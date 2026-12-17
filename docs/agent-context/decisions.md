# 결정 기록

새 결정은 맨 위에 추가한다. 오케스트레이터는 작업을 마칠 때 주요 결정을 이 형식으로 기록한다.

## 2026-12-17 — PR #26 리뷰 대응: 관리자 신고 목록 페이지 경계 (pr26-review-paging)

- 배경: PR #26 리뷰(naayoung, 2026-12-16). `GET /api/admin/reports`의 오프셋 검사가 `page × size > Integer.MAX_VALUE`라 `page=2147483647&size=1`이 통과했고, Spring Data `Page.hasNext()`의 `page + 1`이 넘쳐 빈 목록에도 `hasNext=true`를 돌려줬다. 기존 컨트롤러 테스트가 이 값을 200으로 고정하고 있었다.
- 결정: 조건을 `>=`로 바꿔 같은 값도 400 `ERR_PLACE_INVALID_PAGE`로 막는다(PR #23과 같은 규칙). 단위 테스트 `AdminReportSearchConditionTest`를 추가하고 컨트롤러 테스트의 허용 경계를 `(MAX-1, 1)`로 옮겼다.
- 고려한 대안: page 상한을 따로 두기 — 다른 목록과 규칙이 달라져 기각.
- 영향과 후속 작업: 다른 page·size 검증 경로는 없다(추천은 page 0 고정, 북마크 목록은 페이지 없음). 같은 리뷰의 추천 API·`tb_place_tag` 스키마 충돌(#23)은 #26을 막지 않는 지적이라 코드 변경 없이 PR #28 문서(03·06·07 등)에 통합 과제로 적었다.
- 관련 task_id와 증거 경로: `pr26-review-paging` — `docs/agent-context/evidence/pr26-review-paging/` (LOW, H2 테스트 392건·Checkstyle·build 통과, Codex 교차 리뷰 지적 없음, F1 minor(PR #28 문서 문구) 해결, GATE: PASSED)

## 2026-12-12 — 이슈 #14 4단계: 관리자 신고 검토·장소 숨김·정책 위반 삭제 (issue14-admin)

- 배경: 이슈 #14 "관리자 기능" 항목과 "삭제·숨김 장소는 일반 사용자에게 노출되지 않아야 함" 비기능 요구.
- 결정:
  - 인가: `/api/admin/**` hasRole("ADMIN")(세션 필터가 DB 역할로 ROLE_* 부여), 권한 부족·CSRF 실패 403을 JsonAccessDeniedHandler로 공통 형식(ERR_AUTH_ACCESS_DENIED / ERR_AUTH_INVALID_CSRF).
  - 숨김·삭제는 tb_place.pl_sts(ACTIVE/HIDDEN/DELETED) 논리 삭제(사용자 선택: "상태 컬럼(논리 삭제)"). 비ACTIVE는 지도·추천·내 북마크 제외, 상세·반응·신고·작성자 수정·삭제 404(작성자 포함).
  - 신고 검토: 목록(상태별 최신순 페이지)·상세·처리(PENDING에서만), 숨김·삭제 시 해당 장소 PENDING 신고 자동 RESOLVED(사용자 선택: "목록·상세·처리"). 신고 접수 Location은 /api/admin/reports/{id}.
  - 락 순서는 모든 경로에서 장소 → 신고(숨김·삭제: 장소 쓰기 락, 신고 처리: 장소 공유 락 → 신고 쓰기 락)로 InnoDB 교착 방지.
- 고려한 대안: 관리자 삭제를 물리 삭제(신고 기록 소실로 기각), 장소별 신고 묶음 검토(사용자 기각), 추천 후보 상태 최신 재확인(Codex 지적, RR 일관 스냅샷이라 기각), 북마크 해제 공유 락(Codex 지적, 직렬화 가능한 결과라 기각).
- 영향과 후속 작업:
  - 배포 전 issue-14.sql 4단계 적용, 관리자 계정은 DB에서 user_role='ADMIN' 지정.
  - F5: Spring Security 7.0.3·Tomcat 11.0.18 인가 우회 계열 CVE — 새 관리자 보호가 의존하므로 #24를 우선 처리.
  - F2 minor: 신고 목록·최신순 추천 EXPLAIN을 실DB에서 확인(사후 조회 4·5).
  - 웹: CSRF 실패 403 본문 code로 재시도 분기 가능(웹 #6 nit 해소 재료).
- waive(사용자 승인, #14 범위): dependency-scan(#24), secrets-scan(오탐).
- 관련 task_id와 증거 경로: `issue14-admin` — `docs/agent-context/evidence/issue14-admin/` (HIGH, 재시도 1회, Codex cross-review 5건 중 3 확인·2 기각, db-review passed, user-approval approved, GATE: PASSED)

## 2026-12-11 — 이슈 #14 3단계: 추천 장소 목록과 추천 전략 구조 (issue14-recommend)

- 배경: 이슈 #14 "장소 추천" 항목. 비기능 요구 — 추천 방식이 AI 등으로 바뀌어도 장소 등록·조회·지도 탐색에 영향이 적어야 함.
- 결정:
  - `GET /api/places/recommendations?sort=LATEST|POPULAR|DISTANCE|TAGS&size=&lat=&lng=&tags=`, 응답 `data {appliedSort, places[]}`(마커 필드 + distanceKm·matchedTagCount, 미해당은 null).
  - 구조: `PlaceRecommendationStrategy` 인터페이스 + 방식별 Spring 빈 + EnumMap(누락·중복 시 기동 실패), 추천 전용 리포지토리, 순위 조회 → IN 로딩 → 기존 PlaceMarkerAssembler 2단계. 새 방식은 enum 값 + 빈 하나로 확장.
  - TAGS 기준: 요청 tags → 회원 온보딩 취향(PlaceTags 규칙 정규화) → 없으면 POPULAR 대체(사용자 선택: "내 취향 기반").
  - DISTANCE 기준: 요청 lat·lng → 회원 프로필 출발지 → 없으면 400(사용자 선택: "요청 좌표, 없으면 내 출발지"). DB에서 하버사인 중간값 정렬, km는 Java.
  - LATEST는 plSrl 내림차순(인덱스, 동률 없음), 모든 동률은 최신순.
- 고려한 대안: 서비스 내 switch 분기(확장 시 기존 코드 수정 필요해 기각), 후보 반경 축소 후 앱 계산(반경 추정·재조회 필요해 기각), createdAt 최신순(Codex 지적, 확인자 2명이 계약 허용·동등 역전으로 기각), 미해당 근거 필드 키 제거(Codex 지적, 계약 허용으로 기각).
- 영향과 후속 작업: 웹은 `data.places`를 읽어야 한다. 스키마 변경 없음. minor — 추천 쿼리 전체 스캔(규모 증가 시 bounding box·(pl_lat, pl_lng) 인덱스·좋아요 수 비정규화), MySQL 실행 미검증.
- waive(사용자 승인, #14 범위): dependency-scan(#24), secrets-scan(docs/project·evidence 오탐).
- 관련 task_id와 증거 경로: `issue14-recommend` — `docs/agent-context/evidence/issue14-recommend/` (HIGH, 재시도 0회, Codex cross-review 3건 모두 기각, user-approval approved, GATE: PASSED)

## 2026-12-11 — 이슈 #14 2단계: 장소 좋아요·북마크·신고 (issue14-reactions)

- 배경: 이슈 #14 "사용자 반응" 항목(좋아요, 북마크, 신고).
- 결정:
  - 좋아요 PUT/DELETE `/api/places/{plSrl}/like`(멱등, {liked, likeCount}), 북마크 PUT/DELETE `/bookmark`(멱등, 메모·평가 미사용) + `GET /api/users/me/bookmarks`(사용자 선택: "추가·해제·내 목록").
  - 신고 POST `/reports` {reason enum 이름 문자열, detail ≤500 코드 포인트}, 1인 1회 409, 본인 장소 403(사용자 선택: "사유 선택 + 상세, 1인 1회").
  - 장소 삭제: 좋아요·처리된 신고는 함께 삭제, PENDING 신고는 409 ERR_PLACE_HAS_PENDING_REPORTS(사용자 선택: "좋아요는 같이 삭제, 신고는 거부"). 북마크 등 참조 409가 먼저 검사된다.
  - 동시성: 반응 추가 시 장소 PESSIMISTIC_READ(MySQL for share), 제약 위반 시 새 트랜잭션에서 재판단 + 1회 재시도. 좋아요 취소는 잠금 읽기 → DELETE → 집계 순서로 RR 스냅샷이 삭제 뒤 생성.
  - 상세 응답 likeCount/liked/bookmarked, 지도 마커 likeCount(집계 1회).
- 고려한 대안: 좋아요·신고 모두 함께 삭제 또는 모두 409(사용자 기각), FK 위반을 404로만 변환(락 없이는 경합 시 500 가능해 공유 락 채택), 전역 Jackson으로 enum 숫자 차단(다른 API 영향으로 DTO 전용 역직렬화 채택).
- 영향과 후속 작업:
  - 배포 전 issue-14.sql 2단계 적용(북마크 중복·NULL·FK 규칙 사전 조회).
  - minor 남음: F15 좋아요 취소 회원 서브쿼리 락 범위(userSrl 사용 권장), F7 InnoDB 데드락·락 타임아웃 500, F3 rate limit 없음, F8 신고 Location의 GET 없음(관리자 단계).
  - 동시성은 H2로만 검증. MySQL Testcontainers 도입이 후속 과제.
- waive(사용자 승인, #14 범위): dependency-scan(#24), secrets-scan(docs/project·evidence 오탐).
- 관련 task_id와 증거 경로: `issue14-reactions` — `docs/agent-context/evidence/issue14-reactions/` (HIGH, 재시도 1회, Codex cross-review 6건 중 5 확인·1 기각, db-review passed, user-approval approved, GATE: PASSED)

## 2026-12-10 — 이슈 #14 1단계: 장소 태그 저장과 지도 검색어·태그 필터 (issue14-tags-search)

- 배경: 이슈 #14의 "장소 등록 시 태그 저장", "검색어 또는 태그로 필터링" 항목. 사용자가 #14 전 범위를 단계별 커밋으로 진행하기로 했다(태그·검색 → 좋아요·북마크·신고 → 추천 → 관리자).
- 결정:
  - 태그는 자유 태그 조인 테이블 tb_place_tag(@ElementCollection)로 저장(사용자 선택: "자유 태그 조인 테이블"). Prefer 참조는 그대로 둔다.
  - 규칙: strip, 영문 A~Z만 소문자, 빈 값·중복 제거, 각 1~20자, 최대 10개, 쉼표 금지(400 ERR_PLACE_INVALID_TAG). PATCH는 null=유지, []=삭제, 값=교체.
  - 지도 조회 keyword(plNm·plDesc LIKE, '!' 이스케이프, 1~50자, 공백만이면 무시)와 tags(OR, 반복 또는 쉼표 구분). 마커·상세 응답에 정렬된 tags.
  - 운영 스키마는 docs/database/issue-14.sql을 사람이 먼저 적용한다.
- 고려한 대안: Prefer를 태그 마스터로 쓰는 다대다(정해진 태그만 가능해 기각), 쉼표 태그를 MultiValueMap으로 보존(쉼표 금지가 더 단순해 기각), 공백 keyword 400(Codex 지적, 확인자 2명이 의도된 동작으로 기각).
- 영향과 후속 작업:
  - 배포 전 issue-14.sql 적용 필요(운영 `sql_require_primary_key` 확인).
  - minor F1: 앞 와일드카드 LIKE는 인덱스를 못 쓴다. 실DB `SHOW INDEX FROM tb_place`·`EXPLAIN` 확인 후 (pl_lat, pl_lng) 인덱스 검토.
  - 위험 경로의 `**/domain/**`이 설명 문장 안에 있어 glob으로 읽히지 않는다(바닥 LOW로 판정됨). project-context.md 위험 경로 정리 제안.
- waive(사용자 승인, #14 남은 단계까지 같은 원인이면 적용): dependency-scan(#24 기존 취약점), secrets-scan(커밋 안 된 docs/project/·evidence 오탐).
- 관련 task_id와 증거 경로: `issue14-tags-search` — `docs/agent-context/evidence/issue14-tags-search/` (HIGH, 재시도 1회, Codex cross-review, db-review passed, user-approval approved, GATE: PASSED)

## 2026-12-10 — 이슈 #18: RESTful 경로·JSON camelCase 통일 (issue18-rest-api-v2)

- 배경: 웹 연동 전에 API 형식을 한 규칙으로 정리(이슈 #18). 단수형 경로, 조회용 POST, 인증 DTO만 snake_case, 리소스 없음이 400인 상태였다.
- 결정:
  - 장소 API `/api/places`(생성 201 + Location), 지도 조회 `GET /api/places?swLat=&swLng=&neLat=&neLng=`, 사진 표시 `GET /api/places/{plSrl}/photos/{photoFileSrl}`(장소 범위 조회), 회원가입 `/api/auth/sign-up`.
  - JSON은 camelCase 유지(사용자 결정: snake_case 전환 검토 후 "camelCase 유지" 선택 — main의 장소·프로필 API와 웹 내부 코드가 이미 camelCase).
  - 장소·사진 없음 404, 경로 변수 타입 오류·필수 쿼리 파라미터·multipart `request` 파트 누락은 공통 형식 400(고정 메시지).
  - Codex 교차 리뷰 지적(pre-existing) F1·F2도 함께 수정: 디스크 원본 부재 사진은 404, multipart 파트 누락도 공통 400.
- 고려한 대안: JSON 전체 snake_case(프로필 API 계약까지 바뀌어 기각), 인증만 snake 유지(스타일 혼재로 기각).
- 영향과 후속 작업:
  - pick-place-web은 머지 후 `VITE_AUTH_CONTRACT=camelCase`로 전환해야 한다.
  - Spring Boot 4.0.3 의존성 취약점(F3) → 이슈 #24.
  - minor: 검증 실패·본문 파싱·IllegalArgument 400 응답에는 code 필드가 없다.
  - `PickPlaceApiApplicationTests`는 localhost MySQL을 써서 에이전트가 실행하지 않는다(H2 전환은 후속).
- waive(사용자 승인): dependency-scan(기존 의존성 취약점, #24), secrets-scan(테스트 fixture·커밋 안 된 docs/evidence 오탐).
- 관련 task_id와 증거 경로: `issue18-rest-api-v2` — `docs/agent-context/evidence/issue18-rest-api-v2/` (HIGH, 재시도 1회, Codex cross-review, user-approval approved, GATE: PASSED). 앞선 `rest-api-cleanup`(옛 브랜치 기준)·`issue18-rest-api`(구현 후 round 0이라 cross-review blocked)는 사용자 승인으로 abandon.

## 2026-12-02 — PR #17 리뷰 대응: 참조 있는 장소 삭제 거부, PATCH 빈 문자열 삭제 (pr17-review-fixes)

- 배경: PR #17 리뷰(naayoung) P2 두 건. 북마크가 연결된 장소 삭제가 FK 위반으로 롤백되고, 장소 수정에서 선택 항목을 빈 문자열로 보내도 기존 값이 남았다.
- 결정: 장소를 참조하는 tb_bookmark·tb_place_review·tb_photo가 있으면 삭제를 거부하고 409 `ERR_PLACE_HAS_REFERENCES`로 응답한다(사용자 결정, 확인은 장소 행 쓰기 락·작성자 권한 확인 뒤). PATCH는 null=변경 없음, 선택 항목 빈 문자열=값 삭제(null 저장), 장소명 빈 문자열=`ERR_PLACE_INVALID_TITLE`.
- 고려한 대안: 연관 데이터 함께 삭제(다른 사용자의 북마크·후기가 사라져 기각), 논리 삭제(스키마 변경 필요·HIGH, 추후 검토).
- 영향과 후속 작업: 프론트는 장소 삭제의 409를 처리해야 한다. minor 남음 — 컨트롤러 409 계약 테스트 없음(F1), 생성 시 빈 값은 ""·수정 시 null로 표현이 다름(F2).
- 관련 task_id와 증거 경로: `pr17-review-fixes` — `docs/agent-context/evidence/pr17-review-fixes/` (MEDIUM, GATE: PASSED, user-approval approved)

## 2026-11-03 — 장소 등록 응답 plSrl·사진 개별 삭제 API (place-photo-manage)

- 배경: 알려진 이슈 #8(등록 응답에 생성 ID 없음), #19(사진 개별 삭제 API 없음).
- 결정:
  - `POST /api/place` 응답 data를 `{ plSrl }`로 바꿨다. 하위 호환이다.
  - `DELETE /api/place/{plSrl}/photos/{photoFileSrl}`를 추가했다. 처리 순서는 장소 행 락 → 작성자 인가 → 해당 장소 소속 사진만 조회 → 행 bulk 삭제 → 커밋 후 디스크 삭제다.
  - 없는 사진과 다른 장소의 사진은 같은 응답(`ERR_PLACE_PHOTO_NOT_FOUND`)으로 구분하지 않는다.
  - 단건 삭제와 다건 삭제는 FileService의 공용 로직을 쓴다.
- 고려한 대안: photoFileSrl만으로 사진을 조회한 뒤 장소를 비교하기(IDOR 회귀 위험이 있어 쿼리에서 장소 범위로 조회하는 방식 채택).
- 영향과 후속 작업:
  - 사진 순서 변경 API는 아직 없다.
  - 일반 파일 삭제 `FileService.delete`는 락 없이 커밋 전에 디스크를 지운다(#17, 별도 이슈).
  - 같은 사진을 동시에 삭제하는 경우는 MySQL에서 검증하지 않았다(H2만).
- 관련 task_id와 증거 경로: `place-photo-manage` — `docs/agent-context/evidence/place-photo-manage/`(증거 폴더는 2026-12-12 정리로 삭제, 결과는 이 기록과 PR #17 참고)
  - HIGH, 재시도 없이 GATE PASSED, 테스트 148건
  - dependency-scan·sast는 사용자 승인으로 waive했다(의존성 변경 없음, 도구 없음).

## 2026-11-03 — 장소 상세 조회 API (place-detail-api)

- 배경: 지도 마커 클릭 후 보여줄 상세 화면용 API가 없었다.
- 결정:
  - `GET /api/place/{plSrl}`를 추가했다. 응답은 `PlaceDetailResponse`로, 장소 필드, 사진(오름차순), createdAt/updatedAt, isOwner를 담는다.
  - 작성자 user_id(createdBy)는 응답에 넣지 않고, 작성자인지 여부만 isOwner로 알린다.
  - readOnly 트랜잭션, 락 없음, 사진 JOIN FETCH 1회.
  - 없는 장소는 기존 `ERR_PLACE_NOT_FOUND`(400)를 유지했다.
- 고려한 대안: 작성자 아이디를 노출하기(개인정보 노출을 이유로 기각), 404로 바꾸기(Q8 미결이라 보류).
- 영향과 후속 작업:
  - 공개 범위(Q4)를 도입할 때 상세 조회와 지도 조회에 같은 필터를 적용해야 한다. 그러지 않으면 IDOR가 된다.
  - 경로 변수 타입 불일치(`/api/place/abc`)는 공통 에러 형식이 아니다(GlobalExceptionHandler 후속 과제).
  - 사진 정렬 테스트가 약하다(minor).
- 관련 task_id와 증거 경로: `place-detail-api` — `docs/agent-context/evidence/place-detail-api/`(증거 폴더는 2026-12-12 정리로 삭제, 결과는 이 기록과 PR #17 참고)
  - MEDIUM, GATE PASSED, 테스트 128건
  - api-contract-tests는 MockMvc 컨트롤러 테스트로 기록했다.
  - dependency-scan은 사용자 승인으로 waive했다(의존성 변경 없음, 도구 없음).

## 2026-11-03 — 장소·파일 보안·정합성 결함 수정 (place-file-hardening)

- 배경: 알려진 이슈 #1(세션 쿠키 설정 미적용), #3(장소 삭제 시 사진 미정리), #4(오류 응답에 서버 경로 노출), #5(사진 업로드 검증 부족).
- 결정:
  - 세션 설정을 최상위 `server.servlet.session.*`로 옮겼다.
  - FileException 메시지에서 경로·IOException을 빼고 로그로만 남긴다.
  - 장소 사진은 `file.imageTypes`(.jpg .jpeg .png .gif .webp, 대소문자 무시)와 매직 바이트로 검증한다.
  - 장소 삭제 시 사진·파일 행을 bulk 삭제하고 디스크 파일은 커밋 후에만 지운다.
  - 장소 수정·삭제는 장소 행을 PESSIMISTIC_WRITE로 잠근다.
  - 실DB 검증용으로 `testRuntimeOnly 'com.h2database:h2'`(2.4.240)를 추가했다.
- 고려한 대안: 동시성은 DB FK에 의존하기(DDL 미확인으로 기각), 통합 테스트는 Testcontainers(Docker 미기동, 사용자가 H2 선택).
- 영향과 후속 작업:
  - 사진 업로드에 새 오류 코드 `ERR_FILE_INVALID_IMAGE`가 생겼다.
  - 운영에서는 `SESSION_COOKIE_SECURE=true`가 필요하다.
  - 남은 minor 이슈:
    - 락 타임아웃 힌트가 없다(InnoDB 기본 50초 대기).
    - 수정 중 큰 업로드가 락을 오래 잡는다.
    - H2와 InnoDB는 동작이 다르다. MySQL Testcontainers는 후속 과제다.
    - Bookmark·Photo·PlaceReview가 장소를 참조하면 삭제가 실패할 수 있다.
    - polyglot 이미지를 막지 못한다.
- 관련 task_id와 증거 경로: `place-file-hardening` — `docs/agent-context/evidence/place-file-hardening/`(증거 폴더는 2026-12-12 정리로 삭제, 결과는 이 기록과 PR #17 참고)
  - HIGH, 재시도 1회
  - 1회차: FAILED. concurrency-review가 failed였고 important 2건(동시성, 실DB 미검증)이 나왔다.
  - 2회차: GATE PASSED. 테스트 116건이다.
  - waive(사용자 승인): api-contract-tests, dependency-scan, sast. 도구가 없어서다.

## 2026-11-03 — 이슈 #14 테스트 자산 정리

- 배경: `feature/#14`에 수동 테스트용 자산(Q16)이 남아 있어 `main`에 PR을 올리기 전에 정리가 필요했다.
- 결정(사용자 승인): `PlacePageController`·`static/test/place.html` 삭제, 미추적 `templates/file-test.html` 삭제, `FileController`의 주석 처리 테스트 코드와 `SecurityConfig`의 `/test/place` 허용은 커밋 상태로 되돌림, `/files/` 업로드 디렉토리를 `.gitignore`에 추가(디스크 파일은 유지).
- 고려한 대안: 프론트 연동 전까지 테스트 페이지 유지(사용자가 삭제 선택).
- 영향과 후속 작업: 지도 수동 테스트 페이지가 없어진다. 샌드박스에서 시작된 Gradle 데몬이 `.gradle` 잠금 파일 쓰기를 막아 검사가 환경 문제로 실패했고, `--no-daemon`으로 다시 실행해 통과했다.
- 관련 task_id와 증거 경로: `issue14-cleanup` — `docs/agent-context/evidence/issue14-cleanup/`(증거 폴더는 2026-12-12 정리로 삭제, 결과는 이 기록과 PR #17 참고) (LOW, unit-tests·lint·build passed, GATE: PASSED)

## 2026-11-03 — devhub를 hub 최신(e307d5f)으로 업데이트

- 배경: `devhub status`가 `external_skills must be <plugin>:<skill>` 오류로 실패했다. 설치된 devhub CLI는 hub `3ae5e1a`부터 생긴 `superpowers:<이름>` 형식을 요구하는데, `hub.lock`은 그 이전 `ed3e189`에 고정되어 예전 형식(`test-driven-development`)의 에이전트 정의를 읽고 있었다.
- 결정: `devhub update --latest` → `devhub sync`로 `e307d5f`에 맞췄다. 생성 파일(CLAUDE.md, AGENTS.md, `.claude/`, `.codex/`, `.agents/`)을 바꿨고 overlay는 비어 있어 덮어쓴 수정은 없다.
- 고려한 대안: hub 저장소를 직접 고치기(원격 main에 이미 수정이 있어 불필요).
- 영향과 후속 작업: 플러그인 Skill이 선택적 보조로 표시되고, `docs/agent-context/gate-policy.json`으로 `lint`·`integration-tests`·`api-contract-tests`를 해당 없음으로 선언할 수 있게 됐다(사용자만 작성). `.devhub/hub.lock` 변경은 커밋 대상이다. 로컬 hub 클론(`~/.devhub/hub`)은 원격보다 4커밋 뒤처져 있다(devhub는 스냅샷을 쓰므로 동작에는 영향 없음).
- 관련 task_id와 증거 경로: 없음(설정 작업, `devhub status` → `clean`)

## 2026-11-02 — 린트 도입: Checkstyle(네이버 컨벤션 v1.2 + 커스텀)

- 배경: 린트 도구가 없어 모든 작업의 품질 게이트가 `lint` UNVERIFIED에서 멈췄다(Q20). IntelliJ에는 네이버 코딩 컨벤션 v1.2 스킴(들여쓰기 공백 4칸)이 설정되어 있었지만 터미널·에이전트에서는 검사할 수 없었다.
- 결정: Gradle `checkstyle` 플러그인(10.21.2)과 네이버 공식 규칙(`naver/hackday-conventions-java`)을 `config/checkstyle/`에 두고 `maxWarnings = 0`으로 강제한다. 커스텀: 탭 대신 공백 4칸, enum의 닫는 `;` 단독 줄 허용, `UUID` 약어 허용, test 코드의 한글 메서드명 허용. 기존 코드는 import를 네이버 순서로 재정렬하고 `static final` 순서·120자 초과·파일 끝 줄바꿈을 고쳤다(로직 변경 없음).
- 고려한 대안: gate-policy.json으로 lint를 n/a 선언(사용자가 보류), 현재 import 순서에 규칙을 맞추기(IntelliJ 스킴과 어긋나 기각), 한글 테스트명을 영문으로 변경(86곳 수정 부담으로 기각).
- 영향과 후속 작업: `./gradlew build`가 린트 위반에서 실패한다. IntelliJ CheckStyle-IDEA 플러그인의 규칙도 같은 파일로 바꿔야 IDE와 검사 기준이 일치한다.
- 관련 task_id와 증거 경로: 없음(설정 작업, `./gradlew checkstyleMain checkstyleTest` 경고 0건, `./gradlew build` 통과·테스트 72/72)

## 2026-10-23 — 프로젝트 문서화(docs/project/) 및 devhub 연결 점검

- 배경: 사용자 요청으로 커밋·코드 기반 개발 현황, API 명세 문서화와 devhub 에이전트 동작 점검을 수행.
- 결정: 사람용 문서는 `docs/project/`(01~08)에 두고, 에이전트 운영 기록은 이 디렉토리에 유지한다. 코드는 수정하지 않았다(문서만 작성, LOW·직접 처리).
- 고려한 대안: Claude Docs 등 외부 문서 — 사용자가 저장소 `docs/` 하위를 지정해 채택하지 않음.
- 영향과 후속 작업: 발견한 이슈는 `docs/project/06-known-issues-and-todos.md`, 미결 질문은 `07-open-questions.md`. 린트 도구 부재로 모든 작업의 게이트가 `lint` UNVERIFIED가 됨(Q20).
- 관련 task_id와 증거 경로: `devhub-smoke-baseline` — `docs/agent-context/evidence/devhub-smoke-baseline/`(증거 폴더는 2026-12-12 정리로 삭제, 결과는 이 기록과 PR #17 참고) (unit-tests 72/72 passed, build passed, GATE: UNVERIFIED — lint missing, waive 안 함)

## YYYY-MM-DD — <결정 제목>

- 배경:
- 결정:
- 고려한 대안:
- 영향과 후속 작업:
- 관련 task_id와 증거 경로:
