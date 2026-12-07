## 14. 변경 이력

- **v2**
  - API base path를 `/api/v1`로 변경
  - 에러 응답을 ProblemDetail(RFC 9457) + `code`, `errors` 확장 형식으로 변경
  - 쿠키 기반 JWT에 맞춰 CSRF 보호 활성화 (SPA용 쿠키 CSRF)
  - 관리자 계정 생성을 Flyway 시드에서 환경변수 기반 `AdminInitializer`로 변경
  - 시간 타입을 `TIMESTAMPTZ` / `Instant` / ISO-8601 UTC로 통일
  - 조회수를 상세 조회 API에서 분리 (`POST /posts/{slug}/views`, M6)
  - Next.js 빌드 시 API 비의존 설정, `output: 'standalone'`, `middleware.ts` → `proxy.ts`
  - slug·태그 정규화 및 검증 규칙 추가
  - M3에 DB 백업, rate limiting, 보안 헤더, 로그 용량 제한, 롤백 추가
  - 인덱스, FK 삭제 정책, 상태 코드·ErrorCode 목록, API 요청·응답 예시 추가
- **v2.1**
  - 페이지네이션 범위 초과 시 `400`, `sort` 파라미터 미지원 (7장)
  - 목록·검색 쿼리 파라미터를 요청 record로 받는 규칙, 목록 정렬은 Repository에 고정 (5장)
  - 글 목록 보조 정렬(`id`), 카테고리 없는 글의 응답, M4 전 `tags` 처리 명시 (8-1)
  - 성공 응답에 공통 래퍼를 쓰지 않는다는 결정 명시 (7장)

- **v2.2**
  - 로깅 규칙 추가: 예외 로그는 `GlobalExceptionHandler` 한 곳, 4xx `WARN`·5xx `ERROR`, 요청 추적 ID(`RequestIdFilter`, `X-Request-Id`), 출력·SQL 로그·민감정보 기준 (5장)
  - Nginx가 `X-Request-Id`를 넘기고 접근 로그에 포함 (12-4)

- **v2.3**
  - 글 상세 경로 `slug`는 형식 검사 없이 조회하고 맞지 않으면 `404` (8-1)
  - 조회수 증가는 직접 UPDATE 쿼리로 해 `updatedAt`을 바꾸지 않음 (8-2)

- **v2.4**
  - 카테고리 목록에 글 0개 카테고리 포함(관리자 화면 공용), `postCount`는 PUBLISHED 기준, `name` 오름차순 정렬, 배열 응답 (8-1)

- **v2.5**
  - 로컬 시드는 Flyway가 아니라 `LocalDataInitializer`(`@Profile("local")`)로 엔티티를 통해 저장 (5장, 12-1)
  - DB 테스트는 Support 클래스의 `@ActiveProfiles("test")`로 실행, 테스트 프로필은 `test` 하나 (5장)

- **v2.6**
  - 프론트 API 기반: `API_INTERNAL_URL` 필수(누락 시 오류)·`.env.example` 복사, `server-only`, `rewrites`는 M2로, 캐시는 데이터 함수에 두고 요청 시점 API 뒤에서 호출 (11장)
  - 프론트 에러 처리(`ApiError`), 날짜 표시(KST `YYYY.MM.DD`, `Intl`, 라이브러리 없음) (11장)
  - 프론트 테스트: Vitest로 `lib/` 순수 함수만, 정확한 버전 고정, CI에 test 단계 (1장, 11장, 12-6)

- **v2.7**
  - 400 `errors[].reason`에 프레임워크 내부 메시지를 내보내지 않고, 타입 변환 실패는 일반 메시지로 바꿈 (9장)

- **v2.8**
  - API `page` 상한 9999 (7장)
  - 글 목록 페이지: `?page`는 1부터(상한 10000), 잘못되거나 범위를 넘은 값은 `notFound()`, `PostCard` 표시 항목, 이전·다음 이동, 빈 목록 문구, `(public)` 레이아웃 헤더 (11장)

- **v2.9**
  - Markdown 렌더링: 서버 컴포넌트 `MarkdownAsync`, Shiki 라이트·다크 테마와 언어 지연 로딩·대체 언어, raw HTML 기본 이스케이프 유지, `@tailwindcss/typography`(렌더러가 `prose` 요소로 감쌈), 시드 글로 확인 (1장, 11장)

- **v2.10**
  - 글 상세 페이지: API 호출 전 `isValidSlug`(6장 slug 규칙)로 걸러 `notFound()`, 404는 `getPost`가 `null`로 바꿔 `notFound()`(`'use cache'` 경계에서 `ApiError`가 일반 `Error`가 되므로), 표시 항목, `(public)/not-found.tsx`(루트 not-found는 M5) (11장)
  - 공개 페이지 캐시 기준을 '렌더링 전략' 한 곳에 정리: 데이터 함수(60초)와 `MarkdownRenderer`(`cacheLife('max')`)만 캐시하고 페이지 전체는 캐시하지 않음(정적 셸 + 본문 스트리밍, `generateStaticParams`를 쓰지 않아 ISR 업그레이드 미적용). 다른 곳은 이를 가리키도록 정리 (1장, 8-1, 11장)

- **v2.11**
  - 페이지네이션 숫자 변환은 Spring 기본 동작(빈 값·공백은 기본값, 관대한 숫자 형식 허용, 같은 키는 첫 값)을 따르고 바뀐 값에 범위 검사, 주요 동작은 테스트로 고정 (7장)

