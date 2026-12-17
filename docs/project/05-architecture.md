# 05. 아키텍처와 핵심 흐름

> 기준: `feature/#14-recommend` HEAD `2fb0ad6` (2026-12-12, PR #25·#26 머지 전)

## 계층 구조

```mermaid
flowchart LR
    subgraph Web
      AC[AuthController]
      PFC[ProfileController]
      PC[PlaceController]
      RC[PlaceReactionController<br/>MyBookmarkController]
      REC[PlaceRecommendationController]
      ADM[AdminReportController<br/>AdminPlaceController]
    end
    subgraph Service
      AS[AuthService]
      PFS[ProfileService]
      PS[PlaceService]
      PMA[PlaceMarkerAssembler]
      PRS[PlaceReactionService]
      PRC[PlaceReactionCommandService]
      RS[PlaceRecommendationService]
      STR[전략 빈 4개]
      CR[RecommendationContextResolver]
      APS[AdminPlaceService]
      ARS[AdminReportService]
      FS[FileService 외 3개]
    end
    subgraph Global
      UIP[UserInfoProvider]
      SAF[SessionAuthenticationFilter]
      ADH[JsonAccessDeniedHandler]
      GEH[GlobalExceptionHandler]
    end
    subgraph Repository
      UR[(User·UserDetails)]
      PR[(PlaceRepository)]
      PRR[(PlaceRecommendationRepository)]
      LR[(PlaceLike·PlaceReport·Bookmark)]
      FR[(File·PhotoFile·UserFile)]
    end
    DISK[(로컬 디스크 files/)]

    AC --> AS --> UR
    PFC --> PFS --> UR
    PFS --> FR
    PC --> PS --> PR
    PS --> PMA
    PS --> LR
    PS --> FS --> DISK
    FS --> FR
    RC --> PRS --> PRC --> PR & LR
    PRS --> PMA
    REC --> RS --> CR --> UR
    RS --> STR --> PRR
    RS --> PMA --> FR & LR
    ADM --> APS & ARS
    APS --> PR & LR
    ARS --> PR & LR
    SAF --> UR
    UIP --> UR
```

- `place` 서비스가 `file` 서비스를 호출한다(반대 방향은 없다). 단, `FileService`/`FileMetadataService`는 `Place` 엔티티를 파라미터로 받아 `file → place` 엔티티 의존이 있다.
- 추천(`service/recommendation`)은 지도·등록 흐름(`PlaceService`, `PlaceRepository`)과 분리돼 있다. 추천 쿼리 전용 `PlaceRecommendationRepository`가 따로 있다.
- `PlaceMarkerAssembler`는 지도·내 북마크·추천이 함께 쓰는 마커 조립기다. 장소 수와 관계없이 사진 조회 1회, 좋아요 집계 1회로 끝낸다.
- 현재 사용자 정보는 대부분 `UserInfoProvider`(SecurityContext 기반)를 거쳐 얻는다. 예외적으로 `AuthService.me()`는 세션 속성을 직접 읽는다.

## 인증·CSRF·403 흐름

```mermaid
sequenceDiagram
    participant B as Browser
    participant F as Security Filter Chain
    participant SAF as SessionAuthenticationFilter
    participant ADH as JsonAccessDeniedHandler
    participant AC as AuthController/AuthService
    participant DB as MySQL

    B->>F: GET /api/auth/csrf
    F-->>B: CSRF 쿠키와 응답 본문의 토큰 값

    B->>F: POST /api/auth/login (X-XSRF-TOKEN)
    F->>F: CsrfFilter 검증 (실패 시 ADH → 403 ERR_AUTH_INVALID_CSRF)
    F->>AC: permitAll
    AC->>DB: findByUserId(소문자) + BCrypt 비교
    AC->>AC: 기존 세션 invalidate → 새 세션 생성<br/>AUTH_SESSION_USER_SRL = userSrl, TTL 7일
    AC-->>B: 200 + Set-Cookie JSESSIONID

    B->>F: 이후 요청 (JSESSIONID)
    F->>SAF: 세션에서 userSrl 읽기
    SAF->>DB: findById(userSrl) — 매 요청 DB 조회
    SAF->>SAF: SecurityContext에 SessionUserPrincipal + ROLE_USER/ROLE_ADMIN
    F->>F: authorizeHttpRequests
    alt 미인증
        F-->>B: 401 빈 본문 (HttpStatusEntryPoint)
    else /api/admin/** 인데 ROLE_ADMIN 아님
        F->>ADH: AccessDeniedException
        ADH-->>B: 403 ERR_AUTH_ACCESS_DENIED
    end
```

핵심:

- 세션에는 사용자 PK(`AUTH_SESSION_USER_SRL`)만 저장하고, 역할과 상태는 요청마다 DB에서 다시 읽는다. DB에서 `user_role`을 바꾸면 다음 요청부터 바로 적용된다.
- 인가 규칙 순서: `GET /api/auth/csrf`·`POST /api/auth/login`·`POST /api/auth/sign-up`·`OPTIONS /**` 공개 → `/api/auth/me`·`/api/auth/logout` 인증 → `/api/admin/**` `hasRole("ADMIN")` → 나머지 `authenticated()`.
- `JsonAccessDeniedHandler`(#14 4단계): 403을 공통 `ApiResponse` 형식으로 쓴다. `CsrfException`이면 `ERR_AUTH_INVALID_CSRF`, 그 밖은 `ERR_AUTH_ACCESS_DENIED`. 예외 메시지·클래스명은 응답에 넣지 않는다. `CsrfFilter`도 같은 핸들러를 쓴다. 웹은 `code`로 "토큰 재발급 후 재시도"와 "권한 없음"을 구분할 수 있다.
- 서비스 계층의 403(작성자 아님 `ERR_AUTH_ACCESS_DENIED`, 본인 장소 신고 `ERR_PLACE_REPORT_OWN_PLACE`)은 `PickPlaceException`으로 `GlobalExceptionHandler`가 처리한다.
- Spring Security 기본 formLogin, httpBasic, logout, rememberMe는 모두 끈다. 로그인과 로그아웃은 `AuthService`가 직접 처리한다.
- 세션 쿠키 `HttpOnly`, `SameSite=Lax`, `Secure=${SESSION_COOKIE_SECURE:false}`(운영은 true 필요). CSRF 쿠키는 `HttpOnly=false`, `SameSite=Lax`.
- CORS는 `Customizer.withDefaults()`인데 `CorsConfigurationSource` 빈이 없다. 지금은 **같은 출처에서만** 동작한다 **[확인 필요: 프론트 도메인]**.
- `SpringSecurityAuditorAware`가 Principal의 `userId`를 `created_by`/`updated_by`에 기록한다.

## 노출 차단 (`pl_sts`, #14 4단계)

장소의 노출 상태는 `tb_place.pl_sts`(`ACTIVE`/`HIDDEN`/`DELETED`) 하나로 관리한다. 숨김·정책 위반 삭제는 **논리 삭제**라 행과 신고 기록이 남는다.

| 경로 | 차단 방식 | 비ACTIVE 장소 결과 |
|---|---|---|
| 지도 조회(P1) | JPQL `p.plSts = ACTIVE` | 목록에서 빠짐 |
| 추천(C1) | 모든 순위 쿼리와 장소 로딩 쿼리에 `plSts = ACTIVE` | 목록에서 빠짐 |
| 내 북마크(B1) | JPQL `p.plSts = ACTIVE` (북마크 행은 남김) | 목록에서 빠짐, 복구 시 다시 보임 |
| 상세·사진(P2·P6) | `PlaceService.getPlace()`의 `filter(Place::isActive)` | 404 `ERR_PLACE_NOT_FOUND` |
| 작성자 수정·삭제·사진 삭제(P4·P5·P7) | `getPlaceForUpdate()`(쓰기 락 후 `isActive`) | 404 (작성자 본인도) |
| 좋아요·북마크·신고 추가(R1·R3·R5) | `getPlaceForShare()`(공유 락 후 `isActive`) | 404 |
| 좋아요·북마크 취소(R2·R4) | `getPlace()`/`getPlaceForShare()` | 404 |
| 관리자(M1~M5) | 상태로 거르지 않음 | 정상 처리 |

락을 먼저 잡은 뒤 상태를 확인하므로, 관리자 숨김이 먼저 커밋되면 뒤따른 작성자 수정·반응 추가는 락을 얻은 다음 404가 된다.

## 반응 동시성 (#14 2단계)

좋아요·북마크·신고는 같은 회원이 같은 장소에 동시에 여러 번 요청하거나, 장소 삭제와 겹칠 수 있다. UNIQUE 제약(`uk_place_like`, `uk_bookmark_place_user`, `uk_place_report`)과 장소 행 락으로 처리한다.

```mermaid
sequenceDiagram
    participant C as Controller
    participant RS as PlaceReactionService (트랜잭션 없음)
    participant CS as PlaceReactionCommandService (@Transactional)
    participant DB as MySQL

    C->>RS: like(plSrl)
    RS->>CS: addLike (트랜잭션 1)
    CS->>DB: SELECT ... FOR SHARE (장소 공유 락) + isActive
    CS->>DB: exists? 없으면 INSERT + flush
    alt UNIQUE 위반 (동시 요청)
        DB-->>CS: DataIntegrityViolationException → 트랜잭션 1 롤백
        RS->>CS: findLikeStateAfterConflict (새 읽기 트랜잭션)
        alt 내 좋아요가 이미 있음
            CS-->>RS: {liked: true, likeCount} → 멱등 성공
        else 그 사이 내 DELETE가 커밋됨
            RS->>CS: addLike 1회 재시도 (재시도도 위반이면 원래 예외)
        end
    end
```

- **공유 락**: 반응 추가는 장소 행을 `PESSIMISTIC_READ`(MySQL 8 `FOR SHARE`)로 읽는다. 반응 추가끼리는 서로 막지 않고, 장소 삭제·관리자 숨김(쓰기 락)과는 직렬화된다. 그래서 장소 삭제와 겹쳐도 FK 위반 500이 아니라 404가 된다. H2처럼 공유 락이 없는 DB에서는 Hibernate가 쓰기 락으로 대신한다.
- **제약 위반 재판단**: `PlaceReactionService`는 일부러 트랜잭션 밖에 있다. 저장 트랜잭션이 UNIQUE 위반으로 롤백되면 롤백 전용 트랜잭션을 이어 쓰지 않고, 새 트랜잭션에서 상태를 다시 확인해 멱등 성공·409(`ERR_PLACE_ALREADY_REPORTED`)·404로 바꾼다.
- **좋아요 취소 순서**: 잠금 읽기 → DELETE → 집계. MySQL REPEATABLE READ 스냅샷은 첫 일반 SELECT에서 만들어지므로, 집계 전 쿼리를 잠금 읽기·DELETE로만 두어 같은 회원의 동시 취소가 먼저 커밋돼도 집계가 그 삭제를 보게 한다.
- **장소 삭제와의 관계**: 작성자 삭제는 장소 쓰기 락 → 참조(북마크 등) 409 → PENDING 신고 409 → 좋아요·처리된 신고 삭제 순서다.
- 이 동작은 **H2로만 검증했다**(MySQL Testcontainers 없음). InnoDB 데드락·락 타임아웃이 나면 공통 형식이 아닌 500이 된다(→ [06](06-known-issues-and-todos.md)).

## 관리자 락 순서 (#14 4단계)

신고와 장소를 함께 바꾸는 경로가 여러 개라, **모든 경로에서 장소 → 신고 순서로 락을 잡아** InnoDB 교착을 피한다.

| 경로 | 1. 장소 락 | 2. 신고 락·변경 |
|---|---|---|
| 관리자 숨김·정책 위반 삭제(M4·M5) | 장소 쓰기 락(`FOR UPDATE`) | 그 장소 PENDING 신고 일괄 UPDATE → RESOLVED |
| 관리자 신고 처리(M3) | 장소 공유 락(`FOR SHARE`, 장소 행이 없어도 계속) | 신고 행 쓰기 락 → PENDING 재확인 → `process()` |
| 신고 접수(R5) | 장소 공유 락 | 신고 INSERT |
| 작성자 장소 삭제(P5) | 장소 쓰기 락 | PENDING 확인 → 처리된 신고 DELETE |

- 신고 처리는 장소 행을 바꾸지 않으므로 공유 락이면 충분하다. 같은 장소의 다른 신고 처리·신고 접수와는 서로 막지 않고, 숨김·삭제(쓰기 락)와만 직렬화된다.
- 신고 행 쓰기 락 안에서 PENDING을 다시 확인하므로, 다른 관리자의 처리나 숨김의 일괄 RESOLVED와 결과가 섞이지 않는다(뒤에 온 쪽은 409).

## 추천 전략 구조 (#14 3단계)

이슈 #14 비기능 요구 "추천 방식이 AI 등으로 바뀌어도 장소 등록·조회·지도 탐색에 영향이 적어야 함"을 위한 구조다.

```mermaid
flowchart LR
    REQ[GET /api/places/recommendations] --> RQ[PlaceRecommendationRequest.of<br/>sort·size·lat/lng·tags 검증]
    RQ --> CR[RecommendationContextResolver<br/>기준값 결정]
    CR -->|DISTANCE: 요청 좌표 → 프로필 좌표 → 400| CTX[RecommendationContext]
    CR -->|TAGS: 요청 태그 → 온보딩 취향 → 없으면 POPULAR| CTX
    CTX --> MAP{EnumMap<br/>RecommendationType → Strategy}
    MAP --> L[LatestRecommendationStrategy]
    MAP --> P[PopularRecommendationStrategy]
    MAP --> D[DistanceRecommendationStrategy]
    MAP --> T[TagRecommendationStrategy]
    L & P & D & T --> RANK[순위 쿼리: 장소 번호 + 근거값, 상위 size개]
    RANK --> LOAD[RankedPlaces.load: IN 로딩 + 태그 fetch, 순위 순서 유지]
    LOAD --> PMA[PlaceMarkerAssembler: 사진·좋아요 수]
    PMA --> RES[appliedSort + places]
```

- **인터페이스 + 빈**: `PlaceRecommendationStrategy`(`type()`, `recommend(context)`)를 구현한 `@Component`가 방식마다 하나씩 있다.
- **EnumMap**: `PlaceRecommendationService` 생성자가 전략 빈 목록을 `EnumMap<RecommendationType, Strategy>`로 만든다. 같은 방식의 빈이 둘이거나 빠진 방식이 있으면 **애플리케이션 기동이 실패**한다.
- **확장**: 새 방식(AI 등)은 `RecommendationType` 값 하나와 전략 빈 하나로 추가한다. 서비스·컨트롤러·지도 코드는 바꾸지 않는다. 서비스 안 switch 분기는 확장 시 기존 코드를 고쳐야 해서 기각했다(decisions.md).
- **2단계 조회**: 순위 쿼리는 장소 번호(와 근거값)만 `Pageable` 크기만큼 가져오고, 장소는 `findAllWithTagsByPlSrlIn`으로 한 번에 읽는다. 컬렉션 fetch join과 LIMIT을 같이 쓰면 Hibernate가 메모리에서 자르기 때문이다.
- **거리**: DB가 하버사인 중간값 `a`로 정렬하고(거리와 단조 증가), `asin`·`sqrt`와 km 반올림은 Java(`GeoPoint.kmFromHaversine`)가 한다.
- **동률**: 모든 순위의 마지막 기준은 `plSrl` 내림차순(최신순)이라 결과 순서가 항상 같다.
- **일관성**: 순위·장소·사진·좋아요 수를 읽기 전용 트랜잭션 하나에서 읽어 MySQL REPEATABLE READ의 같은 스냅샷을 쓴다.
- **확장성 한계**: 순위 쿼리는 ACTIVE 장소 전체를 스캔·집계한다(→ [06](06-known-issues-and-todos.md)).

## 파일 저장 흐름

```mermaid
sequenceDiagram
    participant PS as PlaceService (@Transactional)
    participant FS as FileService
    participant LFS as LocalFileStorageService
    participant FMS as FileMetadataService
    participant TX as TransactionSynchronization

    PS->>FS: uploadPhoto(files, place)
    FS->>FS: uuid = randomUUID()
    FS->>LFS: createDirectory(files/<uuid>)
    FS->>TX: afterCompletion 콜백 등록 (트랜잭션 없으면 ERR_FILE_SAVE_INCORRECT_TRANSACTION)
    loop 파일마다 (seq = 1, 2, ...)
        FS->>FS: 확장자(file.imageTypes) + 이미지 시그니처 검사
        FS->>LFS: Files.write(files/<uuid>/<uuid>_<seq>)
        FS->>FMS: tb_file + tb_photo_file 저장
    end
    Note over TX: 커밋 실패/롤백 시 이번 요청에서 쓴 파일을 디스크에서 삭제
```

| 동작 | 메서드 | 규칙 |
|---|---|---|
| 새 그룹 업로드 | `upload` / `uploadPhoto` | 새 UUID, 순번 1부터. 장소 사진은 이미지 확장자 + 매직 바이트 검사 |
| 기존 그룹에 추가 | `update` / `updatePhoto` | UUID 형식 검사, 기존 최대 순번 + 1부터, **그룹 최신 파일의 업로더만** 가능 |
| 장소 사진 삭제 | `deletePlacePhoto` / `deletePlacePhotos` | 행 bulk 삭제 → **커밋 후** 디스크 삭제(롤백 시 유지, 실패는 로그만) |
| 일반 파일 삭제 | `delete(uuid, seqList)` | 파일별 업로더 검사 → 디스크 삭제 → 행 삭제 (커밋 전 디스크 삭제, 락 없음) |
| 다운로드 | `download(uuid, seqList, headers)` | 1개면 원본(`attachment`), 여러 개면 임시 ZIP |
| 이미지 표시 | `FileDownloadService.displayImage` | `inline`, 확장자/내용 기반 Content-Type |

- 클라이언트로 나가는 파일 예외 메시지에는 서버 경로나 IOException 메시지를 넣지 않고 로그로만 남긴다(2026-11-03 보강).
- 장소 수정(사진 추가)·삭제·사진 삭제는 장소 행 쓰기 락 안에서 실행되어 서로 직렬화된다.

## 예외 처리 구조

```mermaid
classDiagram
    RuntimeException <|-- PickPlaceException
    PickPlaceException <|-- AuthException
    PickPlaceException <|-- FileException
    PickPlaceException <|-- PlaceException
    class PickPlaceException {
      HttpStatus status
      String code  // ExceptionCode.name()
      String message
    }
    class ExceptionCode {
      <<enum>>
      HttpStatus status
      String korErrorMessage
    }
    PickPlaceException --> ExceptionCode
    AccessDeniedHandler <|.. JsonAccessDeniedHandler
    JsonAccessDeniedHandler --> ExceptionCode
```

- 의도적으로 던지는 예외는 모두 `PickPlaceException`을 상속한다. 코드 이름은 `ERR_<도메인>_<내용>` 규칙을 따른다.
- `GlobalExceptionHandler`가 `ApiResponse.error(code, message)`로 바꾼다. 요청 형식 오류(파라미터 누락·타입 불일치·multipart 파트 누락)도 `ERR_REQUEST_*` 코드로 바꾼다(#18).
- Security 필터 단계의 403은 `JsonAccessDeniedHandler`가, 401은 `HttpStatusEntryPoint`(빈 본문)가 처리한다.
- 성공 응답 메시지는 `SuccessCode` enum으로 관리하고 `ApiResponse.ok(...)` / `ApiResponse.created(location, ...)`로 만든다.

## 테스트 현황

2026-12-12 소스 기준: 테스트 클래스 37개, 테스트 메서드 375개(`@Test` 372 + `@ParameterizedTest` 3). PR #26 본문 기준 실행 건수 389건(매개변수 케이스 포함), Checkstyle 통과. 아래 개수는 `@Test`·`@ParameterizedTest` 어노테이션 수다.

| 영역 | 테스트 클래스 (개수) | 종류 |
|---|---|---|
| 파일 | `FileServiceTest`(39), `LocalFileStorageServiceTest`(6) | 단위 |
| 공통 | `ApiResponseTest`(3), `GlobalExceptionHandlerTest`(2), `UserInfoProviderTest`(6), `SessionCookiePropertiesTest`(3), `AdminAuthorizationTest`(9) | 단위·보안 설정 |
| 인증·프로필 | `AuthServiceTest`(5), `AuthControllerTest`(3), `AuthControllerApiTest`(7), `ProfileIntegrationTest`(11) | 단위·MockMvc·H2 통합 |
| 장소 도메인·DTO | `PlaceTest`(25), `PlaceStatusTest`(5), `PlaceReportTest`(3), `PlaceTagsTest`(9), `MapBoundTest`(5), `PlaceSearchConditionTest`(7), `PlaceRecommendationRequestTest`(8) | 단위 |
| 장소 컨트롤러 | `PlaceControllerTest`(40), `PlaceReactionControllerTest`(16), `PlaceRecommendationControllerTest`(9), `AdminPlaceControllerTest`(15) | MockMvc API 계약 |
| 장소 서비스 | `PlaceServiceTest`(29), `PlaceReactionServiceTest`(11), `PlaceReactionCommandServiceTest`(2), `PlaceDeletePhotoCleanupTest`(3) | 단위 |
| 추천 | `PlaceRecommendationServiceTest`(5), `PlaceRecommendationStrategyTest`(7), `RecommendationContextResolverTest`(7) | 단위 |
| H2 통합 | `PlaceDeleteIntegrationTest`(7), `PlaceDetailIntegrationTest`(5), `PlacePhotoDeleteIntegrationTest`(4), `PlaceTagSearchIntegrationTest`(14), `PlaceReactionIntegrationTest`(18), `PlaceRecommendationIntegrationTest`(12), `PlaceAdminIntegrationTest`(14) | 실DB(H2 MySQL 모드) |
| 컨텍스트 | `PickPlaceApiApplicationTests`(1) | localhost MySQL 필요 — 에이전트 검증에서 제외 |

- 2026-10-23판에서 지적한 "`PlaceController` MockMvc 테스트 없음"은 해소됐다.
- 동시성(락 대기·제약 위반 재판단)은 H2 `LOCK_TIMEOUT=500`으로 결정적으로 검증한다. InnoDB 동작과 다를 수 있다.

## 변경 이력

- 2026-10-23판: 인증 흐름(401만), 파일 저장 흐름, 예외 구조, 테스트 72개 표가 있었다. 403 처리, 노출 차단, 반응 동시성, 관리자 락 순서, 추천 전략 구조를 추가하고 테스트 표를 갱신했다.
