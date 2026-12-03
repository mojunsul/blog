## 3. 전체 아키텍처

```
사용자 브라우저
     │ https://blog.도메인
     ▼
┌──────────── OCI 인스턴스 (Docker Compose) ────────────┐
│  Nginx (:80, :443) + Certbot                          │
│   ├ /api/*  → backend  (Spring Boot :8080)            │
│   ├ /stats/script.js, /stats/api/send → umami (:3000) │
│   └ 그 외   → frontend (Next.js :3000)                 │
│                                                       │
│  backend ──→ postgres (:5432, 외부 비공개)              │
│  backend ──→ redis (:6379, 외부 비공개, Refresh 토큰)    │
│  umami ──→ umami-db (12-8, 대시보드는 SSH 터널)          │
│  frontend ─(서버 컴포넌트 fetch)→ http://backend-<색>:8080│
│  backend ─(변경 커밋 뒤 캐시 갱신)→ frontend-<색>:3000/internal
│                                                       │
│  호스트 cron → backup.sh (매일, 12-5)                  │
│   ├ exec postgres pg_dump → 호스트 임시 파일            │
│   └ run --rm backup (oci-cli, 상주 안 함) ─ 업로드 ─┐    │
└──────────────────────────────────────────────────┼────┘
                                                   ▼
                                  OCI Object Storage (blog-backup)
```

**핵심 결정**
- API는 `api.` 서브도메인이 아니라 **같은 도메인의 `/api` 경로**로 연결한다.
  - same-origin이므로 CORS 설정이 필요 없다.
  - 인증 쿠키가 별도 도메인 설정 없이 전달된다.
- Nginx `proxy_pass`에 URI(끝의 `/`)를 붙이지 않는다 → `/api` 경로가 그대로 Spring에 전달된다 (설정은 12-4).
- `/actuator`, `/swagger-ui`, `/v3/api-docs`는 `/api`로 시작하지 않으므로 외부에서 Spring에 도달하지 않는다. 헬스체크는 Docker 네트워크 내부(`http://backend-<색>:8080/actuator/health`, 색은 12-6 '블루·그린 배포')에서만 호출한다.
- PostgreSQL·Redis 포트는 외부에 열지 않는다.
- 프론트의 `/internal/`(캐시 갱신, 11장 '렌더링 전략')은 backend만 Docker 네트워크로 부르고, Nginx가 외부 요청을 `404`로 막는다 (12-4).
- Spring은 프록시 뒤에서 동작하므로 `server.forward-headers-strategy: framework`를 설정한다.
- **모든 시간은 UTC로 저장**하고, API는 ISO-8601 + 오프셋 형식으로 응답한다. 표시용 시간대 변환(KST)은 프론트에서 한다.

---

