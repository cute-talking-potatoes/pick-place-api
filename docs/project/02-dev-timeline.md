# 02. 개발 타임라인

`git log --all`, `gh pr list --state all`, `gh issue list --state all`을 시간순으로 정리했다(2026-12-12 기준). 머지된 PR 6개(#10, #11, #13, #17, #22는 `main`, #16은 `feature/#14`), 열린 PR 3개(#23, #25, #26)가 있다.

## 브랜치 그래프

```mermaid
gitGraph
    commit id: "fe78acc Init 엔티티"
    commit id: "이슈 템플릿 x7"
    commit id: "530173b 공통 예외"
    commit id: "9b09f74 회원가입 #10"
    commit id: "e281986 파일 업로드 #11"
    commit id: "b592528 공통 응답 #13"
    commit id: "ff99896 장소·파일 보안 #17"
    commit id: "b430073 온보딩·프로필 #22" tag: "origin/main"
    branch "feature/issue-20"
    commit id: "ee066fe 장소 검색 목록"
    commit id: "690fb83 공개 리뷰"
    commit id: "895155e 계약 문서" tag: "PR #23"
    checkout "origin/main"
    branch "feature/#18"
    commit id: "4685bc3 /api/places"
    commit id: "dee2333 sign-up·camelCase"
    commit id: "d949c13 404·400 정리"
    commit id: "36c93fc devhub 업데이트"
    commit id: "e4648ec #18 결정 기록" tag: "PR #25"
    branch "feature/#14-recommend"
    commit id: "a04461e 태그·검색"
    commit id: "f9f69a1 좋아요·북마크·신고"
    commit id: "3e769f8 추천"
    commit id: "ea636ba 관리자 인가·403"
    commit id: "5b8f397 신고 검토·숨김·삭제"
    commit id: "2fb0ad6 #14 4단계 기록" tag: "PR #26"
```

- `origin/main`은 `b430073`(PR #22, 2026-12-09)이다. 로컬 `main`은 `b592528`에 멈춰 있어 갱신이 필요하다.
- PR #25(`feature/#18` → `main`)와 PR #26(`feature/#14-recommend` → `feature/#18`)은 쌓인 PR이다. #25가 머지되면 #26의 base가 `main`으로 바뀐다(PR #26 본문).
- 팀원 PR #23(`feature/issue-20` → `main`)은 `b430073` 위에서 갈라져 #25·#26과 독립이다. 함께 머지할 때 경로 충돌 정리와, #26과 겹치는 추천 API(`GET /api/places/recommendations`)·`tb_place_tag` 스키마 통합이 필요하다(→ [07](07-open-questions.md) Q27).
- 이 문서 작업 브랜치 `feature/#27`은 `feature/#14-recommend`(`2fb0ad6`) 위에 있다.

## 단계별 진행

### 1단계 — 기반 설계 (2026-03-08 ~ 04-12)

| 날짜 | 커밋 | 작성자 | 내용 |
|---|---|---|---|
| 03-08 | `fe78acc` | 박지혁 | 프로젝트 초기 세팅. **전체 도메인 JPA 엔티티를 한 번에 설계**(회원, 장소, 사진, 파일, 게시글, 채팅, 모임, 알림)와 공통 `BaseEntity`, Enum |
| 03-15 | `ec4ea42`~`906b5e7` | 박지혁 | GitHub 이슈 템플릿 3종 추가·수정 (커밋 7개) |
| 04-12 | `ae9832b` | 박지혁 | `application.properties` → `application.yml` |
| 04-12 | `327ce1c` | 박지혁 | `Double` 컬럼(위도·경도·평점)의 `precision` 어노테이션 수정 |
| 04-12 | `530173b` | 박지혁 | 공통 예외 `PickPlaceException` + `ExceptionCode`(`ERR_도메인_메시지` 규칙) |

### 2단계 — 인증과 공통 인프라 (2026-05-25 ~ 05-28)

| 날짜 | 커밋 / PR | 이슈 | 작성자 | 내용 |
|---|---|---|---|---|
| 05-25 | `9b09f74` / PR #10 | #8, #9 | 이나영 | **세션 기반 회원가입·로그인·로그아웃·내 정보**. 세션 복원 필터, CSRF 쿠키, `ApiResponse`, 전역 예외 처리, JPA Auditing |
| 05-27 | `e281986` / PR #11 | #1 | 박지혁 | **공통 파일 업로드 시스템**. UUID 그룹 + 순번 저장, 추가 업로드, 삭제, 단건/ZIP 다운로드, 확장자 화이트리스트, 소유자 검증 |
| 05-28 | `b592528` / PR #13 | #12 (Refs #9) | 이나영 | **공통 응답·예외 구조 개선**. `SuccessCode`, `PickPlaceException`이 HTTP 상태를 가짐, 실패 응답에 `code`, 기본 정책 `anyRequest().authenticated()` |

### 3단계 — 장소·지도 1차와 파일 보강 (2026-06-21 ~ 12-04, PR #17)

`feature/#14` → `fix/place-file-hardening` → `feature/place-detail` → `feature/place-photo-manage` 순서로 쌓인 커밋 11개를 PR #17 하나로 스쿼시 머지했다(`ff99896`, 2026-12-04).

| 시기 | 원래 작업 (task / PR) | 내용 |
|---|---|---|
| 06-23 ~ 07-05 | 이슈 #14 초기 커밋 | 장소 저장, `PlaceController`(지도 영역 조회 `POST /api/place/map`, 등록·수정·삭제, 사진 표시), 작성자 권한 검증, 테스트 페이지 |
| 07-02 ~ 07-03 | PR #16 (closes #15) | 파일 서비스 4분리(`FileService`·`LocalFileStorageService`·`FileMetadataService`·`FileDownloadService`), 트랜잭션 밖 저장 금지, 롤백 시 파일 삭제 |
| 10-23 | `devhub-smoke-baseline` | devhub 연결 점검, `docs/project/` 최초 작성(커밋 안 함) |
| 11-02 | (설정) | Checkstyle(네이버 컨벤션 v1.2 + 커스텀) 도입 |
| 11-03 | `issue14-cleanup` | 테스트 페이지·`PlacePageController`·`file-test.html` 삭제, `/files/` gitignore |
| 11-03 | `place-file-hardening` | 세션 쿠키 설정 위치 수정, 오류 응답에서 서버 경로 제거, 장소 사진 이미지 확장자·매직 바이트 검사, 장소 삭제 시 사진·파일 정리(커밋 후 디스크 삭제), 장소 행 `PESSIMISTIC_WRITE`, H2 통합 테스트 도입 |
| 11-03 | `place-detail-api` | 장소 상세 `GET /api/place/{plSrl}`(`isOwner`) |
| 11-03 | `place-photo-manage` | 등록 응답 `{ plSrl }`, 사진 개별 삭제 API |
| 12-02 | `pr17-review-fixes` | PR #17 리뷰(naayoung) 대응: 북마크·후기·사진이 참조하는 장소 삭제는 409 `ERR_PLACE_HAS_REFERENCES`, PATCH 빈 문자열은 값 삭제 |

### 4단계 — 온보딩·프로필 (2026-12-02 ~ 12-09, PR #22)

| 날짜 | 커밋 / PR | 이슈 | 작성자 | 내용 |
|---|---|---|---|---|
| 12-09 | `b430073` / PR #22 | #19 | 이나영 | **`/api/users/me` 프로필·온보딩·프로필 이미지 선택 API**. `tb_user_details` 확장, `tb_preference`, 인증 응답에 `onboardingCompleted`, 회원 행 잠금으로 첫 상세 생성 직렬화, `@DynamicUpdate`. 수동 SQL `docs/database/issue-19.sql`, 계약 문서 `docs/issue-19-onboarding-profile.md`. 통계·업로드 HTTP 경로는 남음 |

### 5단계 — RESTful 경로·camelCase 통일 (2026-12-10, PR #25, 이슈 #18, 머지 전)

| 날짜 | 커밋 | 내용 |
|---|---|---|
| 12-10 | `4685bc3` | 장소 API `/api/place` → `/api/places`, 등록 201 + `Location`, 지도 조회 `GET /api/places?swLat=...`, 사진 표시 `GET /api/places/{plSrl}/photos/{photoFileSrl}` |
| 12-10 | `dee2333` | 회원가입 `/api/auth/signup` → `/api/auth/sign-up`, 인증 JSON camelCase(`userId`, `passwordConfirm`) |
| 12-10 | `d949c13` | 장소·사진 없음 404, 경로 변수 타입 오류·필수 파라미터·multipart 파트 누락 공통 400 |
| 12-10 | `36c93fc` | devhub를 dev-agent-hub `05efcdf`로 업데이트 |
| 12-10 | `e4648ec` | 결정 기록·게이트 증거(`issue18-rest-api-v2`, HIGH, GATE PASSED, 테스트 194건) |

### 6단계 — 메인 지도 태그·검색, 반응, 추천, 관리자 (2026-12-10 ~ 12-12, PR #26, 이슈 #14, 머지 전)

| 날짜 | 커밋 | 단계 / task | 내용 |
|---|---|---|---|
| 12-10 | `3825755`, `a04461e`, `4ec05a5` | 1단계 `issue14-tags-search` | `tb_place_tag` 수동 SQL, 장소 태그 저장(`@ElementCollection`), 지도 조회 `keyword`·`tags` 필터, 응답 `tags` |
| 12-11 | `b31cac4`, `f9f69a1`, `34a58c0` | 2단계 `issue14-reactions` | `tb_place_like`·`tb_place_report`·북마크 UNIQUE 수동 SQL, 좋아요·북마크(PUT/DELETE 멱등), 신고(1인 1회), 내 북마크 목록, 상세 `likeCount`/`liked`/`bookmarked`, 장소 삭제 시 좋아요·처리된 신고 함께 삭제 |
| 12-11 | `3e769f8`, `836e176` | 3단계 `issue14-recommend` | `GET /api/places/recommendations`(LATEST/POPULAR/DISTANCE/TAGS), 추천 전략 인터페이스 + 방식별 빈 + EnumMap. 스키마 변경 없음 |
| 12-12 | `f5c8122`, `ea636ba`, `5b8f397`, `2fb0ad6` | 4단계 `issue14-admin` | `tb_place.pl_sts`·인덱스 수동 SQL, `/api/admin/**` ADMIN 전용, 403 공통 형식(`JsonAccessDeniedHandler`), 신고 목록·상세·처리, 장소 숨김·복구·정책 위반 삭제(논리 삭제), 비노출 장소 차단 |

네 단계 모두 HIGH, GATE PASSED(재시도 1·1·0·1회). PR #26 기준 최종 테스트 389건(실행 건수)이다.

### 7단계 — 진행 중 (2026-12-09 ~ 현재)

| 대상 | 작성자 | 상태 | 내용 |
|---|---|---|---|
| PR #23 (`feature/issue-20`) | 이나영 | 열림, 머지 전 | `GET /api/places/search`(검색·지역·태그 필터·정렬·페이지), `GET /api/places/recommendations`(저장 취향 일치 추천), `GET /api/places/{plSrl}/reviews`(공개 리뷰 페이지), 장소 태그 저장과 `issue-20-place-tag.sql`(12-14 추가, HEAD `483bc41`). `Related to #20` |
| PR #25 (`feature/#18`) | 박지혁 | 열림, 머지 전 | 위 5단계. `Closes #18` |
| PR #26 (`feature/#14-recommend`) | 박지혁 | 열림, 머지 전 | 위 6단계. `Closes #14` |
| 이슈 #24 | 박지혁 | 열림 | Spring Boot 의존성 보안 업데이트(trivy HIGH 26·CRITICAL 11). PR #26 본문은 관리자 보호가 의존하므로 **우선 처리**하라고 적음 |
| 이슈 #27 | 박지혁 | 열림 (이 문서 작업) | `docs/project/` 최신화, `project-context.md` 위험 경로 glob 정리 |

## 개발 순서 요약

```
엔티티 전체 설계 → 공통 예외 → 인증(세션/CSRF) → 공통 파일 저장소 → 공통 응답 규격
→ 장소 저장 → 파일 서비스 분리 → 지도·장소 CRUD·사진 표시 → 테스트 자산 정리 → 파일·장소 보안 보강
→ 장소 상세·사진 개별 삭제 → (PR #17 머지) → 온보딩·프로필(PR #22)
→ RESTful 경로·camelCase(#18) → 태그·검색 → 좋아요·북마크·신고 → 추천 → 관리자(#14)
```

패턴: **공통 기반을 먼저 만들고 그 위에 도메인 기능을 얹는다.** 공통 모듈 문제는 별도 이슈(#15, #18, #24)로 떼어 처리한다. #14는 한 PR 안에서 단계별 커밋(SQL → 기능 → 결정 기록)으로 나눴다.

## 이슈 번호 매핑

| 이슈 | 주제 | 관련 PR/커밋 | 상태 (GitHub 기준) |
|---|---|---|---|
| #1 | 공통 파일 업로드 | PR #11 | 닫힘 |
| #6 | OAuth2 소셜 로그인 | – | 열림, 미착수 |
| #8 | 회원가입 | PR #10 | 닫힘 |
| #9 | 인증 기능 진행 관리(상위 이슈) | PR #10, #13에서 Refs | 열림 (#6 남음) |
| #12 | 공통 응답/예외 개선 | PR #13 | 닫힘 |
| #14 | 메인 지도 및 장소 추천 | PR #17(일부), PR #26 | 열림, 체크리스트 전부 체크됨, PR #26 머지 시 닫힘 |
| #15 | 파일 서비스 수정 | PR #16 | 닫힘 |
| #18 | RESTful 경로·JSON camelCase | PR #25 | 열림, PR #25 머지 시 닫힘 |
| #19 | 온보딩·프로필 | PR #22 | 열림 (프로필 이미지 업로드 HTTP 경로·통계 남음) |
| #20 | 스팟리스트·장소상세·취향 추천 | PR #23 | 열림 |
| #21 | 친구·모임·채팅 | – | 열림, 미착수 |
| #24 | 의존성 보안 업데이트 | – | 열림 |
| #27 | 프로젝트 문서 최신화·위험 경로 정리 | (이 작업) | 열림 |

이슈 #2~#5, #7은 `gh issue list`에 나오지 않는다(PR 번호와 번호 공간을 공유한다). PR #10의 head 브랜치가 `feature/#2`인 것으로 보아 #2는 회원가입 관련이었을 가능성이 있다 **[확인 필요]**.

## 변경 이력

- 2026-10-23판은 `feature/#14` HEAD `b93eb05`와 미커밋 변경(테스트 페이지 허용, 주석 처리된 `FileController`, 미추적 `file-test.html`·`files/`)까지만 다뤘다. 그 미커밋 변경은 2026-11-03 `issue14-cleanup`에서 정리됐고 커밋들은 PR #17로 머지됐다.
