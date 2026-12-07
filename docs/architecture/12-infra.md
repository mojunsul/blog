## 12. 인프라와 배포

### 12-1. 로컬 개발
- `infra/docker-compose.yml`로 PostgreSQL과 Redis만 실행 (Redis는 `redis:8`, `127.0.0.1:6379`, 비밀번호 없음, 영속화 없음. 지워져도 다시 로그인하면 된다)
- 시드 데이터는 `local` 프로필로 처음 기동할 때 들어간다. 다시 넣으려면 `docker compose down -v`로 DB 볼륨을 지운 뒤 재기동한다.
- Spring Boot(IDE, `local` 프로필), Next.js(`npm run dev`)는 직접 실행

### 12-2. 서버 (OCI)
- `docker-compose.prod.yml`: nginx, certbot, frontend-blue·frontend-green, backend-blue·backend-green(두 색은 12-6 '블루·그린 배포'), postgres, redis, backup, umami, umami-db (certbot은 12-3, backup은 12-5. 둘 다 `profiles`로 상주하지 않는다. umami·umami-db는 12-8)
  - 최상위 `name: blog-prod`. 로컬용 `docker-compose.yml`과 같은 `infra/`에 있어 이름을 주지 않으면 둘 다 프로젝트 이름이 `infra`가 되고, 볼륨(`infra_postgres-data`)을 함께 써 로컬 시드 DB로 운영 구성이 뜬다.
  - 이미지: `image: ghcr.io/mojunsul/blog-backend:${IMAGE_TAG:-latest}`(frontend는 `blog-frontend`)와 `build: ../backend`(`../frontend`)를 함께 둔다. 로컬은 `IMAGE_TAG=local`로 `up -d --build`, 서버는 `pull` 후 `up -d --no-build`(소스가 없어도 `build`는 빌드할 때만 읽힌다). deploy(12-6)도 이 이름으로 push한다. deploy 전의 첫 배포는 아래 '서버 준비'대로 서버에서 빌드한다.
  - 호스트에 여는 포트는 nginx `80:80`·`443:443`뿐이다. postgres·backend·frontend에는 `ports`를 두지 않는다 (같은 compose 네트워크에서 서비스 이름으로 접속). 예외는 루프백에만 묶는 umami `127.0.0.1:3001:3000`(대시보드 SSH 터널용, 12-8)이다.
  - postgres: `postgres:18`(로컬과 같다), `TZ: UTC`, named volume `postgres-data:/var/lib/postgresql`, `pg_isready` healthcheck(로컬과 같다)
    - `POSTGRES_DB: ${POSTGRES_DB:-blog}`, `POSTGRES_USER: ${POSTGRES_USER:-blog}` (로컬 compose와 같은 기본값)
    - `POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?POSTGRES_PASSWORD is required}`. 비밀번호만 기본값 없이 필수로 둔다. 비거나 없으면 compose가 컨테이너를 만들기 전에 실패해, 로컬 compose의 기본값 `blog`로 운영 DB가 뜨지 않는다.
  - backend(`backend-blue`·`backend-green`): 두 서비스는 같은 정의를 `x-backend` 앵커로 한 번 쓰고 붙인다(frontend도 `x-frontend`로 같다). 12-7의 환경변수를 `env_file`이 아니라 `environment`에 `${VAR}` 치환으로 넣는다 (값은 `infra/.env`). postgres·redis healthy 이후 기동.
    - DB 값은 postgres와 같은 식을 쓴다: `DB_URL: jdbc:postgresql://postgres:5432/${POSTGRES_DB:-blog}`, `POSTGRES_USER: ${POSTGRES_USER:-blog}`, `POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?...}`. `infra/.env`에서 `POSTGRES_DB`·`POSTGRES_USER`를 비워도 두 서비스가 같은 기본값을 받는다 (`env_file`이면 빈 값이 backend에만 그대로 들어가 어긋난다).
    - `REDIS_HOST: redis`, `REDIS_PASSWORD: ${REDIS_PASSWORD:?REDIS_PASSWORD is required}`(redis 서비스와 같은 식).
    - `JWT_SECRET`·`ADMIN_USERNAME`·`ADMIN_PASSWORD`는 기본값 없이 `${VAR}`. 비면 빈 문자열이 들어가 12-7대로 backend 기동이 멈춘다.
    - 공개 페이지 캐시 갱신(M6, 5장 '공개 페이지 캐시 갱신'): `REVALIDATE_URL: http://frontend-<같은 색>:3000/internal/revalidate`(비밀값 아님, `API_INTERNAL_URL`처럼 직접 적는다), `REVALIDATE_SECRET: ${REVALIDATE_SECRET:?REVALIDATE_SECRET is required}`(frontend와 같은 식). 비면 backend는 요청하지 않아 즉시 반영이 조용히 빠지므로, 기동 검사 대신 compose가 실행 전에 실패하게 한다. frontend가 backend에 `depends_on`하므로 backend에는 frontend `depends_on`을 두지 않는다 (순환. frontend가 뜨기 전의 변경은 호출 실패 `WARN`과 60초 갱신으로 처리된다).
  - frontend(`frontend-blue`·`frontend-green`): `API_INTERNAL_URL: http://backend-<같은 색>:8080` (11장 'API 주소 처리'. 새 frontend가 새 backend API와 짝을 이루게 색마다 값만 다르다), `REVALIDATE_SECRET: ${REVALIDATE_SECRET:?REVALIDATE_SECRET is required}` (11장 '렌더링 전략'의 즉시 반영), `SITE_URL: ${SITE_URL:?SITE_URL is required}` (11장 'Metadata', 값은 `infra/.env`). 도메인이 들어가 저장소에 두지 않으므로 `.env`에서 받고, 비면 compose가 컨테이너를 만들기 전에 실패한다 (비어 있으면 글 상세가 모두 오류 화면이 된다).
  - redis (M6, Refresh 토큰 저장소, 10-6): `redis:8`(메이저 태그, 12-7과 같은 이유), `ports` 없음.
    - 비밀번호: `environment`에 `REDISCLI_AUTH: ${REDIS_PASSWORD:?REDIS_PASSWORD is required}`를 두고 `command: ["sh", "-c", "exec redis-server --appendonly yes --requirepass \"$$REDISCLI_AUTH\""]`로 같은 값을 쓴다. `REDISCLI_AUTH`는 `redis-cli`가 읽는 변수라 healthcheck가 비밀번호를 인자로 받지 않는다. compose 네트워크 안이지만 PostgreSQL처럼 비밀번호를 둔다 (umami 등 같은 네트워크의 다른 컨테이너가 접속하지 못하게).
    - healthcheck: `["CMD-SHELL", "redis-cli ping | grep -q PONG"]`(인증이 틀리면 `NOAUTH` 오류를 출력하고도 종료 코드가 0이라 출력을 본다), `interval: 5s`, `timeout: 3s`, `retries: 10`(postgres와 같다).
    - 영속화: AOF(`--appendonly yes`, 기본 `appendfsync everysec`) + named volume `redis-data:/data`. 재시작·배포마다 관리자가 다시 로그인하지 않게 한다. 12-5 백업에는 넣지 않는다: 잃어도 다시 로그인하면 되고, 최대 1초분의 쓰기 손실도 같다.
      - 확인: `docker compose -f infra/docker-compose.prod.yml exec redis redis-cli CONFIG GET appendonly`가 `yes`이고 `exec redis ls /data/appendonlydir`가 성공한다 (`restart`로는 기본 RDB 스냅샷과 컨테이너의 `/data`가 남아 AOF를 확인할 수 없다). 볼륨 영속은 로그인 뒤 `down` → `up -d`(`-v` 없이) 해도 재발급이 성공하는지로 본다.
- PostgreSQL 데이터는 named volume으로 영속화
- 비밀값은 서버의 `infra/.env`에만 둔다. 원본은 GitHub Secrets이고, 자동 배포부터는 deploy가 매번 `.env`를 다시 쓴다 (12-6 '`.env` 동기화')
  - `POSTGRES_PASSWORD`, `JWT_SECRET`, `ADMIN_USERNAME`, `ADMIN_PASSWORD`, `REDIS_PASSWORD`(12-2 redis, `openssl rand -hex 32`. 16진수라 `command`의 셸 인용에 걸리는 문자가 없다), `REVALIDATE_SECRET`(backend·frontend 공용, `openssl rand -hex 32`. 바꾸면 deploy가 두 컨테이너를 함께 다시 만든다), `UMAMI_DB_PASSWORD`, `UMAMI_APP_SECRET`(12-8), 그리고 비밀값은 아니지만 도메인이 든 `SITE_URL`(`https://blog.도메인`, 로컬에서 운영 compose를 띄울 때는 `https://localhost`)과 설치마다 다른 `UMAMI_WEBSITE_ID`(12-8) (Object Storage는 인스턴스 주체로 인증해 키가 없다, 12-5)
  - 비밀값이 아닌 `IMAGE_TAG`(비우면 `latest`)도 `infra/.env.example`에 둔다. 로컬은 셸에서 `IMAGE_TAG=local`로 덮어쓴다. 서버 첫 배포(deploy 이슈 전)에는 `infra/.env`에 `IMAGE_TAG=local`을 둔다는 안내(아래 '서버 준비')도 같은 주석에 적는다.
  - `infra/.env.example`의 기본값 안내 주석은 로컬 compose 기준이므로, 운영 compose는 `POSTGRES_PASSWORD`가 필수라는 점을 함께 적는다.
  - `JWT_SECRET`은 `openssl rand -base64 32`로 만든다 (Base64, 디코딩 후 32바이트 이상, 10-6). 바꾸면 발급된 Access 토큰이 모두 무효가 된다.
  - 관리자 비밀번호 변경 (5장 '관리자 계정 생성', README에 같은 절차를 적는다). 저장소 폴더(`~/blog`)에서:
    1. GitHub Secret `ADMIN_PASSWORD`를 바꾼다 (서버 `.env`는 deploy가 덮어쓰므로 직접 고치지 않는다, 12-6).
    2. `docker compose -f infra/docker-compose.prod.yml exec postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "DELETE FROM admin"'` (다시 만든 관리자는 id가 달라 Redis에 남은 Refresh 토큰이 재발급에서 거절되어 로그인 상태가 풀린다, 10-6. 이미 발급된 Access 토큰은 만료(15분)까지 남는다)
    3. Actions에서 deploy를 `workflow_dispatch`로 실행한다. 새 색 backend가 바뀐 `.env`로 만들어진다 (12-6 '블루·그린 배포'. `restart`는 컨테이너를 다시 만들지 않아 바뀐 값을 읽지 않는다).
    4. 새 비밀번호로 로그인한다. backend가 기동하지 않으면 그 deploy 실행 로그의 롤백 출력(`logs`, 12-6 9단계. 실패한 새 색 컨테이너는 롤백이 지운다)에서 값 검사(5장) 오류를 보고 Secret을 고쳐 3을 다시 한다. 기동하지 못하면 deploy가 이전 `.env`로 롤백하므로 이전 비밀번호로 계정이 다시 만들어진다.
- **서버 준비** (최초 1회, 절차는 README)
  - 인스턴스: `VM.Standard.A1.Flex`(arm64, Always Free) 4 OCPU·24GB 한 대, Canonical Ubuntu 24.04, 부트 볼륨 기본값. 계정은 Pay As You Go라 유휴 Always Free 인스턴스 회수 대상이 아니다. 예약 공인 IP(Reserved Public IP)를 붙인다 (인스턴스를 다시 만들어도 DNS를 고치지 않게).
  - OCI 보안 목록: 수신 TCP 80·443·22 모두 `0.0.0.0/0`. 22는 deploy(12-6)의 GitHub 러너 IP가 고정되지 않아 열고, 키 인증만 허용한다 (`/etc/ssh/sshd_config`의 `PasswordAuthentication no`를 확인).
  - 인스턴스 iptables: Ubuntu 이미지 기본 규칙이 22 외 수신을 `REJECT`하므로 `/etc/iptables/rules.v4`에서 22 규칙 다음 줄에 80·443 `ACCEPT`를 넣고 `iptables-restore`로 적용한다. Docker 설치 전에 한다 (`iptables-restore`는 기존 규칙을 비우고 다시 쓰므로 Docker가 만든 규칙이 지워진다).
  - Docker: 공식 문서의 apt 저장소 방식으로 `docker-ce`·`docker-compose-plugin`을 설치하고 `ubuntu` 사용자를 `docker` 그룹에 넣는다 (`get.docker.com` 스크립트는 문서가 운영용으로 권하지 않는다).
  - 저장소: `git clone https://github.com/mojunsul/blog.git ~/blog` (Public이라 인증이 필요 없다). compose·Nginx 설정은 이 폴더에서 읽는다. 설정 갱신은 deploy(12-6)가 배포 커밋을 체크아웃해 맞춘다 (서버에서 `git pull`하지 않는다).
    - 이 이슈의 설정(certbot 서비스, 443 블록, `.gitignore`)은 머지 전 구현 검증에서 서버로 확인해야 하므로, 최초 발급·첫 배포·확인 방법(12-3)은 기능 브랜치에서 한다: clone 뒤 `git checkout chore/#109-server-https`, 구현 세션이 push하면 `git pull`. PR이 머지되면 돌아가기 전에 브랜치 끝 SHA를 적어 두고(`git rev-parse HEAD`) `git checkout main && git pull`로 돌아간다. merge commit으로 머지하므로 main의 커밋은 브랜치와 다르고, 그사이 main에 다른 `infra/` 변경이 머지됐을 수 있다. `git diff <브랜치 끝 SHA> HEAD -- infra`가 비어 있으면 설정이 같으므로 컨테이너를 다시 띄우지 않고, 차이가 있으면 `docker compose -f infra/docker-compose.prod.yml up -d --force-recreate`로 모든 서비스를 다시 만든다. Nginx 설정(`nginx.conf`·`conf.d/`, 12-4)은 마운트만 되어 있어 compose 정의가 같으면 `up -d`가 컨테이너를 다시 만들지 않고, 파일 하나를 마운트한 `nginx.conf`는 git이 파일을 교체하면 reload로도 반영되지 않기 때문이다. nginx로 좁히지 않는 이유: 같은 차이에 다른 서비스의 마운트 파일이 섞여도 놓치지 않고, 한 번뿐인 절차라 수 초 다운타임은 문제되지 않는다 (`infra/.env`·`infra/certbot/`은 git이 추적하지 않아 브랜치를 바꿔도 남는다).
  - `.env`: `infra/.env.example`을 `infra/.env`로 복사해 채우고 `chmod 600`. 같은 값을 GitHub Secrets(12-6 표)에도 등록한다. 첫 자동 배포부터 deploy가 이 파일을 다시 쓴다.
  - 첫 배포 이미지는 서버에서 빌드한다: `infra/.env`에 `IMAGE_TAG=local`을 두고 `docker compose -f infra/docker-compose.prod.yml up -d --build`. 서버도 arm64라 그대로 빌드된다. 로컬에서 빌드해 GHCR에 수동 push하는 방식은 쓰기 토큰(PAT)을 따로 만들어 관리해야 해 택하지 않았다. `IMAGE_TAG`를 셸이 아니라 `.env`에 두는 이유: 이후 `up`·`run`에서 빠지면 `latest`를 GHCR에서 받으려다 실패한다. 첫 자동 배포부터 deploy가 커밋 SHA로 바꾼다 (12-6).
  - 순서: 서버 준비 → DNS(12-3) → `.env` → 인증서 최초 발급(12-3) → 첫 배포 → Healthchecks.io 설정(12-9) → 갱신 cron(12-3) → OCI 설정(12-5) → 이미지 저장소 설정(12-10, 12-5의 동적 그룹을 쓴다). 두 crontab 줄에 ping URL이 들어가므로 Healthchecks.io 설정이 먼저다. 인증서가 없으면 nginx가 기동하지 못하므로 발급이 배포보다 먼저다. 기존 서버를 새 서버로 옮길 때(복구)는 첫 배포 대신 12-5 '복구'의 운영 DB 복구를 하고, 그 마지막 단계에서 백업 crontab을 다시 등록한다.
- 모든 상주 서비스에 `restart: unless-stopped` (실행할 때만 뜨는 certbot은 제외, 12-3)
- backend에 `healthcheck` 설정 (`/actuator/health`), frontend는 같은 색 backend healthy 이후 기동 (`depends_on: condition: service_healthy`). nginx에는 `depends_on`을 두지 않는다: nginx는 업스트림 이름을 요청 때 확인하므로(12-4 '업스트림 이름 확인') backend·frontend가 아직 없어도 기동하고, 그동안 `502`다. backend에 묶으면 한 색만 떠 있는 평소에 다른 색이 없어 nginx를 `up`할 때마다 그 색까지 띄운다.
  - `curl -fsS http://localhost:8080/actuator/health`(JRE 이미지에 `curl`이 있다, 12-7), `interval: 10s`, `timeout: 3s`, `retries: 5`, `start_period: 60s`(작은 서버에서 JVM 기동과 Flyway가 끝나기 전 실패를 세지 않게)
