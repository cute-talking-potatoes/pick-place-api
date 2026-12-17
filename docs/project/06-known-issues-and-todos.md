# 06. 알려진 이슈와 TODO

> 기준: `feature/#14-recommend` HEAD `2fb0ad6` (2026-12-12, PR #25·#26 머지 전)

코드, `docs/agent-context/decisions.md`의 "영향과 후속 작업", PR #17·#22·#23·#25·#26 본문에서 모은 남은 문제다. **이 문서 작업에서 코드는 고치지 않았다.** 우선순위는 제안이며, 고칠지와 어떻게 고칠지는 팀이 정한다. [미검증] 항목은 실행해서 확인하지 않은 추정이다.

## 🔴 우선 처리 권장

| # | 위치 | 문제 | 영향 / 출처 |
|---|---|---|---|
| 1 | `build.gradle` (Spring Boot 4.0.3) | 의존성 취약점 37건(trivy HIGH 26·CRITICAL 11). Spring Security 7.0.3·Tomcat 11.0.18에 **인가 우회 계열 CVE**가 있다 | 새 `/api/admin/**` 보호가 이 계층에 의존한다. **이슈 #24**, PR #26 본문 "#24 우선". #18·#14 게이트에서 사용자 승인으로 waive |
| 2 | 운영 배포 절차 | `ddl-auto: none`이라 `docs/database/issue-19.sql`·`issue-14.sql`(1~4단계)을 앱 배포 전에 사람이 먼저 적용해야 한다. 적용하지 않으면 `pl_sts` 등 매핑 컬럼이 없어 장소 조회가 실패한다 | PR #26 "배포 전 필수". SQL은 운영 DB에 실행된 적 없음 |
| 3 | 관리자 계정 | 관리자 지정 API가 없다. DB에서 `tb_user.user_role = 'ADMIN'`으로 직접 바꿔야 한다 | PR #26 본문 |
| 4 | `chat/domain/entity/Friend.java` | `frdSts` 필드 타입이 `FriendStatus`가 아니라 JPA의 `FetchType`이다 | 친구 상태를 저장할 수 없다. #21 착수 시 반드시 수정 |
| 5 | `application.yml` | DB 접속 계정·비밀번호가 평문으로 커밋되어 있다 | 로컬 전용 값이라도 운영 분리 시 환경변수로 옮겨야 한다 |
| 6 | `PhotoFile.place` | `@JoinColumn`이 없어 FK 컬럼명이 Hibernate 기본값(`place_pl_srl`)이다. 다른 테이블은 `pl_srl` | 실제 MySQL 컬럼명과 다르면 사진 조회·삭제가 실패한다. PR #17 리뷰 요청 P1 "후속 PR에서 수정 예정" **[확인 필요: 실제 DDL]** |

## 🟡 후속 작업 (decisions.md·PR 본문의 남은 항목)

| # | 내용 | 출처 |
|---|---|---|
| 7 | **MySQL Testcontainers 도입.** 반응 공유 락·제약 위반 재판단, 관리자 락 순서, 프로필 회원 행 잠금, 사진 동시 삭제가 모두 H2로만 검증됐다. H2와 InnoDB는 락·스냅샷 동작이 다르다 | place-file-hardening, place-photo-manage, issue14-reactions, issue14-admin, PR #22 |
| 8 | **실DB `EXPLAIN` 확인.** 태그·검색어 LIKE(앞 와일드카드라 인덱스 불가), 관리자 신고 목록(`idx_place_report_sts_srl`, 사후 조회 4), 최신순 추천(PK 역순, 사후 조회 5), 지도 조회(`idx_place_sts_lat_lng`, 사후 조회 3) | issue14-tags-search F1, issue14-admin F2, `issue-14.sql` |
| 9 | **추천 쿼리 확장성.** 순위 쿼리가 ACTIVE 장소 전체를 스캔·집계한다(POPULAR·TAGS는 좋아요 조인 GROUP BY, DISTANCE는 전 행 삼각함수). 규모가 커지면 bounding box 사전 필터·`(pl_lat, pl_lng)` 인덱스·좋아요 수 비정규화·캐시 검토 | issue14-recommend minor |
| 10 | **rate limit 없음.** 좋아요·북마크·신고 API를 반복 호출해도 막지 않는다 | issue14-reactions F3 |
| 11 | **InnoDB 데드락·락 타임아웃 시 500.** 공통 응답 형식이 아니고, 락 타임아웃 힌트가 없어 InnoDB 기본 50초를 기다린다. 장소 수정 중 큰 업로드가 장소 쓰기 락을 오래 잡는다 | issue14-reactions F7, place-file-hardening |
| 12 | 좋아요 취소의 회원 서브쿼리 락 범위. `deleteByPlaceAndUserId`가 `userId` 서브쿼리를 쓰는데 `userSrl` 사용이 권장됐다 | issue14-reactions F15 |
| 13 | **`PickPlaceApiApplicationTests`가 localhost MySQL을 쓴다.** 별도 테스트 설정 없이 `application.yml`을 읽어 로컬 MySQL이 없으면 실패하고, 에이전트 검증에서 제외된다. H2 전환이 후속 과제 | issue18-rest-api-v2, PR #25 |
| 14 | 검증 실패·본문 파싱·`IllegalArgumentException` 400 응답에는 `code` 필드가 없다(메시지만) | issue18-rest-api-v2 minor, PR #25 |
| 15 | 프로필 이미지 **업로드·표시 HTTP 경로 없음.** `FileController`가 비어 있어 웹에서 업로드부터 표시까지 연결할 수 없다. USER 업로드 허용 확장자(`file.fileTypes`)에는 gif/webp가 없고 내용 검사도 없다 | 이슈 #19, PR #22, `docs/issue-19-onboarding-profile.md` |
| 16 | 프로필 통계 항목·집계 기준 미정(방문기록·북마크 등 연동 필요) | 이슈 #19 |
| 17 | 웹 연동: PR #25 머지 후 pick-place-web을 `VITE_AUTH_CONTRACT=camelCase`로 전환, 장소 화면 새 경로 적용. PR #26 머지 후 추천은 `data.places`, 신고 `Location`은 `/api/admin/reports/{id}`, CSRF 403은 `code`로 분기 | PR #25·#26 본문 |
| 18 | **팀원 PR #23과의 정합(#23 머지 전 필수).** ① 추천 API 통합: #26과 #23이 같은 `GET /api/places/recommendations`를 다른 응답(`places`·`appliedSort` / `items`·`reason`)으로 제공 ② `tb_place_tag` DDL·JPA 매핑 통합: #26 `(pl_srl, tag_nm)` vs #23 `(pl_srl, preference_category, preference_type)`, 적용된 쪽이 있으면 데이터 이전 절차 포함 ③ 태그 필터 입력(`tags` vs `background`·`timeSlot`·`style`) ④ 사진 URL(`/api/place/photos/...` → `/api/places/{plSrl}/photos/...`) ⑤ 검색·추천·리뷰에 `pl_sts` 필터 ⑥ 페이지 응답 키(`items`/`places`/`content`/`reports`) 통일 | 코드 비교(→ [03](03-api-spec.md#미머지-pr의-api)) |
| 19 | 장소 삭제 409(`ERR_PLACE_HAS_REFERENCES`)의 컨트롤러 계약 테스트가 없다(서비스·통합 테스트에는 있음). 생성 시 빈 선택 항목은 `""`, 수정 시 `null`로 표현이 다르다 | pr17-review-fixes F1·F2 |
| 20 | 사진 순서 변경 API 없음. 장소 수정으로 사진을 추가할 때마다 새 UUID 그룹이 생긴다 | place-photo-manage |
| 21 | 일반 파일 삭제 `FileService.delete`는 락 없이 커밋 **전에** 디스크를 지운다(DB 롤백 시 파일 복구 안 됨). 장소 사진 삭제는 커밋 후 삭제로 바뀌었다 | place-photo-manage |
| 22 | polyglot 이미지(이미지 시그니처를 가진 다른 형식 파일)는 막지 못한다 | place-file-hardening |
| 23 | `PlaceReview`·`Photo`가 장소를 참조하면 작성자 삭제는 409로 거부된다. 논리 삭제(`pl_sts`)가 생겼으므로 작성자 삭제 정책 재검토 여지 | pr17-review-fixes, issue14-admin |
| 24 | 공개 범위(PRIVATE/FRIENDS/PUBLIC)가 장소·사진에 없다. 로그인한 사용자면 누구나 ACTIVE 장소의 사진을 볼 수 있다 | 이슈 #20, place-detail-api |

## 🔵 API·설계·코드 정리 후보

| # | 위치 | 내용 |
|---|---|---|
| 25 | `ExceptionCode` | 파일 계열은 서버 I/O 실패까지 전부 400이다(보통 500). 장소·사진 없음은 #18에서 404로 바뀌었다 |
| 26 | `GET /api/places` | 결과 개수 제한·페이지네이션이 없다. 넓은 영역을 조회하면 전체 장소와 사진이 한 번에 나간다 |
| 27 | `PlaceService` 권한 | 작성자 판별을 감사 필드 `created_by`(user_id 문자열)로 한다. 작성자 FK(`user_srl`)를 두는 편이 명확하다 |
| 28 | `FileService.getFileSequence` | 그룹에 파일을 추가할 때 **가장 큰 순번 파일의 업로더만** 확인한다 |
| 29 | `FileService.saveFile` | `FileMetadata.create(..., FileType.USER)`로 고정되어 사진도 USER로 기록된다. `FileType`이 실제로 쓰이지 않는다 |
| 30 | CORS | `cors(withDefaults())`이지만 설정 빈이 없다. 프론트를 다른 도메인에 두면 막힌다 |
| 31 | `Post.postStl`, `PostLike.postStl`, `CommentLike.cmtLikeStl` | `Srl` 오타(`Stl`). 컬럼명은 맞고 필드명만 틀렸다 |
| 32 | `Friend.frdNm` | `@Column`이 없어 기본 이름 `frd_nm`에 의존한다 |
| 33 | `application.yml` | `com.mysql.jdbc.Driver`는 구 드라이버 이름이다(`com.mysql.cj.jdbc.Driver` 권장) |
| 34 | `UserRepository`, `UserDetailsRepository` | `user/domain/repository`에 있다. 다른 도메인은 `<도메인>/repository` |
| 35 | 의존성 | `spring-boot-starter-security-oauth2-client`가 있지만 OAuth2 로그인(#6)은 아직 구현되지 않았다 |
| 36 | `Prefer`·`PreferLike` | 장소 태그(`tb_place_tag`)·회원 취향(`tb_preference`)이 따로 구현되어 쓰이지 않는다. `Place.prefer` FK도 비어 있다 |
| 37 | `docs/agent-context/project-context.md` | 위험 경로 glob이 프로젝트 기준 전체 경로가 아니었다(이슈 #27에서 정리 중, 이 문서 범위 밖) |

## 코드 안의 TODO

| 파일 | 내용 |
|---|---|
| `place/dto/PlaceMarkerResponse.java` | 취향 추가 필요 (2026-07-02). 좋아요 수는 #14에서 추가됨 |
| `place/service/PlaceService.java` | 더티체킹으로 업데이트가 반영되는지 확인 (2026-07-02). H2 통합 테스트가 생겼지만 TODO 주석은 남아 있다 |
| `place/domain/entity/Place.java` | 취향(`prefer`) 설정 추가 / 장소명 글자수 검증 위치 결정 |
| `photo/domain/entity/Photo.java` | `Photo` 엔티티가 필요한가? `PhotoFile`로 충분하지 않은가 (2026-06-23) |
| `application.yml` | `ddl-auto`가 항상 `none`인지 확인 |
| `place/domain/entity/PlaceReview.java` | `pl_review_sts` 용도 불명, enum 전환 검토(PR #23은 `'ACTIVE'` 문자열로 필터) |

## 다음 작업 후보 (흐름상 자연스러운 순서)

1. PR #25 → PR #26 순서로 머지, 배포 전 수동 SQL 적용(→ [01](01-overview.md#로컬-실행))
2. 이슈 #24 의존성 보안 업데이트(관리자 보호와 직결)
3. PR #23과 추천 API·`tb_place_tag` 스키마 통합, 경로·상태 필터 정합 후 머지(→ 18번)
4. `PhotoFile.place` `@JoinColumn` 정리, `PickPlaceApiApplicationTests` H2 전환
5. MySQL Testcontainers로 락·제약 경합 재검증, 실DB EXPLAIN 확인
6. 공통 파일 업로드 HTTP API(프로필 이미지 연동, #19)
7. 이후: OAuth2(#6), 친구·모임·채팅(#21), 게시판·알림 (이슈·담당 경계 기준)

실제 우선순위는 [07-open-questions.md](07-open-questions.md)에서 확인이 필요하다.

## 해결된 항목 (2026-10-23판 기준)

| 옛 # | 내용 | 해결 |
|---|---|---|
| 1 | `server.servlet.session.*`가 `spring:` 아래라 쿠키 설정 미적용 | 최상위로 이동, `SessionCookiePropertiesTest` (place-file-hardening, PR #17) |
| 3 | 장소 삭제 시 사진·파일 미정리 | 행 bulk 삭제 + 커밋 후 디스크 삭제 (place-file-hardening) |
| 4 | 오류 응답에 서버 경로·IOException 노출 | 메시지에서 제거, 로그로만 (place-file-hardening) |
| 5 | 장소 사진이 공통 화이트리스트(.txt/.pdf 등) 사용 | `file.imageTypes` + 매직 바이트 검사, `ERR_FILE_INVALID_IMAGE` (place-file-hardening) |
| 7 | `ERR_PLACE_NOT_FOUND`가 400 | 404로 변경 (#18). 파일 계열 400은 남음(#25) |
| 8 | 등록 응답에 `plSrl` 없음 | `{ plSrl }` + 201 `Location` (place-photo-manage, #18) |
| 9 | 수정 시 설명·주소를 비울 수 없음 | 빈 문자열이면 null로 삭제 (pr17-review-fixes) |
| 10 | 지도 조회가 POST | `GET /api/places?...` (#18). 개수 제한 없음은 남음(#26) |
| 11 | `MapBound` 역직렬화 오류가 공통 형식이 아님 | 쿼리 파라미터 + 공통 400 (#18) |
| 12 | 사진 순차 ID로 모든 사진 조회, 에러 메시지가 "장소" | 장소 범위 조회·`ERR_PLACE_PHOTO_NOT_FOUND` (#18). 공개 범위 없음은 남음(#24) |
| 13 | 인증 snake_case / 장소 camelCase 혼재 | 전부 camelCase (#18) |
| 19 | 사진 개별 삭제 API 없음 | `DELETE /api/places/{plSrl}/photos/{photoFileSrl}` (place-photo-manage). 순서 변경은 남음(#20) |
| 26 | 테스트 자산(테스트 페이지, 주석 처리 `FileController`, `file-test.html`, `files/`) | 삭제·되돌림·gitignore (issue14-cleanup) |
| 27 | `PlaceController` MockMvc 테스트 없음 | `PlaceControllerTest` 등 컨트롤러 테스트 4개 추가 |
| – | 장소 삭제 시 북마크·후기 FK로 500 | 409 `ERR_PLACE_HAS_REFERENCES` (pr17-review-fixes) |
| – | CSRF 403 본문 형식 미검증 | `JsonAccessDeniedHandler`로 공통 형식 `ERR_AUTH_INVALID_CSRF` (issue14-admin) |
| – | 린트 도구 없음(옛 Q20) | Checkstyle 도입 (2026-11-02) |
