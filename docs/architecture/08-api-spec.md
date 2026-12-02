## 8. API 명세

### 8-1. 공개 API (인증 불필요)

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/v1/posts` | 글 목록 (필터·검색) |
| GET | `/api/v1/posts/{slug}` | 글 상세 |
| GET | `/api/v1/categories` | 카테고리 목록 + 글 개수 |
| GET | `/api/v1/tags` | 태그 목록 + 글 개수 |

#### GET `/api/v1/posts`
쿼리 파라미터 (모두 선택): `page`, `size`, `category`(slug), `tag`(이름), `q`(제목·본문 키워드)

```
GET /api/v1/posts?page=0&size=10&tag=spring
```
`200 OK`
```json
{
  "content": [
    {
      "id": 12,
      "title": "Spring Security + JWT 정리",
      "slug": "spring-security-jwt",
      "summary": "HttpOnly 쿠키로 JWT 인증 구현하기",
      "thumbnailUrl": null,
      "category": { "name": "Backend", "slug": "backend" },
      "tags": ["spring", "jwt"],
      "publishedAt": "2026-10-11T01:00:00Z",
      "updatedAt": "2026-10-11T03:30:00Z"
    }
  ],
  "page": 0,
  "size": 10,
  "totalElements": 23,
  "totalPages": 3,
  "hasNext": true
}
```
- 목록에는 본문(`content` Markdown)을 포함하지 않는다.
- `updatedAt`은 상세와 같은 값이다. sitemap의 글 `lastModified`(11장 'sitemap·robots')가 쓴다. 글 화면은 표시하지 않는다. 목록 Controller 테스트의 응답 형식 검사에 이 필드를 더하고, `api.d.ts`를 다시 생성한다.
- 정렬: `publishedAt` 내림차순, 같으면 `id` 내림차순 (발행 시각이 같은 글이 페이지 사이에서 중복·누락되지 않도록).
- 카테고리가 없는 글은 `"category": null`.
- 응답의 `tags`는 5장 '글 응답의 `tags`' 방식(페이지 글들의 `id`로 쿼리 한 번)으로 채우고, 태그가 없는 글은 `[]`다.
- **필터** (`category`, `tag`, `q`): 준 것만 적용하고, 여러 개를 주면 모두 만족하는 글(AND)만 나온다. 공개 조건(PUBLISHED, 6장)·정렬·페이지네이션은 필터와 무관하게 같다.
  - 요청은 `PostSearchRequest(page, size, category, tag, q)` record(`@Valid @ModelAttribute`, 5장)로 받는다. 세 값은 **record 생성자에서** 앞뒤 공백을 지우고(`strip()`), 비거나 공백만 남으면 `null`(필터 없음)로 바꾼다. `tag`는 `strip()` 대신 `Tag.normalize`(5장)를 거친다. 검증(`q` 길이)이 정리된 값을 보게 하려는 것이다 (글 작성 `title`의 `strip()`과 같은 이유, 8-4).
  - **`category`**: 카테고리 `slug`와 정확히 같은 글만. 대소문자를 바꾸지 않는다 (`Backend`는 `backend`와 다르다, 상세 경로 `slug`와 같은 방침). 카테고리 없는 글은 나오지 않는다.
  - **`tag`**: 정규화한 이름의 태그가 연결된 글만. `?tag=%20Spring%20`은 `spring`이다.
  - **`q`**: 제목 또는 본문(`content` Markdown 원문)에 키워드가 들어 있는 글만. 대소문자를 구분하지 않고(`lower(...) like`), 키워드를 나누지 않고 한 덩어리로 찾는다 (`spring jwt`는 그 문자열 그대로). `%`·`_`도 일반 문자로 찾는다 (`q=%`는 `%`가 든 글만). 요약(`summary`)·태그 이름은 찾지 않는다. 본문 Markdown 문법(`#`, 코드 블록)도 검색 대상에 들어가는 것은 받아들인다.
  - 입력별 결과
    | 입력 | 결과 |
    |---|---|
    | 없음, 빈 값(`?q=`), 공백만 있는 값(`?q=%20`) | 그 필터 없음 |
    | 없는 카테고리 slug, 없는 태그, 태그 규칙(6장)에 맞지 않는 값 | `200`, `content: []` |
    | `q`가 정리 후 100자 이하 | 검색 |
    | `q`가 정리 후 100자 초과 | `400` `INVALID_INPUT` (`errors`의 `field`는 `q`, `reason`은 "검색어는 100자 이하여야 합니다") |
    - 없는 카테고리·태그를 `404`로 하지 않는 이유: 이 API는 "조건에 맞는 글 목록"이라 맞는 글이 없는 것과 같다. 존재 여부를 가리려면 필터마다 조회와 분기가 더 생긴다. 카테고리·태그 페이지가 없는 이름을 어떻게 보여 줄지는 그 화면 이슈가 정한다 (11장).
    - `category`·`tag`에 길이 검사를 두지 않는 이유: 같음 비교라 긴 값은 맞는 글이 없을 뿐이고, 요청 길이는 Tomcat 헤더 한도(8KB)가 막는다. `q`만 100자로 막는 이유: 사용자가 검색창에 직접 입력하는 값이고, 한 덩어리 검색이라 긴 키워드는 쓸모가 없다. 길이는 Java 문자(UTF-16) 수로 센다 (태그와 같다).
  - **같은 키가 여러 개**면 Spring 바인딩 기본 동작대로 값이 쉼표로 이어진 한 문자열이 된다 (문자열 대상은 `ArrayToStringConverter`. `page`·`status`처럼 첫 값만 쓰는 것과 다르다). 그 뒤 위 정리·검증을 그대로 거친다: `?q=a&q=b`는 `q=a,b` 검색, `?tag=a&tag=b`는 `a,b`라 태그 패턴에 맞는 이름이 없어 `content: []`, `?q=&q=b`는 `,b`. 직접 파싱하지 않는 이유는 7장 페이지네이션과 같다 (프론트는 키를 하나만 보낸다).
  - 위 정리(빈 값·공백·`tag` 정규화), `q` 길이 경계(100·101자, 앞뒤 공백 포함 102자), 같은 키 동작은 Controller 테스트로 고정한다 (인코딩된 쿼리 문자열을 `URI`로 그대로 보낸다, 7장). 같은 키 동작이 위와 다르면 구현을 멈추고 이슈에 남긴다.
- **조회 방식**: `PostQueryRepository.searchPublished(PostSearchRequest)`(QueryDSL, 5장)가 조건을 동적으로 붙인다. 조건이 셋이라 파생 쿼리로는 조합마다 메서드가 필요하다. 이 메서드로 바꾸면서 `PostRepository.findAllByStatusOrderByPublishedAtDescIdDesc`는 지운다.
  - `category`: `post.category`를 left join한 별칭의 `slug` 같음 비교. 목록 쿼리는 이 join에 fetch join을 걸어 카테고리를 함께 읽는다 (지금의 `@EntityGraph`와 같은 목적).
  - `tag`: `exists (select 1 from PostTag pt where pt.post = post and pt.tag.name = :tag)`. join하지 않는 이유: 글 행이 늘지 않아 `distinct`가 필요 없고 count가 정확하다.
  - `q`: `title.containsIgnoreCase(q) or content.containsIgnoreCase(q)`. QueryDSL이 상수의 `%`·`_`를 이스케이프해 `like ... escape '!'`로 보낸다. `%`·`_`를 일반 문자로 찾는 것은 Repository 테스트로 고정하고(`%`·`_`가 든 글과 안 든 글), 결과가 다르면 구현을 멈추고 이슈에 남긴다.
  - 전문 검색(PostgreSQL `tsvector`, `pg_trgm` 인덱스)은 쓰지 않는다. 글이 수백 건인 개인 블로그라 `like` 전체 스캔으로 충분하고, 인덱스·마이그레이션·한국어 형태소 처리 비용이 크다. 운영에서 느리면 측정 후 다시 검토한다.
  - 정렬(위 '정렬')은 이 쿼리에 고정하고, 필터별·조합·정렬·DRAFT 제외·count(태그 여러 개 글이 중복되지 않음)를 Repository 테스트로 검증한다 (5장).
- `tags` 순서는 태그 이름 오름차순이다 (상세·관리자 상세도 같다). 연결 순서를 저장하는 컬럼이 없어 입력 순서는 보존하지 않는다.

#### GET `/api/v1/posts/{slug}`
`200 OK`
```json
{
  "id": 12,
  "title": "Spring Security + JWT 정리",
  "slug": "spring-security-jwt",
  "summary": "HttpOnly 쿠키로 JWT 인증 구현하기",
  "content": "# 들어가며\n본문 Markdown...",
  "thumbnailUrl": null,
  "category": { "name": "Backend", "slug": "backend" },
  "tags": ["spring", "jwt"],
  "publishedAt": "2026-10-11T01:00:00Z",
  "updatedAt": "2026-10-11T03:30:00Z",
  "viewCount": 128
}
```
- 없거나 DRAFT인 글: `404` (`POST_NOT_FOUND`)
- `viewCount`는 `view_count` 값이다(M6, 8-2). 상세 Controller 테스트의 응답 형식 검사에 이 필드를 더하고, `api.d.ts`를 다시 생성한다.
- `tags`는 목록과 같은 쿼리에 `List.of(id)`를 넘겨 채운다 (5장).
- 조회수는 이 API에서 증가시키지 않는다 (프론트 캐시 때문에 실제 방문 수와 맞지 않고, GET이 상태를 바꾸면 안 되기 때문).
- 경로의 `slug`는 형식을 검사하지 않고 그대로 조회한다. 규칙에 맞지 않거나 대소문자가 다른 값(`Spring-Jwt`)도 `404`다 (식별자라서 "그런 글이 없다"가 맞는 응답이다).
  - 단, 서버가 경로 형식을 거절하는 값은 조회 전에 `400`이다 (10-5): Spring Security 방화벽이 거절하는 값(`;` 등)은 ProblemDetail `INVALID_INPUT`, Tomcat이 먼저 거절하는 인코딩된 `/`(`%2F`)는 Tomcat 기본 응답.