- **v2.12**
  - `csrf.spa()`는 Spring Security 7.0부터 (10-2)
  - Security 필터 설정: 세션 없음, 경로 규칙(Swagger `/swagger-ui.html`, `/error` 허용), `csrf.spa()` + SameSite 쿠키 저장소, 401·403 오류 응답 구분(CSRF는 `INVALID_CSRF_TOKEN`), 방화벽 거절은 `400` `INVALID_INPUT`·Tomcat이 먼저 거절하는 `%2F`는 Tomcat 기본 `400`(8-1 slug 404의 예외), Security 401·403·방화벽 400은 로그 없음 (5장, 8-1, 9장, 10-5)
  - `GET /api/v1/auth/csrf`: `204`, 쿠키가 없을 때만 `XSRF-TOKEN` 발급, 명시적 진입점으로 두는 이유, 컨트롤러가 `CsrfToken.getToken()`으로 토큰 확정 (7장, 8-3, 10-5)
  - `csrf.spa()`는 모든 요청에서 토큰을 미리 불러와 쿠키 없는 요청의 응답마다 `XSRF-TOKEN`이 붙는 것을 받아들임 (10-5)
  - `XSRF-TOKEN` 쿠키 속성(`Path=/`, HTTPS 요청일 때만 `Secure`)과 CSRF 검사 제외 메서드를 10-5에 맞춤, `Secure` 프로필 설정은 access·refresh 쿠키만(#69) (10-1, 10-2)
  - ProblemDetail 생성 코드를 `ProblemDetailFactory`·`ProblemDetailResponseWriter`(`global/exception`)로 공유, 직렬화는 Boot `JsonMapper` 빈, `/error`(ERROR 디스패치)는 Boot 기본 형식 (5장, 9장)

- **v2.13**
  - 관리자 계정 생성: `blog.admin.*` 설정(`global/config/AdminProperties`), 두 값이 모두 비면 prod는 기동 실패·그 외는 건너뜀, 한쪽만 있으면 항상 기동 실패, username(50자, 앞뒤 공백 없음)·password(12자 이상, 72바이트 이하) 검증, `AdminProperties.toString()`에서 비밀번호 마스킹, `PasswordEncoderConfig` 분리, `Admin`은 `createdAt`만, 비밀번호 변경은 행 삭제 후 재시작 (5장, 12-2)

- **v2.14**
  - 저장소 구조에 `docs/verification.md`(검증 세션 규칙) 추가 (4장)

- **v2.15**
  - 로그인·`me`: 요청 검증(username `@NotBlank`·50자, password `@NotEmpty`·공백만 허용), 72바이트 초과 비밀번호는 `401`, username 정확히 비교, 같은 키는 마지막 값, 재로그인 시 기존 Refresh 유지, `me`는 토큰의 `sub`만 사용 (8-3)
  - 로그인 실패 로그는 `GlobalExceptionHandler`의 `WARN`만, 입력 username은 남기지 않음 (5장)
  - access·refresh 쿠키 `Secure`는 `blog.auth.secure-cookie`(local만 `false`), 쿠키는 `@Component` `CookieUtil`에서 생성 (10-1)
  - JWT: HS256, `sub`·`iat`·`exp`, 키는 Base64 디코딩 32바이트 이상·기동 시 검사(local·test는 비면 무작위 키), `AuthProperties`, 필터는 잘못된 토큰을 무시하고 인가 단계의 `401`에 맡김, 아이디가 없어도 더미 해시로 BCrypt 비교, Refresh 토큰 생성·해시 방식 (10-5, 10-6, 12-2)
  - Security 경로 규칙에 `POST /api/v1/auth/login` 허용 추가, `JwtAuthenticationFilter`는 빈이 아니게 등록 (10-5)
  - JWT 키 판정은 `strip()` 후 표준 Base64 디코더, `access_token` 쿠키가 여러 개면 첫 값만 사용(Path를 `/api`보다 길게 바꾸지 않는 제약 포함) (10-6)

- **v2.16**
  - 설계 문서를 `docs/architecture/NN-*.md` 장별 파일로 분리하고 `docs/architecture.md`는 목차로 변경, 변경 이력을 `docs/changelog.md`로 분리 (장 본문은 변경 없음, 00장 머리말과 4장 구조 그림만 새 구조에 맞게 수정)

- **v2.17**
  - `refresh_token.used_at` 추가: 재발급해도 행을 지우지 않고 `used_at`을 채워 "쓴 토큰"과 "없는 토큰"을 구분, 재사용(만료 전 쓴 토큰) 감지 시 그 관리자의 토큰을 모두 삭제하고 `WARN` 로그 (6장, 8-3, 10-6, 5장)
  - 재발급은 조건부 UPDATE 한 문장으로 동시 요청을 하나만 성공시키고, 감지 삭제가 롤백되지 않게 `noRollbackFor = BusinessException.class`를 통합 테스트로 고정 (10-6)
  - 로그아웃은 인증 없이 허용(CSRF는 검사), 쿠키가 없거나 무효여도 `204`와 만료 쿠키, 쿠키 값에 해당하는 행만 삭제. 재발급·로그아웃 경로를 Security 규칙에 추가 (8-3, 10-1, 10-3, 10-5)
  - 만료 정리: 매일 04:00 KST `@Scheduled` (`RefreshTokenCleaner`, `SchedulingConfig`) (6장, 10-6)
  - 만료는 `expires_at <= now`로 한 번 정의해 재발급·재사용 판정·정리가 따름, `refresh_token` 쿠키가 여러 개면 첫 값(재발급·로그아웃 공통, Path 제약 포함), `RefreshTokenCleaner`는 `domain/auth/scheduler`, 5장 구조도에 `SchedulingConfig`·Cleaner·V2 마이그레이션 반영 (5장, 8-3, 10-6)

- **v2.18**
  - 관리자 카테고리 생성·수정·삭제 API 명세: 요청 검증(name 앞뒤 공백 제거 후 1~50자, slug 6장 패턴·100자), 이름 중복 허용, 생성·수정 응답 `AdminCategoryResponse(id, name, slug)`, 경로 `id` 형식 오류 `400`, 검사 순서(`400` → `404` → `409`) (6장, 8-4)
  - slug 중복은 확인 쿼리 없이 DB 유니크 제약 위반을 서비스 안에서 flush로 잡아 `DUPLICATE_SLUG`로 변환 (8-4)
  - 삭제는 `@Modifying` JPQL 벌크 삭제의 행 수로 `404`를 판정하고 글의 `category_id`는 FK `ON DELETE SET NULL`에 맡김, 영속성 컨텍스트 어긋남 방지 규칙 (8-4)
  - 카테고리 관리자 행위 로그는 `id`·`slug`만 남기고 `name`은 제외, 5장 구조도에 category 패키지 구성 반영 (5장, 8-4)
  - 설계 검증 반영: slug 필수 `@NotBlank`, name 제어 문자(NUL 포함) 금지 `400`, 앞뒤 공백은 `strip()`(전각 공백 제거, NBSP는 받아들임), 수정·삭제 경쟁의 `ObjectOptimisticLockingFailureException`은 `404`, 숫자·불리언·배열·객체 필드 값의 결과 명시 (8-4)

- **v2.19**
  - 관리자 글 목록·단건 조회 API 명세: `AdminPostSearchRequest(page, size, status)`, `status` 값(대소문자 구분·없는 값 `400`, 앞뒤 공백은 지움, 값 없음·공백만 있는 값은 전체, 같은 키는 첫 값), 정렬 `id` 내림차순, 범위 밖 페이지는 `200` 빈 목록, 응답 `AdminPostSummaryResponse`·`AdminPostDetailResponse`(`PUT` 응답도 후자), 단건 `id` 형식 오류 `400`·없으면 `404 POST_NOT_FOUND` (DRAFT도 조회), 검사 순서 (5장, 8-4)
  - 목록 조회는 QueryDSL 없이 파생 쿼리 두 개로 하고 M4에 `PostQueryRepository`로 이전 (8-4)
  - 단건 조회는 `findWithCategoryById`(`@EntityGraph`, 상태 조건 없음)로 하고 Repository 테스트로 검증 (8-4)

- **v2.20**
  - 관리자 글 작성·수정·삭제 API 명세: 작성·수정 공통 요청 `PostRequest`, 작성 응답 `PostCreateResponse(id, slug)`, 필드 검증(title 앞뒤 공백 제거 후 1~200자·제어 문자 금지, summary·thumbnailUrl 빈 값은 `null`, content 최대 100,000자, thumbnailUrl은 `http(s)` URL 최대 500자, 텍스트 필드 NUL 금지), `status`·`categoryId` 입력 변환 결과, 검사 순서(`400` → 글 `404` → 카테고리 `404` → `409`) (5장, 8-4)
  - `tags`는 M2 요청에 두지 않고 M4에서 추가(보내도 무시, 응답 `[]`) (8-4)
  - 발행 시각: PUBLISHED → DRAFT로 돌려도 `publishedAt`을 유지하고 다시 발행해도 최초 시각을 쓴다. 관리자 응답의 DRAFT `publishedAt`은 "발행 이력이 없으면 `null`"로 수정 (6장, 8-4)
  - 수정은 slug 변경을 허용(기존 주소는 `404`, 자기 slug는 중복 아님), slug 중복은 제약 이름(`post_slug_key`)으로 가려 FK 등 다른 제약 위반을 `409`로 오인하지 않음, 삭제는 `@Modifying` 벌크 삭제의 행 수로 `404` 판정 (8-4)
  - 글 행위 로그는 `id`·`slug`만 남기고 `title` 제외 (5장), Nginx `client_max_body_size`는 1MB 이상으로 명시 (12-4)

- **v2.21**
  - OpenAPI 명세를 프론트 타입 생성의 입력으로 정리: 응답 DTO의 nullable 필드에만 `@Schema(nullable = true)`, `OpenApiConfig`의 `OpenApiCustomizer`가 `Response` 스키마의 모든 property를 `required`로 하고 `$ref`+`null`을 `oneOf`로 변환(단위 테스트로 고정), 에러 응답·상태 코드·쿼리 파라미터 펼침은 명세에 반영하지 않음 (5장)
  - 프론트 `API 타입 생성`: `gen:api` 실행 조건, `openapi-typescript` 정확한 버전 고정, 생성 파일 ESLint 제외, 별칭 파일 없이 파일별 한 줄 별칭, `lib/api/types.ts` 삭제, `ProblemDetail`은 `errors.ts`에 직접 정의, 명세 불일치는 백엔드에서 수정, 재생성 누락은 CI 대신 PR 규칙으로 막음 (11장)

- **v2.22**
  - 관리자 화면 접근 제어를 `proxy.ts`에서 클라이언트 `AdminAuthGuard`(`GET /auth/me`)로 변경: `access_token`(`Path=/api`)이 `/admin` 페이지 요청에 실리지 않아 쿠키 검사가 불가능하고, `Path` 확대·표시 쿠키 추가는 채택하지 않음 (10-1, 11장)
  - 프론트 `관리자 인증`: `client.ts`의 경로·CSRF 헤더(쿠키 없으면 `GET /auth/csrf` 먼저)·401 재발급 한 번 재시도(`singleFlight`)·실패 시 `/admin/login?next=` 이동, `parseNextParam` 열린 리다이렉트 방지, `loginSchema`와 로그인 결과별 화면, 로그아웃 위치, 화면 확인 목록 (11장)
  - 로컬 `rewrites`는 `next dev`에서만, 목적지는 `API_INTERNAL_URL` (11장)
  - CSRF 토큰 호출 시점을 "화면 진입 시"에서 "상태 변경 요청 전 쿠키가 없을 때"로 변경 (8-3, 10-2, 10-3)
  - 설계 검증 반영: `next` 쿼리 같은 키 여러 개는 첫 값만 검사, `GET /auth/csrf` 실패(비2xx·쿠키 없음·네트워크)는 원래 요청을 보내지 않고 오류로 던짐, `rewrites`의 `API_INTERNAL_URL` 검사는 개발 분기 안에서만 하고 `.env.local` 없는 빌드를 확인 수단에 추가 (11장)

- **v2.23**
  - 프론트 `관리자 글 목록`(11장): 관리자 레이아웃 메뉴("글"·"카테고리")·로그아웃, `/admin` → `/admin/posts` redirect, URL `?status=&page=`(`page`는 공개 목록과 같은 규칙, `status`는 `parseStatusParam`으로 `DRAFT`·`PUBLISHED`만), 잘못된 값은 API 호출 없이 "잘못된 주소입니다.", 클라이언트 `AdminPostList`·`lib/api/admin-posts.ts`, 상태별 문구, `window.confirm` 삭제와 결과별 처리(`404`는 목록 갱신), 다시 불러오는 동안에도 "불러오는 중...", 공개 반영 지연 안내, 화면 확인(빈 목록은 local 시드 글을 API로 지운 뒤, 로딩·버튼 막기·"첫 페이지로" 포함)
  - 로그아웃 실패 문구, `Pagination`의 링크 주소를 `pageHref` prop으로 받음, '관리자 인증' 화면 확인의 `next` 값을 `/admin/posts` 기준으로 수정 (11장)
  - 공개 반영 지연을 stale-while-revalidate 동작(60초 뒤 첫 요청이 갱신 시작, `expire` 없음이라 상한 없음, 클라이언트 캐시 `stale` 5분)으로 정정 (11장 '렌더링 전략'), 8-4는 그 항목을 가리킨다
  - 로그아웃 상태의 `/admin`은 가드가 `redirect`보다 먼저라 `/admin/login?next=%2Fadmin`으로 간다고 정정 ('관리자 글 목록' 레이아웃·화면 확인 1번, '관리자 인증' 화면 확인 6번) (11장)

- **v2.24**
  - 프론트 `관리자 글 작성·수정`(11장): `PostForm`이 카테고리(`GET /categories`, 새 `lib/api/admin-categories.ts`)와 글을 불러와 폼을 채움, 수정 경로 `id`는 `parsePostIdParam`으로 숫자만 통과, 입력 항목(태그는 M4), `postSchema`(서버 규칙·메시지와 같음, slug는 `lib/slug.ts`의 `SLUG_PATTERN`·`MAX_SLUG_LENGTH` 공유), 저장 결과별 화면(`400` `errors`·`409`·`404`를 필드·폼 오류로), 발행된 글의 slug 변경 confirm, `beforeunload` 이탈 경고(앱 안 클라이언트 이동은 경고하지 않음), 화면 확인 목록
  - 미리보기(`MarkdownPreview`)는 브라우저에서 react-markdown 동기 `Markdown` + `remarkGfm`로 렌더링하고 코드 하이라이팅은 하지 않음, raw HTML 금지 유지 (11장, 10-4)
  - 8-4 `PUT`의 slug 변경 경고 위치를 11장 '관리자 글 작성·수정'으로 연결
  - 설계 검증 반영(11장): 불러오기는 `Promise.allSettled` 후 `401` > 글 `404` > 그 외 순으로 판정, 목록에 없는 `categoryId`는 초기값 `""`, 미리보기 중 본문 오류는 "작성"으로 전환하고 포커스, 화면 확인에 `postSchema` 길이·제어 문자·NUL 경계 추가, 화면 확인 2번에 본문 앞뒤 공백 유지·요약·썸네일 URL의 앞뒤 공백 제거 후 길이와 공백만 있는 값(`null` 저장)·썸네일 URL 제어 문자 확인 추가, 콘솔 입력 절차에 `bubbles: true` 명시, 제어 문자는 가운데에 넣고 썸네일 URL은 `\s`에 들지 않는 `\u0001`로 확인, `null` 저장은 수정 화면의 `GET` 응답으로 확인, 앞뒤 공백을 붙인 200자 제목·200자 slug 통과 확인 추가

- **v2.25**
  - 프론트 `관리자 카테고리`(11장): `/admin/categories` 한 화면에 생성·수정 공용 `CategoryForm`과 목록 표(이름·slug·발행 글 수), 저장·삭제 뒤 `getCategories()`로 목록을 다시 불러옴, `lib/api/admin-categories.ts`에 생성·수정·삭제 함수 추가
  - `categorySchema`를 `schemas/category.ts`로 두고 서버 `CategoryRequest`와 같은 규칙·메시지(slug 상한 100자), 저장·삭제 결과별 화면(`409` slug 아래, 수정 중 `404`는 고정 문구, 삭제 `404`는 성공과 같음)
  - 삭제 확인은 글 유무와 상관없이 항상 같은 문구(`postCount`는 PUBLISHED만 셈), 카테고리 slug 변경 확인은 M4로 미룸
  - 8-4 카테고리 공개 반영 지연 항목을 11장 '렌더링 전략'·'관리자 카테고리'로 연결
  - 설계 검증 반영: '프론트엔드 테스트'의 단위 테스트 제외 목록에 `categorySchema`와 '관리자 카테고리' 화면 확인 추가, 화면 확인에 저장·삭제 뒤 다시 불러오기 실패(7번)와 저장 `401` 로그인 이동(5번), 삭제 `401` 로그인 이동(6번) 추가

- **v2.26**
  - Docker 이미지(12-7): 멀티 스테이지, 공식 이미지 메이저 태그 고정(`eclipse-temurin:21-jdk`·`21-jre`, `node:24-alpine`), 베이스 이미지의 일반 사용자(`ubuntu`·`node`)로 실행, 비밀값은 이미지에 넣지 않음
  - backend: wrapper로 `bootJar`(테스트 제외), layered jar 추출 후 레이어별 `COPY`, 기본 프로필은 이미지의 `SPRING_PROFILES_ACTIVE=prod`, JVM 옵션은 compose `JAVA_TOOL_OPTIONS`
  - frontend: standalone·static·public만 복사, `HOSTNAME=0.0.0.0`, 빈 `public`을 위한 `.gitkeep`, `.nvmrc`와 태그를 함께 바꿈
  - 확인 방법(로컬 빌드·기동·실행 사용자) 추가, 4장·목차에 반영
  - 설계 검증 반영: backend 의존성 캐시를 `./gradlew dependencies` 선행(jar를 받지 않음)에서 BuildKit 캐시 마운트로 바꾸고 효과 범위(로컬 재빌드만, CI 제외)를 적음

- **v2.27**
  - 운영 compose(12-2): 프로젝트 이름 `blog-prod`(로컬 compose와 볼륨이 섞이지 않게), `image`(`ghcr.io/mojunsul/blog-*:${IMAGE_TAG:-latest}`)와 `build`를 함께 두어 로컬 빌드와 GHCR 이미지를 같은 파일로 씀, 호스트 포트는 nginx `80`만, postgres·backend healthcheck와 기동 순서, 로그 제한을 `x-logging` 앵커로 공통 적용, `.env.example`에 `IMAGE_TAG`
  - Nginx(12-4): `nginx:1-alpine`, 접근 로그에 `rid=$request_id`, gzip, `client_max_body_size 2m`, rate limit(로그인 `5r/m` burst 5, `/api/` `10r/s` burst 20, `limit_req_status 429`), frontend `proxy_buffering off`(스트리밍), 프록시·보안 헤더는 `server` 블록에(`X-Frame-Options: DENY`, `X-Powered-By` 숨김)
  - 429·502는 Nginx 기본 HTML이고 프론트는 기존 "그 외" 문구로 처리(변경 없음), 로컬 HTTP 로그인은 `Secure` 쿠키를 끄지 않고 Chromium 계열 브라우저로 확인
  - 확인 방법 추가, 10-4·8-4·12-3·12-6(`up -d --no-build`)·12-7에 값과 참조 반영
  - 설계 검증 반영: Nginx `resolver 127.0.0.11` + 변수 `proxy_pass`로 업스트림 이름을 요청 때 확인(기동 순서·컨테이너 재생성 후 502 방지, 3장 문구 일반화), 운영 compose의 `POSTGRES_PASSWORD`는 `:?` 필수·DB 이름·사용자 기본값은 postgres와 backend가 같게(`environment` 치환), 429 문구는 화면별 "그 외" 행 참조로, 확인 방법에 재생성 후 502·비밀번호 누락·작성 후 목록 순서 추가
  - 설계 검증 반영: 재생성 확인 명령에 `-f infra/docker-compose.prod.yml`과 `IMAGE_TAG=local`을 붙이고, `-p blog-prod`만 쓰는 범위를 조회 명령(`ps`·`logs`)으로 좁힘
- **v2.28**
  - 서버 준비(12-2): A1.Flex 4 OCPU·24GB Ubuntu 24.04, 예약 공인 IP, 보안 목록(22는 본인 IP)·iptables(Docker 설치 전), Docker 공식 apt 저장소, 저장소 clone, 첫 배포는 서버에서 빌드(`.env`의 `IMAGE_TAG=local`), 관리자 비밀번호 변경 명령
  - HTTPS(12-3): Cloudflare A 레코드 DNS only, 저장소에 도메인을 두지 않음(`server_name _`, `--cert-name blog`), `certbot/certbot:v5.8.0`(`profiles`, 상주 안 함), 인증서·웹루트는 `infra/certbot/` bind mount
  - 최초 발급은 임시 Nginx + webroot(`--dry-run` 먼저), 갱신은 호스트 cron(`renew` 후 `nginx -s reload`), HSTS `max-age=31536000`, 80 → 443 `301`
  - 로컬 운영 compose는 자체 서명 인증서로 실행(12-4 확인 방법), 4장에 `infra/certbot/` 추가
  - 도메인은 Cloudflare Registrar에서 구매(12-3)
  - 설계 검증 반영: 최초 발급·첫 배포·확인은 기능 브랜치 체크아웃으로 하고 머지 뒤 main으로 복귀(12-2), README에는 도메인·이메일 자리표시자만 두고 실제 값은 실행 때만 입력(12-3), `.env.example` `IMAGE_TAG` 주석에 서버 첫 배포 값 안내, 12-4 포트 확인에 443 추가, 인증서 만료 감시를 13장 M5에 적고 M5 전까지 주 1회 `certbot certificates`로 확인
  - 설계 검증 반영: main 복귀 뒤 `git diff <브랜치 끝 SHA> HEAD -- infra`에 차이가 있으면 `up -d --force-recreate`로 다시 만듦(마운트한 Nginx 설정 반영, 12-2), 갱신 시점을 고정 30일이 아니라 수명의 약 1/3(certbot 4.0+, ARI)로 고치고 주간 점검 기준을 수명 비율(90일 30일·64일 21일 미만)로 변경, 주간 점검을 README 인증서 갱신 절차에 적음(12-3)
- **v2.29**
  - deploy 워크플로(12-6): `ubuntu-24.04-arm` 러너 네이티브 빌드, GHCR에 SHA·`latest` 태그 push(서버는 SHA만 사용), 패키지 Public으로 pull 인증 없음, 경로 필터·`workflow_dispatch`·`concurrency`(취소 안 함)
  - 서버 스크립트 `infra/deploy.sh`: 배포 커밋 체크아웃, Secrets로 만든 `.env` + `IMAGE_TAG=<SHA>`, Nginx 설정 변경 시 nginx 재생성, backend healthy + Nginx 경유 `/`·`/api/v1/posts` 헬스체크, 실패(pull 포함) 시 이전 HEAD·`.env`로 롤백
  - `.env` 원본은 GitHub Secrets 하나(배포마다 덮어씀), SSH 22를 `0.0.0.0/0`·키 인증만으로 변경, 관리자 비밀번호 변경을 Secret + `workflow_dispatch`로 변경(12-2), 수동 롤백·확인 방법 추가, 4장에 `deploy.sh`
  - 설계 검증 반영: 롤백 확인을 빈 커밋 대신 경로 필터 안 파일(`deploy.yml` 주석)을 바꾼 커밋 push로, 로그 기준은 스텝 머리 `env:` 목록의 `***`만 허용, 경로 필터 미실행을 머지 전 기능 브랜치에서 확인(필터 밖 파일만 바꾼 커밋 단독 push), `git cat-file -e`로 스크립트 존재 먼저 확인, 대기 실행은 하나만 남음, Re-run 30일 제한(12-6)
  - 설계 검증 반영: 로그 기준에서 허용하는 `***`를 스텝 머리 `env:`·`with:` 입력 목록(`docker/login-action`의 `password` 포함)으로 넓히고, 그 밖의 `***`는 출처 명령을 찾아 원문을 복원해 고정 문구와의 우연한 일치인지 값 출력인지 판정(12-6)
  - 구현 검증 질문 반영: 로그 기준에 `GITHUB_TOKEN`을 받는 액션이 자기 스텝에서 스스로 마스킹한 토큰 자리(`actions/checkout`의 `AUTHORIZATION: basic ***`) 허용 추가, 성공 시 이미지 정리를 `docker image prune -af`에서 backend·frontend 이전 태그와 태그 없는 이미지로 좁힘(갱신 cron의 certbot 이미지 보존, 12-3), 정리 실패는 롤백하지 않음(12-6)
  - 설계 검증 반영: 이미지 정리에서 지울 태그가 없으면(같은 SHA 재배포) 정상으로 보고 `grep -v`를 `|| true`로 감쌈, nginx·postgres·certbot 이미지가 자동 정리되지 않는 근거를 정리 필터(`blog-*`)로 고치고 버전을 올린 뒤의 이전 이미지 삭제를 수동 운영(README)으로 옮김(12-6)
  - 설계 검증 반영: 버전을 올린 뒤 certbot은 `profiles`라 배포의 `up -d`가 새 이미지를 받지 않으므로, 수동 운영에서 `pull certbot`으로 새 버전을 먼저 받은 뒤 이전 태그를 지우는 순서로 고치고 `rm` 거부 보호는 nginx·postgres로 한정, 조회 명령의 저장소 이름을 `nginx`·`postgres`·`certbot/certbot`으로 명시(12-6)
- **v2.30**
  - DB 백업(12-5): 호스트 cron이 `infra/backup/backup.sh` 실행, postgres 컨테이너 `pg_dump -Fc` → 임시 파일 → compose `backup` 서비스(`oci-cli`, profile)로 버킷 `blog-backup` 업로드, 실패 시 `~/backup.log`에 기록하고 재시도 없음
  - Object Storage 인증을 인스턴스 주체(동적 그룹·정책, 생성·조회·읽기만)로 정해 `.env`·Secrets에 백업 값 없음, 보관 14일은 수명 주기 규칙
  - 복구 절차(운영 DB·새 DB 테스트)와 확인 방법, M5 전 주간 점검·M5 Push 모니터, 12-6 수동 운영에 backup 이미지 갱신 추가
  - 3장 구성도에 호스트 cron·backup.sh·`run --rm` backup 흐름 반영, oci-cli 날짜 태그 고정 이유(메이저 태그 없음), 새 서버 복구 때 동적 그룹 OCID 교체·백업 crontab 재등록 절차 추가(12-2 '서버 준비' 순서에서 참조, 'OCI 설정'의 최초 1회와 새 서버마다 하는 단계 구분)
  - 구현 중 발견 반영: 서버 `ubuntu`가 uid 1001이라 이미지 사용자 `oracle`(uid 1000)이 600 임시 파일을 읽지 못해, 업로드 `run`에 `--user "$(id -u):$(id -g)"`를 추가(644·표준 입력 업로드는 택하지 않은 이유 함께, 12-5)
  - 구현 중 발견 반영: 서버 권한으로 `os object delete`를 하면 `NotAuthorizedOrNotFound`가 아니라 `BucketNotFound`(404)로 실패해, '확인 방법' 권한 항목을 실제 값과 권한 거부라는 해석으로 고치고 새 서버 복구 0단계는 특정 코드 하나에 기대지 않게 고침(12-5)
  - 설계 검증 반영: 새 서버 복구 0단계의 대기 조건을 권한 없이도 성공하는 `os ns get`에서 `OBJECT_INSPECT`가 필요한 `os object list`로 바꿔 '받기'의 목록 조회와 합침, README 0단계·인증 확인 문구도 맞춤(12-5)
- **v2.31**
  - 태그 엔티티(5장): `Tag`·`PostTag`(`@EmbeddedId PostTagId` + `@MapsId`, 단방향) 패키지와 매핑, 정규화를 `Tag.normalize`(`strip` + `toLowerCase(Locale.ROOT)`) 한 곳에 두고 생성자도 거침, `PostTag` 저장 시 `merge` SELECT를 받아들임
  - 글 응답 `tags`를 `PostTagRepository.findAllWithTagByPostIdIn` 한 번(fetch join)으로 채워 N+1 방지, `tags`는 이름 오름차순(8-1)
- **v2.32**
  - 관리자 글 작성·수정 `tags`(8-4): `PostRequest` 생성자에서 `Tag.normalize`·중복 제거 후 검증(최대 10개, 항목 필수·50자·문자/숫자/하이픈 패턴, 6장), `errors` `field`는 `tags`·`tags[i]`(정규화 후 위치), 본문 형식(배열만, 항목 숫자·불리언은 문자열 변환)
  - 저장은 글 저장 뒤 `findAllByNameIn`으로 있는 태그를 읽고 없는 것만 생성, 수정은 `deleteAllByPostId` 벌크 삭제 후 다시 연결(전체 교체), 연결이 없어진 태그는 남김, 동시 생성·삭제 경합은 `500`으로 받아들임
  - 관리자 단건·수정 응답 `tags`를 `findAllWithTagByPostIdIn`으로 채움, 태그 정규화 호출 위치를 서비스에서 `PostRequest` 생성자로 옮김(5장)
  - `tags` 검증 메시지 4종 확정(8-4), 태그만 바꾼 `PUT`은 `updatedAt` 유지(8-4), 태그 입력 전 폼 저장 시 태그 연결이 지워지는 과도기 동작 명시·태그 Zod는 태그 입력과 함께 추가(6장, 8-4, 11장 `postSchema` 머리말·디렉터리 주석도 tags 제외로 맞춤)
- **v2.33**
  - 공개 글 목록 필터(8-1): `category`(slug 정확히 같음)·`tag`(`Tag.normalize`)·`q`(제목·본문, 대소문자 무시, `%`·`_` 일반 문자) AND 조합, `PostSearchRequest` 생성자에서 `strip`·빈 값 `null`, `q` 100자 초과 `400`, 없는 카테고리·태그는 `200` 빈 목록, 같은 키 여러 개는 쉼표로 이어진 값
  - 조회는 `PostQueryRepository.searchPublished`(QueryDSL)로 옮기고 파생 쿼리 `findAllByStatusOrderByPublishedAtDescIdDesc` 삭제, 태그 필터는 `exists` 서브쿼리, 전문 검색 인덱스는 쓰지 않음 (8-1)
  - 공개 목록·상세 응답 `tags`를 `findAllWithTagByPostIdIn`으로 채움 (8-1)
  - QueryDSL 사용 규칙: `QuerydslConfig`, 별도 `@Repository` 클래스, `null` 조건 `BooleanExpression`, count 쿼리 분리(`PageableExecutionUtils`), Repository 테스트 `@Import` (5장)
  - 관리자 글 목록은 M4에도 파생 쿼리 유지 (8-4)
  - 공개 글 목록 `PostCard`의 태그 미표시 이유를 "항상 `[]`"에서 "`TagBadge`는 #122에서 더함"으로 수정 (11장 '글 목록 페이지')
  - 공개 글 상세의 태그 미표시 이유를 목록 참조에서 "표시 여부·방식은 #122 설계에서 정함"으로 분리 (11장 '글 상세 페이지')
- **v2.34**
  - 검색 페이지(11장 '검색 페이지'): 헤더의 `next/form` GET 폼(`q`, `maxLength` 100), `/search?q=&page=` URL, `parseSearchQuery`(`trim`, 빈 값은 안내 문구, 같은 키 여러 개·100자 초과는 `notFound()`)·`searchHref`, 결과 없음·범위 밖 `page` 처리, `noindex`
  - 검색 데이터 함수 `searchPosts`는 캐시하지 않음 (검색어 키가 끝없이 늘어 공용 메모리 LRU를 밀어냄) — '렌더링 전략'에 예외 명시
  - '프론트엔드 테스트'의 Vitest 대상에 `search.ts` 추가
- **v2.35**
  - 공개 태그 목록(8-1): PUBLISHED 글이 없는 태그 제외, `postCount` 내림차순·같으면 `name` 오름차순, 배열 응답, `TagRepository.findAllWithPublishedPostCount` JPQL 생성자 표현식, `TagController`·`TagService` (5장 패키지 구조)
  - `GET /api/v1/tags` 인증 없이 허용 (10-5)
  - 8-4 '태그 처리'의 글 없는 태그 공개 여부를 8-1 결정으로 갱신
- **v2.36**
  - 관리자 글 폼 태그 입력(11장 '관리자 글 작성·수정'): 쉼표로 구분한 한 줄 `input`(칩 입력·자동완성 없음), 수정 폼 초기값 `tags.join(", ")`, 항상 `tags` 전송(빈 입력은 `[]`), 과도기 동작(태그 미전송) 설명 삭제
  - `lib/tags.ts`의 `parseTags`(빈 조각은 버림)·`validateTags`(개수 초과 → 앞 항목부터 항목마다 길이 → 패턴 순 첫 메시지)와 `postSchema` `tags`, 서버 `400`의 `tags[i]`는 `tags` 칸에 표시
  - 화면 확인 11번: 수정 화면 태그는 8-1 이름 오름차순(입력 순서 보존 안 됨)
  - '프론트엔드 테스트'의 Vitest 대상에 `tags.ts` 추가, 6장·8-4의 "태그 입력이 생기면" 문구를 현재형으로
- **v2.37**
  - 카테고리·태그 페이지(11장 '카테고리·태그 페이지'): `/categories/{slug}`·`/tags/{name}`, 목록 API(`getPublicCategories`·`getPublicTags`, `lib/api/taxonomy.ts`)로 존재 확인 후 없는 값·PUBLISHED 글 없는 태그는 `notFound()`, 상태별 화면 표, `getPosts`에 `category`·`tag` 필터 인자(캐시함)
  - Next 16.4 `params`가 퍼센트 인코딩을 풀지 않아 태그 경로는 `parseTagNameParam`(`decodeURIComponent`, 실패는 `null`)으로 해석, 정규화하지 않고 정확히 같은 이름만 받음. 주소는 `categoryHref`·`tagHref`(`lib/taxonomy.ts`)
  - `TagBadge`, `PostCard`·글 상세에 카테고리 링크와 태그 표시, 글 목록(`/`) 위 태그 목록 `nav`(`/tags` 페이지·헤더 메뉴·카테고리 메뉴는 두지 않음)
  - '프론트엔드 테스트'의 Vitest 대상에 `taxonomy.ts` 추가
- **v2.38**
  - 관리자 카테고리 slug 변경 확인 창(11장 '관리자 카테고리' '저장'): 수정 모드에서 slug를 바꾸면 Zod 검증 뒤 `window.confirm`, 취소하면 요청 없음. M4 카테고리 페이지로 공개 주소가 생겨 "M4에서 다시 검토" 문구를 결정으로 바꿈
- **v2.39**
  - Giscus 댓글(11장 '글 상세 페이지'): 이 저장소 Discussions의 `Comments`(Announcement) 카테고리, `specific` 매핑 `post-{id}` + `strict`(slug 변경에도 유지), 설정값은 컴포넌트 상수(공개 식별자), `<article>` 안 본문 뒤 `section`, `useEffect`로 스크립트 삽입(`@giscus/react` 미사용)·정리 때 컨테이너 비우기(StrictMode 이중 실행), 로드 실패 시 빈 영역, `giscus.json` 미사용
  - 12-4: CSP 설계 때 Giscus `script-src`·`frame-src` 포함
- **v2.40**
  - Metadata(11장 'Metadata'): 사이트 주소는 실행 시점 환경변수 `SITE_URL`(`lib/site.ts`의 `siteUrl()`, 기본값 없음, `server-only`). 루트 layout에서 읽으면 빌드 때 실행되므로 `metadataBase`는 글 상세 `generateMetadata`에만 둔다. `Host` 헤더로 주소를 만들지 않음
  - 루트 `title` 템플릿 `%s | Blog`, 공통 `description`·`openGraph`(`siteName`·`locale`·`type`, `og:title` 없음), 페이지별 `title`(상세·카테고리·태그·검색), 확인에 걸린 경로는 `{}`, 목록·카테고리·태그에는 canonical 없음
  - 글 상세: `description`은 요약(없으면 사이트 설명), canonical·`og:url` `/posts/{slug}`, `og:type` `article`·`publishedTime`. `og:image`·`twitter:*`는 두지 않음
  - 운영 compose frontend에 `SITE_URL: ${SITE_URL:?...}`(12-2), GitHub Secrets에 `SITE_URL` 추가(12-6, 없으면 배포 3단계 `pull`에서 실패해 롤백), 이미지 실행 환경변수(12-7)
- **v2.41**
  - sitemap·robots(11장 'sitemap·robots'): `/`, 모든 PUBLISHED 글(`lastModified` = `updatedAt`), 글 있는 카테고리, 공개 태그 목록. 목록·분류는 `lastModified` 없음. robots는 `/admin`·`/api/` 차단(`/search`는 `noindex`라 막지 않음). 둘 다 `connection()` 뒤 실행, API 오류는 `500`
  - 전체 글은 공개 목록 API를 `size=50`으로 `hasNext`까지 읽는 `getAllPublishedPosts()`(별도 백엔드 API 없음), 항목은 `buildSitemap`(`lib/sitemap.ts`, Vitest)
  - 공개 글 목록 응답에 `updatedAt` 추가(8-1)
  - 사이트 주소는 'Metadata'의 `siteUrl()`(v2.40)을 쓴다. 운영 확인은 머지 후 `robots.txt`의 `Sitemap:`과 `/sitemap.xml` `200`(11장 'sitemap·robots' 화면 확인 5)
- **v2.42**
  - RSS 피드·푸터(11장 'RSS 피드·푸터'): RSS 2.0 `/rss.xml`(Route Handler, `connection()` 뒤 실행), 데이터는 sitemap과 같은 `getAllPublishedPosts()`의 앞 20개, 항목은 제목·링크·`guid` `post-{id}`·요약·카테고리·`pubDate`(본문·태그 없음), `buildRss`(`lib/rss.ts`, Vitest)
  - XML 이스케이프는 `escapeXml`(CDATA 미사용), XML 1.0에서 못 쓰는 문자 제거를 `escapeXml` 안에서 모든 문자열 값에 적용(요약은 NUL만 막고, 제목·카테고리 이름의 `\P{Cc}`도 U+FFFE·U+FFFF는 통과시키므로)
  - `(public)/layout.tsx`에 RSS `alternate`(상대 주소)와 `RSS` 링크 푸터. 글 상세 `alternates`에 `types`를 함께 넣음('Metadata', 얕은 병합). 'Metadata'의 `metadataBase` 설명을 이 상대 주소에 맞게 고침
  - 'sitemap·robots'·'RSS 피드·푸터' 화면 확인의 60초 대기를 '렌더링 전략'의 stale-while-revalidate에 맞춰 "한 번 요청해 갱신을 시작한 뒤 다시 요청"으로 고침
- **v2.43**
  - not-found 화면(11장 '글 상세 페이지'): 루트 `app/not-found.tsx` 하나가 `notFound()`와 맞지 않는 URL(`/foo`, `/admin/foo`)을 모두 맡고 `app/(public)/not-found.tsx`는 없앰. 헤더·검색·`main`은 `components/layout/PublicShell.tsx`로 옮겨 `(public)/layout.tsx`와 함께 씀. 맞지 않는 URL은 `404`+`noindex`, `title`은 기본값 `Blog`. 푸터도 `PublicShell`에 넣어 맞지 않는 URL에도 보임, RSS `alternate`는 `(public)/layout.tsx` `metadata`에 남아 맞지 않는 URL에는 없음('RSS 피드·푸터' 푸터 문장·화면 확인 4 함께 고침)
- **v2.44**
  - 방문자 분석(12-8): Umami를 같은 서버에 셀프 호스팅(`umami` `ghcr.io/umami-software/umami:3` + 전용 `umami-db` `postgres:18`, 백업 안 함). 수집은 블로그 도메인의 `/stats/script.js`·`/stats/api/send`만 Nginx로 열고(`api` zone 적용), 대시보드는 `127.0.0.1:3001` 루프백 포트에 SSH 터널로만 접속(서브도메인·인증서 추가 없음). `CLIENT_IP_HEADER: x-real-ip`, `DISABLE_TELEMETRY`, 설치·매월 업데이트·실패 처리·확인 방법
  - 환경변수 `UMAMI_DB_PASSWORD`·`UMAMI_APP_SECRET`(필수)·`UMAMI_WEBSITE_ID`(비우면 스크립트 없음)를 `.env`·GitHub Secrets에 추가(12-2, 12-6 표). 12-2 포트 예외, 12-4 location·`api` zone 대상, 3장 다이어그램 반영
  - 배포 스크립트(12-6 3·6단계): `up -d`를 블로그 서비스(`nginx frontend backend postgres`)와 Umami(`umami umami-db`, 실패 무시)로 나눠 Umami 실패로 배포가 롤백되지 않게 함. 12-8 '실패 처리'에 배포 중 Umami 실패, 12-4 `api` zone 설명에 수집 요청 반영
  - 프론트(11장 '방문자 분석 스크립트'): `(public)/layout.tsx`에 `Suspense` 안의 `UmamiScript`(`connection()` 뒤 `UMAMI_WEBSITE_ID`를 읽어 `next/script` `afterInteractive`). 관리자 페이지와 주소로 바로 연 not-found 화면에는 없음
- **v2.45**
  - 실패 알림(12-9): M5 Uptime Kuma 대신 Healthchecks.io 무료 플랜으로 인증서 갱신·DB 백업 cron의 성공 신호를 받고, 예약 시각 + 유예 1시간 안에 신호가 없으면 메일 알림. 같은 서버 셀프 호스팅은 서버 다운을 못 잡고 감시용 서버를 늘리게 되어, UptimeRobot은 무료 플랜에 heartbeat가 없어 택하지 않음
  - 사이트 업타임(HTTP) 감시는 두지 않음(방문이 적고, 배포 실패는 deploy 롤백·GitHub 메일, PAYG라 유휴 회수 없음). Umami도 감시하지 않음(12-8)
  - 12-3 갱신 crontab 끝에 443 응답 인증서 `openssl x509 -checkend 1209600`(14일)과 ping, 12-5 백업 crontab에 ping을 붙이고 "M5 전까지" 주간 점검을 알림 메일 대응으로 바꿈. ping URL은 crontab에만 둠
  - 1장 부가 기능, 13장 M5 표기 변경
  - 12-2 '서버 준비' 순서 끝에 OCI 설정(12-5)을 두고 백업 crontab은 Healthchecks.io 설정 뒤로 정함, 계정이 Pay As You Go임을 12-2에 적음. 12-6 실패 알림 메일의 받는 사람(push한 관리자) 명시
- **v2.46**
  - 조회수(8-2): `POST /api/v1/posts/{slug}/views`는 쿠키 `post_viewed`(글마다 `Path=/api/v1/posts/{slug}/views`, 24시간, 10-1)가 있으면 세지 않고 `204`, 없으면 PUBLISHED 글만 직접 UPDATE로 1 올리고 쿠키를 줘 `204`, 없거나 DRAFT면 `404` `POST_NOT_FOUND`. Redis·서버 메모리·id 목록 쿠키를 택하지 않은 이유와 받아들이는 오차(동시 첫 요청, slug 변경, 봇). `view_count` 컬럼은 V1에 있어 마이그레이션 없음(6장)
  - 공개 상세 응답에 `viewCount`(8-1), 목록·관리자 API에는 없음. 상세 화면은 발행일 뒤 `조회 N`(`PostMeta` 선택 prop), 값은 `getPost` 캐시라 늦을 수 있음(11장)
  - 프론트(11장 '글 상세 페이지'): `PostViewTracker`(클라이언트)가 `useEffect`에서 `fetch`로 한 번 호출, `apiFetch`를 쓰지 않고 실패는 모두 무시, StrictMode 가드 없음
  - CSRF 제외를 `POST /api/v1/posts/*/views`로 한정하고 인증 없이 허용(10-2, 10-5). 방문자 브라우저에 `XSRF-TOKEN`이 생기는 것을 받아들임. `SecurityConfigTest`가 다른 경로·다른 메서드(`PUT`)·두 마디 경로의 `403`으로 한정을 확인(8-2)
  - Nginx `views` zone(`10r/m`, `burst=10 nodelay`)과 정규식 location, 확인 방법(12-4)
- **v2.47**
  - deploy 필수 Secret 검사(12-6): '서버 배포' 스텝 첫머리에서 `UMAMI_WEBSITE_ID`를 뺀 Secret이 비었으면 이름만 `::error::`로 출력하고 서버 접속 전에 실패. 빈 값이 compose `:?` 보간을 파일 전체에서 막아 Umami 값 누락에도 블로그가 롤백되던 문제(#163). Umami 값을 `:-`로 바꾸는 방식은 택하지 않음. 12-6 Secrets 표, 확인 방법(`workflow_dispatch --ref`), 12-8 '실패 처리' 반영, 11장 운영 연결 확인의 실패 원인 문구 수정. 확인 방법은 필수 Secret 하나만 빠진 준비와 두 실행의 로그 기준을 명시, README '배포 결과 확인'에 롤백 없는 실패 추가
- **v2.48**
  - 이미지 업로드(8-4 `POST /api/v1/admin/images`, M6): multipart 파트 `file`을 서버가 받아 앞부분 바이트로 JPEG·PNG·GIF·WebP를 판정(파트 `Content-Type`·파일 이름 무시, SVG 제외)하고 5MB 이하만 `{UUID}.{확장자}`로 Object Storage에 올려 `201` `{url}`. 검사 순서와 결과(`415`·`413` `IMAGE_TOO_LARGE`·`400` `INVALID_INPUT`/`INVALID_IMAGE`·`503` `IMAGE_STORAGE_UNAVAILABLE`·`500`). Pre-Authenticated Request는 서버가 내용을 보지 못해 택하지 않음
  - `ImageStorage` 구현을 프로필로 나눔: prod는 OCI Java SDK + 인스턴스 주체(클라이언트는 첫 업로드 때 생성), prod 밖은 항상 `503`. 객체는 지우지 않음
  - `thumbnailUrl`은 업로드 이미지 주소 형식(`ImageUrls.UPLOADED_IMAGE_URL_PATTERN`)만 받음. 이전 외부 주소는 지우지 않고 공개 화면에서 썸네일 없음으로 봄 (8-4)
  - ErrorCode `INVALID_IMAGE`·`IMAGE_TOO_LARGE`·`IMAGE_STORAGE_UNAVAILABLE` (9장), 5장 `domain/image` 패키지, 1장 OCI Java SDK
  - 프론트(11장): 관리자 폼의 "이미지 올리기"(썸네일)·"이미지 넣기"(본문, `![이미지 설명](url)` 삽입)와 결과 표, `client.ts`의 `FormData` 전송, 썸네일을 `PostCard`·글 상세 상단에 `next/image`로 표시하고 `og:image`에 넣음, `images.remotePatterns`, `lib/image.ts` 단위 테스트
  - 12-10 이미지 저장소: 공개 버킷 `blog-images`(목록 비공개), 12-5 동적 그룹에 생성 권한만 더함, 환경변수·Secret 추가 없음, 확인 방법. Nginx는 업로드 location만 `client_max_body_size 6m` (12-4). 같은 도메인 `/images` 프록시는 Nginx·`next/image` 설정이 늘어 택하지 않음
  - 설계 검증 반영: 7장 형식에 이미지 업로드만 `multipart/form-data` 예외, 5장 관리자 행위 로그에 이미지 업로드, 11장 상세 썸네일은 `preload` 대신 `loading="eager"` + `fetchPriority="high"`·썸네일 제어 문자 확인 제거·`lib/` 트리에 `image.ts`·`api/admin-images.ts`, 12-4 '확인 방법'에 업로드 location 본문 크기 확인
- **v2.49**
  - Redis 8 도입(M6, #158): Refresh 토큰 저장소를 DB에서 Redis로 옮김. 키 `refresh_token:{해시}`(Hash, `adminId`·`used`, TTL 14일)와 관리자별 Set, `markUsed`는 Lua 스크립트로 원자적 판정(`MARKED`·`REUSED`·`NOT_FOUND`), 만료는 TTL이 맡아 `RefreshTokenCleaner`·`SchedulingConfig` 제거, `refresh_token` 테이블은 `V3__drop_refresh_token.sql`로 삭제 (10-6, 6장, 5장)
  - 재발급은 `@Transactional`(`noRollbackFor`) 없이 동작, 지운 뒤 다시 만든 관리자의 토큰은 `adminId`가 달라 거절, 재사용 감지 `WARN`은 username 대신 `adminId` (10-6, 5장 로깅·관리자 계정 생성, 8-3)
  - Redis 연결 실패·지연(`timeout: 2s`)은 인증 API만 `500` `INTERNAL_ERROR`, Actuator Redis 헬스 포함 (10-6, 8-3)
  - 백엔드 캐시는 두지 않음: 공개 조회는 프론트 캐시가 맡는다 (1장)
  - 인프라: 운영 compose `redis` 서비스(비밀번호 `REDIS_PASSWORD`, AOF + `redis-data` 볼륨, 백업 제외), backend `REDIS_HOST`·`REDIS_PASSWORD`, Secret 추가와 필수 Secret 여덟 개, 로컬 compose에 비밀번호 없는 Redis (12-1, 12-2, 12-6, 12-7, 3장, 4장)
  - 테스트: Testcontainers `redis:8`을 `TestContainers`에 추가, `RedisRepositoryTestSupport`(`@DataRedisTest`, CLAUDE.md·13장 테스트 원칙에도 추가) (10-6, 5장)
  - 13장 M6 행에서 Redis 캐시 제거, 12-2 redis AOF 확인 수단(`CONFIG GET appendonly`, `/data/appendonlydir`) 추가
- **v2.50**
  - 공개 페이지 즉시 반영(on-demand revalidate, M6, #159): 글·카테고리 생성·수정·삭제가 커밋되면 백엔드가 `@TransactionalEventListener`(AFTER_COMMIT)로 프론트 `POST /internal/revalidate`를 동기 호출(`X-Revalidate-Secret`, 연결 1초·읽기 2초), 실패는 `WARN`만 남기고 60초 갱신으로 대신함 (5장 '공개 페이지 캐시 갱신', 8-4)
  - 트리거를 Server Action이 아니라 백엔드에 둠: `access_token`이 `Path=/api`라 프론트 서버가 관리자를 인증할 수 없다 (11장 '렌더링 전략')
  - 프론트: 데이터 함수 다섯 개에 캐시 태그 `public-data` 하나, Route Handler가 시크릿 검사(`isValidRevalidateSecret`, SHA-256 + `timingSafeEqual`) 뒤 `revalidateTag(…, { expire: 0 })`. `cacheLife({ revalidate: 60 })`는 대비책으로 유지. 관리자 글 목록·카테고리 안내 문구 변경 (11장)
  - 인프라: `REVALIDATE_SECRET`(backend·frontend 공용, compose 필수, Secret 추가와 필수 Secret 아홉 개), backend `REVALIDATE_URL`, Nginx `location ^~ /internal/`은 `404` (12-2, 12-4, 12-6, 12-7, 3장)
  - `frontend/.env.example`에 `REVALIDATE_SECRET=`(빈 값, 비우면 `401`) 추가, 12-4 확인 방법의 `infra/.env` 채울 값에 `REVALIDATE_SECRET`·`REDIS_PASSWORD` 명시, 12-7의 `REVALIDATE_SECRET`이 운영 compose에서는 필수임을 명시 (11장 '렌더링 전략', 12-4, 12-7)

- **v2.51**
  - 무중단 배포(M6, #160): backend·frontend를 blue·green 두 벌(`x-backend`·`x-frontend` 앵커)로 정의하고, 배포는 쉬는 색에 새 버전을 띄워 nginx 컨테이너 안 `wget`으로 확인한 뒤 전환 파일 `infra/nginx/active/upstream.conf`를 바꾸고 `nginx -t` + `nginx -s reload`로 전환, Nginx 경유 확인 뒤 이전 색 제거 (12-6 '블루·그린 배포'·서버 스크립트 1~9단계)
  - 실패 처리: 전환 전 실패는 Nginx를 건드리지 않아 요청이 끊기지 않고 새 색만 지움, 전환 후 실패는 전환 파일·Nginx를 이전 색으로 되돌림. #160 이전 컨테이너는 `--remove-orphans`로 정리, 전환 배포와 #160 이전 커밋으로 되돌릴 때의 처리 (12-6)
  - Nginx: 기본값 blue `set` 뒤 `include /etc/nginx/active/*.conf`, `active/` 디렉터리 마운트, nginx의 backend `depends_on` 제거, `nginx.conf`가 바뀐 배포만 nginx 재생성 (12-4, 12-2)
  - frontend의 `API_INTERNAL_URL`과 backend의 `REVALIDATE_URL`은 같은 색끼리 연결 (12-2, 3장, 11장)
  - 마이그레이션 호환 규칙: 한 번에 해도 되는 변경과 두 배포로 나누는 변경(expand–contract), Redis·쿠키·JWT 형식도 이전 버전과 호환 (12-6)
  - 메모리는 배포 중에만 한 벌씩 더 떠 제한·JVM 옵션을 더하지 않음, 확인 방법(전환 배포·무중단 루프·메모리·전환 전 롤백) (12-6)
  - 두 색 서비스 이름 반영: 운영 DB 복구 1·4단계는 `backend-blue`·`backend-green` 둘 다(12-5), Umami 확인 3은 `frontend-blue`(12-8), Secrets 변경 반영은 backend·frontend가 늘 새 색으로 만들어짐, 배포 후 정리의 실패 무시 규칙은 7·8단계 모두 (12-6), 3장 구성도 줄 정리
- **v2.52**
  - 테스트 보강(#161): 백엔드 커버리지를 Gradle `jacoco` 플러그인으로 측정해 HTML 리포트만 만들고 기준치로 빌드를 실패시키지 않음, 측정해도 테스트하지 않는 코드를 위치(`클래스.메서드`·조건식)와 이유로 열거 (5장)
  - 메서드 파라미터 제약 실패(`HandlerMethodValidationException`)도 `400` `INVALID_INPUT`, `errors[].field`는 Java 파라미터 이름이라 요청 이름을 따로 주지 않음, 형식 오류(`?n=abc`)는 `errors` `[]` (9장)
  - 프론트엔드는 커버리지 도구를 두지 않음 (11장 '프론트엔드 테스트')
- **v2.53**
  - Refresh 토큰 관리자별 Set 정리(#170): `markUsed`가 `MARKED`면 Lua 스크립트 안에서 Set의 해시를 `SREM`(Set 키는 저장된 `adminId`로 스크립트 안에서 만들고 접두사·해시는 `ARGV`), `deleteByTokenHash`는 `HGET`한 `adminId`의 Set에서도 해시를 빼고 키가 없으면 아무것도 하지 않음. 사용 처리된 토큰 키는 재사용 감지용으로 TTL까지 남고 재사용 때 `deleteAllByAdminId`는 Set의 쓸 수 있는 토큰만 지움. 메모리 설명·Repository·통합 테스트 목록 갱신 (10-6)
- **v2.54**
  - 검색 요청 수 제한(#171): `search` zone(`30r/m`, `burst=10 nodelay`, 키는 값이 있는 `q`(인코딩된 이름 `%71` 포함, Tomcat·Next가 이름도 디코딩)가 하나라도 있을 때만 IP인 `map $args`)을 `location = /search`(새로 추가, frontend로 `proxy_buffering off`)와 `location /api/`(브라우저가 검색 API를 바로 불러 우회하지 못하게, `api` zone과 함께)에 건다. 거절은 Nginx 기본 `429` HTML, 확인 방법 추가 (12-4, 11장 '검색 페이지')
