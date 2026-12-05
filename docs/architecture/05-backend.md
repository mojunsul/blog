## 5. 백엔드 구조

**도메인(기능) 단위 패키지**로 구성한다.

```
backend/src/main/java/io/github/mojunsul/blog/
├ BlogApplication.java
├ global/
│  ├ config/          # QuerydslConfig, JpaAuditingConfig, OpenApiConfig, ClockConfig, PasswordEncoderConfig, AdminProperties, AuthProperties, RevalidateProperties
│  ├ security/        # SecurityConfig, JwtProvider, JwtAuthenticationFilter, CookieUtil,
│  │                  # ProblemDetailAuthenticationEntryPoint, ProblemDetailAccessDeniedHandler, ProblemDetailRequestRejectedHandler
│  ├ exception/       # ErrorCode, BusinessException, GlobalExceptionHandler, ProblemDetailFactory, ProblemDetailResponseWriter
│  ├ init/            # AdminInitializer, LocalDataInitializer (ApplicationRunner)
│  ├ logging/         # RequestIdFilter
│  ├ revalidate/      # PublicContentChangedEvent, FrontendCacheRevalidator ('공개 페이지 캐시 갱신')
│  └ common/          # BaseTimeEntity, PageResponse, ImageUrls(업로드 이미지 주소 형식, 8-4)
└ domain/
   ├ post/
   │  ├ controller/   # PostController(공개), AdminPostController(관리자)
   │  ├ service/      # PostService
   │  ├ repository/   # PostRepository, PostQueryRepository(QueryDSL)
   │  ├ entity/       # Post, PostStatus
   │  └ dto/          # PostSearchRequest, AdminPostSearchRequest, PostRequest(작성·수정 공통), PostCreateResponse, PostSummaryResponse, PostDetailResponse,
   │                  # AdminPostSummaryResponse, AdminPostDetailResponse ...
   ├ category/
   │  ├ controller/   # CategoryController(공개), AdminCategoryController(관리자)
   │  ├ service/      # CategoryService
   │  ├ repository/   # CategoryRepository
   │  ├ entity/       # Category
   │  └ dto/          # CategoryRequest, CategoryResponse, AdminCategoryResponse
   ├ tag/
   │  ├ controller/   # TagController(공개)
   │  ├ service/      # TagService
   │  ├ repository/   # TagRepository, PostTagRepository
   │  ├ entity/       # Tag, PostTag, PostTagId
   │  └ dto/          # TagResponse
   ├ image/           # 이미지 업로드 (8-4 `POST /admin/images`). DB 테이블이 없어 repository가 없다
   │  ├ controller/   # AdminImageController
   │  ├ service/      # ImageService, ImageStorage(인터페이스), OciImageStorage(prod), UnavailableImageStorage(prod 밖)
   │  ├ entity/       # ImageType (형식 판정 enum, PostStatus처럼 도메인 값을 둔다)
   │  └ dto/          # ImageUploadResponse
   └ auth/            # AuthController, AuthService, Admin·AdminRepository,
                      # RefreshTokenRepository(Redis, StringRedisTemplate)·MarkUsedResult (10-6)

backend/src/main/resources/
├ application.yaml          # 공통
├ application-local.yaml    # 로컬 DB, Swagger 활성화
├ application-prod.yaml     # 운영 (값은 환경변수 주입, Swagger 비활성화)
└ db/migration/
   ├ V1__init_schema.sql
   ├ V2__add_refresh_token_used_at.sql
   └ V3__drop_refresh_token.sql       # Refresh 토큰을 Redis로 옮김 (10-6)

backend/src/test/java/io/github/mojunsul/blog/
├ support/
│  ├ TestContainers.java               # PostgreSQL·Redis 컨테이너 하나씩을 모든 테스트가 공유
│  ├ RepositoryTestSupport.java        # @DataJpaTest + Testcontainers + @ActiveProfiles("test")
│  ├ RedisRepositoryTestSupport.java   # @DataRedisTest + Testcontainers + @ActiveProfiles("test") (10-6)
│  └ IntegrationTestSupport.java       # @SpringBootTest + Testcontainers + @ActiveProfiles("test")
├ fixture/                              # 엔티티별 테스트 데이터 (PostFixture ...)
└ domain/...                            # 도메인별 Repository / Service / Controller 테스트
```