- **로그 용량 제한** (디스크가 작아서 필수). 모든 서비스에 같은 값을 `x-logging` 앵커로 한 번 정의해 붙인다.
  ```yaml
  logging:
    driver: json-file
    options:
      max-size: "10m"
      max-file: "3"
  ```

### 12-3. HTTPS (Nginx + Certbot)
**도메인·DNS**
- 도메인은 Cloudflare Registrar에서 산다 (`.com` 등, `.kr`은 팔지 않는다). 원가로 팔아 연장 가격이 오르지 않고, 등록과 함께 DNS가 Cloudflare로 정해져 1장과 맞는다. 실제 이름은 저장소 어디에도(설정 파일·README·문서) 두지 않는다 (아래).
- Cloudflare DNS(1장)에 A 레코드 `blog` → 예약 공인 IP(12-2). 프록시 상태는 **DNS only**(회색 구름)로 둔다. 프록시를 켜면 Cloudflare가 TLS를 끝내고 Nginx의 `$remote_addr`가 Cloudflare IP가 되어, IP당 rate limit(12-4)이 방문자를 한 묶음으로 센다.
- 저장소의 설정 파일에는 도메인을 쓰지 않는다. `server_name _`이고 인증서는 `--cert-name blog`로 발급해 경로가 `/etc/letsencrypt/live/blog/`로 고정된다. README·문서의 명령에는 자리표시자 `blog.도메인`·`<이메일>`만 쓰고, 실제 값은 서버에서 명령을 실행할 때만 입력한다. 실제 도메인이 들어가는 곳은 Cloudflare DNS와 서버에 남는 인증서 설정(`infra/certbot/conf`, git 제외)뿐이다.

**compose** (12-2)
- `certbot`: `certbot/certbot:v5.8.0`. 이 이미지는 메이저 태그가 없고 `latest`는 메이저가 바뀌어도 따라가므로 정확한 버전으로 고정한다 (12-7 메이저 태그 원칙의 예외). `profiles: [certbot]`이고 `restart`를 두지 않는다: 상주하지 않고 `docker compose -f infra/docker-compose.prod.yml run --rm certbot <명령>`으로만 실행한다 (배포의 `up -d`는 띄우지 않는다). 로그 옵션은 다른 서비스와 같다.
- 인증서와 ACME 웹루트는 호스트 폴더를 bind mount 한다: `./certbot/conf:/etc/letsencrypt`, `./certbot/www:/var/www/certbot` (nginx는 둘 다 `:ro`). named volume이 아닌 이유: 최초 발급 때 compose 밖의 임시 Nginx가 같은 웹루트를 읽어야 하고, 로컬에서 자체 서명 인증서를 같은 경로에 넣기 쉽다. `infra/certbot/`은 개인 키가 있어 `.gitignore`에 넣는다.
- nginx: `443:443`을 열고 위 두 폴더를 마운트한다.

**Nginx** (`conf.d/blog.conf`, 12-4)
- 80 server: `location /.well-known/acme-challenge/ { root /var/www/certbot; }`, 그 외는 `location / { return 301 https://$host$request_uri; }`.
- 443 server: `listen 443 ssl;`, `http2 on;`, `ssl_certificate /etc/letsencrypt/live/blog/fullchain.pem;`, `ssl_certificate_key /etc/letsencrypt/live/blog/privkey.pem;`. 프로토콜·암호 목록은 Nginx 기본값(TLSv1.2·TLSv1.3)을 쓴다. 12-4의 프록시 헤더·보안 헤더·location은 모두 이 블록에 둔다.
- HSTS: 443 server에 `add_header Strict-Transport-Security "max-age=31536000" always;`. `includeSubDomains`·`preload`는 두지 않는다: `blog.`의 하위 도메인은 쓰지 않고, preload 목록은 등록 후 빼기 어렵다.
- 인증서 파일이 없으면 nginx가 기동하지 못하고 재시작을 반복한다. 그래서 최초 발급은 compose를 띄우기 전에 아래 절차로 한다.

**최초 발급** (서버, 저장소 폴더에서 1회)
1. `dig +short blog.도메인`이 예약 공인 IP를 돌려주는지 확인한다.
2. 임시 Nginx로 웹루트를 연다: `docker run -d --rm --name acme -p 80:80 -v "$PWD/infra/certbot/www:/usr/share/nginx/html:ro" nginx:1-alpine`. 이미지 기본 설정이 80에서 `/usr/share/nginx/html`을 서빙하므로 설정 파일이 따로 필요 없다.
3. `docker compose -f infra/docker-compose.prod.yml run --rm certbot certonly --webroot -w /var/www/certbot --cert-name blog -d blog.도메인 -m <이메일> --agree-tos --no-eff-email --dry-run`이 성공하면 `--dry-run`을 빼고 다시 실행한다. 이메일은 저장소에 넣지 않고 명령에만 쓴다. 실패하면 오류(DNS·80 포트)를 고친 뒤 `--dry-run`부터 다시 한다. `--dry-run`은 스테이징 서버를 써서 반복 실패해도 실제 발급 제한에 걸리지 않는다.
4. `docker stop acme` 후 첫 배포(12-2 '서버 준비')를 한다.
- 웹루트로 발급하는 이유: `--standalone`은 임시 Nginx 없이 한 줄이지만 갱신 설정에 standalone이 저장돼, nginx가 80을 쓰는 동안 `certbot renew`가 실패한다. 더미(자체 서명) 인증서를 먼저 넣어 nginx를 띄운 뒤 지우고 발급하는 방식은 단계가 더 많다.

**갱신** (호스트 cron)
- `ubuntu` 사용자 crontab에 한 줄을 둔다 (README에 같은 줄을 적는다):
  ```
  17 3 * * * cd $HOME/blog && { docker compose -f infra/docker-compose.prod.yml run --rm -T certbot renew -q && docker compose -f infra/docker-compose.prod.yml exec -T nginx nginx -s reload && echo | openssl s_client -connect 127.0.0.1:443 2>/dev/null | openssl x509 -noout -checkend 1209600 && curl -fsS -m 10 --retry 5 -o /dev/null <ping URL>; } >> $HOME/certbot-renew.log 2>&1
  ```
  - 끝의 두 단계는 실패 알림(12-9)이다: Nginx가 실제로 내보내는 인증서가 14일(`1209600`초) 넘게 남았을 때만 Healthchecks.io에 성공 신호를 보낸다. 파일이 아니라 443 응답을 보므로 갱신·reload·마운트 중 어디가 어긋나도 걸린다. 갱신이 정상이면 남은 기간이 수명의 1/3(64일 인증서는 약 21일) 아래로 내려가지 않아 14일 조건이 정상 상태에서 실패하지 않는다. `-checkend`는 남은 기간이 그보다 짧으면 `Certificate will expire`를 출력하고 1로 끝난다. `openssl`은 Ubuntu 이미지 기본 패키지다.
  - `certbot renew`는 수명의 약 1/3이 남은 인증서만 갱신하므로(certbot 4.0+ 기본값, 90일 인증서는 30일·64일 인증서는 약 21일. Let's Encrypt가 ARI로 더 이른 시점을 알려 주면 그때 갱신한다) 매일 돌려도 대부분 아무것도 하지 않는다. reload는 갱신 여부와 상관없이 매일 한다 (graceful이라 연결이 끊기지 않는다). `--deploy-hook`은 certbot 컨테이너 안에서 실행돼 nginx 컨테이너에 신호를 보낼 수 없다.
  - `-T`: cron에는 TTY가 없어 `run`·`exec`가 TTY를 붙이려다 실패하지 않게 한다.
- certbot 컨테이너 루프(상주하며 12시간마다 `renew`) 대신 cron인 이유: 루프 방식은 reload를 위해 nginx의 `command`도 셸 루프로 덮어써야 해 이미지 기본 진입 스크립트를 건너뛰고, 두 루프의 주기가 따로 돈다. cron은 명령이 한 줄로 드러나고 갱신 직후 reload된다.
- 실패 처리: `renew`가 실패하면 reload를 건너뛰고 오류가 `~/certbot-renew.log`에 남는다. 다음 날 다시 시도하며, 수명의 1/3이 남은 때부터 시도하므로 그 안에 고치면 된다. Let's Encrypt는 만료 안내 메일을 보내지 않으므로, 줄의 어느 단계든 실패하면 성공 신호가 가지 않아 그날 알림 메일이 온다 (12-9). 메일을 받으면 `~/certbot-renew.log`를 보고 고친 뒤 crontab 줄의 명령을 셸에서 한 번 실행한다. 남은 기간은 `docker compose -f infra/docker-compose.prod.yml run --rm certbot certificates`의 `VALID: N days`로 본다 (Let's Encrypt는 2027-02-10부터 기본 64일로 발급한다). README의 인증서 갱신 절차에 이 대응과 명령을 적는다. `-q`라 성공하면 certbot은 출력이 없어 로그가 거의 늘지 않으므로 따로 정리하지 않는다.

**로컬에서 운영 compose 띄우기**
- 443 블록 때문에 인증서가 있어야 nginx가 뜬다. 자체 서명 인증서를 같은 경로에 만든다: `mkdir -p infra/certbot/conf/live/blog && openssl req -x509 -nodes -newkey rsa:2048 -days 30 -subj /CN=localhost -keyout infra/certbot/conf/live/blog/privkey.pem -out infra/certbot/conf/live/blog/fullchain.pem`
- 이후 12-4 '확인 방법'의 `http://localhost`는 `https://localhost`(`curl -k`, 브라우저는 경고 화면에서 계속 진행)로 바꿔 읽는다. `http://localhost`는 `301`이다.

**확인 방법** (서버, 이슈 완료 조건. `blog.도메인`은 실제 도메인)
- 브라우저로 `https://blog.도메인`에서 관리자 로그인 → 글 작성(`PUBLISHED`) → 글 목록·상세를 확인한다.
- `curl -sI http://blog.도메인/posts`가 `301`이고 `Location: https://blog.도메인/posts`. `curl -sI https://blog.도메인/`에 `Strict-Transport-Security: max-age=31536000`이 있다.
- `docker compose -f infra/docker-compose.prod.yml run --rm certbot renew --dry-run`이 성공한다. crontab 줄의 명령을 셸에서 한 번 직접 실행해 종료 코드 0과 `certbot-renew.log`를 확인한다.
- 서버 밖(로컬 PC)에서 `nc -z -w 3 <공인 IP> 5432`·`8080`·`3000`이 실패하고, `curl -s -o /dev/null -w '%{http_code}\n' https://blog.도메인/actuator/health`가 `404`(Next)다.
- 관리자 비밀번호 변경: README 절차(12-2)대로 바꾼 뒤 새 비밀번호로 로그인되고 이전 비밀번호는 `401`이다.

### 12-4. Nginx 설정 요점
nginx 이미지는 `nginx:1-alpine`(12-7과 같은 메이저 태그 원칙). `infra/nginx/nginx.conf`를 `/etc/nginx/nginx.conf`로, `infra/nginx/conf.d/`를 `/etc/nginx/conf.d/`로, 전환 파일 디렉터리 `infra/nginx/active/`를 `/etc/nginx/active/`로(12-6 '블루·그린 배포') 읽기 전용 마운트한다. 접근·오류 로그는 이미지 기본대로 표준 출력·표준 오류로 나가 Docker 로그 제한(12-2)을 받는다.

- `nginx.conf` (`http` 블록)
  - `server_tokens off;` (`Server: nginx`만 남는다. 업스트림의 `Server` 헤더는 Nginx가 기본으로 숨긴다)
  - 접근 로그 형식: 기본 `combined` 뒤에 `rt=$request_time rid=$request_id`를 붙인 `main`
  - gzip: `gzip on`, `gzip_types`에 `application/json`·`text/css`·`application/javascript`·`image/svg+xml`, `gzip_min_length 1024`. 주 대상은 `/api` JSON이다 (Spring은 압축하지 않는다). Next 응답은 Next가 직접 압축해 `Content-Encoding`이 있어 Nginx가 다시 압축하지 않는다.
  - `client_max_body_size 2m;` — 글 작성·수정 요청 본문은 `content` 최대 100,000자 기준 약 600KB 이하다 (8-4). 기본값 1MB를 그대로 쓰지 않고 여유를 두어 명시한다. 이미지 업로드 한 곳만 아래 location에서 `6m`으로 늘린다.
  - 업스트림 이름 확인: `resolver 127.0.0.11 valid=10s;`(Docker 내장 DNS). `proxy_pass`에 호스트 이름을 그대로 쓰면 오픈소스 Nginx는 설정을 읽을 때 한 번만 확인해, frontend보다 먼저 뜨면 `host not found in upstream`으로 종료되고, 컨테이너를 다시 만들어 IP가 바뀌면 옛 IP로 보내 `502`가 이어진다. 그래서 `conf.d/blog.conf`의 `proxy_pass`는 변수로 써서 요청 때 확인하고 결과를 10초 캐시한다. `upstream` 블록의 `server ... resolve`(1.27.3 이상)는 메이저 태그(`1-alpine`)로는 버전을 보장하기 어렵고 국내 자료도 적고, 배포마다 nginx를 재시작하는 방식은 배포 절차가 늘고 기동 순서 문제가 남아 둘 다 택하지 않았다. 이름을 확인하지 못하면(컨테이너가 없을 때) `502`다.
  - rate limit zone (키 `$binary_remote_addr`, IP당)
    | zone | 대상 | `rate` | `burst` |
    |---|---|---|---|
    | `login` (1m) | `/api/v1/auth/login` | `5r/m` | `5 nodelay` |
    | `api` (10m) | 그 외 `/api/`, `/stats/api/send`(12-8) | `10r/s` | `20 nodelay` |
    | `views` (1m) | `POST /api/v1/posts/{slug}/views`(8-2) | `10r/m` | `10 nodelay` |
    | `search` (1m) | `q`가 있는 `/search`와 `/api/` 요청 | `30r/m` | `10 nodelay` |
    - 로그인: 연속 6회(1 + burst)까지 바로 처리하고, 그 뒤는 12초에 1회. 관리자 1명이 비밀번호를 몇 번 틀리는 정도는 막히지 않고, 대입 공격은 분당 5회로 줄어든다.
    - `api`: 서버 컴포넌트의 API 호출은 Nginx를 거치지 않으므로(`http://backend-<색>:8080`, 3장) 브라우저가 직접 부르는 요청(관리자 화면 API, Umami 수집 `/stats/api/send`)만 받는다. 관리자 화면 한 번에 몇 건, 수집은 페이지 이동 한 번에 1건(12-8)이라 같은 IP 카운터를 나눠 써도 여유가 크다.
    - `views`: 글 상세 한 번에 1건이다. 연속 11회(1 + burst)까지 바로 처리하고 그 뒤는 6초에 1회라, 글을 빠르게 넘겨 읽는 방문자는 막히지 않고 쿠키를 버리며 부르는 반복 증가는 IP당 분당 10회로 묶인다. 인증 없이 상태를 바꾸는 요청이라 `api`보다 좁게 따로 둔다. 거절(`429`)은 프론트가 무시한다 (11장 '글 상세 페이지').
    - `search`: 공개 검색은 인덱스를 쓰지 못하는 `like`라(8-1) 한 번에 공개 글 본문 전체를 두 번(목록·count) 훑고, 결과를 캐시하지 않는다 (11장 '검색 페이지'). 서버 컴포넌트의 검색 API 호출은 Nginx를 거치지 않으므로 페이지 경로 `/search`에서 센다. 브라우저가 `/api/v1/posts?q=`를 바로 부르면 `api`(초당 10회)만 걸려 우회되므로 `/api/`에도 같은 zone을 함께 건다. 키는 `map $args $search_limit_key { "~(^|&)(q|%71)=[^&]" $binary_remote_addr; default ""; }`라 값이 있는 `q`가 하나도 없는 요청은 세지 않는다 (Nginx는 키가 빈 요청을 세지 않는다). 그래서 공개 페이지마다 헤더 `<Form>`이 보내는 `/search` prefetch(`next/form`은 화면에 보이면 `action` 경로를 `q` 없이 prefetch한다)와 `q` 없는 API 호출은 쓰지 않는다. `$arg_q`(첫 번째 `q`만 봄)를 쓰지 않는 이유: `?q=&q=a`처럼 같은 키를 여러 개 보내면 첫 값이 비어 세지 않고 지나간다. `%71`을 함께 보는 이유: Tomcat의 요청 파라미터와 Next의 `searchParams`(`URLSearchParams`)는 값뿐 아니라 이름도 디코딩해 `?%71=a`를 `q=a` 검색으로 처리하므로, 원문 `$args`에서 `q`만 보면 세지 않고 지나간다 (`%71`은 숫자뿐이라 대소문자가 없다). `q`의 값 검사(공백만 있는 값, `%20` 등)는 하지 않는다: 인코딩된 원문이 비었는지만 보고, 세는 쪽으로 틀려도 정상 사용에 지장이 없다.
      - 수치: 연속 11회(1 + burst)까지 바로 처리하고 그 뒤는 2초에 1회. 검색 한 번은 페이지 요청 1건과 결과 화면의 `Pagination` 링크 prefetch(이전·다음 최대 2건)라 몇 번 연달아 검색하거나 결과를 넘겨도 막히지 않고, 반복 요청은 IP당 분당 30회(본문 전체 훑기 60번)로 묶인다. `api`를 그대로 쓰지 않는 이유: 분당 600회까지 허용해 막는 효과가 없다. 같은 IP를 나눠 쓰는 방문자(회사·공용 NAT)가 함께 묶이는 것은 개인 블로그 검색 빈도로 보아 받아들인다.
    - `limit_req_status 429;` (기본값 `503`은 서버 장애와 구분되지 않는다)