#### GET `/api/v1/categories`
```json
[
  { "id": 1, "name": "Backend", "slug": "backend", "postCount": 8 },
  { "id": 2, "name": "Infra", "slug": "infra", "postCount": 3 }
]
```
- 글이 없는 카테고리도 `postCount: 0`으로 포함한다. 관리자 카테고리 화면(M2)도 이 API로 목록을 조회한다 (관리자용 목록 API는 따로 두지 않는다).
- `postCount`는 PUBLISHED 글 기준.
- 정렬: `name` 오름차순, 같으면 `id` 오름차순. 페이지네이션 없이 배열로 응답한다.

#### GET `/api/v1/tags`
```json
[
  { "name": "spring", "postCount": 5 },
  { "name": "jwt", "postCount": 2 }
]
```
- `postCount`는 PUBLISHED 글 기준. **PUBLISHED 글이 하나도 없는 태그는 넣지 않는다** (카테고리와 다르다). 이유: 연결이 없어진 태그를 지우지 않아(8-4 '태그 처리') 글 없는 태그가 쌓이고, DRAFT에만 달린 태그 이름은 작성 중인 글의 주제를 공개하게 된다. 카테고리는 관리자가 직접 만들고 관리자 화면도 이 API를 써서(위) 0개를 보여야 하지만, 태그는 관리자 화면에서 목록을 쓰지 않는다.
- 정렬: `postCount` 내림차순, 같으면 `name` 오름차순. 많이 쓴 태그를 앞에 보이려는 것이다. 페이지네이션 없이 배열로 응답한다 (개인 블로그라 태그가 수십 개, 카테고리와 같다).
- 조회는 `TagRepository.findAllWithPublishedPostCount()` JPQL 한 번이다: `PostTag`에서 `tag`·`post`를 inner join하고 `post.status = PUBLISHED`로 거른 뒤 `group by t.id, t.name`, `count(pt)`를 `TagResponse(name, postCount)` record로 생성자 표현식(`select new`, 카테고리 목록과 같다) 조회한다. inner join이라 글 없는 태그는 자연히 빠진다. 같은 태그를 한 글에 두 번 연결할 수 없어(`post_tag` PK) `count(pt)`가 글 수다.
- 계층은 카테고리 공개 목록과 같다: `TagController`(`tag/controller`) → `TagService.getTags()`(`tag/service`, `@Transactional(readOnly = true)`) → Repository. 분기가 없어 Service 테스트는 두지 않는다 (CLAUDE.md 테스트). 인증 없이 허용한다 (10-5 경로 표).
- 테스트: Repository 테스트로 DRAFT 글은 세지 않음, PUBLISHED 글이 없는 태그(DRAFT에만 달림·연결 없음) 제외, 정렬(개수 내림차순·같으면 이름 오름차순)을 고정한다. Controller 테스트(`@WebMvcTest`)로 `200`과 배열 응답 형식, `SecurityConfigTest`에 비로그인 `GET /api/v1/tags` `200`을 더한다.

### 8-2. 조회수 API (M6)
| Method | URL | 설명 |
|---|---|---|
| POST | `/api/v1/posts/{slug}/views` | 조회수 1 증가, `204` |

- 브라우저가 글 상세 페이지를 그린 뒤 한 번 부른다 (11장 '글 상세 페이지'). 요청 본문은 없다.
- 처리 순서: Nginx rate limit(`views` zone, 12-4) → Spring Security 방화벽(10-5, `;` 등은 `400` `INVALID_INPUT`) → 아래 표. CSRF 검사는 받지 않는다(10-2).
  | 요청 | 결과 |
  |---|---|
  | `post_viewed` 쿠키가 실려 옴 (값은 보지 않는다. 빈 값·여러 개도 같다) | `204`. 글을 조회·증가하지 않고 `Set-Cookie`도 없다 |
  | 쿠키 없음, `slug`가 PUBLISHED 글 | `204`. `view_count` 1 증가, `Set-Cookie: post_viewed` |
  | 쿠키 없음, 없거나 DRAFT인 글 | `404` `POST_NOT_FOUND`. 쿠키를 주지 않는다 |
  - 경로의 `slug`는 상세(8-1)와 같이 형식을 검사하지 않고 그대로 찾는다 (맞지 않으면 `404`).
  - 쿠키가 있으면 글을 찾지 않으므로, 쿠키를 받은 뒤 삭제되거나 DRAFT가 된 글도 `204`다. 결과가 조회수를 바꾸지 않는 것은 같아 받아들인다.
- **중복 방지**: 같은 브라우저가 같은 글을 24시간 안에 다시 열면 세지 않는다. 쿠키 `post_viewed`(값 `1`, `Path=/api/v1/posts/{slug}/views`, `Max-Age=86400`, 10-1)로 판단한다.
  - 글마다 Path가 달라 쿠키가 글마다 따로 생기고, 그 글의 이 API 요청에만 실린다. 국내 예제에 흔한 "글 id 목록을 쿠키 하나에 이어 붙이는" 방식을 쓰지 않는 이유: 쿠키 하나의 `Max-Age`를 다시 쓰므로 글마다 24시간을 따로 셀 수 없고, 목록 파싱과 크기(4KB) 처리가 필요하다.
  - 쿠키를 택한 이유: 서버 상태가 생기지 않고(10-5 STATELESS) 의존성이 늘지 않는다. Redis(M6)는 Refresh 토큰에만 쓰고(10-6), 서버(메모리·Redis)에 IP·글을 두면 재시작 때 사라지고 IP를 보관하며 NAT 뒤 방문자를 한 명으로 센다. 쿠키를 지우거나 API를 직접 부르면 다시 셀 수 있지만, 조회수는 정확해야 하는 값이 아니고 Nginx rate limit이 IP당 증가 속도를 묶는다(12-4).
  - 받아들이는 오차: 쿠키를 받기 전에 같은 브라우저의 요청 두 개가 동시에 오면 둘 다 센다(개발 모드 StrictMode, 11장). slug를 바꾸면 Path가 달라져 같은 방문자를 다시 센다. 봇은 거르지 않는다(JS를 실행하는 크롤러만 부르고, User-Agent 판별은 우회가 쉽다).
- 계층
  - `PostController`: `@PostMapping("/{slug}/views")`, `@CookieValue(name = "post_viewed", required = false)`로 쿠키를 받는다. 있으면 Service를 부르지 않고 `204`. 없으면 `PostService.increaseViewCount(slug)`를 부른 뒤 `CookieUtil`의 쿠키를 `Set-Cookie`로 붙여 `204`. 쿠키는 HTTP 요청·응답의 일이라 인증 쿠키(`AuthController`)처럼 컨트롤러가 다룬다.
  - `PostService.increaseViewCount(String slug)`(`@Transactional`): Repository가 바꾼 행 수가 `0`이면 `BusinessException(ErrorCode.POST_NOT_FOUND)`.
  - `PostRepository.increaseViewCount(String slug, PostStatus status)`: `@Modifying` + `@Query("update Post p set p.viewCount = p.viewCount + 1 where p.slug = :slug and p.status = :status")`, `int`(바뀐 행 수) 반환. Service가 `PUBLISHED`를 넘긴다.
- 증가는 직접 UPDATE 쿼리로 한다. 엔티티 변경 감지를 쓰면 `@LastModifiedDate`가 `updatedAt`을 조회 시각으로 바꾸고, 동시 요청에서 증가분이 유실된다.
- 조회수 노출은 공개 상세 응답의 `viewCount`뿐이다 (8-1). 목록·관리자 API에는 넣지 않는다.
- 테스트
  - Repository: PUBLISHED 글은 `1`을 돌려주고 `view_count`가 1 늘며 `updated_at`이 그대로다(영속성 컨텍스트를 비운 뒤 다시 읽는다). DRAFT 글과 없는 slug는 `0`이고 값이 그대로다.
  - Service: 바뀐 행이 `0`이면 `POST_NOT_FOUND` 예외, `1`이면 예외 없음.
  - Controller(`@WebMvcTest`): 쿠키 없음 → `204`, Service 1회 호출, `Set-Cookie`에 `post_viewed`와 `Path=/api/v1/posts/{slug}/views`. 쿠키 있음 → `204`, Service 호출 없음, `Set-Cookie` 없음. Service가 `POST_NOT_FOUND`를 던짐 → `404` ProblemDetail, `Set-Cookie` 없음.
  - `CookieUtilTest`: `post_viewed` 쿠키의 이름·값·Path·`Max-Age=86400`·HttpOnly·SameSite=Lax·Secure(설정값).
  - `SecurityConfigTest`: 인증·CSRF 토큰 없이 `POST /api/v1/posts/nope/views` → `404` `POST_NOT_FOUND`(CSRF·인가를 지난다). 같은 조건의 `POST /api/v1/posts/nope`(다른 경로), `PUT /api/v1/posts/nope/views`(다른 메서드), `POST /api/v1/posts/a/b/views`(두 마디) → 모두 `403` `INVALID_CSRF_TOKEN`(제외 범위가 POST와 한 마디 경로뿐, 10-5).