**백엔드 규칙**
- 스키마 변경은 **반드시 Flyway 마이그레이션 파일**로 한다. `spring.jpa.hibernate.ddl-auto: validate`.
- 이미 적용된 마이그레이션 파일은 수정하지 않고 새 버전 파일을 추가한다.
- 마이그레이션에 비밀번호, 비밀번호 해시 등 비밀값을 넣지 않는다.
- 엔티티를 API 응답으로 직접 반환하지 않는다. 요청·응답 DTO는 Java `record`로 작성한다.
- 예외는 `BusinessException(ErrorCode)`로 던지고 `GlobalExceptionHandler`가 ProblemDetail 형식으로 변환한다 (9장).
- `@ManyToMany`를 쓰지 않고 연결 엔티티(`PostTag`)로 매핑한다.
  - `Tag`는 `id`, `name`만 있다 (`tag` 테이블에 시각 컬럼이 없어 `BaseTimeEntity`를 상속하지 않는다). 이름을 바꾸는 메서드는 두지 않는다.
  - **태그 이름 정규화는 `Tag.normalize(String)`(static) 한 곳에서 한다**: `strip()` 후 `toLowerCase(Locale.ROOT)`. `Tag` 생성자도 이 메서드를 거친 값을 저장해 정규화되지 않은 이름이 DB에 들어갈 수 없게 하고, 글 요청은 `PostRequest` 생성자가 이 메서드로 정규화한 뒤 중복을 지운다 (8-4 글 작성 '태그 처리'). 규칙이 서비스 여러 곳(작성·수정, 검색 필터)에 흩어지지 않게 엔티티에 둔다. `Locale.ROOT`는 서버 기본 로케일이 터키어면 `I`가 `ı`로 바뀌는 것을 막는다.
  - `PostTag`는 복합 키 `@EmbeddedId PostTagId(postId, tagId)`와 `@MapsId`를 붙인 `@ManyToOne(fetch = LAZY)` `post`·`tag`로 매핑한다 (`post_tag`에 대리 키가 없다). `PostTagId`는 `@Embeddable` 클래스(`Serializable`, `equals`·`hashCode`)다. 생성자는 저장된(`id`가 있는) `Post`·`Tag`를 받아 키를 채운다.
  - 단방향으로 둔다: `Post`에 `@OneToMany postTags` 컬렉션을 두지 않는다. 글 목록이 페이지 쿼리라 컬렉션 fetch join을 쓸 수 없고, 글 삭제는 DB FK가 `post_tag`를 지우므로(8-4 글 삭제) `Post`가 연결을 알 필요가 없다.
  - `PostTag` 저장은 `PostTagRepository.saveAll`로 한다. 키를 직접 채운 엔티티라 Spring Data가 새 엔티티로 보지 않고 `merge`해 행마다 SELECT가 한 번 더 나간다. 글당 최대 10개(6장)라 받아들이고 `Persistable`을 구현하지 않는다.
  - **글 응답의 `tags`는 글을 먼저 조회한 뒤 `PostTagRepository.findAllWithTagByPostIdIn(postIds)` 한 번으로 채운다** (`select pt from PostTag pt join fetch pt.tag t where pt.post.id in :postIds order by t.name`). 목록은 그 페이지 글들의 `id`, 상세는 `List.of(id)`를 넘겨 글 수와 무관하게 쿼리가 하나 더 나간다. 서비스가 결과를 `postId`별로 묶어(`groupingBy`, 쿼리 순서 유지) 응답을 만들고, 태그가 없는 글은 `[]`다. 정렬은 8-1 `tags` 순서. 빈 목록을 넘기면 Hibernate가 `in`을 거짓 조건(`1=0`)으로 바꿔 빈 결과가 나온다 (Hibernate 7.4에서 확인). `default_batch_fetch_size`를 쓰지 않는 이유는 `Post`에 컬렉션이 필요해서다(위 단방향).