- `conf.d/blog.conf` (`server_name _`): 80 server는 ACME 경로와 HTTPS 리다이렉트만 두고(12-3), 아래 항목은 모두 443 server에 둔다.
  - `server` 블록에 기본값 `set $backend backend-blue:8080;`, `set $frontend frontend-blue:3000;`을 두고 바로 다음 줄에 `include /etc/nginx/active/*.conf;`로 전환 파일의 `set`이 덮어쓰게 한다(12-6 '블루·그린 배포'. glob이라 파일이 없어도 기동하고 그때는 blue로 보낸다). `proxy_pass http://$backend;`처럼 쓴다. URI 부분(끝의 `/`)을 붙이지 않으므로 변수를 써도 요청 URI가 그대로 전달된다 (`/api/...` 경로 유지, 3장).
  - `location /api/` → `proxy_pass http://$backend;` + `limit_req zone=api ...` + `limit_req zone=search burst=10 nodelay;` (한 location의 `limit_req` 여러 개는 모두 적용되어 하나라도 넘으면 `429`). `login`·`views`·`/api/v1/admin/images` location에는 `search`를 걸지 않는다 (`q`를 받지 않는다).
  - `location = /api/v1/auth/login` → 같은 `proxy_pass` + `limit_req zone=login ...` (이 location에는 `api` zone을 겹쳐 걸지 않는다)
  - `location ~ ^/api/v1/posts/[^/]+/views$` → 같은 `proxy_pass` + `limit_req zone=views ...` (`api` zone을 겹쳐 걸지 않는다). 접두사 location `/api/`에 `^~`가 없어 정규식이 맞으면 정규식 location이 쓰인다. 메서드를 나누지 않는 이유: 이 경로에는 POST 말고 쓸 메서드가 없다.
  - `location = /api/v1/admin/images` → 같은 `proxy_pass` + `/api/`와 같은 `limit_req zone=api ...` + `client_max_body_size 6m;` (8-4 이미지 업로드: 파일 5MB + multipart 경계 여유, Spring `max-request-size`와 같은 값). 서버 전체 값을 올리지 않는 이유: 다른 API는 2MB로 충분하고, 큰 본문을 받는 곳을 인증이 필요한 한 경로로 좁힌다. `client_max_body_size`는 `proxy_set_header`와 달리 location에 두어도 `server` 블록의 다른 값을 끊지 않는다.
  - `location = /stats/script.js`, `location = /stats/api/send` → Umami (`set $umami umami:3000;`, 12-8)
  - `location ^~ /internal/` → `return 404;`. 프론트의 캐시 갱신 Route Handler(11장 '렌더링 전략')는 backend만 compose 네트워크로 부르므로 외부에 열지 않는다. 시크릿이 있어도 바깥에서 닿을 이유가 없는 경로라 막는다. `^~`라 정규식 location이 끼어들지 않는다.
  - `location = /search` → `location /`와 같은 `proxy_buffering off;` + `proxy_pass http://$frontend;`에 `limit_req zone=search burst=10 nodelay;`. exact location은 쿼리 문자열과 무관하게 경로로 맞추므로 클라이언트 이동의 RSC 요청(`/search?q=..&_rsc=..`)도 여기에 걸린다. `/search/`(끝 `/`)는 `location /`로 가고 Next가 `/search`로 리다이렉트해 다시 여기를 거친다.
  - `location /` → `proxy_pass http://$frontend;` + `proxy_buffering off;`. Nginx가 응답을 버퍼링하면 Next의 `Suspense` 스트리밍(11장 '렌더링 전략')이 끝날 때까지 묶여 나간다. Next 문서는 `next.config`에서 `X-Accel-Buffering: no` 헤더를 붙이는 방법도 들지만, 프록시 동작이라 Nginx 설정에 둔다.
  - `/actuator`, `/swagger-ui`, `/v3/api-docs`는 따로 막지 않는다. `/api/`로 시작하지 않아 `location /`(frontend)로 가고 Next의 404가 나간다 (3장).
  - 프록시 헤더는 `server` 블록에 한 번 둔다: `Host $host`, `X-Real-IP $remote_addr`, `X-Forwarded-For $proxy_add_x_forwarded_for`, `X-Forwarded-Proto $scheme`, `X-Request-Id $request_id`(클라이언트가 보낸 값을 덮어씀. 32자 16진수라 백엔드 형식 검사(5장 '로깅')를 통과한다). `proxy_hide_header X-Powered-By;`(Next가 붙이는 프레임워크 정보)도 같이 둔다.
  - 보안 헤더(`server` 블록, `always`로 오류 응답에도): `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`. 이 블로그를 다른 사이트가 iframe으로 넣을 일이 없어 `SAMEORIGIN`도 두지 않는다 (Giscus는 우리가 남의 iframe을 넣는 쪽이라 상관없다). CSP `frame-ancestors`는 CSP 전체를 설계할 때 함께 정한다 (그때 Giscus용 `script-src`·`frame-src https://giscus.app`도 넣는다, 11장 '글 상세 페이지'). HSTS도 여기에 같이 둔다 (값은 12-3).
  - `proxy_set_header`·`add_header`는 location에서 하나라도 쓰면 `server` 블록 값을 물려받지 않으므로 location에는 두지 않는다.
- backend·frontend가 내려가 있으면 Nginx 기본 `502` HTML이 나간다. 브라우저의 API 호출은 프론트가 `code: null`인 `ApiError`로 처리하고(11장 '에러 처리'), 페이지 요청은 그 HTML이 그대로 보인다. 배포는 전환 전에 새 색을 확인하고(12-6 '블루·그린 배포') 끊기는 경우가 드물어 별도 오류 페이지는 두지 않는다.
- 429 응답 본문은 Nginx 기본 HTML이다. 프론트는 ProblemDetail이 아닌 응답을 `code: null`로 바꾸고(11장 '에러 처리'), 로그인 화면(11장 '관리자 인증')과 관리자 화면은 이미 429를 각 화면 결과 표의 "그 외" 행 문구로 보여 주므로 프론트를 바꾸지 않는다. 429 전용 문구는 관리자 1명이 겪을 일이 드물어 두지 않는다.
  - `/search`의 429도 Nginx 기본 HTML이 그대로 보인다 (주소로 들어오면 그 HTML, 헤더 검색의 클라이언트 이동은 RSC가 아닌 응답이라 Next가 전체 페이지 이동으로 바꿔 같은 HTML). 결과 화면의 prefetch가 `429`여도 화면에는 드러나지 않는다. 사람이 검색해서는 닿기 어려운 수치라 전용 오류 페이지(`error_page`)를 두지 않는다.

**확인 방법** (로컬, 이슈 완료 조건. HTTPS(12-3) 추가 후에는 12-3 '로컬에서 운영 compose 띄우기'를 먼저 한다)
- 실행: `infra/.env`에 12-7의 backend 환경변수(`JWT_SECRET`, `ADMIN_USERNAME`, `ADMIN_PASSWORD`, DB 계정, `REDIS_PASSWORD`), backend·frontend 공용 `REVALIDATE_SECRET`(`openssl rand -hex 32`, 12-2)과 frontend의 `SITE_URL`, Umami 필수 값 두 개(12-8 '환경변수')를 채우고 `IMAGE_TAG=local docker compose -f infra/docker-compose.prod.yml up -d --build`. 조회 명령(`ps`·`logs`)은 파일 없이 `-p blog-prod`로 하고, 컨테이너를 만드는 명령(`up` 등)은 `-p`만으로는 파일을 찾지 못해 위와 같이 `IMAGE_TAG=local`과 `-f infra/docker-compose.prod.yml`을 붙인다. `docker compose -p blog-prod ps`에서 backend-blue·backend-green이 `healthy`이고 (서비스를 지정하지 않은 `up`이라 두 색이 다 뜬다, 12-6 '블루·그린 배포') nginx만 `0.0.0.0:80->80/tcp`·`0.0.0.0:443->443/tcp`를 가진다.
- 로그인: prod 설정 그대로(`Secure` 쿠키) 확인한다. Chromium 계열 브라우저(Chrome·Edge)는 `http://localhost`를 보안 컨텍스트로 보아 `Secure` 쿠키를 HTTP에서도 저장·전송한다 (설계 때 Chromium으로 확인). 그래서 `blog.auth.secure-cookie`를 끄는 로컬용 덮어쓰기를 두지 않는다. Safari 등 다른 브라우저로는 확인하지 않는다.
- 브라우저에서 관리자 로그인 → 글 작성(`PUBLISHED`) → 글 목록·상세(`/`, `/posts/{slug}`) 순으로 확인한다. 운영 DB에는 시드가 없어 처음에는 목록이 비어 있다.
- 필수 비밀번호: `infra/.env`의 `POSTGRES_PASSWORD`를 비우고 `docker compose -f infra/docker-compose.prod.yml config`가 `POSTGRES_PASSWORD is required`로 실패한다.
- 재생성 후 연결: `IMAGE_TAG=local docker compose -f infra/docker-compose.prod.yml up -d --force-recreate --no-deps backend-blue frontend-blue` 뒤 backend-blue가 `healthy`가 되면 `curl -s -o /dev/null -w '%{http_code}\n' http://localhost/`와 `/api/v1/posts`가 `502`가 아니라 `200`이다 (nginx는 그대로 둔 채).
- 600KB 본문: 관리자 화면 콘솔에서 `content`를 `"가" + "\u0001".repeat(99999)`(JSON에서 약 600KB, 8-4)로 `POST /api/v1/admin/posts`를 `X-XSRF-TOKEN`과 함께 보내 `201`. 확인한 글은 삭제한다.
- 이미지 업로드 본문 크기: `head -c 3000000 /dev/zero | curl -s -o /dev/null -w '%{http_code}\n' -X POST -H 'Content-Type: application/octet-stream' --data-binary @- http://localhost/api/v1/admin/images`가 `403`(CSRF 없음: 10장대로 CSRF 필터가 인가보다 먼저다. location이 빠져 서버 블록 2m이 걸리면 `413`. 폼 형식이면 Tomcat이 본문을 파라미터로 읽으므로 `Content-Type`을 바꾼다), `head -c 7000000`(7MB)은 `413`(Nginx 6m), 같은 3MB를 `/api/v1/admin/posts`로 보내면 `413`(서버 블록 2m).
- 비노출: `curl -i http://localhost/actuator/health`·`/swagger-ui/index.html`·`/v3/api-docs`가 Spring 응답(JSON)이 아니라 Next 404. `curl -s -o /dev/null -w '%{http_code}\n' -X POST -H "X-Revalidate-Secret: $(grep ^REVALIDATE_SECRET= infra/.env | cut -d= -f2)" http://localhost/internal/revalidate`가 `404`(Nginx, 맞는 시크릿이어도)이고, 같은 요청을 `docker compose -f infra/docker-compose.prod.yml exec backend-blue curl ... http://frontend-blue:3000/internal/revalidate`로 보내면 `204`다. `nc -z localhost 5432`·`8080`·`3000`이 실패한다 (로컬 개발용 PostgreSQL·`bootRun`·`npm run dev`를 끈 상태에서).
- rate limit: `for i in $(seq 10); do curl -s -o /dev/null -w '%{http_code}\n' -X POST http://localhost/api/v1/auth/login; done`에서 앞 6회는 `403`(CSRF 없음), 이후 `429`.
  - 검색: `for i in $(seq 15); do curl -s -o /dev/null -w '%{http_code}\n' 'http://localhost/search?q=a'; done`에서 앞 11회는 `200`, 이후 `429`. 이어서 `/`·`/posts/{위에서 작성한 글 slug}`·`/search`(`q` 없음)는 `429`가 아니고, `'http://localhost/api/v1/posts?q=a'`·`'http://localhost/api/v1/posts?%71=a'`·`'http://localhost/search?%71=a'`는 `429`다 (같은 zone, 인코딩된 이름도 센다). 30초쯤 기다려 제한이 풀린 뒤 같은 반복을 `'http://localhost/api/v1/posts?q=a'`로 보내면 앞 11회는 `200`, 이후 `429`다 (`api` zone의 burst 20보다 먼저 걸린다).
  - 조회수: `for i in $(seq 15); do curl -s -o /dev/null -w '%{http_code}\n' -X POST http://localhost/api/v1/posts/nope/views; done`에서 앞 11회는 `404`(없는 글, CSRF 없이 통과), 이후 `429`. 그동안 `GET /api/v1/posts`는 `429`가 아니다 (zone이 따로다).
- 헤더: `curl -sI http://localhost/`에 `X-Content-Type-Options`·`X-Frame-Options`가 있고 `Server: nginx`(버전 없음), `X-Powered-By`가 없다.
- 요청 ID: `curl -si -H 'X-Request-Id: client-abc' -X POST http://localhost/api/v1/auth/login`(제한이 풀린 뒤)의 응답 `X-Request-Id`가 `client-abc`가 아닌 32자 16진수이고, `docker compose -p blog-prod logs nginx`의 `rid=`와 같다. backend 로그 대조는 브라우저 로그인 한 번으로 한다: 로그인 성공 `INFO`의 `requestId`가 같은 요청의 Nginx `rid=`와 같다.
- 로그 옵션: 각 컨테이너의 `docker inspect -f '{{.HostConfig.LogConfig}}'`가 `json-file`, `max-size:10m`, `max-file:3`.

### 12-5. DB 백업
호스트 cron이 매일 `infra/backup/backup.sh`를 실행한다: postgres 컨테이너의 `pg_dump`(custom 형식) → 호스트 임시 파일 → compose `backup` 서비스(OCI CLI)가 Object Storage 버킷 `blog-backup`에 업로드. 보관은 버킷의 수명 주기 규칙(14일)이 한다. **복구 절차를 README에 적고, 최소 한 번은 실제로 복구 테스트를 한다.**

**결정**
- 호스트 cron: 인증서 갱신(12-3)과 같은 방식이라 명령이 crontab 한 줄로 드러난다. backup 컨테이너 안에서 cron을 돌리면 cron 데몬이 든 이미지를 따로 만들어야 한다. `pg_dump`는 postgres 컨테이너에서 `exec`로 실행해, 클라이언트 버전이 항상 서버와 같다 (`pg_dump`는 서버보다 낮은 버전이면 덤프를 거부한다).
- 덤프 형식은 custom(`-Fc`): 기본으로 압축되어 gzip 단계가 필요 없고, `pg_restore`의 `--no-owner`·`--exit-on-error`·테이블 단위 복구를 쓸 수 있다. plain SQL + gzip은 읽기 쉽지만 `psql`이 오류 뒤에도 계속 진행해(`ON_ERROR_STOP`을 따로 줘야 한다) 택하지 않았다.
- 업로드는 OCI CLI + **인스턴스 주체**(instance principal): 서버 인스턴스 자체가 권한을 받아, 저장하는 키가 없다 (AWS EC2의 IAM 역할과 같은 방식). S3 호환 API는 `aws` CLI로 익숙하지만 사용자에 묶인 고정 키(Customer Secret Key)를 `.env`·GitHub Secrets·deploy 동기화(12-6)로 관리해야 해 택하지 않았다. 그래서 `infra/.env.example`에 백업 값을 추가하지 않는다. 네임스페이스는 CLI가 요청 때 조회하고 리전은 인스턴스 리전을 쓴다.
- 서버 권한은 객체 생성·조회·읽기만 준다 (삭제·덮어쓰기 없음). 서버가 털려도 지난 백업을 지우거나 덮어쓸 수 없고, 정리는 Object Storage 서비스의 수명 주기 규칙이 한다. 그래서 스크립트는 보관 정리를 하지 않는다.

