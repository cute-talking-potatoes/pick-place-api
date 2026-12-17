# 01. 개요와 실행 방법

> 기준: `feature/#14-recommend` HEAD `2fb0ad6` (2026-12-12, PR #25·#26 머지 전)

## 서비스 개요

**Pick Place**는 사진 촬영(출사) 장소를 지도에서 찾고, 등록하고, 사진과 함께 공유하고, 추천받는 서비스다. 이 저장소는 그 백엔드 API다. 프론트엔드는 별도 저장소(`cute-talking-potatoes/pick-place-web`, 이슈 #19~#21 본문 기준)에 있다.

이슈 #19~#21의 "서비스 목적"은 "사진을 찍고 싶지만 어디로 가야 할지 모르는 사용자에게 사진 찍기 좋은 장소를 추천한다"이다. 엔티티 설계(2026-03-08 최초 커밋)와 이슈로 보면 다음 기능을 목표로 한다.

| 영역 | 목표 기능 | 현재 상태 (이 브랜치) |
|---|---|---|
| 회원 | 로컬 회원가입/로그인, OAuth2 소셜 로그인(#6), 온보딩 취향, 프로필(출발지·교통수단·좌표), 프로필 이미지 | 가입·로그인·온보딩·프로필 구현. 소셜 로그인 미구현. 프로필 이미지는 "선택"만 되고 업로드 HTTP 경로 없음 |
| 장소 | 등록/수정/삭제, 상세, 지도 영역 조회, 검색어·태그 필터, 태그 | 구현 |
| 반응 | 좋아요, 북마크, 신고 | 구현 (북마크 메모·평가는 미사용) |
| 추천 | 최신·인기·거리·태그 추천, 추후 AI 추천으로 확장 | 4가지 방식 구현, 전략 구조로 확장 가능 |
| 관리자 | 신고 검토, 장소 숨김·복구, 정책 위반 삭제 | 구현 |
| 스팟 리스트·리뷰 | 장소 검색 목록·태그 필터, 취향 추천, 공개 리뷰 조회(#20) | 팀원 PR #23에 있음, 머지 전(#26과 추천·태그 통합 필요) |
| 사진 | 장소별 사진 업로드·표시·개별 삭제, 사진첩(공개 범위) | 장소 사진 구현, `Photo` 엔티티는 존폐 검토 중 |
| 파일 | 공통 파일 저장/추가/삭제/다운로드(ZIP) | 서비스 계층 구현, 외부 API 없음(`FileController` 비어 있음) |
| 커뮤니티 | 게시글(공지/문의/일반), 댓글·대댓글, 좋아요 | 엔티티만 |
| 소셜 | 친구, 1:1/그룹/오픈 채팅(#21) | 엔티티만 |
| 모임 | 출사 모임 개설·모집·참여(#21) | 엔티티만 |
| 알림 | 모임/채팅/게시글/댓글 알림 | 엔티티만 |

## 기술 스택

| 구분 | 사용 기술 | 비고 |
|---|---|---|
| 언어 | Java 17 (Gradle toolchain) | |
| 프레임워크 | Spring Boot 4.0.3 | `spring-boot-starter-webmvc`. 의존성 취약점 업데이트는 이슈 #24 |
| 보안 | Spring Security 7 | 세션 기반 커스텀 로그인, CSRF 쿠키, `/api/admin/**`는 `ROLE_ADMIN`. `oauth2-client` 의존성은 있으나 미사용 |
| 데이터 | Spring Data JPA (Hibernate), MySQL 8 | `ddl-auto: none`. 스키마 변경은 `docs/database/*.sql`을 사람이 수동 적용 |
| JSON | Jackson 3 (`JsonMapper`) | |
| 검증 | Bean Validation | 인증·프로필·신고 DTO |
| 기타 | Lombok | |
| 빌드 | Gradle wrapper | `./gradlew --no-daemon build` (Checkstyle 포함) |
| 린트 | Checkstyle 10.21.2 | 네이버 컨벤션 v1.2 + 커스텀(`config/checkstyle/`), 경고 0건 강제 |
| 테스트 | JUnit 5, Mockito, Spring Security Test, MockMvc, H2(MySQL 모드) | 통합 테스트는 H2. MySQL Testcontainers 없음 |

## 패키지 구조

```
src/main/java/talkingpotatoes/pickplaceapi
├── PickPlaceApiApplication.java      # @EnableJpaAuditing 포함
├── global                            # 공통
│   ├── api          ApiResponse(ok/created/error), SuccessCode, GlobalExceptionHandler
│   ├── config       SecurityConfig (필터 체인, PasswordEncoder, Clock)
│   ├── security     SessionAuthenticationFilter, SessionUserPrincipal, UserInfoProvider,
│   │                SpringSecurityAuditorAware, JsonAccessDeniedHandler(403 공통 형식)
│   ├── exception    PickPlaceException ← AuthException / FileException / PlaceException, ExceptionCode
│   └── domain       BaseEntity(감사 필드), ActiveStatus, UserStatus, Visibility
├── user
│   ├── controller   AuthController(/api/auth), ProfileController(/api/users/me)
│   ├── service      AuthService, ProfileService
│   ├── dto          AuthRequest/Response, SignUpRequest, Profile*, Onboarding*, Preference*
│   └── domain       User, UserDetails, Preference(@Embeddable), Bookmark, PreferenceCategory,
│                    PreferredTransport, UserRole, repository(UserRepository, UserDetailsRepository)
├── place
│   ├── controller   PlaceController(/api/places), PlaceReactionController(like·bookmark·reports),
│   │                MyBookmarkController(/api/users/me/bookmarks), PlaceRecommendationController,
│   │                AdminReportController(/api/admin/reports), AdminPlaceController(/api/admin/places)
│   ├── service      PlaceService, PlaceMarkerAssembler, PlaceReactionService, PlaceReactionCommandService,
│   │                AdminPlaceService, AdminReportService
│   │   └── recommendation   PlaceRecommendationService, PlaceRecommendationStrategy(인터페이스),
│   │                        Latest/Popular/Distance/TagRecommendationStrategy, RecommendationContextResolver,
│   │                        RecommendationContext, RecommendedPlace, RankedPlaces
│   ├── repository   PlaceRepository, PlaceRecommendationRepository, PlaceLikeRepository, PlaceReportRepository,
│   │                BookmarkRepository, 순위 projection(PlaceDistanceRank, PlaceTagRank, PlaceLikeCount)
│   ├── dto          PlaceRequest, MapBound, PlaceSearchCondition, PlaceMarkerResponse, PlaceDetailResponse,
│   │                PlaceCreateResponse, PlaceLike/Bookmark/Report*, PlaceRecommendation*, Admin*
│   └── domain       Place, PlaceLike, PlaceReport, PlaceReview, Prefer, PreferLike,
│                    PlaceTags(태그 규칙), GeoPoint, RecommendationType, ReportReason, ReportStatus
├── file             controller(FileController — 비어 있음) · service(FileService, LocalFileStorageService,
│                    FileMetadataService, FileDownloadService) · repository · domain(File, PhotoFile, UserFile, ImageFormat)
├── photo            domain(Photo)
├── post             domain(Post, Comment, PostLike, CommentLike)
├── chat             domain(Chatroom, ChatUser, ChatMessage, Friend)
├── meeting          domain(Meeting, MeetingDetails)
└── alert            domain(Alert)

src/main/resources
├── application.yml                  # DB, JPA, multipart, 세션 쿠키 설정
└── prop/file.yml                    # 파일 저장 경로, 일반 파일 허용 확장자, 장소 사진 허용 확장자

src/test/resources
├── place-delete-h2.properties       # 장소·반응·추천·관리자 통합 테스트용 H2(MySQL 모드)
└── profile-h2.properties            # 프로필 통합 테스트용 H2

docs/database
├── issue-19.sql                     # 온보딩·프로필(#22) 수동 마이그레이션
└── issue-14.sql                     # #14 1~4단계 수동 마이그레이션
```

계층 규칙: `controller → service → repository`, DTO는 `dto` 패키지, 엔티티는 `domain/entity`.

- `UserRepository`·`UserDetailsRepository`는 `user/domain/repository`에 있어 다른 도메인(`<도메인>/repository`)과 위치가 다르다.
- `Bookmark` 엔티티는 `user` 패키지에 있지만 `BookmarkRepository`와 내 북마크 컨트롤러는 장소 반응 기능이라 `place` 패키지에 있다.
- 2026-11-03 테스트 자산 정리로 `PlacePageController`, `static/test/place.html`, `templates/file-test.html`은 삭제됐다.

## 설정 요약

| 키 | 값 | 설명 |
|---|---|---|
| `spring.datasource.url` | `jdbc:mysql://localhost:3306/pickplace...` | 로컬 MySQL. 계정 정보는 `application.yml`에 평문으로 있다(→ [06](06-known-issues-and-todos.md)) |
| `spring.jpa.hibernate.ddl-auto` | `none` | 테이블 자동 생성 안 함 |
| `spring.servlet.multipart.max-file-size` | `50MB` | 파일 1개 최대 |
| `spring.servlet.multipart.max-request-size` | `300MB` | 요청 전체 최대 |
| `server.servlet.session.timeout` | `7d` | `AuthService.SESSION_TTL`(7일)도 코드에서 설정 |
| `server.servlet.session.cookie.*` | `http-only: true`, `same-site: lax`, `secure: ${SESSION_COOKIE_SECURE:false}` | 운영에서는 `SESSION_COOKIE_SECURE=true` 필요 |
| `file.filePath` | `files/` | 업로드 파일 저장 루트(실행 디렉토리 기준 상대경로, `.gitignore`에 `/files/`) |
| `file.fileTypes` | `.txt .pdf .jpg .jpeg .png ""` | 일반(회원) 파일 허용 확장자. `""`는 확장자 없는 파일 |
| `file.imageTypes` | `.jpg .jpeg .png .gif .webp` | 장소 사진 허용 확장자(대소문자 무시, 매직 바이트도 검사) |

## 로컬 실행

1. MySQL 8을 띄우고 `pickplace` 데이터베이스와 계정을 만든다. 접속 정보는 `application.yml`을 따른다.
2. 기본 테이블을 만든다. `ddl-auto: none`이고 초기 스키마 DDL은 저장소에 없다 **[확인 필요: 초기 스키마 DDL 공유 위치]**.
3. 수동 마이그레이션 SQL을 **순서대로** 적용한다. 각 파일은 "사전 조회 → 기대 결과 확인 → DDL 한 문장씩 실행 → 사후 조회" 형식이다.
   1. `docs/database/issue-19.sql` — `tb_user.onboarding_completed`, `tb_user_details` 제약·좌표·프로필 이미지 컬럼, `tb_preference` 테이블 (#22, `main`에 이미 있음)
   2. `docs/database/issue-14.sql` 1단계 — `tb_place_tag`
   3. 같은 파일 2단계 — `tb_place_like`, `tb_place_report`, `tb_bookmark` NOT NULL·UNIQUE·인덱스
   4. 같은 파일 3단계 — 스키마 변경 없음
   5. 같은 파일 4단계 — `tb_place.pl_sts`, `idx_place_sts_lat_lng`, `idx_place_report_sts_srl`

   SQL 없이 이 브랜치를 실행하면 `pl_sts` 등 매핑 컬럼이 없어 장소 조회가 실패한다(PR #26 본문).
4. 관리자 API를 쓰려면 DB에서 해당 회원의 `tb_user.user_role`을 `'ADMIN'`으로 바꾼다(관리자 지정 API는 없다).
5. 실행:
   ```bash
   ./gradlew --no-daemon bootRun
   ```
6. 수동 테스트 페이지는 삭제됐다. `GET /api/auth/csrf`로 토큰을 받은 뒤 curl·HTTP 클라이언트·웹 프론트로 호출한다(→ [03](03-api-spec.md)).

테스트:

```bash
./gradlew --no-daemon test                          # 단위 + MockMvc + H2 통합 테스트
./gradlew --no-daemon checkstyleMain checkstyleTest  # 린트
./gradlew --no-daemon build                         # 린트 + 테스트 + 빌드
```

- `*IntegrationTest` 8개는 `src/test/resources/*-h2.properties`로 **H2(MySQL 호환 모드)**를 쓴다. 컨트롤러 테스트는 MockMvc(서비스 목 사용)다. 실제 MySQL이 필요 없다.
- 예외: `PickPlaceApiApplicationTests.contextLoads`는 별도 설정 없이 `application.yml`을 써서 **localhost MySQL에 접속한다.** MySQL이 없으면 실패하고, devhub 검증 에이전트는 이 테스트를 실행하지 않는다(→ [06](06-known-issues-and-todos.md)).
- Gradle은 `--no-daemon`으로 실행한다. 샌드박스에서 시작된 데몬이 재사용되어 `.gradle` 잠금 파일 쓰기가 막힌 적이 있다(`project-context.md`, 2026-11-03).

## 팀과 협업 방식

| 구성원 | 담당 (커밋·이슈 기준) |
|---|---|
| 박지혁 (pjh5365) | 초기 엔티티 설계, 공통 예외, 파일 업로드 시스템, 장소·메인 지도·추천·반응·관리자(#14), RESTful 정리(#18), Checkstyle·devhub 도입. 이슈 본문상 담당 경계: 메인 지도·위치 기반 추천·방문기록·북마크·파일·커뮤니티 게시글·알림 |
| 이나영 (naayoung) | 세션 인증(회원가입/로그인), 공통 응답·예외 처리, 보안 설정, 온보딩·프로필(#19/PR #22), 장소 검색 목록·공개 리뷰(#20/PR #23). 이슈 본문상 담당 경계: 스팟 리스트·장소 상세·취향 추천, 친구·모임·채팅(#21), OAuth2(#6) |

- GitHub 이슈 템플릿 3종: 신규 기능 개발 / 기능 수정 / 버그 수정 (`.github/ISSUE_TEMPLATE/`). 이슈 #27은 "📝 문서" 라벨을 쓴다.
- 브랜치: `feature/#<이슈번호>`(팀원은 `feature/issue-<번호>`) → PR(`Closes #n` 또는 `Related to #n`) → `main` 스쿼시 머지. 의존하는 PR은 앞 PR 브랜치를 base로 쌓는다(PR #26 → `feature/#18`).
- 커밋 메시지: `Feat:`, `Fix:`, `Refactor:`, `Docs:`, `Chore:`, `Rename:`, `Test:` 접두어 + 한글 요약.
- 클래스 Javadoc에 `@author`, `@since` 기록(최근 추가 클래스 일부는 생략).
- 지혁 담당 작업은 devhub 에이전트 흐름(품질 게이트·Codex 교차 리뷰·리뷰 안내)으로 검증한다(→ [08](08-devhub-agent-check.md)).

## 변경 이력

- 2026-10-23판: 패키지 구조에 `PlacePageController`·테스트 페이지, 세션 설정 들여쓰기 오류, 로컬 실행 시 테스트 페이지 사용 방법이 있었다. 모두 이후 작업으로 바뀌어 위 내용으로 대체했다.