- 시간 타입은 엔티티에서 `Instant`를 사용하고, 테스트 가능하도록 `Clock` 빈을 주입받는다.
- 검증은 프론트(Zod)와 무관하게 **서버에서 반드시 다시 한다** (`@Valid` + Bean Validation).
- Actuator는 `health`만 노출한다. Swagger는 `local` 프로필에서만 활성화한다.
- **OpenAPI 명세는 프론트 타입 생성의 입력이다** (11장 'API 타입 생성'). springdoc 기본 출력은 응답 필드에 `required`·nullable이 없어 생성 타입이 모든 필드를 `?`(선택)로 만들고, 객체 참조의 nullable은 어노테이션만으로 올바르게 표현되지 않는다 (`@Schema(nullable = true)`를 `$ref` 필드에 붙이면 `$ref`와 `"type": "null"`이 한 스키마에 같이 나와 생성기가 `null`을 버린다, springdoc 3.1.1·OpenAPI 3.1에서 확인). 그래서 아래처럼 한다.
  - 응답 DTO에서 `null`이 될 수 있는 필드에만 `@Schema(nullable = true)`를 붙인다. 그 외 응답 필드는 항상 값이 있다 (`tags`는 항상 배열).
    - 공개 `PostSummaryResponse`·`PostDetailResponse`: `summary`, `thumbnailUrl`, `category`
    - `AdminPostSummaryResponse`: `category`, `publishedAt`
    - `AdminPostDetailResponse`: `summary`, `thumbnailUrl`, `categoryId`, `category`, `publishedAt`
  - `global/config/OpenApiConfig`의 `OpenApiCustomizer` 빈이 이름에 `Response`가 들어간 스키마(`PageResponseXxx` 포함)에만 다음을 적용한다. `Request` 스키마는 검증 어노테이션이 `required`를 이미 만들므로 건드리지 않는다.
    - 모든 property를 `required`에 넣는다 (응답은 `null`이어도 필드를 내려 주므로 키가 빠지는 경우가 없다. 응답 DTO마다 `requiredMode`를 붙이는 반복을 피한다).
    - `$ref`이면서 `types`에 `null`이 있는 property는 `oneOf: [{$ref}, {type: null}]`로 바꾼다 (스칼라의 `["string", "null"]`은 springdoc이 올바르게 만들므로 그대로 둔다).
  - 이 두 규칙은 Spring 없는 단위 테스트(`OpenApiConfigTest`)로 고정한다: 커스터마이저를 직접 호출해 `Response`의 `required`, `$ref`+`null`의 `oneOf` 변환, 스칼라 nullable 유지, `Request` 스키마 불변을 확인한다. `@Schema(nullable = true)`를 빠뜨렸는지는 이 테스트가 모르므로, 생성 타입(`api.d.ts`)의 `| null`을 위 목록과 대조해 확인한다 (완료 조건).
  - 에러 응답(`ProblemDetail`의 `code`·`errors` 확장)과 상태 코드(201·204), `@ModelAttribute` 쿼리 파라미터 펼침은 명세에 반영하지 않는다. 프론트는 `components.schemas`만 쓰고(`paths`는 쓰지 않는다), 반영하려면 엔드포인트마다 어노테이션이 필요해 얻는 것에 비해 반복이 크다. Swagger UI의 "Try it out"은 이 때문에 정확하지 않을 수 있다.