**compose `backup` 서비스** (`docker-compose.prod.yml`, certbot처럼 상주하지 않는다)
```yaml
  # 상주하지 않고 backup.sh가 `run --rm backup <oci 명령>`으로만 실행한다
  backup:
    image: ghcr.io/oracle/oci-cli:20261028
    profiles: [backup]
    environment:
      OCI_CLI_AUTH: instance_principal
    logging: *default-logging
```
- 이미지는 Oracle 공식 이미지(arm64 포함, 진입점 `oci`, 사용자 `oracle` uid 1000)를 날짜 태그로 고정한다. 메이저 태그 원칙(12-7)의 예외다: 태그는 주간 날짜 태그·`latest`·`main`·`sha-*`뿐이라 메이저 태그가 없고, `latest`는 CLI 메이저가 바뀌어도 따라가 명령·출력이 예고 없이 바뀔 수 있다. 버전을 올릴 때는 12-6 '수동 운영'대로 한다. `restart`·`depends_on`·`ports`는 두지 않는다.

**`infra/backup/backup.sh`** (`set -Eeuo pipefail`, 저장소 루트에서 실행)
1. 이름 `blog-<UTC 시각>.dump`(`date -u +%Y%m%dT%H%M%SZ`, 겹치지 않아 덮어쓸 일이 없다), 임시 파일은 `mktemp`(모드 600), `trap ... EXIT`로 항상 지운다.
2. `docker compose -f infra/docker-compose.prod.yml exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > 임시 파일`. 파이프로 바로 올리지 않는 이유: `pg_dump`가 중간에 실패해도 업로드가 끝까지 가 잘린 백업이 정상처럼 남는다. 파일로 받으면 덤프가 성공한 뒤에만 올린다.
3. `docker compose ... run --rm -T --user "$(id -u):$(id -g)" -v "<임시 파일>:/tmp/<이름>:ro" backup os object put --bucket-name blog-backup --name <이름> --file /tmp/<이름> --no-overwrite --no-multipart`. `--user`: 임시 파일은 실행한 호스트 사용자 소유 600인데, 서버의 `ubuntu`는 uid 1001이라 이미지 사용자 `oracle`(uid 1000)로는 읽지 못한다. 호스트 uid로 실행하면 600을 유지한 채 읽고, 인스턴스 주체 인증은 홈 디렉터리의 설정 파일이 필요 없어 그대로 동작한다. 644로 열면 덤프가 같은 호스트의 다른 사용자에게 보이고, 표준 입력 업로드(`--file -`)는 `--no-multipart`와 함께 쓸 수 없어(CLI가 거부) 택하지 않았다. `--no-multipart`: 128MiB를 넘으면 기본이 멀티파트인데, 실패했을 때 남는 미완료 업로드를 지울 권한(삭제)을 주지 않으므로 한 번에 올린다 (덤프는 그보다 훨씬 작다).
4. 성공: `<UTC 시각> 백업 완료: <이름> (<바이트> bytes)`를 출력, 종료 코드 0.
5. 실패(2·3의 어느 명령이든): `trap ... ERR`로 `<UTC 시각> 백업 실패`를 출력하고 0이 아닌 코드로 끝난다. 재시도하지 않고 다음 날 실행을 기다린다 (관리자 1명의 블로그라 하루치 변경이 적다). 배포(12-6)가 postgres를 다시 만드는 중이면 `exec`가 실패하는데 같은 처리다.

**예약** (`ubuntu` crontab, README에 같은 줄을 적는다. 서버 시간대는 UTC)
```
30 18 * * * cd $HOME/blog && { bash infra/backup/backup.sh && curl -fsS -m 10 --retry 5 -o /dev/null <ping URL>; } >> $HOME/backup.log 2>&1
```
- 18:30 UTC = 03:30 KST, 방문이 적은 시각이다. 성공하면 하루 한 줄이라 로그를 따로 정리하지 않는다.
- `bash`로 실행해 실행 권한 비트에 기대지 않는다. 스크립트는 deploy가 체크아웃한 커밋의 것을 쓴다 (12-6).

**OCI 설정** (콘솔. 절차는 README. 12-2 '서버 준비'의 첫 배포 뒤에 한다). 1·3·4는 테넌시에 남아 최초 1회만 하고, 2(규칙의 OCID)와 5(호스트 crontab)는 인스턴스에 묶여 새 서버마다 다시 한다 (아래 '복구' 0·5단계).
1. 버킷 `blog-backup`: 인스턴스와 같은 리전·루트 컴파트먼트, Standard 계층, Private(기본값), 버전 관리 끔.
2. 동적 그룹 `blog-backup`(Default 도메인): 규칙 `instance.id = '<인스턴스 OCID>'`. 인스턴스를 새로 만들면(새 서버) 규칙의 OCID를 새 인스턴스 것으로 바꾼다. 규칙이 그 OCID 하나뿐이라 이전 인스턴스는 그 즉시 권한을 잃는다 (백업도 실패한다). 두 서버를 함께 쓰는 기간은 없어 규칙에 둘을 같이 두지 않는다. 이미지 업로드(12-10)도 이 그룹에 정책을 더해 쓰므로, 바꾸면 업로드 권한도 함께 옮겨 간다.
3. 정책(루트 컴파트먼트) 두 줄. 두 번째는 수명 주기 규칙이 객체를 지우는 데 필요하다 (없으면 규칙 저장이 거부된다). `<리전>`은 리전 식별자(예: `ap-chuncheon-1`).
   ```
   Allow dynamic-group blog-backup to manage objects in tenancy where all {target.bucket.name='blog-backup', any {request.permission='OBJECT_CREATE', request.permission='OBJECT_INSPECT', request.permission='OBJECT_READ'}}
   Allow service objectstorage-<리전> to manage object-family in tenancy
   ```
4. 버킷 수명 주기 정책 규칙: 대상 객체, 동작 삭제, 14일, 접두사 없음, 활성. 생성 뒤 14일이 지난 객체를 서비스가 비동기로 지워, 보관 개수는 14~15개다.
5. 위 crontab 줄을 등록한다. ping URL이 필요해 Healthchecks.io 설정(12-9) 뒤에 한다.

**실패 알아채기**
- 실패는 `~/backup.log`의 `백업 실패` 줄로 남는다. 스크립트가 0으로 끝날 때만 위 crontab 줄의 `curl`이 Healthchecks.io에 성공 신호를 보내고, 신호가 없으면 그날 알림 메일이 온다 (12-9).
- 메일을 받으면 `~/backup.log`를 보고 고친 뒤 스크립트를 직접 한 번 실행하고, `docker compose -f infra/docker-compose.prod.yml run --rm -T backup os object list --bucket-name blog-backup --fields name,size,timeCreated`에서 그 객체를 확인한다. README의 백업 절차에 이 대응과 명령을 적는다.

**복구** (README에 적는다. 모두 저장소 폴더 `~/blog`에서)
- 받기: `os object list`(위)로 이름을 고르고 `(umask 077; docker compose -f infra/docker-compose.prod.yml run --rm -T backup os object get --bucket-name blog-backup --name <이름> --file - > ~/restore.dump)`.
- 운영 DB 복구(데이터 손실·새 서버):
  0. 새 서버만: 먼저 'OCI 설정' 2대로 동적 그룹 규칙의 OCID를 새 인스턴스로 바꾸고, '받기'의 `os object list`가 객체 목록을 출력할 때까지 기다린다 (IAM 변경 반영에 몇 분 걸릴 수 있다). 목록 조회는 `OBJECT_INSPECT` 권한이 있어야 성공해 반영을 보여 준다. `os ns get`은 권한 없이도 성공해 대기 조건으로 쓰지 않는다. 바꾸기 전에는 목록 조회가 `BucketNotFound`(404) 등 권한 오류로 실패한다 (Object Storage는 권한이 없을 때 버킷이 없다는 404를 돌려준다). 10분이 지나도 실패하면 규칙의 OCID와 정책을 콘솔에서 다시 확인한다. 그 뒤 출력된 목록에서 이름을 골라 '받기'를 이어 한다.
  1. `docker compose -f infra/docker-compose.prod.yml up -d postgres` (새 서버는 '서버 준비'에서 첫 배포 대신 이것부터 한다), `docker compose ... stop backend-blue backend-green` (어느 색이 떠 있든 둘 다 멈춘다, 12-6 '블루·그린 배포')
  2. `docker compose ... exec -T postgres sh -c 'dropdb -U "$POSTGRES_USER" "$POSTGRES_DB" && createdb -U "$POSTGRES_USER" "$POSTGRES_DB"'` (새 서버에서는 backend가 Flyway로 만든 빈 스키마가 있을 수 있어 항상 다시 만든다)
  3. `docker compose ... exec -T postgres sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --no-owner --exit-on-error' < ~/restore.dump`. 실패하면 DB가 일부만 복구된 상태이므로 원인(오류 줄)을 고친 뒤 2부터 다시 한다. 받은 파일이 깨졌으면 그 전날 백업을 받는다.
  4. `docker compose ... up -d --no-build` → 두 색 backend가 모두 `healthy`가 된다 (서비스를 지정하지 않은 `up -d`라 두 색이 다 뜨고, Nginx는 현재 색으로 보낸다. 다음 배포가 이전 색을 지운다, 12-6) (Flyway 이력도 복구되어 마이그레이션이 이어진다). `rm ~/restore.dump`
  5. 새 서버만: 'OCI 설정' 5대로 crontab 줄을 등록하고(ping URL은 Healthchecks.io 콘솔에서 복사한다, 12-9) `crontab -l`로 확인한다. crontab은 이전 호스트에만 있어 빠뜨리면 백업이 멈추고, 성공 신호도 끊겨 다음 날 알림 메일이 온다.
  - `admin` 행이 복구되므로 관리자 값 검사(5장 '관리자 계정 생성')는 건너뛰고, 로그인 비밀번호는 백업 시점의 것이다. `.env`의 값과 다르면 12-2 '관리자 비밀번호 변경'을 한다.
- 복구 테스트(새 DB, 운영 DB는 건드리지 않는다):
  1. 직접 백업: `bash infra/backup/backup.sh`가 종료 코드 0이고 출력한 이름을 받는다 (cron 백업 뒤 바뀐 글이 있어도 비교가 어긋나지 않게 새로 만든다).
  2. 위 '받기'로 그 객체를 받는다.
  3. 임시 DB: `docker run -d --rm --name restore-test -e POSTGRES_USER=blog -e POSTGRES_DB=blog -e POSTGRES_HOST_AUTH_METHOD=trust postgres:18` (포트를 열지 않고 compose 네트워크에도 붙지 않아 비밀번호를 두지 않는다), `until docker exec restore-test pg_isready -h localhost -U blog -d blog; do sleep 1; done`. `-h localhost`인 이유: 이미지의 초기화 단계 임시 서버는 소켓으로만 받아, 소켓으로 확인하면 초기화가 끝나기 전에 복구를 시작한다.
  4. `docker exec -i restore-test pg_restore -U blog -d blog --no-owner --exit-on-error < ~/restore.dump`가 종료 코드 0.
  5. 같은 질의 `SELECT (SELECT count(*) FROM post), (SELECT count(*) FROM category)`를 `docker exec restore-test psql -U blog -d blog -Atc '<질의>'`와 운영 `docker compose ... exec -T postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Atc "<질의>"'`로 실행해 두 결과가 같다.
  6. `docker stop restore-test`(`--rm`이라 컨테이너와 익명 볼륨이 지워진다), `rm ~/restore.dump`.

**확인 방법** (서버, 이슈 완료 조건)
- 머지 전에는 기능 브랜치로 확인한다: OCI 설정 뒤 서버에서 `git fetch -q origin && git checkout -q --detach origin/chore/#111-db-backup`(구현 세션이 push하면 다시 실행). 추가된 것은 profile 서비스와 스크립트뿐이라 실행 중인 서비스는 바뀌지 않는다. 그사이 main 배포가 있으면 서버가 main 커밋으로 돌아가 cron이 스크립트를 찾지 못하므로 다시 체크아웃한다. 머지 뒤 main 배포가 main 커밋으로 맞춘다.
- 인증: `docker compose -f infra/docker-compose.prod.yml run --rm -T backup os ns get`이 네임스페이스를 출력한다. 컨테이너에서 인스턴스 메타데이터(`169.254.169.254`)에 닿지 못해 실패하면 구현을 멈추고 이슈에 설계 질문으로 남긴다.
- 백업: `bash infra/backup/backup.sh`가 종료 코드 0과 `백업 완료` 줄을 출력하고, `os object list`(위)에 그 이름이 있다. 서버 `/tmp`에 덤프 임시 파일이 남지 않는다.
- 권한: 그 객체에 `run --rm -T backup os object delete --bucket-name blog-backup --name <이름> --force`가 `BucketNotFound`(HTTP 404)로 실패하고 객체가 남아 있다. 버킷이 있는데 이 오류가 나므로 권한 거부를 뜻한다 (Object Storage는 권한이 없을 때 버킷이 없다는 404를 돌려준다).
- 예약: crontab 등록 다음 날 `os object list`에 `time-created`가 그날 18:30 UTC 무렵인 객체가 있고 `~/backup.log`에 `백업 완료` 줄이 있다.
- 보관: OCI Cloud Shell에서 `oci os object-lifecycle-policy get --bucket-name blog-backup`의 규칙이 `action: DELETE`, `time-amount: 14`, `time-unit: DAYS`, `is-enabled: true`다 (서버 권한에는 정책 조회가 없다). 실제 삭제는 14일 뒤라 이슈 범위에서는 설정으로 확인한다.
- 실패 처리(로컬): `infra/.env`에 `POSTGRES_PASSWORD`를 두고 운영 compose의 postgres만 띄운 뒤(`up -d postgres`) 스크립트를 실행하면, 인스턴스 주체를 얻지 못해 업로드가 실패해 `백업 실패` 줄과 0이 아닌 종료 코드로 끝나고 임시 파일이 남지 않는다.
- 복구 테스트: 위 '복구 테스트'대로 해 두 수가 같다. 이슈 코멘트에 객체 이름, 글·카테고리 수, 날짜를 남긴다 (네임스페이스·OCID는 적지 않는다).