### 8-3. 인증 API

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/v1/auth/csrf` | CSRF 토큰 쿠키 발급 |
| POST | `/api/v1/auth/login` | 로그인 |
| POST | `/api/v1/auth/refresh` | Access 재발급 + Refresh Rotation |
| POST | `/api/v1/auth/logout` | 로그아웃 |
| GET | `/api/v1/auth/me` | 로그인 상태 확인 |

#### GET `/api/v1/auth/csrf`
- 인증 불필요. 본문 없이 `204`.
- 요청에 `XSRF-TOKEN` 쿠키가 없으면 토큰을 새로 만들어 쿠키로 내려보낸다 (속성은 10-1·10-5).
  ```
  Set-Cookie: XSRF-TOKEN=...; Path=/; SameSite=Lax        (HTTPS 요청이면 Secure 추가)
  ```
- 이미 쿠키가 있으면 그 토큰을 그대로 쓰므로 `Set-Cookie`가 없다 (Spring Security 기본 동작).
- `csrf.spa()`는 모든 요청에서 토큰을 미리 불러오므로 다른 API 응답에도 같은 쿠키가 붙는다 (10-5). 그래도 이 API를 두는 이유는 프론트가 쿠키가 없을 때 부르는 명시적 진입점이 필요해서다. 첫 상태 변경 요청(로그인 POST) 전에 다른 API를 우연히 먼저 불렀는지에 기대지 않는다.

#### POST `/api/v1/auth/login`
요청 (헤더 `X-XSRF-TOKEN` 필요, 10장 참고)
```json
{ "username": "admin", "password": "********" }
```
`200 OK`
```
Set-Cookie: access_token=...; HttpOnly; Secure; SameSite=Lax; Path=/api; Max-Age=900
Set-Cookie: refresh_token=...; HttpOnly; Secure; SameSite=Lax; Path=/api/v1/auth; Max-Age=1209600
```
```json
{ "username": "admin" }
```
- 실패: `401` (`INVALID_CREDENTIALS`). 아이디·비밀번호 중 무엇이 틀렸는지 구분하지 않는다 (응답 본문이 같고, 응답 시간도 같게 한다. 10-6).
- local 프로필에서는 두 쿠키에 `Secure`가 없다 (10-1).
- 요청 검증 (`LoginRequest` record, `@Valid @RequestBody`). 검증 실패는 `400` `INVALID_INPUT`, `errors`에 필드별 사유.
  | 필드 | 규칙 | 어기면 |
  |---|---|---|
  | username | 필수(`null`·빈 값·공백만 있는 값 거절, `@NotBlank`), 50자 이하(`admin.username` 컬럼) | `400` |
  | password | 필수(`null`·빈 값 거절, `@NotEmpty`). 공백만 있는 값은 허용 | `400` |
  - password에 `@NotBlank`를 쓰지 않는 이유: 관리자 비밀번호는 공백을 포함한 모든 문자를 허용하므로(5장 '관리자 계정 생성') 공백만으로 된 비밀번호도 로그인할 수 있어야 한다. 길이 상한은 검증에 두지 않고 아래처럼 인증 실패로 처리한다.
  - password가 UTF-8 72바이트를 넘으면 `401` `INVALID_CREDENTIALS`. BCrypt는 비교할 때 72바이트 뒤를 잘라 버려 앞 72바이트가 같으면 맞다고 하므로(Spring Security 7.1.1 `BCrypt.checkpw`), 저장할 수 없는 길이(5장)의 입력은 서비스에서 실패로 본다.
  - username은 앞뒤 공백을 지우지 않고 대소문자까지 그대로 비교한다 (`admin `, `Admin`은 `admin`과 다른 값이라 `401`). 관리자 생성 때 앞뒤 공백을 금지하므로(5장) 정확히 같은 값만 맞다.
  - 본문이 없거나 JSON 파싱에 실패하면 `400` `INVALID_INPUT` (`errors` `[]`, 9장 기존 처리). 필드 값이 배열·객체여도 같다. 숫자·불리언은 Jackson 기본 변환으로 문자열이 된다 (`"username": 1`은 `"1"`).
  - `Content-Type`이 JSON이 아니면 Spring 기본 `415` (ProblemDetail, `errors` `[]`, `code` 없음. 9장 기존 처리). 프론트는 항상 JSON으로 보낸다.
  - 같은 키가 여러 개면 마지막 값을 쓴다 (Jackson 기본, `{"username":"a","username":"b"}`는 `b`). 알 수 없는 필드는 무시한다 (Jackson 3 기본).
  - 같은 키, 숫자 값 변환 동작은 Controller 테스트로 고정한다 (7장 페이지네이션처럼 프레임워크 업그레이드로 바뀌면 드러나게).
- 이미 로그인한 상태에서 다시 로그인해도 새 토큰을 발급하고 기존 Refresh 토큰은 그대로 둔다 (다른 기기의 로그인 유지). 만료된 토큰은 Redis TTL로 지워진다 (10-6).

#### POST `/api/v1/auth/refresh`
- 요청 본문 없음 (헤더 `X-XSRF-TOKEN` 필요). `refresh_token` 쿠키로 인증한다. 같은 이름의 쿠키가 여러 개면 첫 값만 쓴다 (10-6).
- 성공 `204`: 새 `access_token`·`refresh_token` 쿠키를 로그인과 같은 속성으로 발급하고 (10-1), 기존 Refresh 토큰은 쓴 것으로 표시해 더는 쓸 수 없게 한다 (키는 만료까지 남는다, 10-6).
- 실패 `401` `INVALID_REFRESH_TOKEN`. 쿠키가 없거나 비어 있음, 저장소에 없음(위조·만료·로그아웃), 이미 사용됨, 관리자를 다시 만들어 없는 관리자의 토큰을 구분하지 않는다. 실패 응답에서 쿠키를 지우지 않는다 (프론트가 로그인 화면으로 보내면 로그인 성공 때 덮어써진다).
- **재사용 감지**: 만료 전인데 이미 쓴 것으로 표시된 토큰이 들어오면 탈취로 간주한다. 해당 관리자의 Refresh 토큰을 모두 삭제하고(다른 기기 포함) `WARN` 보안 이벤트 로그를 남긴 뒤 같은 `401`로 응답한다 (10-6).
- **동시 요청**: 같은 Refresh 토큰으로 요청 둘이 동시에 오면 하나만 성공하고 나머지는 재사용으로 판정되어 그 관리자의 토큰이 모두 지워진다 (성공한 쪽이 받은 새 토큰도 포함). 프론트가 한 번만 호출하도록 막는 것이 전제다 (10-3). 같은 브라우저의 다른 탭에서 동시에 호출하는 드문 경우에는 다시 로그인하게 되는 것을 받아들인다.

#### POST `/api/v1/auth/logout`
- 요청 본문 없음 (헤더 `X-XSRF-TOKEN` 필요). 인증 없이 호출할 수 있다: Access 토큰이 만료된 상태에서도 로그아웃되어야 한다 (10-5).
- `204`와 함께 두 쿠키를 `Max-Age=0`으로 내려 지운다 (이름·`Path`·`Secure`는 발급 때와 같게, 10-1).
- `refresh_token` 쿠키의 값(여러 개면 재발급과 같이 첫 값, 10-6)에 해당하는 키 하나만 삭제한다 (다른 기기의 로그인은 유지). 쿠키가 없거나 비어 있거나 저장소에 없는 값이어도(이미 로그아웃, 만료) 오류 없이 같은 `204`로 응답한다. 로그아웃은 여러 번 불러도 결과가 같고, 어떤 상태에서도 브라우저의 쿠키가 지워져야 하기 때문이다.
- Redis 연결 실패·지연(10-6)이면 로그인·재발급·로그아웃 모두 `500` `INTERNAL_ERROR`다 (쿠키를 내리지 않는다). 프론트는 각 화면의 5xx 처리대로 보여 준다 (11장).

#### GET `/api/v1/auth/me`
- 로그인 상태: `200` + `{ "username": "admin" }`, 아니면 `401` (`UNAUTHORIZED`, `AuthenticationEntryPoint`).
- username은 `access_token`의 `sub`에서 꺼내고 DB를 조회하지 않는다. 그래서 관리자 행을 지운 뒤에도 남은 Access 토큰은 만료(최대 15분)까지 `200`이다 (비밀번호 변경 절차 직후 잠깐 생기는 차이라 받아들인다, 5장).
- 응답 DTO는 로그인과 같은 `AdminResponse(username)`.

### 8-4. 관리자 API (`/api/v1/admin/**`, ROLE_ADMIN)

| Method | URL | 설명 |
|---|---|---|
| GET | `/api/v1/admin/posts` | 전체 목록 (DRAFT 포함, `?status=` 필터) |
| GET | `/api/v1/admin/posts/{id}` | 수정용 단건 조회 |
| POST | `/api/v1/admin/posts` | 글 작성 |
| PUT | `/api/v1/admin/posts/{id}` | 글 수정 |
| DELETE | `/api/v1/admin/posts/{id}` | 글 삭제 |
| POST | `/api/v1/admin/categories` | 카테고리 생성 |
| PUT | `/api/v1/admin/categories/{id}` | 카테고리 수정 |
| DELETE | `/api/v1/admin/categories/{id}` | 카테고리 삭제 (글의 카테고리는 NULL) |
| POST | `/api/v1/admin/images` | 이미지 업로드 (M6, Object Storage) |

- 상태 변경 요청(POST/PUT/DELETE)은 모두 `X-XSRF-TOKEN` 헤더가 필요하다.
- 인증 없음: `401`, 권한 없음·CSRF 불일치: `403`

#### POST `/api/v1/admin/posts`
요청 (`PostRequest` record, `@Valid @RequestBody`. `PUT`도 같은 record를 쓴다)
```json
{
  "title": "Spring Security + JWT 정리",
  "slug": "spring-security-jwt",
  "summary": "HttpOnly 쿠키로 JWT 인증 구현하기",
  "content": "# 들어가며\n...",
  "thumbnailUrl": null,
  "categoryId": 1,
  "status": "PUBLISHED",
  "tags": ["Spring", "jwt"]
}
```
`201 Created`
```
Location: /api/v1/admin/posts/12
```
```json
{ "id": 12, "slug": "spring-security-jwt" }
```
- 응답 DTO는 `PostCreateResponse(id, slug)`.
- 검증 실패: `400` (`INVALID_INPUT`), 없는 카테고리: `404` (`CATEGORY_NOT_FOUND`), slug 중복: `409` (`DUPLICATE_SLUG`)

**검증 규칙** (검증 실패는 `400` `INVALID_INPUT`, `errors`에 필드별 사유)
| 필드 | 규칙 | 어기면 |
|---|---|---|
| title | 필수(`null`·빈 값·공백만 있는 값 거절, `@NotBlank`), 앞뒤 공백을 제거한 값 기준 1~200자, 제어 문자 금지(`@Pattern(regexp = "^\\P{Cc}+$")`) | `400` |
| slug | 필수(`@NotBlank`), 6장 slug 규칙(`@Pattern`), 최대 200자(`@Size(max = 200)`) | `400` |
| summary | 선택, 앞뒤 공백을 제거한 값 기준 최대 500자, 빈 값·공백만 있는 값은 `null`로 저장, NUL(`\u0000`) 금지 | `400` |
| content | 필수(`@NotBlank`), 최대 100,000자(`@Size(max = 100000)`), NUL 금지. 앞뒤 공백은 그대로 둔다 | `400` |
| thumbnailUrl | 선택, 앞뒤 공백을 제거한 값 기준 최대 500자, 빈 값·공백만 있는 값은 `null`로 저장, 값이 있으면 이미지 업로드(아래 `POST /api/v1/admin/images`)가 돌려준 주소 형식이어야 한다(`@Pattern(regexp = ImageUrls.UPLOADED_IMAGE_URL_PATTERN)`, 아래 '`thumbnailUrl` 형식') | `400` |
| categoryId | 선택. `null`이거나 없으면 카테고리 없는 글 | 없는 id: `404` |
| status | 필수, `DRAFT` 또는 `PUBLISHED` | `400` |
| tags | 선택(없음·`null`은 `[]`, 태그 없는 글). 정규화·중복 제거 후 최대 10개(`@Size(max = 10)`). 각 항목은 필수(`@NotBlank`: `null`·빈 값·공백만 있는 값 거절), 최대 50자(`@Size(max = 50)`), 6장 태그 패턴(`@Pattern`). 항목 제약은 `List<@NotBlank @Size @Pattern String>`처럼 타입 인자에 단다 | `400` |

- **앞뒤 공백 제거와 빈 값 처리는 `PostRequest` 생성자에서 한다.** `title`·`summary`·`thumbnailUrl`을 `String.strip()`하고, `summary`·`thumbnailUrl`은 제거한 뒤 빈 값이면 `null`로 바꾼다 (검증·저장·응답이 모두 같은 값을 쓰게 하고, 폼이 빈 입력을 `""`로 보내도 DB에 빈 문자열이 남지 않게 한다). `strip()`의 공백 기준과 NBSP 처리는 카테고리 `name`과 같다 (8-4 카테고리).
- **NUL을 막는 이유**: PostgreSQL이 NUL이 든 문자열을 거절해 `DataIntegrityViolationException`이 되고, 이 예외는 slug 중복 판정과 겹친다(아래). 텍스트 필드(`title`·`summary`·`content`·`thumbnailUrl`)는 검증에서 NUL을 막는다. `title`·`thumbnailUrl`은 줄바꿈·탭 같은 제어 문자도 막고, `summary`·`content`는 줄바꿈·탭을 허용한다 (여러 줄 입력이 가능하다). `slug`는 패턴이 이미 막는다.
- **`content` 최대 100,000자**: 개인 블로그 글 길이에 충분하고, 어떤 입력이든 요청 본문이 Nginx `client_max_body_size`(`2m`, 12-4) 안에 들게 하는 값이다. 한글은 UTF-8로 3바이트라 content만 최대 약 300KB이고, 줄바꿈·따옴표는 JSON에서 2바이트, 그 밖의 제어 문자는 6바이트(`\u00XX`)로 늘어도 최대 약 600KB다. 다른 필드를 더해도 1MB를 넘지 않는다. 그래서 앱이 먼저 `400`으로 거절하고 Nginx의 `413`은 직접 요청이 아니면 나오지 않는다. 길이는 Java 문자(UTF-16) 수로 센다 (컬럼 길이는 코드 포인트 수라 검증을 통과한 값이 컬럼을 넘지 않는다). 최대 길이의 `content`가 검증을 통과하는 것을 Controller 테스트로 확인한다.
- **`thumbnailUrl` 형식**: 업로드한 이미지의 공개 주소만 받는다. 패턴은 `^https://objectstorage\.[a-z0-9-]+\.oraclecloud\.com/n/[a-z0-9]+/b/blog-images/o/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.(jpg|png|webp|gif)$`(리전·네임스페이스 자리는 문자 종류만 본다)이고, `global/common/ImageUrls`의 상수 `UPLOADED_IMAGE_URL_PATTERN`으로 두어 업로드가 만드는 주소(아래 '공개 주소')와 같은 곳에서 관리한다.
  - 외부 URL을 받지 않는 이유: 썸네일은 `next/image`로 표시하고(11장 '글 목록 페이지'), `next/image`는 허용한 원격 주소(`images.remotePatterns`)만 최적화한다. 허용 밖 주소가 저장되면 그 글의 썸네일이 깨진다. 같은 패턴을 프론트의 표시 조건과 Zod에도 쓴다 (11장).
  - 어기면 `errors[].reason` "썸네일은 올린 이미지 주소여야 합니다" (11장 Zod와 같은 문구). 스킴이 `https`로 고정되어 `javascript:`·`data:` 같은 값은 그대로 거절된다. 객체가 실제로 있는지는 확인하지 않는다 (서버가 외부로 요청을 보내지 않는다).
  - 이 규칙 이전에 저장된 외부 URL은 마이그레이션으로 지우지 않는다. 그 글을 수정해 저장하면 `400`이 나므로 칸을 비우거나 이미지를 올려 바꾼다. 공개 화면은 패턴에 맞지 않는 값을 썸네일 없음으로 본다 (11장).
- **`categoryId`**: 값이 있으면 `CategoryRepository.findById`로 조회하고 없으면(`0`·음수 포함) `404` `CATEGORY_NOT_FOUND`다 (경로 `id`와 같은 방침: 값 범위는 검사하지 않고 없는 id로 본다).
- **태그 처리** (`tags`)
  - **정규화와 중복 제거는 `PostRequest` 생성자에서 한다.** `null` 목록은 `List.of()`로 바꾸고, `null`이 아닌 항목은 `Tag.normalize`(5장)를 거친 뒤 `distinct()`로 중복을 지운다 (처음 나온 순서 유지, `null` 항목은 하나만 남아 `@NotBlank`에 걸린다). 검증이 저장될 값을 보게 하려는 것이다 (`title`의 `strip()`과 같은 이유): 개수는 중복을 지운 뒤 세어 `["Spring", "spring"]`은 1개이고, 길이·패턴은 소문자로 바꾼 값으로 검사해 `toLowerCase`로 모양이 바뀌는 문자(`İ` → `i̇`)도 저장 전에 거절된다. 길이는 Java 문자(UTF-16) 수로 센다 (`content`와 같은 이유로 컬럼을 넘지 않는다).
  - `errors`의 `field`는 개수 위반이면 `tags`, 항목 위반이면 `tags[i]`다. `i`는 정규화·중복 제거 **후** 목록의 위치라 보낸 배열의 위치와 다를 수 있다 (프론트 Zod가 같은 규칙으로 먼저 걸러 직접 요청에서만 나온다, 11장 '관리자 글 작성·수정'). 한 항목이 여러 규칙을 어기면(`" "`은 필수와 패턴) 같은 `field`로 여러 개 나온다.
  - `errors[].reason` 메시지 (프론트 Zod도 같은 문구를 쓴다, 11장 '관리자 글 작성·수정')
    | 규칙 | 메시지 |
    |---|---|
    | 10개 초과 (`field` `tags`) | "태그는 10개 이하여야 합니다" |
    | 항목 필수 | "빈 태그는 쓸 수 없습니다" |
    | 항목 50자 초과 | "태그는 50자 이하여야 합니다" |
    | 항목 패턴 위반 | "태그는 문자·숫자·하이픈만 쓸 수 있습니다" |
  - **허용 문자를 문자·숫자·하이픈으로 제한하는 이유**: 태그 이름이 `/tags/{name}` 경로(11장)와 `?tag=` 쿼리에 그대로 들어간다. `/`(`%2F`, Tomcat 거절)·`;`(Security 방화벽 거절, 10-5)는 그 주소가 열리지 않고, 공백·`.`·`+`·`#`은 인코딩된 주소가 지저분해지거나 경로 처리를 따로 확인해야 한다. 그래서 slug처럼 하이픈으로 잇는다(`node-js`, `cpp`). 한글 태그는 `\p{L}`로 받는다.
  - **저장 (작성·수정 공통)**: 글을 저장해 slug 중복(`409`)을 먼저 가린 뒤 태그를 연결한다 (작성은 `saveAndFlush`로 `id`를 받은 뒤, 수정은 `flush` 뒤). `TagRepository.findAllByNameIn(names)`로 있는 태그를 읽고, 없는 이름만 `Tag`로 만들어 `TagRepository.saveAll`한 뒤, 전부 `PostTag`로 만들어 `PostTagRepository.saveAll`한다 (5장). `tags`가 비어 있으면 조회·저장을 하지 않는다.
  - **수정은 연결을 전체 교체한다**: 위 연결 전에 `PostTagRepository.deleteAllByPostId(postId)`(`@Modifying` JPQL `delete from PostTag pt where pt.post.id = :postId`, 반환 `void`)로 그 글의 연결을 모두 지운다. 바뀐 태그만 골라 고치지 않는 이유: 글당 최대 10행이라 지우고 다시 넣어도 비용이 작고, 비교 분기가 없다. 수정은 `PostTag`를 영속성 컨텍스트로 읽지 않으므로 벌크 삭제 뒤 같은 키를 다시 저장해도 충돌하지 않는다 (`clearAutomatically`를 쓰지 않는다. 쓰면 이미 읽은 `Post`가 분리된다).
  - **연결이 없어진 태그는 지우지 않는다.** 지우려면 수정·삭제마다 고아 태그를 찾는 쿼리가 더 필요하고, 같은 이름은 다음 글에서 다시 쓰인다. 개인 블로그라 남아도 수십 개다. 공개 태그 목록은 PUBLISHED 글이 없는 태그를 빼고 보인다 (8-1).
  - **동시 요청**: 두 요청이 같은 새 태그를 동시에 만들면 늦은 쪽이 `tag.name` 유니크 위반으로, 내용이 바뀌지 않은 수정 중에 다른 요청이 그 글을 지우면 `post_tag` FK 위반으로 `500`이다 (slug 변환은 제약 이름으로 가려 이 위반을 `409`로 바꾸지 않는다). 관리자 1명이고 폼이 요청 중 "저장"을 막아(11장) 겹칠 일이 거의 없어 받아들인다. 다시 저장하면 성공한다 (먼저 커밋된 태그를 읽는다).
- **본문 형식** (Jackson 3.1.5 기본 변환을 확인한 결과이고, 카테고리 요청과 같은 방침이라 직접 파싱하지 않는다. Controller 테스트로 고정해 프레임워크 업그레이드로 바뀌면 드러나게 한다)
  - 본문이 없거나 JSON 파싱에 실패하면 `400` `INVALID_INPUT` (`errors` `[]`), JSON이 아닌 `Content-Type`은 `415`, 같은 키가 여러 개면 마지막 값, 알 수 없는 필드는 무시한다 (카테고리 8-4와 같다). 필드가 `null`이거나 없으면 그 필드의 필수 규칙을 따른다 (`title`·`slug`·`content`·`status`는 `400`, `summary`·`thumbnailUrl`·`categoryId`는 값 없음, `tags`는 `[]`).
  - 문자열 필드(`title`, `slug`, `summary`, `content`, `thumbnailUrl`)의 숫자·불리언은 문자열로 변환된 뒤 위 규칙을 받고, 배열·객체는 `400` (`errors` `[]`) — 카테고리와 같다.
  - `status`: `"DRAFT"`·`"PUBLISHED"`만 받는다. `"draft"`(대소문자 다름), `""`, 없는 값(`"ARCHIVED"`), 불리언, 배열·객체는 `400` (`errors` `[]`, 열거형 변환 실패는 필드 오류가 아니라 파싱 실패다). 숫자 `0`·`1`은 Jackson 기본 동작으로 열거형 순서(`DRAFT`·`PUBLISHED`)로 받아들여진다: 프론트가 보내지 않는 형태라 막지 않고, 막으려면 Jackson 설정을 따로 바꿔야 하는 비용에 비해 얻는 것이 없다. `null`·없음은 필수 위반 `400`이다 (`errors`에 `status`).
  - `categoryId`: 정수는 그 값으로 조회한다. 숫자 문자열(`"1"`)은 `1`, 소수(`1.5`, `1.0`)는 소수점 아래를 버린 `1`, 빈 문자열(`""`)은 `null`(카테고리 없음)로 변환된다 (Jackson 기본 동작). 숫자로 읽히지 않는 문자열(`"abc"`), 불리언, 배열·객체, Long 범위를 넘는 수는 `400` (`errors` `[]`).
  - `tags`: 배열만 받는다. 배열이 아닌 값(`"spring"`, 객체)과 항목의 배열·객체는 `400` (`errors` `[]`). 항목의 숫자·불리언은 문자열로 변환된 뒤 위 규칙을 받는다 (`[1, true]` → `["1", "true"]`, 다른 문자열 필드와 같다). 같은 키가 여러 개면 마지막 배열이다.
  - 한 필드가 여러 규칙을 어기면(`"slug": ""`는 필수와 패턴) `errors`에 같은 `field`로 항목이 여러 개 나올 수 있고 순서는 정하지 않는다.

#### GET `/api/v1/admin/posts`
쿼리 파라미터 (모두 선택): `page`, `size`(7장), `status`(`DRAFT` 또는 `PUBLISHED`)

```
GET /api/v1/admin/posts?page=0&size=10&status=DRAFT
```
`200 OK` — 응답은 `PageResponse<AdminPostSummaryResponse>` (공개 목록과 같은 페이지 형식, 8-1)
```json
{
  "content": [
    {
      "id": 13,
      "title": "작성 중인 글",
      "slug": "draft-post",
      "status": "DRAFT",
      "category": { "name": "Backend", "slug": "backend" },
      "publishedAt": null,
      "createdAt": "2026-10-12T09:00:00Z",
      "updatedAt": "2026-10-12T09:30:00Z"
    }
  ],
  "page": 0,
  "size": 10,
  "totalElements": 1,
  "totalPages": 1,
  "hasNext": false
}
```
- 요청은 `AdminPostSearchRequest(page, size, status)` record(`@Valid @ModelAttribute`, 5장)로 받는다. `page`·`size` 검증은 공개 목록(`PostSearchRequest`)과 같고, `status`만 다르다. 공개 목록의 요청 record에 `status`를 넣지 않는다: 공개 API가 DRAFT 조회 파라미터를 받는 길을 만들지 않기 위해서다.
- 공개 목록과 다른 응답 필드: `status`, `createdAt`, `updatedAt`이 있고 `publishedAt`은 한 번도 발행하지 않은 DRAFT면 `null`이다 (발행했다가 DRAFT로 돌린 글은 최초 발행 시각이 남는다, 글 작성·수정). 관리자 목록 화면이 쓰지 않는 `summary`, `thumbnailUrl`, `tags`는 넣지 않는다. 카테고리가 없는 글은 `"category": null` (공개와 같다).
- **`status` 값**: 필터를 주지 않으면(파라미터 없음, `?status=`) DRAFT·PUBLISHED 모두 조회한다. 값은 Spring 바인딩 기본 동작을 따른다 (7장 페이지네이션과 같은 방침: 직접 파싱하지 않는다).
  | 입력 | 결과 |
  |---|---|
  | `DRAFT`, `PUBLISHED` | 그 상태만 |
  | 앞뒤 공백이 있는 값(`%20DRAFT`, `DRAFT%20`) | 공백을 지운 값 기준으로 그 상태만 |
  | 없음, `?status=`, 공백만 있는 값(`%20`) | 전체 |
  | `draft`(대소문자 다름), `ARCHIVED`(없는 값), `null` | `400` `INVALID_INPUT` (`errors`의 `field`는 `status`, `reason`은 "형식이 올바르지 않습니다") |
  - 같은 키가 여러 개면 첫 값만 바꾸고 검사한다 (`page`와 같다): `?status=DRAFT&status=abc`는 `DRAFT`, `?status=abc&status=DRAFT`는 `400`, `?status=&status=DRAFT`는 전체. 첫 값이 공백만 있고 뒤에 값이 있는 `?status=%20&status=DRAFT`는 `400`이다 (빈 값과 달리 공백만 있는 값은 같은 키가 둘 이상이면 값 없음으로 처리되지 않는다).
  - 위 표와 같은 키 동작은 Spring Boot 4.1.1에서 `@WebMvcTest`로 확인한 결과다 (인코딩된 쿼리 문자열을 `URI`로 그대로 보내 디코딩까지 포함). Controller 테스트로 고정해 프레임워크 업그레이드로 바뀌면 드러나게 한다 (7장).
- **정렬: `id` 내림차순** (최근에 만든 글이 먼저). `publishedAt`은 DRAFT가 `null`이라 쓰지 않는다. `id`는 유일해 같은 값이 없으므로 페이지 사이에서 중복·누락이 없고, 관리자 목록은 발행 순서가 아니라 작성한 순서로 찾기 때문이다. `createdAt`을 쓰지 않는 이유: `id`가 작성 순서와 같고, 보조 정렬 키가 필요 없다. `(status, published_at)` 인덱스는 이 쿼리가 쓰지 않는다. 글이 수백 건인 개인 블로그라 순차 스캔으로 충분해 인덱스를 더하지 않는다.
- 범위 밖 페이지(`page`가 `totalPages` 이상)는 오류가 아니라 `200`에 `content: []`다.
- **조회 방식**: QueryDSL 없이 Spring Data 파생 쿼리 두 개(`findAllByOrderByIdDesc`, `findAllByStatusOrderByIdDesc`)로 하고, `status`가 없으면 앞의 것을 부른다 (서비스가 분기). 필터가 `status` 하나라 동적 쿼리가 필요 없다. M4에서도 관리자 목록에 필터를 더하지 않으므로 그대로 두고, `PostQueryRepository`(QueryDSL, 5장)는 공개 목록 검색(8-1)만 맡는다. 카테고리는 `@EntityGraph(attributePaths = "category")`로 함께 읽어 글마다 쿼리가 나가지 않게 한다 (공개 목록과 같다).
- 정렬은 Repository 메서드 이름에 고정하고 Repository 테스트로 검증한다 (5장). 조회 로그는 남기지 않는다 (5장).

#### GET `/api/v1/admin/posts/{id}`
수정 폼을 채우는 용도다. 응답은 `AdminPostDetailResponse`로, 공개 상세(`PostDetailResponse`, 8-1)의 필드에 `status`, `categoryId`, `createdAt`을 더한다. PUBLISHED·DRAFT 모두 조회한다.

`200 OK`
```json
{
  "id": 12,
  "title": "Spring Security + JWT 정리",
  "slug": "spring-security-jwt",
  "summary": "HttpOnly 쿠키로 JWT 인증 구현하기",
  "content": "# 들어가며\n본문 Markdown...",
  "thumbnailUrl": null,
  "status": "PUBLISHED",
  "categoryId": 1,
  "category": { "name": "Backend", "slug": "backend" },
  "tags": ["jwt", "spring"],
  "publishedAt": "2026-10-11T01:00:00Z",
  "createdAt": "2026-10-10T12:00:00Z",
  "updatedAt": "2026-10-11T03:30:00Z"
}
```
- `categoryId`는 폼의 카테고리 선택값이다 (작성 요청이 `categoryId`로 받는다). 카테고리가 없는 글은 `categoryId`와 `category`가 모두 `null`이다. `category`는 공개 상세와 같은 이름·slug 형태로, 폼이 선택된 항목을 표시하는 데 쓴다.
- `publishedAt`은 한 번도 발행하지 않은 DRAFT면 `null`이다 (발행했다가 DRAFT로 돌린 글은 최초 발행 시각이 남는다, `PUT`). `tags`는 태그 이름 배열이고 순서는 8-1 `tags` 순서, 태그가 없으면 `[]`다. 조회수(`viewCount`)는 넣지 않는다 (공개 상세에만 둔다, 8-2).
- 조회는 `PostRepository.findWithCategoryById(Long id)`(`@EntityGraph(attributePaths = "category")`)로 한다. 상태 조건이 없어 DRAFT·PUBLISHED 모두 조회되고(공개 상세의 `findBySlugAndStatus`와 다르다), 카테고리를 함께 읽어 `category`·`categoryId` 때문에 쿼리가 더 나가지 않는다. Repository 테스트로 검증한다. `tags`는 그 뒤 `PostTagRepository.findAllWithTagByPostIdIn(List.of(id))`로 채운다 (5장 글 응답 `tags`). `AdminPostDetailResponse.from`은 `Post`와 태그 이름 목록을 받는다.
- 없는 `id`: `404` `POST_NOT_FOUND`.
- 경로의 `id`가 Long으로 읽히지 않으면(`abc`, 범위 초과) `400` `INVALID_INPUT` (`errors` `[]`). Long으로 읽히면 그 값으로 조회하고, 없으면(`0`, 음수 포함) `404`다 (카테고리와 같다, 아래 '공통').
- `PUT`의 응답(`200` + 수정된 상세 응답)도 같은 `AdminPostDetailResponse`다.

**공통 (글 목록·단건 조회)**
- 검사 순서: 인증(`401`·`403`) → 쿼리·경로 형식과 검증(`400`) → 존재(`404`). 조회 API라 CSRF 헤더는 필요 없다 (GET).

#### PUT `/api/v1/admin/posts/{id}`
- 본문은 작성과 같은 `PostRequest` (전체 교체, 7장). `200` + 수정된 `AdminPostDetailResponse` (단건 조회 응답과 같은 DTO).
- 보낸 값으로 `title`, `slug`, `summary`, `content`, `thumbnailUrl`, `category`, `status`, `tags`를 모두 바꾼다. `summary`·`thumbnailUrl`·`categoryId`를 생략하거나 `null`로 보내면 그 값이 지워지고(카테고리 없는 글), `tags`를 생략하거나 `null`·`[]`로 보내면 연결이 모두 지워진다 (POST '태그 처리'). 응답의 `tags`는 단건 조회와 같은 쿼리로 다시 읽는다 (DB 정렬 순서를 그대로 쓰려고 요청 값을 정렬해 내려주지 않는다).
- **slug 변경을 허용한다.** 자기 자신과 같은 slug로 보내는 것은 중복이 아니다 (다른 값만 바꾸는 경우). 다른 글이 쓰는 slug면 `409` (`DUPLICATE_SLUG`). PUBLISHED 글의 slug를 바꾸면 기존 `/posts/{slug}` 주소는 곧바로 `404`가 된다 (리다이렉트·이전 slug 보관 없음, 카테고리 slug와 같다. 개인 블로그라 외부 링크가 거의 없다). 바꿀 때의 확인 창은 11장 '관리자 글 작성·수정'.
- 같은 내용으로 `PUT`하면 변경 감지에 걸리지 않아 `updatedAt`도 그대로다. `updatedAt`은 `post` 행 컬럼이 바뀐 시각이라, 태그만 바꾼 `PUT`도 `updatedAt`이 그대로다 (`post_tag`만 바뀐다). 태그 구성이 바뀌었을 때 갱신하려면 이전 태그와 비교하는 분기가 생기고(위 '수정은 연결을 전체 교체한다'의 이유와 어긋난다), 관리자 목록의 수정일(11장 '관리자 글 목록')도 글 행의 수정 시각으로 보고 태그 변경은 반영하지 않는다. 테스트로 따로 고정하지 않는다 (이 동작을 만드는 코드가 없고 `@LastModifiedDate` 기본 동작이다).
- 없는 `id`: `404` (`POST_NOT_FOUND`). 본문의 `categoryId`가 없는 카테고리면 `404` (`CATEGORY_NOT_FOUND`).

#### DELETE `/api/v1/admin/posts/{id}`
- `204`. 없는 `id`: `404` (`POST_NOT_FOUND`). 같은 `id`를 두 번 지우면 두 번째는 `404`다 (카테고리 삭제와 같다). 하드 삭제다 (6장). 연결된 `post_tag` 행은 DB FK `ON DELETE CASCADE`가 지운다.
- **삭제 쿼리는 `@Modifying` JPQL 한 문장(`delete from Post p where p.id = :id`)이 지운 행 수를 돌려준다.** 0이면 `404`다. `findById` 후 `delete`로 하지 않는 이유는 카테고리 삭제와 같다 (조회와 삭제 사이에 다른 요청이 먼저 지우면 삭제가 0행이라 Hibernate가 예외를 던져 `500`이 된다). `post_tag` 정리를 DB에 맡기므로 M4에서 `PostTag` 엔티티를 매핑해도 이 삭제는 `PostTag`를 읽지 않는다 (`PostTag`에 `cascade`를 걸지 않는다).

**발행 시각 (`publishedAt`, 6장)**: 서비스가 `Clock`으로 정한 시각을 쓴다 (5장).
| 요청 | 글의 이전 상태 | 결과 |
|---|---|---|
| 작성 `DRAFT` | - | `publishedAt = null` |
| 작성 `PUBLISHED` | - | `publishedAt = now` |
| 수정 `PUBLISHED` | 한 번도 발행하지 않은 `DRAFT` (`publishedAt = null`) | `publishedAt = now` (최초 발행) |
| 수정 `PUBLISHED` | `PUBLISHED`, 또는 발행했다가 `DRAFT`로 돌린 글 | 기존 `publishedAt` 유지 |
| 수정 `DRAFT` | `PUBLISHED` | `status`만 `DRAFT`, `publishedAt`은 **지우지 않고 유지** |
- 발행했던 글을 `DRAFT`로 돌려도 `publishedAt`을 지우지 않는다: 6장이 `publishedAt`을 "최초 발행 시각"이고 이후 바뀌지 않는다고 정했고, 다시 발행할 때 목록 순서(`publishedAt` 내림차순)가 바뀌지 않게 하기 위해서다. 공개 API는 PUBLISHED만 조회하므로(6장) DRAFT의 `publishedAt`은 공개되지 않는다. 관리자 응답에서 DRAFT의 `publishedAt`은 "한 번도 발행하지 않았으면 `null`, 발행했다가 돌린 글이면 최초 발행 시각"이다.
- 엔티티는 기존 `publish(now)`(상태를 PUBLISHED로 바꾸고 `publishedAt`이 비었을 때만 `now`를 넣는다)를 그대로 쓰고, DRAFT로 돌리는 메서드를 더한다. 서비스는 요청의 `status`에 따라 둘 중 하나를 부른다.

**공통 (글 작성·수정·삭제)**
- 경로의 `id`가 Long으로 읽히지 않으면(`abc`, 범위 초과) `400` `INVALID_INPUT` (`errors` `[]`). Long으로 읽히면 그 값으로 조회하고, 없으면(`0`, 음수 포함) `404`다 (단건 조회와 같다).
- 검사 순서: 인증·CSRF(`401`·`403`) → 경로·본문 형식과 검증(`400`) → 글 존재(`404` `POST_NOT_FOUND`, 수정·삭제) → 카테고리 존재(`404` `CATEGORY_NOT_FOUND`, 작성·수정) → slug 중복(`409`). 그래서 없는 글에 잘못된 본문을 보내면 `400`, 없는 글에 없는 카테고리를 보내면 `POST_NOT_FOUND`, 없는 카테고리에 중복 slug를 보내면 `CATEGORY_NOT_FOUND`다.
- **slug 중복 판정은 DB 유니크 제약(`post.slug`)에 맡긴다.** 카테고리와 같은 이유로 확인 쿼리 없이 저장 시점의 제약 위반을 `DUPLICATE_SLUG`로 바꾼다. 제약 위반이 서비스 밖에서 나오면 `500`이 되므로 `saveAndFlush`(작성)와 수정 뒤 `flush`(수정)를 서비스 안에서 호출한다.
  - **카테고리와 다른 점: 제약 이름으로 가린다.** `post`에는 유니크 말고도 위반할 수 있는 제약이 있다 (`category_id` FK: `categoryId` 조회와 저장 사이에 그 카테고리가 지워지는 경쟁). `DataIntegrityViolationException`의 원인 `org.hibernate.exception.ConstraintViolationException`의 제약 이름이 slug 유니크(`post_slug_key`)일 때만 `DUPLICATE_SLUG`로 바꾸고, 그 밖의 위반은 그대로 던져 `500`으로 둔다 (기대하지 않은 오류를 `409`로 잘못 알리지 않는다). 제약 이름이 실제 PostgreSQL 오류에서 꺼내지는지는 통합 테스트(실제 DB)로 확인한다 (Service 테스트는 예외를 mock으로 만들어 이를 확인할 수 없다).
  - 수정의 flush에서 `ObjectOptimisticLockingFailureException`(UPDATE가 0행: `findWithCategoryById` 뒤 flush 전에 다른 요청이 그 글을 지움)이 나오면 `404` (`POST_NOT_FOUND`)로 바꾼다.
  - 수정은 글을 `PostRepository.findWithCategoryById`(단건 조회와 같은 메서드)로 읽는다. 응답이 `category`를 쓰므로 카테고리가 바뀌지 않는 경우에도 추가 쿼리가 나가지 않는다.
- **관리자 행위 로그** (5장): 성공한 뒤에만 `PostService`가 `INFO`로 남긴다. 작성·수정은 `id`와 `slug`, 삭제는 `id`만 넣는다. `title`은 사용자 입력이라 줄바꿈 등으로 로그 줄을 위조할 수 있어 넣지 않는다 (카테고리 `name`과 같다). slug는 패턴 검증을 통과한 값이다. 실패(`404`·`409`)는 `GlobalExceptionHandler`의 `WARN`이 기록이다.
- 공개 API(`/api/v1/posts`)는 변경 즉시 바뀐 DB 값을 돌려준다. 생성·수정·삭제가 커밋되면 백엔드가 프론트 데이터 캐시를 바로 만료시킨다 (5장 '공개 페이지 캐시 갱신'). 갱신 호출이 실패했을 때의 반영 지연과 관리자 화면의 안내는 11장 '렌더링 전략'·'관리자 글 목록'.

#### POST `/api/v1/admin/categories`
요청 (`CategoryRequest` record, `@Valid @RequestBody`)
```json
{ "name": "Backend", "slug": "backend" }
```
`201 Created`
```
Location: /api/v1/admin/categories/1
```
```json
{ "id": 1, "name": "Backend", "slug": "backend" }
```
- 응답 DTO는 생성·수정 공통 `AdminCategoryResponse(id, name, slug)`. 글 개수를 세는 `CategoryResponse`(8-1)와 달리 `postCount`가 없다: 방금 만든·고친 카테고리라 프론트가 목록을 다시 불러 갱신한다 (관리자용 목록 API를 따로 두지 않는다, 8-1).
- `Location`은 단건 조회가 없는 리소스(`GET /admin/categories/{id}`는 두지 않는다)의 식별용이다. 7장 `201` 규칙을 따른다.
- 이름은 중복을 허용한다 (`name`에 유니크 제약이 없다, 6장). 식별은 `slug`로 하고 `name`은 표시용이다.
- slug 중복: `409` (`DUPLICATE_SLUG`).

**검증 규칙** (글 작성의 규칙 표와 같은 방식, 검증 실패는 `400` `INVALID_INPUT`, `errors`에 필드별 사유)
| 필드 | 규칙 | 어기면 |
|---|---|---|
| name | 필수(`null`·빈 값·공백만 있는 값 거절, `@NotBlank`), 앞뒤 공백을 제거한 값 기준 1~50자, 제어 문자 금지(`@Pattern(regexp = "^\\P{Cc}+$")`, 유니코드 `Cc`: U+0000~001F, U+007F~009F) | `400` |
| slug | 필수(`null`·빈 값·공백만 있는 값 거절, `@NotBlank`), 6장 slug 규칙(`@Pattern`), 최대 100자(`@Size(max = 100)`, `category.slug` 컬럼) | `400` |

- name의 앞뒤 공백은 `CategoryRequest` 생성자에서 `String.strip()`으로 제거해, 검증·저장·응답이 모두 제거된 값을 쓴다 (`" Backend "`는 `"Backend"`). `strip()`과 `@NotBlank`는 둘 다 `Character.isWhitespace` 기준이라(5장 관리자 username과 같다) 전각 공백(U+3000)·탭·줄바꿈은 제거되고, 그것만 있는 값은 빈 값이 되어 `400`이다. NBSP(U+00A0)는 `isWhitespace`가 공백으로 보지 않아 제거도 거절도 하지 않는다 (받아들인다: 관리자 1명의 입력이고 표시만 어색할 뿐이다). 안쪽 공백은 그대로 둔다.
- 제어 문자(NUL 포함)가 안쪽에 있는 name은 `400`이다. PostgreSQL이 NUL을 거절해 `DataIntegrityViolationException`이 되면 `409 DUPLICATE_SLUG`로 잘못 나가므로 검증에서 막는다. 제거 대상인 앞뒤의 줄바꿈·탭은 위 `strip()`이 먼저 지운다. 길이는 Java 문자(UTF-16) 수로 세어, 컬럼 길이(코드 포인트 수)를 넘는 값이 검증을 통과하지 않는다.
- slug는 공백을 제거하지 않는다. 앞뒤 공백·대문자·밑줄·연속 하이픈은 패턴 위반으로 `400`이다 (글 slug와 같다).
- 한 필드가 여러 규칙을 어기면(`"slug": ""`는 필수와 패턴) `errors`에 같은 `field`로 항목이 여러 개 나올 수 있다. 순서는 정하지 않는다.
- 본문이 없거나 JSON 파싱에 실패하면 `400` `INVALID_INPUT` (`errors` `[]`), JSON이 아닌 `Content-Type`은 Spring 기본 `415`, 같은 키가 여러 개면 마지막 값, 알 수 없는 필드는 무시한다 (모두 로그인 요청과 같다, 8-3). 필드가 `null`이거나 없으면 필수 위반 `400`이다.
  - 필드 값이 배열·객체면 `400` `INVALID_INPUT` (`errors` `[]`), 숫자·불리언은 Jackson 기본 변환으로 문자열이 된 뒤 위 규칙을 받는다 (`"slug": 1`은 `"1"`이라 통과, `"name": true`는 `"true"`). 같은 키·변환·배열·객체 동작은 Controller 테스트로 고정한다 (프레임워크 업그레이드로 바뀌면 드러나게, 8-3).

#### PUT `/api/v1/admin/categories/{id}`
- 본문은 생성과 같다 (전체 교체). `200` + 수정된 `AdminCategoryResponse`.
- 자기 자신과 같은 slug로 보내는 것은 중복이 아니다 (이름만 바꾸는 경우). 다른 카테고리가 쓰는 slug면 `409` (`DUPLICATE_SLUG`).
- slug를 바꾸면 기존 slug는 곧바로 쓸 수 없다 (리다이렉트·이전 slug 보관 없음). 글은 `category_id`로 연결되어 있어 글의 연결은 유지된다. `/categories/{slug}` 같은 기존 링크는 `404`가 되는 것을 받아들인다 (개인 블로그, 외부 링크가 거의 없다).
- 없는 `id`: `404` (`CATEGORY_NOT_FOUND`).

#### DELETE `/api/v1/admin/categories/{id}`
- `204`. 없는 `id`: `404` (`CATEGORY_NOT_FOUND`). 같은 `id`를 두 번 지우면 두 번째는 `404`다 (글 삭제와 같다).
- 그 카테고리의 글(DRAFT 포함)은 지워지지 않고 `category_id`만 `NULL`이 된다 (6장 FK `ON DELETE SET NULL`). 공개 API는 `"category": null`로 응답한다 (8-1).

**공통 (카테고리 생성·수정·삭제)**
- 경로의 `id`가 Long으로 읽히지 않으면(`abc`, 범위 초과) `400` `INVALID_INPUT` (`errors` `[]`). Long으로 읽히면 그 값으로 조회하고, 없으면(`0`, 음수 포함) `404`다.
- 검사 순서: 인증·CSRF(`401`·`403`) → 경로·본문 형식과 검증(`400`) → 존재(`404`) → slug 중복(`409`). 그래서 없는 `id`에 잘못된 본문을 보내면 `400`이고, 없는 `id`에 중복 slug를 보내면 `404`다.
- **slug 중복 판정은 DB 유니크 제약(`category.slug`)에 맡긴다.** 서비스가 먼저 `exists`로 확인하면 확인과 저장 사이에 같은 slug가 들어올 수 있어 어차피 제약 위반을 따로 처리해야 하므로, 확인 쿼리 없이 저장 시점의 제약 위반만 `DUPLICATE_SLUG`로 바꾼다. `category`에는 유니크 외에 위반할 수 있는 제약이 없다고 본다: NOT NULL·길이는 앞선 검증이 막고, PostgreSQL이 거절하는 NUL은 name 검증(제어 문자 금지)이 막는다.
  - 제약 위반은 INSERT·UPDATE 시점에 나와야 서비스 안에서 잡을 수 있으므로 `saveAndFlush`(생성)와 수정 뒤 `flush`(수정)를 서비스 안에서 호출한다. 수정을 변경 감지에만 맡기면 위반이 트랜잭션 커밋 때 서비스 밖에서 나와 `500`이 된다.
  - 수정의 flush에서 `ObjectOptimisticLockingFailureException`(UPDATE가 0행: `findById` 뒤 flush 전에 다른 요청이 그 카테고리를 지움)이 나오면 `404` (`CATEGORY_NOT_FOUND`)로 바꾼다. 삭제를 행 수로 판정하는 것과 같은 원칙이다(아래).
  - 잡는 예외는 `DataIntegrityViolationException`이다. 관리자가 1명이라 실제 경쟁은 이중 클릭 정도지만, 같은 경로로 순차 중복도 처리되므로 분기가 하나다.
- **삭제는 DB FK에 맡기고, 삭제 쿼리는 `@Modifying` JPQL 한 문장(`delete from Category c where c.id = :id`)이 지운 행 수를 돌려준다.** 0이면 `404`다.
  - JPA가 글의 `category`를 NULL로 바꾸려면 글을 모두 읽어 와야 하고(글이 많으면 N건 UPDATE), 읽어 온 `Post`와 DB 값이 어긋날 수 있다. FK `ON DELETE SET NULL`은 DB가 같은 문장 안에서 처리한다.
  - 벌크 삭제는 영속성 컨텍스트를 거치지 않으므로, 같은 트랜잭션에서 이미 읽은 `Post`는 옛 `category`를 들고 있다. 삭제 서비스 메서드는 글을 읽지 않고 하나의 문장만 실행하므로 어긋날 곳이 없다. 이 메서드에서 글을 읽는 코드를 추가하지 않는다.
  - `findById` 후 `delete`로 하지 않는 이유: 조회와 삭제 사이에 다른 요청이 먼저 지우면 삭제가 0행이라 Hibernate가 예외를 던지고 `500`이 된다. 지운 행 수로 판정하면 이 경우도 `404`다.
- **관리자 행위 로그** (5장): 성공한 뒤에만 서비스가 `INFO`로 남긴다. 생성·수정은 `id`와 `slug`, 삭제는 `id`만 넣는다. `name`은 사용자 입력이라 줄바꿈으로 로그 줄을 위조할 수 있어 넣지 않는다(5장 로그인 실패 로그와 같은 이유). slug는 패턴 검증을 통과한 값이다. 실패(`404`·`409`)는 `GlobalExceptionHandler`의 `WARN`이 기록이다.
- 공개 목록(`GET /api/v1/categories`)은 변경 즉시 바뀐 DB 값을 돌려준다. 생성·수정·삭제도 글과 같이 프론트 데이터 캐시를 바로 만료시킨다 (5장 '공개 페이지 캐시 갱신'). 갱신 호출이 실패했을 때의 반영 지연과 관리자 화면의 안내는 11장 '렌더링 전략'·'관리자 카테고리'.

#### POST `/api/v1/admin/images`
관리자가 글 썸네일·본문에 쓸 이미지를 올린다 (M6). 브라우저 → Nginx → backend → OCI Object Storage 버킷 `blog-images`(12-10) 순으로 서버를 거친다.

요청: `multipart/form-data`, 파트 `file` 하나 (`@RequestPart("file") MultipartFile file`, `consumes = MULTIPART_FORM_DATA_VALUE`). 다른 파트는 무시한다.

`201 Created`
```
Location: https://objectstorage.<리전>.oraclecloud.com/n/<네임스페이스>/b/blog-images/o/3f2b8c1e-4d5a-4b6c-8e7f-0a1b2c3d4e5f.png
```
```json
{ "url": "https://objectstorage.<리전>.oraclecloud.com/n/<네임스페이스>/b/blog-images/o/3f2b8c1e-4d5a-4b6c-8e7f-0a1b2c3d4e5f.png" }
```
- 응답 DTO는 `ImageUploadResponse(url)`. `Location`(7장 `201`)도 같은 주소다.
- 서버 경유로 올리는 이유: 형식·크기를 서버가 받은 바이트로 다시 검사한다 (CLAUDE.md 서버 재검증). Pre-Authenticated Request로 브라우저가 버킷에 바로 올리면 서버가 내용을 보지 못해 올린 뒤 따로 확인하는 단계가 필요하고, 버킷에 CORS 설정이 생긴다. 최대 5MB라 작은 서버를 거쳐도 부담이 작다.

**검사와 결과** (위에서부터 차례로 보고, 처음 걸린 결과를 돌려준다)
| 순서 | 조건 | 결과 |
|---|---|---|
| 1 | 인증 없음 / 권한 없음·CSRF 불일치 | `401` / `403` (8-4 공통) |
| 2 | `Content-Type`이 `multipart/form-data`가 아님 (JSON 등) | `415` (`code` 없음, 다른 API의 `415`와 같다) |
| 3 | multipart 본문을 읽는 중 실패: 파일 파트가 5MB(5,242,880바이트)를 넘음 / 그 밖에 읽지 못함 (`boundary` 없음, 잘린 본문) | `413` `IMAGE_TOO_LARGE` / `400` `INVALID_INPUT` (`errors` `[]`) |
| 4 | `file` 파트가 없음 (이름이 다른 파트만 있음 포함) | `400` `INVALID_INPUT` (`errors` `[]`) |
| 5 | 0바이트, 또는 앞부분 바이트가 아래 네 형식 중 어느 것과도 맞지 않음 (SVG·HTML·PDF, 확장자만 바꾼 파일 등) | `400` `INVALID_IMAGE` |
| 6 | 저장소를 쓸 수 없는 프로필 (`local`·`test`) | `503` `IMAGE_STORAGE_UNAVAILABLE` |
| 7 | Object Storage 호출 실패 (인증·네트워크·OCI 오류) | `500` `INTERNAL_ERROR` (`GlobalExceptionHandler`가 `ERROR` 로그) |
- 같은 이름의 `file` 파트가 여러 개면 첫 파트를 쓴다 (Spring `MultipartRequest.getFile` 기본 동작). Controller 테스트로 고정한다.
- 5MB 정확히는 통과한다. 크기 제한은 `application.yaml`의 `spring.servlet.multipart.max-file-size: 5MB`, `max-request-size: 6MB`다 (경계·파트 헤더 몫의 여유). 넘으면 Spring이 컨트롤러 전에 `MaxUploadSizeExceededException`을 던지고, `GlobalExceptionHandler`가 `handleMaxUploadSizeExceededException`을 재정의해 `IMAGE_TOO_LARGE`로 바꾼다 (재정의하지 않으면 `code` 없는 `413`이다). 요청 전체가 6MB를 넘으면 Nginx가 먼저 `413` HTML을 돌려준다 (12-4). 프론트가 5MB를 먼저 막아(11장) 둘 다 직접 요청에서만 나온다.
- 3의 읽기 실패는 Spring이 `MultipartException`으로 던진다. 처리하지 않으면 `Exception` 처리기의 `500`이 되므로 `GlobalExceptionHandler`에 `@ExceptionHandler(MultipartException.class)`를 두어 `INVALID_INPUT`으로 돌려준다. 하위 클래스인 `MaxUploadSizeExceededException`은 더 가까운 위 재정의가 받는다. 두 경우 모두 Controller 테스트로 확인한다 (`MockMvc`는 크기 제한을 적용하지 않으므로 서비스 mock이 예외를 던지게 해 처리기 연결을 보고, 실제 크기 제한·읽기 실패는 11장 '관리자 글 작성·수정' 화면 확인 12의 콘솔 요청으로 본다).
- 4의 `400`은 Spring의 `MissingServletRequestPartException`을 `GlobalExceptionHandler.createResponseEntity`가 `INVALID_INPUT`으로 채운 것이다 (지금 동작 그대로, 따로 처리하지 않는다).

**형식 판정** (`domain/image/entity/ImageType` enum, `static Optional<ImageType> detect(byte[] bytes)`)
| 형식 | 앞부분 바이트 | 확장자 | 저장 `Content-Type` |
|---|---|---|---|
| `JPEG` | `FF D8 FF` | `jpg` | `image/jpeg` |
| `PNG` | `89 50 4E 47 0D 0A 1A 0A` | `png` | `image/png` |
| `GIF` | `GIF87a` 또는 `GIF89a` | `gif` | `image/gif` |
| `WEBP` | 0~3바이트 `RIFF`, 8~11바이트 `WEBP` | `webp` | `image/webp` |
- 요청 파트의 `Content-Type`과 파일 이름은 보지 않는다 (브라우저·사용자가 정하는 값이라 믿지 않는다). 확장자와 저장 `Content-Type`은 판정한 형식으로 정한다.
- 앞부분만 보고 이미지 전체를 디코딩하지 않는다. 앞부분만 맞춘 파일(이미지 헤더 + HTML)도 `image/*`로 저장되지만, 객체는 블로그와 다른 출처(`objectstorage.*.oraclecloud.com`)에서 나가 블로그 쿠키·페이지에 닿지 않는다. 디코딩하려면 JDK `ImageIO`가 WebP를 읽지 못해 라이브러리를 더해야 한다.
- SVG를 받지 않는 이유: 스크립트를 담을 수 있는 문서 형식이다.
- 위치 정보(EXIF)를 지우지 않는다 (다시 인코딩하지 않는다). 휴대폰 사진은 올리기 전에 관리자가 위치 정보를 지운다 (README의 이미지 업로드 안내에 적는다).

**저장** (`domain/image/service/ImageService`, `ImageStorage` 인터페이스)
- 객체 이름은 `{UUID}.{확장자}`(`UUID.randomUUID()`, 소문자 하이픈 형식)다. 이름을 다시 쓰지 않으므로 덮어쓸 일이 없고, 원래 파일 이름(한글·공백)이 주소에 들어가지 않는다.
- `ImageService.upload(MultipartFile)`: 비었거나(`isEmpty()`) `ImageType.detect(file.getBytes())`가 비면 `BusinessException(INVALID_IMAGE)`, 아니면 이름을 만들어 `ImageStorage.upload(name, type, bytes)`가 돌려준 공개 주소를 응답한다. 5MB 이하라 바이트 배열로 한 번에 읽는다. `getBytes()`의 `IOException`은 `500`이다.
- `ImageStorage` 구현 (프로필로 하나만 빈이 된다)
  - `OciImageStorage`(`@Profile("prod")`): OCI Java SDK `ObjectStorageClient`로 `putObject`(버킷 `blog-images`, `contentType`은 판정한 값, `cacheControl: public, max-age=31536000, immutable`: 같은 이름의 내용이 바뀌지 않는다). 인증은 인스턴스 주체(`InstancePrincipalsAuthenticationDetailsProvider`, 12-5와 같은 방식이라 키가 없다)이고 리전은 인증 제공자의 리전, 네임스페이스는 `getNamespace`로 얻는다.
    - **클라이언트는 첫 업로드 때 만든다** (만든 뒤에는 재사용, `synchronized`). 기동 때 만들면 인스턴스 메타데이터(`169.254.169.254`)가 없는 곳에서 prod 프로필로 띄울 때(12-4 '확인 방법'의 로컬 운영 compose, 12-7 이미지 확인) backend가 뜨지 않고, 서버에서도 메타데이터 응답이 늦으면 배포가 롤백된다. 만들기에 실패하면 그 요청은 7행 `500`이고 다음 요청이 다시 만든다.
    - 재시도·타임아웃은 SDK 기본값을 쓴다. 실패하면 7행이고, 관리자가 다시 올린다.
  - `UnavailableImageStorage`(`@Profile("!prod")`): 항상 `BusinessException(IMAGE_STORAGE_UNAVAILABLE)`. 로컬·테스트에는 OCI 인증이 없고, 로컬 파일 저장 구현을 따로 두면 제공 경로와 `next/image` 설정이 하나 더 생긴다. 로컬은 업로드가 `503`이고 표시는 12-10 '확인 방법'에서 올린 객체 주소로 본다.
- **공개 주소**: `ImageUrls.publicUrl(region, namespace, name)` = `https://objectstorage.{리전 ID}.oraclecloud.com/n/{네임스페이스}/b/blog-images/o/{이름}`. 버킷이 공개(12-10)라 이 주소로 누구나 읽는다. 네임스페이스가 공개 주소에 드러나는 것은 받아들인다 (객체 읽기 말고 쓸 권한이 없다). 단위 테스트로 결과가 `UPLOADED_IMAGE_URL_PATTERN`에 맞는지 확인한다 (형식이 바뀌면 썸네일 검증과 어긋나므로).
- **삭제하지 않는다**: 글을 지우거나 썸네일·본문에서 이미지를 빼도 객체는 남는다. 이미지-글 연결을 DB에 두지 않아 어떤 객체가 쓰이지 않는지 알 수 없고, 서버 권한은 생성뿐이다(12-10, 12-5 백업 버킷과 같은 방침). 개인 블로그라 쌓여도 Always Free 용량(20GB, 백업과 합산) 안이다. 정리가 필요하면 콘솔에서 지운다 (지운 객체를 쓰는 글은 이미지가 깨진다).
- **관리자 행위 로그** (5장): 성공한 뒤에만 `ImageService`가 `INFO`로 객체 이름과 바이트 수를 남긴다. 원래 파일 이름은 사용자 입력이라 넣지 않는다 (8-4 글 로그와 같은 이유).