- Spring Data `Page`를 그대로 직렬화하지 않고 `PageResponse`로 변환해서 반환한다.
- 목록·검색 API의 쿼리 파라미터는 검증 어노테이션을 붙인 요청 record(`@Valid @ModelAttribute`, 예: `PostSearchRequest`)로 받는다. 컨트롤러에서 `Pageable`을 직접 받지 않는다 (임의 `sort` 노출 방지, M4 검색 조건 확장).
- 목록 정렬은 Repository 쿼리에 고정해 Repository 테스트로 검증한다.
- **QueryDSL**: 조건이 동적으로 붙는 조회만 쓴다 (M4 공개 글 검색, 8-1). 고정 조건은 Spring Data 파생 쿼리·JPQL로 둔다.
  - `global/config/QuerydslConfig`가 `JPAQueryFactory(EntityManager)` 빈을 등록한다.
  - QueryDSL 쿼리는 Spring Data 인터페이스에 붙이는 사용자 정의 구현(`PostRepositoryCustom`·`Impl`)이 아니라 별도 `@Repository` 클래스(`PostQueryRepository`)에 두고, 서비스가 `PostRepository`와 함께 주입받는다. 파생 쿼리와 섞이지 않아 어느 쿼리가 QueryDSL인지 클래스로 드러나고, 국내 실무에서도 흔한 방식이다.
  - 조건 메서드는 값이 `null`이면 `null`을 돌려주는 `BooleanExpression` private 메서드로 나누고 `where(...)`에 나열한다 (QueryDSL이 `null` 조건을 무시한다).
  - 페이지 조회는 목록 쿼리와 count 쿼리를 따로 만들고 `PageableExecutionUtils.getPage`로 묶는다 (deprecated된 `fetchResults`를 쓰지 않는다. 첫 페이지 글 수가 `size`보다 적으면 count를 생략한다). count 쿼리에는 fetch join을 걸지 않는다.
  - Repository 테스트: `RepositoryTestSupport`가 `QuerydslConfig`를 `@Import`한다 (`@DataJpaTest` 슬라이스에 포함되지 않는다). `PostQueryRepository`는 JPA Repository 인터페이스가 아니라 슬라이스가 만들지 않으므로, 그 테스트 클래스가 `@Import(PostQueryRepository.class)`한다.
- **로컬 시드 데이터**: `LocalDataInitializer`(`@Profile("local")`, `ApplicationRunner`)가 엔티티와 Repository로 저장한다. 글이 하나라도 있으면 아무것도 하지 않는다. Flyway 마이그레이션에는 스키마만 둔다 (시드를 SQL로 두면 엔티티·스키마 변경을 따라가지 못하고, 버전 번호가 실제 마이그레이션과 충돌한다).
- **테스트 프로필**: DB를 쓰는 테스트는 Support 클래스의 `@ActiveProfiles("test")`로 `test` 프로필에서 실행한다 (`spring.profiles.default: local` 때문에 프로필을 지정하지 않으면 local 설정과 시드가 테스트에 섞인다).
  - 테스트 프로필은 `test` 하나로 둔다. 특정 테스트만 설정이 달라야 하면 프로필을 바꾸지 않고 `@SpringBootTest(properties = ...)`로 그 값만 바꾼다.
  - `build.gradle`에서 프로필을 지정하지 않는다 (`@ActiveProfiles`와 섞이면 시스템 프로퍼티가 덮어써진다).
  - M2에서 프로필에 따라 동작이 달라지는 Controller 테스트가 생기면 `ControllerTestSupport`를 두고 같은 어노테이션을 붙인다.
