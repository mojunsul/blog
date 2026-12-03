#!/usr/bin/env bash
# 서버에서 실행: deploy 워크플로가 .env.next를 보낸 뒤 배포할 커밋의 이 스크립트를 실행한다.
# 쉬는 색(blue/green)에 새 버전을 띄워 확인한 뒤 Nginx가 보내는 색을 바꾼다.
set -Eeuo pipefail

SHA=$1
cd "$HOME/blog"
COMPOSE="docker compose -f infra/docker-compose.prod.yml"
ACTIVE=infra/nginx/active/upstream.conf
PREV=$(git rev-parse HEAD)

# 전환 파일이 없으면 blog.conf 기본값(blue)이 현재 색이라, 두 색이 다 떠 있어도 새 색을 현재 색으로 고르지 않는다.
OLD=blue
if [ -f "$ACTIVE" ] && grep -q backend-green "$ACTIVE"; then OLD=green; fi
if [ "$OLD" = blue ]; then NEW=green; else NEW=blue; fi
SWITCHED=0

write_active() {
	printf 'set $backend backend-%s:8080;\nset $frontend frontend-%s:3000;\n' "$1" "$1" > "$ACTIVE.tmp"
	mv "$ACTIVE.tmp" "$ACTIVE"
}

# nginx.conf는 파일 하나 마운트라 git이 교체하면 reload로 반영되지 않아 컨테이너를 다시 만든다. conf.d·active는 디렉터리 마운트라 reload로 된다.
# nginx -t를 먼저 하는 이유: reload는 설정 오류여도 신호만 보내고 0으로 끝난다.
reload_nginx() {
	if git diff --quiet "$1" "$2" -- infra/nginx/nginx.conf; then
		$COMPOSE exec -T nginx nginx -t
		$COMPOSE exec -T nginx nginx -s reload
	else
		$COMPOSE up -d --no-deps --force-recreate nginx
	fi
}

# start_period 60초 + retries x interval 에 여유를 둔 180초
wait_healthy() {
	local i
	for i in $(seq 36); do
		[ "$($COMPOSE ps --format '{{.Health}}' "backend-$1")" = healthy ] && return 0
		sleep 5
	done
	return 1
}

# 5초 간격 최대 6회. frontend는 healthcheck가 없어 기동 직후 실패와 nginx 재생성 시간을 재시도로 넘긴다.
retry() {
	local i
	for i in $(seq 6); do
		"$@" && return 0
		sleep 5
	done
	return 1
}

probe_new_color() {
	$COMPOSE exec -T nginx wget -q -O /dev/null "http://frontend-$NEW:3000/" \
		&& $COMPOSE exec -T nginx wget -q -O /dev/null "http://backend-$NEW:8080/api/v1/posts"
}

probe_nginx() {
	curl -fsSk -o /dev/null https://localhost/ && curl -fsSk -o /dev/null https://localhost/api/v1/posts
}

rollback() {
	trap - ERR
	set +e
	echo "배포 실패: $PREV 로 롤백"
	$COMPOSE logs --tail 50 "backend-$NEW" "frontend-$NEW"
	git checkout -q --detach "$PREV"
	mv infra/.env.prev infra/.env
	write_active "$OLD"
	$COMPOSE up -d --no-build nginx postgres redis
	$COMPOSE up -d --no-build umami umami-db || echo "Umami 기동 실패 (블로그 배포에는 영향 없음)"
	[ "$SWITCHED" = 1 ] && reload_nginx "$SHA" "$PREV"
	# #160 이전 커밋의 compose에는 두 색이 없어 rm이 실패하고, 그때는 orphan 제거가 지운다
	$COMPOSE rm -sf "backend-$NEW" "frontend-$NEW"
	$COMPOSE up -d --no-build --remove-orphans nginx
	retry probe_nginx && echo "롤백 후 헬스체크 통과" || echo "롤백 후에도 헬스체크 실패"
	exit 1
}
trap rollback ERR

cp infra/.env infra/.env.prev
git checkout -q --detach "$SHA"
(umask 077; { cat infra/.env.next; printf 'IMAGE_TAG=%s\n' "$SHA"; } > infra/.env)
rm infra/.env.next

$COMPOSE pull "backend-$NEW" "frontend-$NEW"
$COMPOSE up -d --no-build "backend-$NEW" "frontend-$NEW"
# Umami 실패는 블로그 배포·롤백 판정에 영향을 주지 않는다
$COMPOSE up -d --no-build umami umami-db || echo "Umami 기동 실패 (블로그 배포에는 영향 없음)"

wait_healthy "$NEW"
retry probe_new_color

write_active "$NEW"
SWITCHED=1
$COMPOSE up -d --no-build nginx
reload_nginx "$PREV" "$SHA"
retry probe_nginx

rm infra/.env.prev

# 배포는 끝났으므로 정리 실패가 롤백으로 이어지면 안 된다. prune -af는 갱신 cron이 쓰는 certbot 이미지까지 지워 blog-*만 정리한다.
trap - ERR
$COMPOSE rm -sf "backend-$OLD" "frontend-$OLD" || echo "이전 색 제거 실패 (배포에는 영향 없음)"
$COMPOSE up -d --no-build --remove-orphans nginx || echo "이전 컨테이너 정리 실패 (배포에는 영향 없음)"
docker image ls --filter 'reference=ghcr.io/mojunsul/blog-*' --filter dangling=false --format '{{.Repository}}:{{.Tag}}' \
	| { grep -v ":$SHA$" || true; } | xargs -r docker rmi || echo "이전 이미지 정리 실패 (배포에는 영향 없음)"
docker image prune -f || echo "태그 없는 이미지 정리 실패 (배포에는 영향 없음)"