### 12-6. CI/CD
```
PR
 ├ backend-ci : ./gradlew test (Testcontainers), build
 └ frontend-ci: lint, typecheck, test(Vitest), build (백엔드 없이 성공해야 함)

main 머지 (deploy.yml)
 → docker buildx로 linux/arm64 이미지 빌드 (backend, frontend)
 → GHCR push (태그: 커밋 SHA + latest)
 → SSH 접속 → 쉬는 색에 새 버전 pull·기동 → 새 색 헬스체크
 → Nginx 전환(reload) → Nginx 경유 헬스체크 → 이전 색 제거
 → 실패 시 이전 색·이전 SHA로 롤백 (블루·그린 배포)
```
**deploy 워크플로** (`.github/workflows/deploy.yml`)
- 실행 조건: `push: branches: [main]` + `paths: [backend/**, frontend/**, infra/**, .github/workflows/deploy.yml]`(문서만 바뀐 머지는 배포하지 않는다), 그리고 `workflow_dispatch`(Secrets만 바꿨을 때 main을 다시 배포). 테스트는 PR CI가 머지 조건이라 다시 돌리지 않는다.
- 동시 실행: `concurrency: { group: deploy, cancel-in-progress: false }`. 배포 도중 취소되면 서버가 반쯤 바뀐 상태로 남으므로, 앞 배포가 끝날 때까지 기다린다. 대기 실행은 그룹에 하나만 남고(새 실행이 대기 중이던 실행을 취소한다) 가장 최근 커밋이 배포되므로 그대로 둔다.
- 러너는 `ubuntu-24.04-arm`(GitHub 호스팅 arm64, Public 저장소 무료)에서 네이티브로 빌드한다. QEMU 에뮬레이션은 Gradle·Next 빌드가 수 배 느려 택하지 않았다.
- 빌드·push: `docker/setup-buildx-action` → `docker/login-action`(`ghcr.io`, `GITHUB_TOKEN`, `permissions: packages: write`) → `docker/build-push-action`으로 backend·frontend 각각 `ghcr.io/mojunsul/blog-backend`(`blog-frontend`)에 `:${{ github.sha }}`·`:latest` 두 태그를 push한다. 서버는 `latest`를 쓰지 않고 SHA 태그만 쓴다 (롤백 뒤에도 `latest`는 실패한 빌드를 가리킬 수 있어서).
- GHCR 패키지는 첫 push 뒤 **Public**으로 바꾼다 (패키지 설정, 1회). 이미지에 비밀값이 없고(12-7) 저장소도 Public이라, 서버에 pull 토큰(PAT)을 두지 않기 위해서다.
- 서버 접속은 액션 없이 `ssh`로 한다. Secrets:
  | 이름 | 값 |
  |---|---|
  | `DEPLOY_HOST` | 예약 공인 IP |
  | `DEPLOY_SSH_KEY` | 배포 전용 ed25519 개인 키 (공개 키는 서버 `ubuntu`의 `authorized_keys`, 비밀번호 없음) |
  | `DEPLOY_KNOWN_HOSTS` | `ssh-keyscan -t ed25519 <IP>` 결과 (호스트 키 고정, `StrictHostKeyChecking`을 끄지 않는다) |
  | `POSTGRES_PASSWORD`, `REDIS_PASSWORD`, `JWT_SECRET`, `ADMIN_USERNAME`, `ADMIN_PASSWORD`, `REVALIDATE_SECRET`, `SITE_URL`, `UMAMI_DB_PASSWORD`, `UMAMI_APP_SECRET`, `UMAMI_WEBSITE_ID` | 서버 `.env` 값 (12-2). `UMAMI_WEBSITE_ID`는 Umami 설치 뒤 등록한다(12-8 '설치', 그 전에는 빈 값이 들어간다). `REDIS_PASSWORD`(#158)·`REVALIDATE_SECRET`(#159)·`UMAMI_DB_PASSWORD`·`UMAMI_APP_SECRET`도 아래 `SITE_URL`과 같은 이유로 이 값을 쓰는 변경이 머지되기 전에 등록한다. `SITE_URL`은 이 값을 쓰는 변경이 main에 머지되기 전에 등록한다 (등록 전에 머지하면 아래 '필수 Secret 검사'에서 배포가 멈춘다) |
- GitHub 러너의 IP는 고정되지 않으므로 22 포트는 `0.0.0.0/0`에 연다 (12-2 '서버 준비'). 비밀번호 로그인은 OCI Ubuntu 이미지 기본값대로 꺼져 있어 키로만 들어온다.

**`.env` 동기화**: 원본은 GitHub Secrets 하나다. 배포마다 워크플로가 Secrets로 `.env` 내용을 만들어 서버로 보내고, 서버의 `.env`를 손으로 고치지 않는다 (고쳐도 다음 배포에서 덮어써진다). `POSTGRES_DB`·`POSTGRES_USER`는 compose 기본값(`blog`)을 쓰므로 보내지 않는다.
- 값은 run 스텝의 `env:`로 받아 `printf 'POSTGRES_PASSWORD=%s\n...' "$POSTGRES_PASSWORD" ...`로 만들고 ssh 표준 입력으로 보낸다 (`umask 077; cat > ~/blog/infra/.env.next`). 명령 인자·`echo`·`set -x`로 다루지 않아 로그에 남지 않는다 (Actions의 시크릿 마스킹은 보조 수단). Actions는 스텝 로그 머리에 `env:` 목록과 액션의 `with:` 입력(예: `docker/login-action`의 `password`)을 `이름: ***`으로 출력하는데, 값이 출력된 것이 아니라 마스킹된 입력 목록이므로 허용한다 (아래 '확인 방법'의 로그 기준).

**필수 Secret 검사**: '서버 배포' 스텝의 run 첫머리에서, 같은 스텝 `env:`로 받은 값 중 `UMAMI_WEBSITE_ID`(빈 값이 정상, 12-8)를 뺀 나머지(위 표의 `DEPLOY_*` 세 개와 `.env` 값 아홉 개)가 비었는지 본다. 빈 값마다 `::error::Secret <이름>이 등록되지 않았다` 한 줄(이름만, 값은 다루지 않는다)을 출력하고, 하나라도 있으면 서버에 접속하기 전에 종료 코드 1로 끝낸다 → 서버는 바뀌지 않고 워크플로 실패 메일이 간다 (9단계와 같다).
- 이유: 등록하지 않은 Secret은 빈 문자열로 `.env`에 들어가고, compose의 `${VAR:?...}`는 빈 값도 오류로 보아 compose 파일 전체의 변수 보간이 실패한다. 그러면 Umami 값 하나가 빠져도 3단계의 첫 명령부터 실패해 블로그까지 롤백된다(Umami 실패를 무시하는 3단계 구분, 12-8 '실패 처리'가 닿지 않는다). 롤백은 앞 커밋으로 되돌아갈 뿐 원인을 알려 주지 않으므로, Secrets가 원본인 쪽에서 먼저 막고 빠진 이름을 바로 보인다. compose의 `:?`는 서버에서 손으로 compose를 실행할 때의 검사로 그대로 둔다.
- Umami 값을 `${VAR:-}`로 바꿔 Umami만 실패하게 하는 방식은 택하지 않았다: 빈 비밀번호·`APP_SECRET`일 때의 동작이 `umami-db` 볼륨이 이미 초기화됐는지와 Umami 구현에 따라 달라지고, `SITE_URL` 같은 다른 필수 값의 누락은 여전히 롤백으로 간다.
- 빌드·push 뒤에 검사한다: 목록을 이 스텝의 `env:` 하나에만 두려고 별도 스텝으로 앞당기지 않는다 (Secret 누락은 드물고, 늦어지는 것은 빌드 몇 분이다. push된 SHA 태그는 서버가 쓰지 않는다).

**블루·그린 배포** (#160): backend·frontend를 blue·green 두 벌로 정의하고(12-2), 배포는 쉬는 색에 새 버전을 띄워 확인한 뒤 Nginx가 보내는 색을 바꾼다(`nginx -s reload`). 새 버전이 확인되기 전까지 이전 색이 그대로 요청을 받으므로 `compose up -d`로 컨테이너를 바꿔 끼우던 수 초의 다운타임이 없다.
- 택한 이유: Nginx 전환 파일 + reload 방식은 국내 Spring 실무 자료에서 흔한 블루·그린이고, 단일 서버 compose에 서비스 정의와 스크립트만 더하면 된다.
  - `--scale backend=2`로 같은 서비스에 두 컨테이너를 띄우는 롤링은 택하지 않았다: 지운 컨테이너의 IP가 Nginx resolver 캐시(10초, 12-4)에 남아 그동안 요청이 실패하고, 어느 컨테이너가 새 버전인지 이름으로 구분되지 않아 롤백이 복잡하다. 쿠버네티스·별도 배포 도구는 서버 한 대 개인 블로그에 과하다.
- 전환 파일: `infra/nginx/active/upstream.conf`. 내용은 `set $backend backend-<색>:8080;`, `set $frontend frontend-<색>:3000;` 두 줄이고, `blog.conf`가 기본값(blue) 다음에 `include`해 덮어쓴다 (12-4). git이 추적하지 않는다 (`.gitignore`에 `infra/nginx/active/*`와 `!infra/nginx/active/.gitkeep`). 디렉터리는 `.gitkeep`으로 추적한다: 없으면 Docker가 마운트할 때 root 소유로 만들어 deploy(`ubuntu`)가 쓰지 못한다. 디렉터리째 마운트하므로 파일을 바꾸면 reload로 반영된다 (파일 하나 마운트는 반영되지 않는다, 12-2 '서버 준비').
  - 현재 색은 전환 파일의 색이고, 파일이 없으면 blue다 (`blog.conf` 기본값과 같다). 새 색은 그 반대다. 그래서 첫 자동 배포 전처럼 두 색이 다 떠 있어도 Nginx가 보내는 색을 새 색으로 고르지 않는다.
- 평소에는 한 색만 떠 있다. 서비스를 지정하지 않은 `up -d`(로컬 확인, 서버 첫 배포 등)는 두 색을 다 띄우지만, 같은 `.env`라 같은 버전이고 Nginx는 현재 색으로만 보내 동작은 같다. 다음 배포가 쉬는 색을 새 버전으로 다시 만들고 이전 색을 지운다.
- 메모리: 배포 중(새 색 기동부터 이전 색 제거까지, 1~3분)만 backend JVM·frontend Node가 한 벌씩 더 뜬다. 서버가 24GB(12-2 '서버 준비')라 겹쳐도 여유가 있어 메모리 제한·`JAVA_TOOL_OPTIONS`(12-7)를 더하지 않는다. JVM 최대 힙 기본값은 컨테이너가 보는 메모리의 1/4이지만 실제 사용량은 그보다 훨씬 작다. 확인은 아래 '확인 방법'.
- 그래도 끊기는 경우(드물어 받아들인다): `nginx.conf`나 compose의 nginx 정의가 바뀐 배포는 nginx 컨테이너를 다시 만드는 동안, postgres·redis 정의가 바뀐 배포는 그 컨테이너를 다시 만드는 동안 끊긴다.
- 배포 전에 열어 둔 탭은 이전 빌드의 `/_next/static` 파일을 새 frontend에서 찾지 못할 수 있다. 새로고침하면 풀리고, 두 빌드의 정적 파일을 함께 서비스하는 설정은 1인 블로그에 과해 두지 않는다.
- 배포 중 두 색이 함께 떠 있는 동안 관리자가 글을 바꾸면, 그 요청을 받은 색의 backend가 같은 색 frontend 캐시만 즉시 갱신한다 (12-2 `REVALIDATE_URL`). 다른 색 frontend는 60초 갱신(11장 '렌더링 전략')으로 따라오므로 두 색에 모두 요청하는 설정은 두지 않는다.
- 두 버전이 같은 DB·Redis를 함께 쓰는 시간이 있으므로 아래 '마이그레이션 호환 규칙'을 지킨다.

**서버 스크립트** `infra/deploy.sh <SHA>`: 워크플로가 `.env.next`를 보낸 뒤 `ssh ... 'cd ~/blog && git fetch -q origin && git cat-file -e <SHA>:infra/deploy.sh && bash <(git show <SHA>:infra/deploy.sh) <SHA>'`로 실행한다 (배포할 커밋의 스크립트를 쓴다. `git show`가 실패하면 `bash`가 빈 스크립트를 받아 0으로 끝나므로 `cat-file -e`로 먼저 확인한다). `set -euo pipefail`.
1. 롤백 지점 보관: `PREV=$(git rev-parse HEAD)`, `cp infra/.env infra/.env.prev`. 현재 색 `OLD`와 새 색 `NEW`를 전환 파일로 정한다 (위 '블루·그린 배포').
2. `git checkout -q --detach <SHA>` (compose·Nginx 설정도 같은 커밋으로 맞춘다), `infra/.env` = `.env.next` 내용 + `IMAGE_TAG=<SHA>`, `chmod 600`, `.env.next` 삭제
3. 새 색 기동: `docker compose -f infra/docker-compose.prod.yml pull backend-$NEW frontend-$NEW` → `up -d --no-build backend-$NEW frontend-$NEW`(postgres·redis는 `depends_on`으로 함께 맞춰진다) → `up -d --no-build umami umami-db || echo ...`(Umami 쪽 실패는 오류만 출력하고 넘어간다, 12-8 '실패 처리'). nginx는 여기서 건드리지 않아 이전 색이 계속 요청을 받는다.
4. 새 색 확인(전환 전): backend-$NEW의 health 상태가 `healthy`가 될 때까지 최대 180초(`start_period` 60초 + `retries`×`interval`에 여유) 기다린다. 이어서 nginx 컨테이너 안에서 `wget -q -O /dev/null http://frontend-$NEW:3000/`와 `http://backend-$NEW:8080/api/v1/posts`가 둘 다 성공하는지 5초 간격 최대 6회 본다 (`nginx:1-alpine`의 busybox `wget`. Nginx가 보낼 이름과 네트워크 그대로 보고, healthcheck가 없는 frontend의 기동 직후 실패를 재시도로 넘긴다). `/`는 frontend와 frontend→backend 연결을, `/api/v1/posts`는 backend와 DB를 확인한다.
5. 전환: 전환 파일을 `NEW`로 쓴다 (임시 파일에 쓰고 `mv`). `up -d --no-build nginx`(compose의 nginx 정의가 바뀌었으면 여기서 다시 만들어진다) → `git diff --quiet $PREV <SHA> -- infra/nginx/nginx.conf`가 실패하면(파일 하나 마운트라 reload로 반영되지 않는다, 12-2 '서버 준비') `up -d --no-deps --force-recreate nginx`, 아니면 `exec -T nginx nginx -t` 뒤 `exec -T nginx nginx -s reload`. `nginx -t`를 먼저 하는 이유: reload는 설정 오류여도 신호만 보내고 0으로 끝나 실패를 놓친다. `conf.d/`·`active/`는 디렉터리 마운트라 reload로 반영된다. reload는 이전 워커가 처리 중인 요청을 마친 뒤 내려가므로 전환 중 요청이 끊기지 않는다.
6. 전환 후 확인(Nginx 경유): `curl -fsSk https://localhost/`와 `https://localhost/api/v1/posts`가 둘 다 2xx인지 5초 간격 최대 6회 본다 (nginx를 다시 만든 경우의 기동 시간을 넘기기 위해).
7. 성공: `.env.prev` 삭제 → 이전 색 제거 → 이미지 정리(8단계), 종료 코드 0. 7·8단계의 명령은 배포가 끝난 뒤의 일이라 실패해도 롤백하지 않고 오류만 출력한 뒤 종료 코드 0으로 끝낸다 (9단계 `trap`에 걸리지 않게 한다).
   - 이전 색 제거: `rm -sf backend-$OLD frontend-$OLD`, 이어서 `up -d --no-build --remove-orphans nginx`(compose에 없는 서비스의 컨테이너만 지운다. #160 이전의 `backend`·`frontend` 컨테이너가 대상이고, 그 뒤로는 지울 것이 없다. profile 서비스(certbot·backup)는 compose에 있어 대상이 아니다). 6단계를 거치는 동안 전환 전 Nginx 워커가 보낸 요청은 끝나고, 남은 요청은 Spring Boot 기본 graceful shutdown이 `docker stop` 대기(10초) 안에서 마친다.
8. 이미지 정리: backend·frontend의 이전 이미지 정리(디스크가 작다. 이전 이미지는 GHCR에 남는다). 이전 색 컨테이너를 지운 뒤라 그 이미지도 지워진다.
   - 정리 대상은 `ghcr.io/mojunsul/blog-*` 중 이번 SHA가 아닌 태그(첫 자동 배포 뒤의 `local` 포함)와 태그 없는 이미지만이다: `docker image ls --filter 'reference=ghcr.io/mojunsul/blog-*' --filter dangling=false --format '{{.Repository}}:{{.Tag}}' | { grep -v ":<SHA>$" || true; } | xargs -r docker rmi`, 이어서 `docker image prune -f`(태그 없는 이미지만. 같은 SHA를 Re-run으로 다시 빌드하면 이전 이미지가 태그를 잃는다). 지울 태그가 없으면(같은 SHA 재배포, 예: Secrets 변경 `workflow_dispatch`) 아무것도 지우지 않는 정상 경우다. `grep -v`는 남는 줄이 없으면 종료 코드 1이라 `pipefail`에서 정리 실패로 가지 않게 `|| true`로 감싼다.
   - `docker image prune -af`를 쓰지 않는 이유: 실행 중이 아닌 이미지를 모두 지워, 갱신 cron이 `run`할 때만 쓰는 certbot 이미지(12-3)까지 지운다. 그러면 갱신 때마다 Docker Hub에서 다시 받아야 하고, 받기에 실패하면 갱신도 실패한다. nginx·postgres·certbot 이미지는 정리 필터가 `blog-*`만 대상으로 하므로 자동 정리되지 않는다. compose에서 버전을 올리면 nginx·postgres는 3·5단계 `up -d`가 서버에 없는 새 이미지를 pull하고 이전 이미지가 남는다. certbot은 `profiles`라 `up -d`가 받지 않으므로 서버에는 이전 이미지만 남고, 새 이미지는 다음 `run` 때 받는다. 이전 이미지 삭제는 아래 '수동 운영'.
9. 실패(2~6의 어느 명령이든 실패하면 `trap ... ERR`로 여기로 온다. 이미지 pull 실패, `nginx -t` 실패도 포함): 아래 순서로 이전 상태로 되돌린 뒤 종료 코드 1 → 워크플로 실패(GitHub 기본 알림 설정으로 실행을 일으킨 사람, 곧 push한 관리자에게 실패 메일이 간다). 첫 자동 배포의 `PREV`는 서버 빌드 이미지(`IMAGE_TAG=local`)라 그대로 되돌아간다.
   1. `docker compose ... logs --tail 50 backend-$NEW frontend-$NEW` 출력
   2. `git checkout -q --detach $PREV`, `mv infra/.env.prev infra/.env`, 전환 파일을 `OLD`로 쓴다 (전환 전 실패면 내용이 그대로다)
   3. `up -d --no-build nginx postgres redis`(이전 정의로 맞춘다. 전환 전 실패면 nginx는 바뀌지 않았으므로 그대로다), Umami `up -d`(실패 무시). 5단계를 지났으면(스크립트가 전환 여부를 변수로 둔다) 5단계와 같은 nginx 처리(`nginx.conf` 차이면 다시 만들기, 아니면 `nginx -t` 뒤 reload)로 이전 색에 돌려보낸다.
   4. 새 색 제거: `rm -sf backend-$NEW frontend-$NEW`, 이어서 `up -d --no-build --remove-orphans nginx`. #160 이전 커밋으로 되돌아가면 그 compose에 두 색이 없어 `rm`이 실패하고 넘어가며, 새 색은 orphan으로 지워진다. 이전 색은 롤백 내내 지우지 않아 전환 전 실패는 요청이 끊기지 않는다.
   5. 6단계를 다시 해 결과를 출력한다.
- #160이 처음 배포될 때(전환 배포): 전환 파일이 없어 `OLD`는 blue, `NEW`는 green이다. 그동안 요청은 #160 이전의 `backend`·`frontend`가 받고, 5단계에서 nginx 정의(마운트 추가, `depends_on` 제거)가 바뀌어 nginx를 다시 만드는 동안만 끊긴다. 7단계의 `--remove-orphans`가 이전 컨테이너를 지우고 `rm -sf backend-blue frontend-blue`는 지울 것이 없다. 실패하면 9단계가 #160 이전 설정으로 nginx를 되돌려 이전 컨테이너로 보낸다.
- 롤백한 배포의 마이그레이션은 되돌리지 않는다. 그래서 아래 마이그레이션 호환 규칙이 필요하다.
- 빌드·push가 실패하면 서버 접속 스텝까지 가지 않아 서버는 바뀌지 않는다. `.env.next`만 보내고 스크립트 실행 전에 접속이 끊기면 남은 `.env.next`는 다음 배포가 덮어쓴다.
- GHCR의 SHA 태그는 정리하지 않는다 (Public 패키지 용량 무료).

**수동 운영** (README에 적는다)
- 이전 버전으로 되돌리기: Actions에서 되돌릴 커밋의 성공한 deploy 실행을 "Re-run all jobs"한다 (그 커밋으로 다시 빌드·배포). Re-run은 원래 실행 뒤 30일 안에만 되므로, 그보다 오래된 커밋은 `git revert` PR로 되돌린다. 이후 main 머지가 다시 배포하므로, 원인 커밋은 `git revert` PR로 고친다.
  - #160 이전 커밋으로 되돌리면 그 커밋의 스크립트가 `backend`·`frontend`를 띄우고 nginx를 다시 만들어(설정 차이) 그쪽으로 보내지만 blue·green 컨테이너는 남는다. 배포가 성공한 뒤 서버에서 `docker compose -f infra/docker-compose.prod.yml up -d --no-build --remove-orphans nginx`로 지운다.
- Secrets 변경 반영(관리자 비밀번호 등, 12-2): Secrets를 바꾸고 Actions에서 deploy를 `workflow_dispatch`로 실행한다. backend·frontend는 값 변경과 상관없이 새 색으로 만들어지고(12-2 '관리자 비밀번호 변경' 3), 그 밖의 서비스(postgres·redis·nginx·umami)는 `.env` 값이 바뀐 것만 compose가 다시 만든다.
- Umami 이미지 업데이트(매월)는 12-8 '업데이트'.
- nginx·postgres·certbot·backup 이미지 버전을 올린 뒤: 그 커밋의 배포가 성공하면 서버에서 `docker image ls <저장소>`(저장소 이름은 `nginx`·`postgres`·`certbot/certbot`·`ghcr.io/oracle/oci-cli`)로 이전 태그를 확인하고 `docker image rm <저장소>:<이전 태그>`로 지운다.
  - nginx·postgres: 실행 중인 컨테이너가 쓰는 이미지는 `rm`이 거부하므로 현재 버전은 지워지지 않는다.
  - certbot·backup: 아래는 certbot 기준이고 backup도 같다 (`pull backup`).
  - certbot: 상주하지 않아 위 보호가 없고 배포가 새 이미지를 받지 않으므로, 먼저 `docker compose -f infra/docker-compose.prod.yml pull certbot`(서비스를 지정하면 profile을 켜지 않아도 받는다)으로 새 버전을 받고, 성공한 뒤에만 이전 태그를 지운다. 받기 전에 지우면 다음 갱신 cron의 `run`이 Docker Hub에서 받아야 하고, 받기에 실패하면 갱신도 실패한다. pull이 실패하면 이전 태그를 그대로 두고 나중에 다시 한다.
- 배포 상태 확인: `docker compose -f infra/docker-compose.prod.yml ps --format '{{.Service}} {{.Image}}'`에 한 색의 backend·frontend만 있고 태그가 배포한 SHA이며, `cat infra/nginx/active/upstream.conf`의 색이 그 색이다.

**확인 방법** (이슈 완료 조건)
- 머지 전에는 기능 브랜치에서 확인한다: 구현 세션이 `on.push.branches`에 `chore/#110-deploy-workflow`를 임시로 더해 push하고, 확인이 끝나면 PR 전 마지막 커밋에서 뺀다. 서버 저장소는 그동안 브랜치 SHA로 detached 상태가 되고, 머지 뒤 첫 main 배포가 main 커밋으로 되돌린다.
  - 첫 실행은 패키지가 아직 Private이라 서버 pull이 실패해 롤백된다. 두 패키지를 Public으로 바꾼 뒤 그 실행을 다시 실행한다.
  - 자동 반영: push 뒤 사람 개입 없이 워크플로가 성공하고, 위 '배포 상태 확인'의 태그가 그 커밋 SHA, `https://blog.도메인`이 정상이다.
  - 롤백: Secret `JWT_SECRET`을 빈 값이 아닌 짧은 Base64 값 `c2hvcnQ=`(디코딩 6바이트, 10-6대로 기동 실패. Secret은 빈 값을 저장할 수 없다)으로 바꾸고, 경로 필터에 드는 파일을 바꾼 커밋(예: `deploy.yml`에 주석 한 줄)을 push → 워크플로가 실패하고, 로그에 롤백이 찍히고, 태그가 이전 SHA이며 사이트가 정상이다. 확인 뒤 Secret을 원래 값으로 되돌리고, 그 주석은 임시 트리거와 함께 PR 전 마지막 커밋에서 뺀다. 빈 커밋(`--allow-empty`)은 바뀐 파일이 없어 경로 필터에 걸려 실행되지 않고, 같은 SHA의 Re-run은 롤백 전후 SHA가 같아 태그로 롤백을 확인할 수 없어 쓰지 않는다.
  - 로그: 두 실행의 로그 전체(`gh run view --log`)에서 각 Secret 값(`DEPLOY_SSH_KEY`는 본문 한 줄)으로 `grep`해 나오지 않고, `grep -F '***'` 결과에서 스텝 머리 `env:`·`with:` 입력 목록의 `이름: ***` 줄은 허용한다. `GITHUB_TOKEN`을 받는 액션이 스스로 마스킹해 출력한 그 토큰 자리(예: `actions/checkout` 스텝의 `http.https://github.com/.extraheader AUTHORIZATION: basic ***`)도 허용한다. 이 토큰은 위 표의 Secret이 아니고 잡이 끝나면 만료되며, 워크플로의 명령이 출력한 것이 아니기 때문이다. 허용은 그 액션 자신의 스텝 안 줄로 한정한다 (워크플로의 run 스텝에서 같은 모양이 나오면 아래 기준으로 판정한다). 그 밖의 `***` 줄은 Actions가 Secret 값과 같은 문자열을 로그 어디서나 바꾸므로 값이 출력된 것인지 우연히 같은 문자열인지 가른다.
    - 줄 앞의 스텝 이름과 앞뒤 줄로 어느 명령의 출력인지(예: 롤백의 `compose logs`) 찾고, `***` 자리에 Secret 값을 대입해 원문을 복원한다.
    - 복원한 원문이 코드·라이브러리의 고정 문구 일부(예: `ADMIN_USERNAME`이 `admin`일 때 `/api/v1/admin` 경로)이면 우연한 일치로 통과다. 값이 들어가는 자리(`이름=값`, 명령 인자, 설정·환경 출력, 인증 헤더)이거나 원문을 복원할 수 없으면 값이 출력된 것으로 보고 실패다 (출력 경로를 고치고 다시 확인한다).
    - 통과로 본 줄은 이슈 코멘트에 스텝 이름과 출처 명령만 적는다 (Public 이슈라 Secret 값과 복원한 원문은 적지 않는다).
  - 경로 필터: 필터 밖 파일만 바꾼 커밋(예: README 커밋)을 그 커밋 하나만 담아 push한다 (push의 경로 필터는 push 전후 차이 전체로 판정하므로 필터 안 파일을 바꾼 커밋과 함께 push하면 실행된다). `gh run list --workflow deploy.yml --commit <SHA>`가 비어 있다.
- 필수 Secret 검사(#163): 기능 브랜치에서 `gh workflow run deploy.yml --ref <브랜치>`로 실행한다 (`workflow_dispatch`는 main에 있는 워크플로를 브랜치의 정의로 돌린다. 임시 트리거가 필요 없다). 첫 실행 전에 필수 Secret이 정확히 하나만 빠지게 한다 (`UMAMI_DB_PASSWORD`·`UMAMI_APP_SECRET`가 둘 다 없는 지금은 `UMAMI_DB_PASSWORD`를 먼저 등록하고 `UMAMI_APP_SECRET`만 남긴다). 그 상태로 실행하면 '서버 배포' 스텝이 그 이름의 `::error::` 줄로 실패하고, 로그에 `배포 실패`·롤백 줄이 없으며, 서버의 '배포 상태 확인' 태그가 실행 전과 같다. 이어서 빠진 Secret을 모두 등록하고 다시 실행하면 성공하고 태그가 브랜치 SHA다 (머지 뒤 첫 main 배포가 main 커밋으로 되돌린다).
  - 두 실행의 로그는 위 '로그' 기준(Secret 값 `grep`, `***` 줄 판정)으로 본다. 실패 실행의 `::error::` 줄은 이름만 담으므로 통과다.
- 머지 후: main 머지 커밋의 deploy가 성공하고 태그가 머지 커밋 SHA다.
- 블루·그린 배포(#160): #110처럼 구현 세션이 `on.push.branches`에 `feat/#160-zero-downtime-deploy`를 임시로 더해 push하고, 확인이 끝나면 PR 전 마지막 커밋에서 뺀다. 무중단 판정은 배포 동안 로컬 PC에서 `while :; do for p in / /api/v1/posts; do curl -s -o /dev/null -w "%{http_code} $p\n" "https://blog.도메인$p"; done; sleep 0.5; done | tee codes.txt`를 돌리고, 워크플로가 끝난 뒤 멈춰 `sort codes.txt | uniq -c`가 `200`만인지 본다 (초당 4건이라 `api` zone(12-4)에 걸리지 않는다).
  - 전환 배포(첫 실행): 워크플로가 성공하고, '배포 상태 확인'이 green·브랜치 SHA이며, `docker ps -a`에 #160 이전의 `blog-prod-backend-1`·`blog-prod-frontend-1`이 없다. nginx를 다시 만드므로 무중단 판정은 하지 않는다.
  - 무중단: 경로 필터에 드는 파일을 바꾼 커밋(예: `deploy.yml`에 주석 한 줄)을 push하고 위 루프를 돌린다 → 워크플로 성공, 색이 blue로 바뀌고 green 컨테이너가 없으며, 루프 결과가 `200`만이다.
  - 메모리: 무중단 확인 중 두 색이 함께 떠 있을 때 서버에서 `free -m`의 `available`이 1GB 이상이고, 배포 뒤 `docker inspect -f '{{.State.OOMKilled}}'`가 모든 컨테이너에서 `false`다.
  - 전환 전 롤백: 위 '롤백'처럼 Secret `JWT_SECRET`을 `c2hvcnQ=`로 바꾸고 경로 필터에 드는 커밋을 push하며 루프를 돌린다 → 워크플로가 실패하고, 로그에 롤백이 찍히고, 색·태그가 실행 전과 같으며, 새 색 컨테이너가 없고, 루프 결과가 `200`만이다. 확인 뒤 Secret을 되돌리고 주석은 임시 트리거와 함께 PR 전 마지막 커밋에서 뺀다.
  - 전환 후 롤백(9단계에서 5단계를 지난 경우)은 운영 Nginx를 일부러 깨야 일으킬 수 있어 서버에서 확인하지 않는다. 구현 검증이 스크립트를 9단계와 대조한다.
  - 두 실행의 로그는 위 '로그' 기준으로 본다. 결과는 이슈 코멘트에 단계별로 남긴다 (도메인은 `blog.도메인`으로 가린다).

**마이그레이션 호환 규칙**: Flyway 마이그레이션은 새 색 backend가 기동할 때 실행된다. 그 순간부터 전환·이전 색 제거까지 이전 버전 코드가 바뀐 스키마로 요청을 받고, 롤백하면 이전 버전 코드가 바뀐 스키마로 다시 기동한다(`ddl-auto: validate`, 마이그레이션은 되돌리지 않는다). 그래서 마이그레이션 하나는 바로 앞 버전 코드와 함께 동작해야 한다.
- 한 번에 해도 되는 변경: 테이블·인덱스 추가, nullable 컬럼 추가, 기본값이 있는 `NOT NULL` 컬럼 추가. 이전 코드는 새 컬럼을 모르고 쓰므로, 새 코드는 이전 코드가 넣은 행(새 컬럼이 `NULL`이거나 기본값)을 처리해야 한다.
- 두 배포로 나누는 변경(expand–contract): 컬럼·테이블 삭제, 이름 변경, 타입 변경, 기존 컬럼에 `NOT NULL` 추가. 첫 배포에서 새 구조를 더하고 코드가 새 구조를 쓰게 하며(이름 변경이면 새 컬럼 추가와 값 복사), 그 배포가 성공한 뒤의 다음 배포에서 옛 구조를 지우거나 제약을 건다. 같은 PR에 두 마이그레이션을 넣지 않는다.
- 같은 이유로 두 버전이 함께 읽고 쓰는 Redis 키·값 형식(10-6), 쿠키·JWT 형식(10장)을 바꿀 때도 이전 버전이 만든 값을 새 버전이 읽을 수 있게 한다.
- 큰 테이블의 긴 잠금은 데이터가 작은 개인 블로그라 따로 규칙을 두지 않는다.

### 12-7. Docker 이미지
운영 배포용 `backend/Dockerfile`, `frontend/Dockerfile`. 빌드 컨텍스트는 각 디렉터리(`docker buildx build --platform linux/arm64 backend`), 플랫폼은 `linux/arm64`(1장). 이미지 이름·태그는 12-2, GHCR push는 12-6 deploy 워크플로가 정한다.

**공통**
- 멀티 스테이지: 빌드 스테이지에서 만들고, 실행 스테이지에는 실행에 필요한 결과만 복사한다.
- 베이스 이미지는 공식 이미지를 **메이저 버전 태그**로 고정한다 (`eclipse-temurin:21-jdk`·`eclipse-temurin:21-jre`, `node:24-alpine`). digest·패치 버전으로 고정하지 않는 이유: 배포마다 이미지를 새로 빌드하므로 메이저 태그면 보안 패치가 자동으로 들어오고, digest 고정은 갱신 도구(Dependabot 등) 없이 1인이 따라가기 어렵다. 대신 같은 커밋이라도 빌드 시점에 따라 베이스가 달라질 수 있다.
- 실행 사용자는 root가 아니다. 베이스 이미지에 있는 일반 사용자(`ubuntu`·`node`, 둘 다 uid 1000)를 `USER`로 지정하고 따로 만들지 않는다.
- 이미지에 비밀값을 넣지 않는다 (`ENV`·`ARG`·복사 파일 모두). 비밀값은 실행 시 compose 환경변수로 받는다 (12-2).
- `.dockerignore`는 각 디렉터리에 두고 빌드 결과물·의존성 폴더·`.env*`·IDE 파일을 뺀다 (로컬 `.env.local` 등이 이미지에 들어가지 않게).

**backend**
- 빌드 스테이지: `eclipse-temurin:21-jdk`에서 저장소의 `./gradlew bootJar`. Gradle 이미지 대신 wrapper를 써서 CI(12-6)와 같은 Gradle 버전으로 빌드한다. `bootJar`만 실행하므로 테스트·`spotlessCheck`는 돌지 않는다 (CI가 한다). 의존성 jar는 레이어가 아니라 BuildKit 캐시 마운트로 재사용한다: `RUN --mount=type=cache,target=/root/.gradle ./gradlew bootJar --no-daemon`(빌드 스테이지는 root). 빌드 파일만 먼저 복사해 `./gradlew dependencies`를 돌리는 방식은 그래프(POM)만 해석하고 jar를 받지 않아 쓰지 않는다. 그래서 소스를 따로 나눠 복사하지 않고 한 번에 복사한다.
  - 효과 범위: 같은 머신의 재빌드(로컬 확인)에서만 Gradle 배포판과 jar를 다시 받지 않는다. CI(12-6)는 매번 새 러너라 캐시 마운트가 비어 있어 매번 받는다. 배포는 main 머지 때만 일어나 받는 시간이 문제 되지 않으므로 buildx 캐시 설정은 두지 않는다.
- layered jar를 쓴다: `build/libs/*.jar`(`bootJar`만 실행하면 plain jar는 생기지 않아 하나뿐)를 `application.jar`로 복사하고 `java -Djarmode=tools -jar application.jar extract --layers --destination extracted`로 풀고, 실행 스테이지에 `dependencies` → `spring-boot-loader` → `snapshot-dependencies` → `application` 순으로 각각 `COPY`한다 (Spring Boot 공식 Dockerfile 방식). 코드만 바뀐 배포는 마지막 레이어만 바뀌어, 작은 서버의 `docker compose pull` 양이 준다.
- 실행 스테이지: `eclipse-temurin:21-jre`, `EXPOSE 8080`, `ENTRYPOINT ["java", "-jar", "application.jar"]`. JRE 이미지에 `curl`이 있어 compose healthcheck(12-2)에 쓸 수 있다.
- 기본 프로필은 **이미지**에 `ENV SPRING_PROFILES_ACTIVE=prod`로 둔다. 이 이미지는 운영 전용이고(로컬은 IDE 실행, 12-1), compose에서 빠뜨렸을 때 Swagger가 켜지고 관리자·JWT 키 검사가 꺼진 기본 설정으로 뜨지 않게 한다. 필요하면 compose가 덮어쓴다.
- JVM 옵션은 이미지에 넣지 않고 compose의 `JAVA_TOOL_OPTIONS`로 준다. 메모리 같은 값은 서버 사양에 따라 달라서다. 주지 않으면 JVM 기본값(컨테이너 메모리 인식)으로 뜬다.
- 실행 시 필요한 환경변수: `DB_URL`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `REDIS_HOST`, `REDIS_PASSWORD`(`application-prod.yaml`, Redis는 10-6), `JWT_SECRET`(10-6), `ADMIN_USERNAME`, `ADMIN_PASSWORD`(5장 '관리자 계정 생성'), `REVALIDATE_URL`·`REVALIDATE_SECRET`(5장 '공개 페이지 캐시 갱신'. 앱은 비면 갱신 요청만 하지 않지만, 운영 compose는 `REVALIDATE_SECRET`을 필수로 받는다, 12-2). 관리자·JWT 값이 비면 prod 설정에 따라 기동이 멈추고 컨테이너는 0이 아닌 코드로 종료한다.

**frontend**
- Node 버전은 `frontend/.nvmrc`(현재 `24`)와 같은 메이저 태그 `node:24-alpine`. Dockerfile은 `.nvmrc`를 읽지 못하므로 `.nvmrc`를 바꿀 때 Dockerfile의 태그도 같이 바꾼다.
- 스테이지: 의존성(`package.json`·`package-lock.json`만 복사 후 `npm ci`) → 빌드(`npm run build`) → 실행. 빌드에는 `API_INTERNAL_URL`·`SITE_URL`도 백엔드도 필요 없다 (11장 '빌드 시 API 의존 제거'·'API 주소 처리'·'Metadata').
- 실행 스테이지에는 `.next/standalone`(→ `./`), `.next/static`(→ `./.next/static`), `public`(→ `./public`)만 복사한다. standalone 서버가 `.next/cache`에 쓰므로 `--chown=node:node`로 복사한다.
  - `public`은 지금 비어 있어 git에 없다. CI 체크아웃에도 폴더가 있도록 `frontend/public/.gitkeep`을 커밋한다.
- `ENV NODE_ENV=production`, `PORT=3000`, `HOSTNAME=0.0.0.0`, `EXPOSE 3000`, `CMD ["node", "server.js"]`. `HOSTNAME`을 주지 않으면 Docker가 넣는 컨테이너 ID 호스트명에만 바인딩되어 다른 컨테이너(Nginx)에서 접속하지 못한다.
- `API_INTERNAL_URL`·`SITE_URL`·`REVALIDATE_SECRET`은 실행 시 compose `environment`로 준다 (11장 'API 주소 처리'·'Metadata'·'렌더링 전략', 12-2).

**확인 방법** (로컬, 이슈 완료 조건)
- 빌드: `docker buildx build --platform linux/arm64 -t blog-backend:local --load backend`, frontend도 같다. 로컬 PostgreSQL·백엔드를 끈 상태에서 성공해야 한다.
- backend: `infra/docker-compose.yml`의 PostgreSQL·Redis를 띄우고 `DB_URL=jdbc:postgresql://host.docker.internal:5432/blog`와 DB 계정, `REDIS_HOST=host.docker.internal`·`REDIS_PASSWORD=`(빈 값이면 비밀번호 없이 접속한다, 로컬 Redis는 비밀번호가 없다), `JWT_SECRET`(`openssl rand -base64 32`), `ADMIN_USERNAME`·`ADMIN_PASSWORD`로 실행 → `curl localhost:8080/actuator/health`가 `UP`. 세 값 중 하나라도 빼면 컨테이너가 종료된다(`docker ps -a`의 Exited, 0이 아닌 코드). 관리자 값 검사는 `admin` 행이 없을 때만 하므로(5장 '관리자 계정 생성'), `ADMIN_*` 누락은 `docker compose down -v`로 비운 DB에서 성공 실행보다 먼저 확인한다.
- frontend: 시드 데이터가 있는 백엔드(`local` 프로필 `bootRun`)를 띄우고 `API_INTERNAL_URL=http://host.docker.internal:8080`만 주어 실행 → `curl localhost:3000/`의 글 목록과 `/posts/{slug}` 상세가 표시된다.
- 실행 사용자: `docker exec <컨테이너> id -u`가 두 이미지 모두 `0`이 아니다.

### 12-8. 방문자 분석 (Umami)
**배치**: 같은 서버에 셀프 호스팅한다. Umami Cloud(무료 요금제)는 설치가 없지만 사용량·보관 기간 제한이 있고 방문 데이터가 외부에 쌓인다. 서버 자원이 남고(12-2 '서버 준비', 4 OCPU·24GB), compose·DB 운영 연습이 되어 택했다.
- 경로: 수집만 블로그 도메인의 같은 출처 경로 `/stats/`로 받고, 대시보드는 외부에 열지 않고 SSH 터널로만 본다 (아래 '대시보드'). 그래서 서브도메인·DNS 레코드·인증서를 늘리지 않고(12-3 그대로), 수집은 블로그의 HTTPS를, 대시보드는 SSH 암호화를 쓴다.
  - 대시보드를 서브도메인으로 열지 않는 이유: Umami는 첫 기동 때 기본 계정 `admin`/`umami`를 만들어, 비밀번호를 바꾸기 전까지 누구나 로그인할 수 있다. 로그인 화면이 인터넷에 열려 대입 공격도 받는다. 관리자 1명이 가끔 보는 화면이라 터널의 번거로움이 작다.
  - 경로(`BASE_PATH`)로 대시보드까지 내는 방식은 Umami가 빌드 때만 읽어 공식 이미지를 다시 빌드해야 해 택하지 않았다.
- 소형 서버 자원: Umami(Next.js 앱)와 전용 PostgreSQL 두 컨테이너가 늘어난다. 메모리는 둘을 합쳐 수백 MB 수준으로 24GB에 비해 작고, 이벤트 행은 작아 개인 블로그 방문량으로는 디스크 증가가 미미하다고 본다. 컨테이너 메모리 제한(`mem_limit`)은 두지 않는다. 실제 값은 '확인 방법'에서 재서 이슈 코멘트에 남긴다. 로그는 다른 서비스와 같은 제한(12-2)을 받는다.

**compose** (`docker-compose.prod.yml`, 12-2)
- `umami-db`: `postgres:18`(블로그 DB와 같은 이미지라 따로 받지 않는다), `POSTGRES_DB: umami`, `POSTGRES_USER: umami`, `POSTGRES_PASSWORD: ${UMAMI_DB_PASSWORD:?UMAMI_DB_PASSWORD is required}`, `TZ: UTC`, named volume `umami-db-data:/var/lib/postgresql`, healthcheck는 postgres와 같다. `ports` 없음.
  - 블로그 DB(`postgres`)에 데이터베이스를 하나 더 두지 않는 이유: 이미 초기화된 운영 볼륨에는 초기화 스크립트가 돌지 않아 손으로 만들어야 하고, 블로그 DB의 백업·복구(12-5)와 계정이 분석 데이터와 섞인다. Umami 공식 compose도 전용 DB 컨테이너를 둔다.
  - 백업하지 않는다 (12-5는 블로그 DB만 덤프한다). 잃어도 방문 통계 이력만 없어진다. 서버를 옮기면(12-5 '복구') 통계는 처음부터 다시 쌓이고, 아래 '설치'를 다시 해 새 웹사이트 ID로 `UMAMI_WEBSITE_ID`를 바꾼다.
- `umami`: `ghcr.io/umami-software/umami:3`(메이저 태그, 12-7 원칙. `linux/arm64` 이미지가 있다). `umami-db` healthy 이후 기동, `restart: unless-stopped`, 로그 옵션 공통.
  - `environment`: `DATABASE_URL: postgresql://umami:${UMAMI_DB_PASSWORD:?UMAMI_DB_PASSWORD is required}@umami-db:5432/umami`, `APP_SECRET: ${UMAMI_APP_SECRET:?UMAMI_APP_SECRET is required}`(Umami 로그인 토큰 서명 키), `CLIENT_IP_HEADER: x-real-ip`, `DISABLE_TELEMETRY: 1`(설치 통계를 Umami 서버로 보내지 않는다).
  - `CLIENT_IP_HEADER`: 지정하지 않으면 Umami는 `cf-connecting-ip`·`x-real-ip`·`x-forwarded-for` 등을 차례로 보고 처음 있는 값을 쓰는데, 클라이언트가 앞 순서의 헤더를 직접 보내면 그 값이 방문자 IP(국가·고유 방문자 계산)가 된다. Nginx가 `$remote_addr`로 덮어쓰는 `X-Real-IP`(12-4)만 믿게 한다.
  - `ports: ["127.0.0.1:3001:3000"]`: 대시보드용 SSH 터널의 도착점이다. 루프백에만 묶여 외부에서 닿지 않는다 (12-2 '호스트에 여는 포트'의 예외). 3001은 로컬 개발의 `next dev`(3000)와 겹치지 않게 골랐다.
  - `init: true`(Umami 공식 compose와 같다): 컨테이너의 PID 1이 `node`라 `SIGTERM`을 직접 처리하지 않아 `stop`이 10초 기본 대기 뒤 강제 종료되는 것을 막는다.
  - healthcheck는 두지 않는다: 다른 서비스가 기다리지 않고, 배포 헬스체크(12-6 4·6단계)도 Umami를 보지 않는다. 배포 스크립트도 Umami를 블로그 서비스와 따로 올리고 그 실패를 무시하므로(12-6 3단계) Umami 문제로 블로그 배포가 롤백되지 않는다.
- 필수 값 두 개는 `:?`로 둔다. 비면 compose가 모든 명령에서 실패하므로(12-2 `POSTGRES_PASSWORD`와 같다) GitHub Secrets에 머지 전에 등록한다 (12-6 표).
- DB 비밀번호는 `DATABASE_URL`에 그대로 들어가므로 URL에서 특수 문자가 없는 `openssl rand -hex 32`로 만든다. `APP_SECRET`도 같은 명령으로 만든다. `APP_SECRET`을 바꾸면 대시보드 로그인만 풀린다.

**Nginx** (`conf.d/blog.conf` 443 server, 12-4)
- `set $umami umami:3000;`을 다른 업스트림 변수 옆에 둔다 (요청 때 이름 확인, 12-4).
- 두 경로만 연다. 그 밖의 `/stats/...`는 `location /`로 가서 Next 404다 (Umami의 로그인·조회 API는 외부에서 닿지 않는다).
  - `location = /stats/script.js` → `rewrite ^ /script.js break;` + `proxy_pass http://$umami;`
  - `location = /stats/api/send` → `rewrite ^ /api/send break;` + `limit_req zone=api burst=20 nodelay;` + `proxy_pass http://$umami;`
  - 변수를 쓴 `proxy_pass`에 URI를 붙이면 요청 URI 전체가 그 값으로 바뀌므로, 경로 앞부분은 `rewrite ... break`로 떼고 URI 없이 넘긴다 (12-4의 URI 없는 `proxy_pass`와 같다).
  - 수집 경로는 공개 API처럼 누구나 부를 수 있어 IP당 `api` zone(12-4)을 같이 건다. 페이지 이동 한 번에 요청 하나라 방문자가 걸릴 일이 없다. 스크립트는 정적 파일이라 걸지 않는다.
- 추적 스크립트는 자기 주소(`/stats/script.js`)에서 마지막 경로를 뗀 곳에 `/api/send`를 붙여 보내므로 수집 주소가 `/stats/api/send`가 된다. `data-host-url`·Umami의 `COLLECT_API_ENDPOINT`는 두지 않는다.
- 같은 출처라 CORS·CSP 설정이 늘지 않는다 (CSP는 12-4대로 아직 없다).

**프론트 스크립트**: 11장 '방문자 분석 스크립트'. 웹사이트 ID는 실행 시점 환경변수 `UMAMI_WEBSITE_ID`로 받는다 (frontend `environment`에 `UMAMI_WEBSITE_ID: ${UMAMI_WEBSITE_ID:-}`). 비밀값이 아니지만(모든 공개 페이지 HTML에 나온다) 설치마다 달라 저장소에 두지 않고, 설치 전에는 비어 있어야 하므로 필수(`:?`)로 두지 않는다.

**환경변수** (`infra/.env.example`, 값 비움)
- `UMAMI_DB_PASSWORD`, `UMAMI_APP_SECRET`: 운영 compose 필수, 만드는 명령(`openssl rand -hex 32`)을 주석에 적는다.
- `UMAMI_WEBSITE_ID`: 비우면 추적 스크립트를 넣지 않는다. 아래 '설치'에서 웹사이트를 만든 뒤 채운다고 주석에 적는다.
- 세 값 모두 GitHub Secrets가 원본이고 deploy가 `.env`에 쓴다 (12-6 표·'`.env` 동기화'). `UMAMI_WEBSITE_ID`를 등록하지 않은 동안은 빈 값이 들어가 스크립트가 없다.

**대시보드** (README에 적는다): 로컬 PC에서 `ssh -N -L 3001:127.0.0.1:3001 ubuntu@<공인 IP>`를 띄우고 브라우저로 `http://localhost:3001`. 배포용 키가 아니라 관리자 본인의 SSH 키로 접속한다.

**설치** (서버, 최초 1회, README에 적는다)
1. `UMAMI_DB_PASSWORD`·`UMAMI_APP_SECRET`을 GitHub Secrets에 등록한 뒤 이 변경을 머지한다. deploy 3단계의 Umami `up -d`가 `umami`·`umami-db` 이미지를 받아 띄우고, Umami가 첫 기동 때 DB 스키마를 만든다.
2. 터널로 대시보드에 `admin`/`umami`로 로그인해 바로 비밀번호를 바꾼다 (설정 → 프로필). 새 비밀번호는 저장소·이슈에 적지 않는다.
3. 웹사이트를 추가한다 (이름 `Blog`, 도메인 `blog.도메인`). 표시된 웹사이트 ID를 GitHub Secret `UMAMI_WEBSITE_ID`로 등록하고 deploy를 `workflow_dispatch`로 실행한다 (frontend만 다시 만들어진다, 12-6 '수동 운영').
4. 관리자 본인의 방문을 빼려면 쓰는 브라우저마다 블로그 페이지 콘솔에서 `localStorage.setItem("umami.disabled", 1)`을 실행한다 (Umami 추적 스크립트의 제외 기능). 앱 코드가 아니라 브라우저 설정이라 토큰 저장 규칙(10장)과 무관하다.

**업데이트** (README의 수동 운영에 적는다): deploy는 `umami` 이미지를 다시 받지 않아(12-6 3단계는 backend·frontend만 `pull`) 처음 받은 버전에 머문다. Umami는 공개 경로로 요청을 받는 Next 앱이라 보안 패치를 따라가야 하므로 매월 첫 주에 `docker compose -f infra/docker-compose.prod.yml pull umami && docker compose -f infra/docker-compose.prod.yml up -d --no-deps umami && docker image prune -f`를 한다 (`prune -f`는 태그를 잃은 이전 이미지만 지운다). 마이그레이션은 Umami가 기동 때 한다. 메이저 버전(4)은 태그를 바꾸는 PR로 올린다. `umami-db`는 nginx·postgres와 같이 따로 받지 않는다.

**실패 처리**
- `umami`·`umami-db`가 내려가면 `/stats/script.js`·`/stats/api/send`가 `502`다. 스크립트는 페이지 렌더링을 막지 않게 불러오므로(11장) 블로그 화면은 그대로이고, 그동안의 방문만 기록되지 않는다. 재시도하지 않는다. `restart: unless-stopped`가 프로세스 종료를 되살린다.
- 배포(12-6 3·9단계) 중 Umami 쪽 `up -d`가 실패해도(이미지 받기 실패, `umami-db`가 healthy가 되지 않아 `dependency failed to start`, 호스트 3001 사용 중 등) 블로그 배포는 성공·롤백 판정에 영향을 받지 않고 워크플로 로그에 오류만 남는다. 그동안은 위와 같이 방문만 기록되지 않는다. 원인을 고친 뒤 서버에서 `docker compose -f infra/docker-compose.prod.yml up -d umami umami-db`로 올린다 (다음 배포도 다시 시도한다). Umami를 들인 이 변경을 롤백하면 이전 커밋의 compose에 Umami가 없어 Umami `up -d`가 서비스 없음으로 실패하고(무시된다), 이미 만든 Umami 컨테이너는 그대로 남는다.
- `UMAMI_DB_PASSWORD`·`UMAMI_APP_SECRET` Secret을 등록하지 않은 경우는 위 Umami 실패와 다르다: compose 변수 보간이 파일 전체를 막아 블로그 서비스도 올릴 수 없으므로, deploy가 서버에 접속하기 전에 멈춘다 (12-6 '필수 Secret 검사'). 등록하고 `workflow_dispatch`로 다시 실행한다.
- 수집 요청이 `429`·`502`여도 스크립트가 오류를 화면에 내지 않는다. 방문 기록 한 건이 빠질 뿐이라 따로 처리하지 않는다.
- `UMAMI_WEBSITE_ID`가 틀린 값이면 스크립트는 불러오지만 Umami가 수집을 받지 않아 통계가 쌓이지 않는다. 프론트는 형식을 검사하지 않고, 아래 확인 방법으로 알아챈다.
- 감시는 하지 않는다. 내려가도 방문 기록만 빠지고, 사이트 업타임 감시를 두지 않는 이유(12-9)와 같다.

**확인 방법** (이슈 완료 조건)
- 로컬(운영 compose, 12-3 '로컬에서 운영 compose 띄우기'·12-4 '확인 방법'의 실행): `infra/.env`에 `UMAMI_DB_PASSWORD`·`UMAMI_APP_SECRET`을 더 채우고 `UMAMI_WEBSITE_ID`는 비운 채 띄운다.
  1. `docker compose -p blog-prod ps`에서 `umami`가 `127.0.0.1:3001->3000/tcp`, `umami-db`는 포트 없음. `ss -ltn`에서 3001이 `127.0.0.1`에만 있다.
  2. `UMAMI_WEBSITE_ID`가 빈 상태에서 `curl -sk https://localhost/`에 `/stats/script.js`가 없다. `infra/.env`의 `UMAMI_DB_PASSWORD`를 비우면 `docker compose -f infra/docker-compose.prod.yml config`가 `UMAMI_DB_PASSWORD is required`로 실패한다 (`UMAMI_APP_SECRET`도 같다).
  3. `http://localhost:3001`에서 위 '설치' 2·3(도메인은 `localhost`)을 하고, ID를 `infra/.env`에 넣어 `IMAGE_TAG=local docker compose -f infra/docker-compose.prod.yml up -d frontend-blue`로 다시 만든다 (로컬은 전환 파일이 없어 Nginx가 blue로 보낸다, 12-6 '블루·그린 배포'. green도 떠 있으면 `frontend-blue frontend-green`을 함께 다시 만든다).
  4. `curl -sk https://localhost/`와 `/posts/{slug}`의 응답에 `/stats/script.js`와 웹사이트 ID가 있고, `/admin/login`·`/foo`(맞지 않는 URL)에는 없다.
  5. `curl -sk -o /dev/null -w '%{http_code} %{content_type}\n' https://localhost/stats/script.js`가 `200`·JavaScript. `https://localhost/stats/login`·`/stats/api/auth/verify`는 Next 404다.
  6. Chromium으로 `https://localhost/`를 연 뒤 글 링크를 눌러 이동하면(클라이언트 이동) 개발자 도구 Network에 `/stats/api/send`가 두 번 `200`이고, 대시보드 웹사이트 화면에 `/`·`/posts/{slug}` 방문이 보인다. `/admin/login`을 직접 열면 send 요청이 없다.
  7. 콘솔에서 `localStorage.setItem("umami.disabled", 1)` 뒤 새로고침하면 send 요청이 없다. 확인 뒤 `localStorage.removeItem("umami.disabled")`.
  8. `docker compose -p blog-prod stop umami` 뒤 `/`는 `200`으로 그대로 보이고 `/stats/script.js`는 `502`. 확인 뒤 `start umami`.
  9. 자원: `docker stats --no-stream`의 `umami`·`umami-db` 메모리와 `docker image ls ghcr.io/umami-software/umami`의 크기를 이슈 코멘트에 적는다.
- 서버(머지 후): 위 '설치'를 한 뒤 휴대폰(모바일 데이터, 서버·로컬과 다른 네트워크)으로 블로그 글 하나를 열면 대시보드에 방문이 보이고 국가가 접속한 나라다 (Docker 내부 IP가 아니라 `X-Real-IP`로 방문자 IP를 받았다는 뜻). 로컬 PC에서 `nc -z -w 3 <공인 IP> 3001`이 실패한다.

### 12-9. 실패 알림 (Healthchecks.io)
호스트 cron 두 개(인증서 갱신 12-3, DB 백업 12-5)가 성공할 때마다 Healthchecks.io(외부 cron 감시 서비스, 무료 Hobbyist 플랜)에 신호를 보내고, 예약 시각과 유예 시간이 지나도 신호가 없으면 Healthchecks.io가 메일을 보낸다. 저장소에 더하는 파일은 없다. 설정은 Healthchecks.io 콘솔과 서버 crontab에만 있다.

**결정**
- 감시 대상은 알아채지 못하면 되돌리기 어려운 조용한 실패 두 가지다. 백업이 멈춘 채 서버를 잃으면 글이 사라지고, 인증서가 만료되면 브라우저 경고로 사실상 사이트가 닫힌다. 손으로 하는 주간 점검은 잊으면 그대로 놓친다.
- 외부 서비스를 쓴다: 같은 서버에서 감시하면 서버나 cron 데몬이 멈춘 것을 알리지 못한다. Uptime Kuma를 셀프 호스팅하려면 감시용 서버가 하나 더 필요하고, 그 서버의 설치·업데이트와 Push 수신 경로(도메인·인증서나 사설망)가 늘어난다. 셀프 호스팅 운영 연습은 Umami(12-8)로 한다.
- Healthchecks.io: 신호가 끊기면 알리는 heartbeat 감시가 무료 플랜(체크 20개)에 있다. UptimeRobot은 무료 플랜에 heartbeat와 인증서 만료 감시가 없다.
- 사이트 업타임(HTTP) 감시는 두지 않는다: 방문이 적은 개인 블로그라 다운의 손해가 작고, 배포 실패는 deploy가 롤백하고 GitHub가 실패 메일을 보낸다(12-6). 계정이 Pay As You Go라 유휴 인스턴스 회수 대상도 아니다(12-2 '서버 준비'). 필요해지면 저장소 변경 없이 외부 서비스(UptimeRobot 무료 HTTP 모니터 등) 콘솔에서 더한다.
- 인증서는 만료일 감시 대신 갱신 줄 끝에서 실제로 내보내는 인증서의 남은 기간을 재고 성공 신호를 보낸다 (12-3 '갱신'). 무료 플랜으로 되고, 갱신·reload 실패와 crontab 누락을 하루 안에 함께 알린다.

**Healthchecks.io 설정** (콘솔, 최초 1회, 절차는 README)
- 관리자 본인 이메일로 가입한다. 알림은 가입 이메일로 가는 기본 Email 통합을 쓴다 (이메일은 저장소·이슈에 적지 않는다). 체크가 down이 될 때와 다시 up이 될 때 한 통씩 온다.
- 체크 두 개. 스케줄 종류는 Cron, 시간대 `UTC`(서버 시간대와 같다), 유예 1시간:
  | 이름 | Cron 식 | 붙이는 crontab 줄 |
  |---|---|---|
  | `blog-cert-renew` | `17 3 * * *` | 12-3 '갱신' |
  | `blog-backup` | `30 18 * * *` | 12-5 '예약' |
  - 유예 1시간: 갱신·백업은 수 분 안에 끝나므로, 예약 시각 1시간 뒤까지 신호가 없으면 실패로 본다.
- ping URL(`https://hc-ping.com/<UUID>`)은 비밀값은 아니지만 아는 사람이 성공 신호를 보내 실패를 가릴 수 있어, 저장소·이슈에 넣지 않고 crontab에만 둔다 (README·문서의 줄에는 자리표시자 `<ping URL>`). 서버를 옮길 때는 같은 체크를 그대로 쓰고 URL을 콘솔에서 복사해 새 crontab에 넣는다 (12-5 '복구' 5단계).

**ping 명령**: `curl -fsS -m 10 --retry 5 -o /dev/null <ping URL>` (Healthchecks.io 문서의 권장 형태). `-f`로 HTTP 오류를 실패로 보고, `-m 10`·`--retry 5`로 일시적인 네트워크 오류를 넘기고, `-o /dev/null`로 응답 본문(`OK`)이 로그에 쌓이지 않게 한다. 성공하면 출력이 없다. 앞 명령이 0으로 끝날 때만(`&&`) 실행한다.

**실패 처리**
- ping 자체가 실패하면(재시도 뒤에도 Healthchecks.io에 닿지 못함) 갱신·백업은 성공했어도 알림 메일이 온다. 로그에 `curl:` 오류 줄이 남아 구분되고, 다음 날 신호가 가면 up 메일로 풀린다. 따로 처리하지 않는다.
- Healthchecks.io가 내려가 있으면 그동안은 알림이 오지 않는다. 외부 서비스 한 곳에 기대는 한계로 받아들인다.

**확인 방법** (서버, 이슈 완료 조건. crontab·콘솔 작업이라 서버 저장소의 체크아웃과 상관없다. 이슈 코멘트에는 날짜와 결과만 적고 ping URL·이메일은 적지 않는다)
1. 콘솔에서 두 체크의 Cron 식·시간대·유예가 위 표와 같고, Email 통합이 켜져 있다. `crontab -l`에 12-3·12-5의 두 줄이 각자의 ping URL과 함께 있다.
2. 인증서 줄의 명령을 셸에서 한 번 실행해 종료 코드 0이고, `blog-cert-renew`의 마지막 ping이 방금이다. 같은 파이프에서 기준만 `-checkend 8000000`(약 93일, 수명 90일 이하보다 길다)으로 바꾸면 `Certificate will expire`와 종료 코드 1이다 (이때는 `curl`을 붙이지 않는다).
3. 백업 줄의 명령을 셸에서 한 번 실행해 종료 코드 0이고, `~/backup.log`에 `백업 완료` 줄, `blog-backup`의 마지막 ping이 방금이다.
4. 알림: 각 체크에 `curl -fsS -m 10 <ping URL>/fail`(실패 신호)을 보내면 체크가 down이 되고 알림 메일이 온다. 이어서 `<ping URL>`을 보내면 up 메일이 온다.
5. 다음 날: 두 체크의 마지막 ping이 각 예약 시각 무렵이고, 그사이 down 메일이 없다.


### 12-10. 이미지 저장소 (Object Storage, M6)
관리자가 올린 이미지(8-4 `POST /api/v1/admin/images`)를 OCI Object Storage 공개 버킷 `blog-images`에 둔다. backend가 OCI Java SDK와 인스턴스 주체로 올리고(1장), 방문자 브라우저와 frontend의 `next/image` 최적화기(11장)는 버킷의 공개 주소에서 바로 읽는다.

- **공개 버킷 직접 주소**: 같은 도메인 경로(`/images/`)로 Nginx가 버킷을 프록시하면 저장소를 바꿔도 본문 주소가 유지되지만, Nginx에 외부 호스트 프록시·캐시 설정이 늘고 `next/image`가 원본을 자기 사이트 주소로 다시 받아야 해 `SITE_URL`에 기댄 이미지 설정이 생긴다. 직접 주소는 `next/image` 허용 패턴(호스트 와일드카드 + 버킷 경로)만으로 되고 리전·네임스페이스를 저장소에 두지 않는다.
- 비밀값·환경변수를 더하지 않는다: 인증은 인스턴스 주체(12-5와 같다)이고 리전·네임스페이스는 SDK가 얻으며 버킷 이름은 코드 상수다. `infra/.env.example`, 12-6 Secrets 표, compose는 바뀌지 않는다. backend 컨테이너는 compose 기본 네트워크에서 인스턴스 메타데이터에 닿는다 (12-5 backup 컨테이너와 같은 네트워크).
- 용량: Always Free Object Storage 20GB를 백업(12-5)과 함께 쓴다. 이미지는 지우지 않는다 (8-4 '삭제하지 않는다'). 콘솔의 버킷 크기를 가끔 본다.

**OCI 설정** (콘솔. 절차는 README. 12-5 'OCI 설정' 뒤에 한다. 모두 테넌시에 남아 최초 1회만 하고, 새 서버는 12-5 'OCI 설정' 2의 동적 그룹 규칙만 바꾸면 된다)
1. 버킷 `blog-images`: 인스턴스와 같은 리전·루트 컴파트먼트, Standard 계층, 버전 관리 끔, 수명 주기 규칙 없음. 만든 뒤 가시성을 Public으로 바꾸고 "객체 나열 허용"은 끈다 (`ObjectReadWithoutList`: 이름을 아는 객체만 읽힌다).
2. 정책(루트 컴파트먼트, 12-5 정책과 같은 정책에 한 줄 더한다):
   ```
   Allow dynamic-group blog-backup to manage objects in tenancy where all {target.bucket.name='blog-images', request.permission='OBJECT_CREATE'}
   ```
   - 생성만 준다. 덮어쓰기(`OBJECT_OVERWRITE`)·삭제·목록이 없어 서버가 털려도 올린 이미지를 바꾸거나 지울 수 없다. 네임스페이스 조회(`getNamespace`)는 권한이 필요 없다.
   - 동적 그룹 이름(`blog-backup`)을 이미지용으로 바꾸지 않는 이유: 그룹은 "이 인스턴스"라는 뜻이라 같고, 이름을 바꾸면 12-5 정책·복구 절차·README를 함께 고쳐야 한다.

**확인 방법** (이슈 완료 조건. 리전·네임스페이스·OCID는 이슈 코멘트에 적지 않는다)
- 머지 전(OCI 설정 뒤, 서버): 앱 변경 없이 backup 컨테이너(12-5)의 OCI CLI로 권한과 공개 범위를 본다. 작은 PNG를 서버 `~/check.png`에 두고(`scp`), 이름 `<이름>`은 `$(uuidgen | tr 'A-Z' 'a-z').png`로 정한다.
  1. 업로드: `docker compose -f infra/docker-compose.prod.yml run --rm -T --user "$(id -u):$(id -g)" -v "$HOME/check.png:/tmp/check.png:ro" backup os object put --bucket-name blog-images --name <이름> --file /tmp/check.png --content-type image/png --no-multipart`가 성공한다.
  2. 공개 읽기: `curl -sI https://objectstorage.<리전>.oraclecloud.com/n/<네임스페이스>/b/blog-images/o/<이름>`이 `200`이고 `Content-Type: image/png`. 이 주소가 8-4 `UPLOADED_IMAGE_URL_PATTERN`에 맞는다 (아래 로컬 화면 확인에 쓴다).
  3. 목록 비공개: 같은 주소에서 `/o/<이름>`을 뺀 `.../b/blog-images/o/`가 `200`이 아니다 (객체 목록이 나오지 않는다).
  4. 권한: 1의 명령 끝에 `--force`(덮어쓰기 확인을 묻지 않음)를 붙여 같은 이름으로 다시 실행하면 권한 오류로 실패하고, `run --rm -T backup os object delete --bucket-name blog-images --name <이름> --force`가 `BucketNotFound`(404)로 실패하며, 2의 `curl`은 그대로 `200`이다 (권한이 없을 때의 404는 12-5 '확인 방법'과 같다).
- 로컬(구현 뒤): 업로드는 `503` 문구, 썸네일 표시는 위 2의 주소로 본다 (11장 '관리자 글 작성·수정'·'글 목록 페이지' 화면 확인). 로컬 운영 compose(12-4 '확인 방법')가 prod 프로필로 그대로 기동한다 (클라이언트를 첫 업로드 때 만든다, 8-4).
- 머지 뒤(deploy 성공 후, 운영): 관리자 화면에서 썸네일과 본문 이미지를 하나씩 올려 `201`과 주소가 위 형식이고, 저장한 PUBLISHED 글의 목록 카드·상세 상단·본문에 이미지가 보이며 `og:image`가 그 주소다. `docker compose -p blog-prod logs backend-blue backend-green`에 업로드 `INFO` 줄이 있다. 확인한 글은 지운다 (객체는 남는다).

---