- **테스트 커버리지**: Gradle 내장 `jacoco` 플러그인으로 측정한다 (의존성 추가 없음). `build.gradle`에서 `test`에 `finalizedBy jacocoTestReport`를 걸어, 테스트가 끝나면 HTML 리포트(`backend/build/reports/jacoco/test/html/index.html`)가 생긴다.
  - 기준치(`jacocoTestCoverageVerification`)로 빌드를 실패시키지 않는다. 무엇을 테스트할지는 CLAUDE.md '테스트'의 계층별 기준이 정하고, 리포트는 그 기준 안에서 빠진 분기를 찾는 데 쓴다. 기준치를 두면 아래처럼 테스트할 이유가 없는 코드까지 숫자를 맞추려고 테스트하게 된다.
  - CI는 리포트를 아티팩트로 올리지 않는다. 1인 프로젝트라 필요할 때 로컬에서 본다.
  - 리포트에 빠진 곳으로 남아도 테스트하지 않는 코드 (#161에서 측정, 놓친 분기 13개·줄 83개 중 `GlobalExceptionHandler.handleHandlerMethodValidationException`(9장, #161에서 테스트 추가)을 뺀 전부). 이 목록에 없는 곳이 빠지면 테스트가 빠진 것이다.
    - 로컬·CI에서 실행할 수 없는 운영 전용 코드: `OciImageStorage` 전체(OCI SDK와 인스턴스 메타데이터에 기댄다, 운영 확인은 12-10), 그것만 부르는 `ImageType.contentType()`.
    - 운영 동작이 아닌 코드: `LocalDataInitializer` 전체(local 프로필의 개발용 시드), `BlogApplication.main`.
    - 재현할 수 없는 checked 예외의 `catch`: `ImageService.upload`의 `MultipartFile.getBytes()` `IOException`, `AuthService.sha256Hex`의 `NoSuchAlgorithmException`(SHA-256은 모든 JVM이 제공한다).
    - 들어오지 않는 값을 막는 방어 조건의 한쪽 분기: 설정 기본값이 빈 문자열이라 `null`이 오지 않는 `AdminProperties.toString`의 `password == null`, `AuthProperties.toString`의 `jwtSecret == null`, `FrontendCacheRevalidator.isBlank`의 `value == null`. Redis가 파이프라인 밖에서 `null`을 주지 않는 `RefreshTokenRepository.deleteAllByAdminId`의 `tokenHashes != null`. springdoc가 지금 DTO로 만들지 않는 스키마 형태를 거르는 `OpenApiConfig.responseSchemaCustomizer`의 `schema.getProperties() != null`와 `OpenApiConfig.isNullableRef`의 조건. `GlobalExceptionHandler.createResponseEntity`의 두 조건: 직접 처리하는 예외는 ProblemDetail을 넘기고 `ResponseEntityExceptionHandler`도 처리하는 예외마다 본문을 ProblemDetail로 만들어 본문이 ProblemDetail이 아닌 경우가 없는 `body instanceof ProblemDetail`의 거짓 분기, 직접 만든 ProblemDetail은 `ProblemDetailFactory`가 `code`·`errors`를 함께 채우고 프레임워크 ProblemDetail은 둘 다 없어 한쪽만 있는 경우가 없는 `errors`·`code` 존재 검사.
    - 분기 없는 한 줄 메서드: `UnavailableImageStorage.upload`(예외만 던진다, 응답 변환은 `BusinessException` 처리 테스트가 확인), `RevalidateProperties.toString`(시크릿을 늘 `****`로 가린다).

**공개 페이지 캐시 갱신 (M6)**
- 글·카테고리를 바꾸면 커밋 뒤 프론트의 `POST /internal/revalidate`를 불러 공개 페이지 데이터 캐시를 바로 만료시킨다. 프론트 쪽 동작·이유와 응답은 11장 '렌더링 전략'의 '즉시 반영'.
- 발행: `PostService`의 `create`·`update`·`delete`와 `CategoryService`의 `create`·`update`·`delete`가 성공 경로 끝에서 `ApplicationEventPublisher.publishEvent(new PublicContentChangedEvent())`를 부른다 (`global/revalidate`, 필드 없는 record). 예외로 끝나는 경로(`404`, slug 중복 등)는 발행하지 않는다. DRAFT 글의 변경처럼 공개 화면이 바뀌지 않는 경우도 가리지 않고 발행한다 (가려내는 규칙보다 한 번 더 부르는 비용이 작다). 조회수 증가(8-2)는 발행하지 않는다 (60초 갱신으로 충분하다).
- 처리: `FrontendCacheRevalidator`(`@Component`)의 `@TransactionalEventListener`(기본 `AFTER_COMMIT`) 메서드가 받는다.
  - 커밋 뒤에 부르는 이유: 커밋 전에 부르면 프론트가 바뀌기 전 데이터를 다시 캐시할 수 있다. 롤백되면 부르지 않는다.
  - 요청: `RestClient`로 `blog.revalidate.url`에 `POST`, 헤더 `X-Revalidate-Secret: {blog.revalidate.secret}`, 본문 없음. 연결 타임아웃 1초, 읽기 타임아웃 2초(`SimpleClientHttpRequestFactory`).
  - 동기로 부른다 (`@Async` 없음): 관리자 API 응답이 갱신 뒤에 나가, 관리자가 저장 직후 공개 페이지를 열면 이미 반영되어 있다. 프론트가 내려가 있으면 관리자 응답이 타임아웃만큼(최대 3초) 늦어진다.
  - 실패(`RestClientException`: 연결 실패·타임아웃·2xx가 아닌 응답)는 잡아서 `WARN` 한 줄(예외 메시지, 시크릿 제외)만 남기고 던지지 않는다. 커밋 뒤 리스너의 예외는 호출한 요청으로 전파되어, 이미 저장된 변경이 `500`으로 보이게 된다. 재시도하지 않는다: 프론트의 60초 갱신(11장 '렌더링 전략')이 대신한다.
  - `url`·`secret` 중 하나라도 비어 있으면 요청하지 않는다 (local·test 기본값, 아래 설정). 로그도 남기지 않는다.
- 설정: `@ConfigurationProperties` record `global/config/RevalidateProperties`(`blog.revalidate`: `url`, `secret`). `application.yaml`에 `url: ${REVALIDATE_URL:}`, `secret: ${REVALIDATE_SECRET:}`. 프로필별 파일에는 두지 않는다: 운영은 compose가 두 값을 주고 비면 compose가 실행 전에 실패한다(12-2). 그래서 `AdminProperties`처럼 `required` 검사를 두지 않는다.
- 테스트
  - `FrontendCacheRevalidator` 단위 테스트(스프링 없음): `MockRestServiceServer.bindTo(RestClient.Builder)`로 묶은 빌더를 받는 생성자를 쓴다 (운영 생성자는 타임아웃을 단 빌더를 넘긴다). `POST`·URL·헤더 값으로 한 번 요청한다, `url`이나 `secret`이 비면 요청하지 않는다, `500` 응답과 연결 실패(`withException(new IOException())`)에도 예외를 던지지 않는다.
  - Service 테스트(`PostServiceTest`·`CategoryServiceTest`, `@Mock ApplicationEventPublisher`): 위 여섯 메서드의 성공 테스트는 `PublicContentChangedEvent` 발행 한 번, 예외 테스트는 발행 없음을 확인한다.
  - 커밋 뒤에만 부르는 것은 Spring의 `@TransactionalEventListener` 동작이라 따로 테스트하지 않는다.

**로깅**
- 예외 로그는 `GlobalExceptionHandler` 한 곳에서만 남긴다. 요청 종류(GET·POST)와 무관하다.
  - 5xx(처리되지 않은 예외): `ERROR` + 스택 트레이스
  - 4xx(`BusinessException`): `WARN` 한 줄 (`code`, 요청 경로), 스택 트레이스 없음
  - 프레임워크가 만드는 4xx(입력 검증 실패, JSON 파싱 실패, 405, Security 필터의 401·403, 방화벽 거절 400 등)는 남기지 않는다. 클라이언트 입력 문제라 서버에서 조치할 것이 없고, 공개 API라 봇 요청으로 로그가 쉽게 늘어난다.
  - 서비스에서 예외를 잡아 로그를 남긴 뒤 다시 던지지 않는다 (같은 에러가 두 번 기록된다).
- 정상 흐름에서는 조회 로그를 남기지 않는다 (요청 기록은 Nginx 접근 로그가 담당). 서비스에서는 관리자 행위(로그인 성공·실패, 글·카테고리 생성·수정·삭제, 이미지 업로드(M6))와 보안 이벤트(Refresh 토큰 재사용 감지)만 `INFO`/`WARN`으로 남긴다 (M2).
  - 카테고리 생성·수정·삭제는 `CategoryService`가 성공한 뒤 `INFO`로 `id`(생성·수정은 `slug`도)만 남긴다. `name`은 로그에 넣지 않는다 (8-4).
  - 글 생성·수정·삭제는 `PostService`가 같은 방식으로 남긴다 (`id`, 생성·수정은 `slug`도). `title`은 로그에 넣지 않는다 (8-4).
  - 공개 페이지 캐시 갱신 실패는 `FrontendCacheRevalidator`가 `WARN`으로 남긴다 ('공개 페이지 캐시 갱신'). 요청 예외가 아니라 `GlobalExceptionHandler`를 거치지 않는다.
  - 재사용 감지는 `AuthService`가 `WARN`으로 남긴다(`adminId`만, 10-6). 이어서 던지는 `INVALID_REFRESH_TOKEN`의 `GlobalExceptionHandler` `WARN`과 별개이고, 재사용이 아닌 재발급 실패는 후자만 남는다.
  - 로그인 성공은 `AuthService`가 `INFO`로 username만 남긴다. 로그인 실패는 `BusinessException(INVALID_CREDENTIALS)`라 `GlobalExceptionHandler`의 `WARN`(`code`, 요청 경로)이 그 기록이고, 서비스에서 따로 남기지 않는다 (같은 실패가 두 번 기록되지 않게). 실패 로그에 입력된 username을 넣지 않는다: 비밀번호를 username 칸에 잘못 입력하면 그대로 로그에 남고, 줄바꿈이 든 값으로 로그 줄을 위조할 수 있다. 누가 시도했는지는 `requestId`로 Nginx 접근 로그(IP)와 연결해 본다.
- **요청 추적 ID**: `RequestIdFilter`가 모든 요청에 ID를 정해 MDC(`requestId`)에 넣고, 응답 헤더 `X-Request-Id`로 돌려준다. 로그 패턴에 `requestId`를 출력해 한 요청의 로그를 묶어 본다.
  - 요청에 `X-Request-Id`가 있고 형식(`^[A-Za-z0-9-]{1,64}$`)에 맞으면 그 값을 쓰고, 없거나 형식이 다르면 UUID를 만든다 (로그 위조 방지).
  - 필터는 Security 필터보다 먼저 실행해 인증 실패 로그에도 ID가 찍히게 하고, 요청이 끝나면 MDC를 비운다.
  - M3부터는 Nginx가 `$request_id`를 `X-Request-Id`로 넘겨 Nginx 접근 로그와 앱 로그를 같은 ID로 연결한다 (12-4).
- 출력은 표준 출력만 쓴다 (운영은 Docker `json-file` 드라이버가 수집, 12-2 용량 제한). 파일 appender, JSON 구조화 로그는 쓰지 않는다.
- SQL 로그(`org.hibernate.SQL: debug`)는 `local` 프로필에서만 켠다.
- 비밀번호, 토큰, 쿠키, `Authorization` 헤더, 요청 본문 전체는 로그에 남기지 않는다.

**관리자 계정 생성**
- 회원가입 API는 만들지 않는다.
- `AdminInitializer`(`ApplicationRunner`)가 앱 시작 시 관리자 계정이 없으면 환경변수 `ADMIN_USERNAME`, `ADMIN_PASSWORD`로 생성한다 (BCrypt).
- 이미 존재하면 아무것도 하지 않는다. 계정이 하나라도 있으면(`count() > 0`) 환경변수의 username이 달라도 새로 만들지 않는다.
- 설정: `application.yaml`의 `blog.admin.username: ${ADMIN_USERNAME:}`, `blog.admin.password: ${ADMIN_PASSWORD:}`, `blog.admin.required: false`를 `@ConfigurationProperties` record `global/config/AdminProperties`로 받는다 (`BlogApplication`의 `@ConfigurationPropertiesScan`으로 등록). `application-prod.yaml`은 `required: true`.
- 관리자가 없을 때 값에 따른 결과 ("비어 있음"은 빈 문자열이거나 공백만 있는 값, `isBlank()`)
  | username | password | `required: false` (local, test) | `required: true` (prod) |
  |---|---|---|---|
  | 비어 있음 | 비어 있음 | `WARN` 한 줄 후 건너뜀 | `IllegalStateException` |
  | 비어 있음 | 값 있음 | `IllegalStateException` (`blog.admin.username` 누락) | 같음 |
  | 값 있음 | 비어 있음 | `IllegalStateException` (`blog.admin.password` 누락) | 같음 |
  | 값 있음 | 값 있음 | 아래 검증을 통과하면 생성, 어기면 `IllegalStateException` | 같음 |
  - prod에서 둘 다 비면 기동을 멈춘다. 관리자 없이 운영 서버가 뜨면 로그인할 방법이 없고, 설정 누락이 조용히 숨는다.
  - local·test에서 둘 다 비면 건너뛴다. 공개 화면 개발에는 관리자가 필요 없고, 저장소가 Public이라 local 기본 비밀번호를 설정 파일에 둘 수 없다. local에서 로그인하려면 IDE 실행 설정이나 셸에 두 환경변수를 넣는다.
  - 한쪽만 있으면 프로필과 무관하게 설정 실수로 보고 멈춘다. 메시지에는 빠진 설정 키 이름만 넣는다.
- 값 검증 (두 값이 모두 있을 때)
  - username: 50자 이하(`admin.username` 컬럼 길이), 앞뒤 공백 없음(`strip()`한 값과 같아야 함). 로그인 때 정확히 같은 값을 입력해야 하므로 공백을 몰래 지우지 않고 설정 오류로 본다.
  - password: 12자 이상, UTF-8 72바이트 이하. BCrypt는 72바이트까지만 쓰고 Spring Security는 넘는 값을 거절하므로, 기동 때 미리 막는다. 공백을 포함한 모든 문자를 허용한다.
- 오류 메시지와 로그에 비밀번호 값을 넣지 않는다 (username은 넣어도 된다).
  - `AdminProperties`는 record라 자동 생성되는 `toString()`에 `password` 원문이 들어간다. `toString()`을 재정의해 `password`는 값이 있으면 `****`, 비어 있으면 빈 값으로 표시한다 (객체를 그대로 로그나 예외 메시지에 넣어도 새지 않게).
- 생성하면 `INFO`로 username만 남긴다 (5장 관리자 행위 로그).
- `PasswordEncoder` 빈은 `BCryptPasswordEncoder`(기본 강도)로 `global/config/PasswordEncoderConfig`에 둔다. `SecurityConfig`와 분리해 Security 설정 변경과 섞이지 않게 한다.
- `Admin` 엔티티는 `BaseTimeEntity`를 상속하지 않는다 (`admin` 테이블에 `updated_at`이 없다). `createdAt`만 `@CreatedDate`로 채운다.
- 비밀번호·username 변경: API를 두지 않는다. 서버에서 `admin` 행을 지우고(Redis에 남은 Refresh 토큰은 새 관리자의 id와 달라 재발급에서 거절되고 TTL로 사라진다, 10-6) `infra/.env`의 값을 바꾼 뒤 backend를 재시작하면 새 값으로 다시 만들어진다 (12-2).

---

