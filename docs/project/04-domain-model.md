# 04. 도메인 모델

> 기준: `feature/#14-recommend` HEAD `2fb0ad6` (2026-12-12, PR #25·#26 머지 전)

엔티티 24개(`PlaceLike`, `PlaceReport` 추가) + 값 컬렉션 2개(`tb_place_tag`, `tb_preference`). 엔티티는 모두 `BaseEntity`를 상속해 감사 컬럼 4개를 가진다.

| 감사 컬럼 | 타입 | 채우는 주체 |
|---|---|---|
| `created_by` | varchar | `SpringSecurityAuditorAware` — 로그인 사용자의 `user_id`. 비로그인(회원가입)이면 null |
| `updated_by` | varchar | 같음 |
| `created_at` | DATETIME | `@CreatedDate` |
| `updated_at` | DATETIME | `@LastModifiedDate` |

> `created_by`는 FK가 아닌 기록용 문자열이지만, **장소 수정·삭제·사진 삭제 권한, 상세의 `isOwner`, 본인 장소 신고 금지 판단에 쓰인다**(`PlaceService`, `PlaceReactionCommandService`).

PK 이름 규칙은 `<약어>_srl`(serial), 테이블 이름은 `tb_<이름>`이다. 스키마는 `ddl-auto: none`이라 엔티티와 별도로 `docs/database/*.sql`을 사람이 적용한다.

## 구현 상태 범례

- 🟢 API까지 구현
- 🟡 서비스/리포지토리에서 사용 중 (외부 API 없음)
- ⚪ 엔티티만 있음

## ERD

```mermaid
erDiagram
    tb_user ||--o| tb_user_details : has
    tb_user_details ||--o{ tb_preference : "취향(값 컬렉션)"
    tb_user ||--o{ tb_bookmark : bookmarks
    tb_user ||--o{ tb_place_like : likes
    tb_user ||--o{ tb_place_report : reports
    tb_user ||--o{ tb_file : uploads
    tb_user ||--o{ tb_user_file : owns
    tb_user ||--o{ tb_photo_file : uploads
    tb_user ||--o{ tb_photo : owns
    tb_user ||--o{ tb_place_review : writes
    tb_user ||--o{ tb_prefer_like : likes
    tb_user ||--o{ tb_post : writes
    tb_user ||--o{ tb_comment : writes
    tb_user ||--o{ tb_meeting : hosts
    tb_user ||--o{ tb_meeting_details : joins
    tb_user ||--o{ tb_chatroom : creates
    tb_user ||--o{ tb_chat_user : joins
    tb_user ||--o{ tb_friend : "user / friend"
    tb_user ||--o{ tb_alert : receives

    tb_prefer ||--o{ tb_place : categorizes
    tb_prefer ||--o{ tb_prefer_like : liked
    tb_place ||--o{ tb_place_tag : "태그(값 컬렉션)"
    tb_place ||--o{ tb_place_like : liked
    tb_place ||--o{ tb_place_report : reported
    tb_place ||--o{ tb_photo_file : has
    tb_place ||--o{ tb_photo : has
    tb_place ||--o{ tb_place_review : reviewed
    tb_place ||--o{ tb_bookmark : bookmarked

    tb_file ||--o{ tb_user_file : "linked as"
    tb_file ||--o{ tb_photo_file : "linked as"

    tb_post ||--o{ tb_comment : has
    tb_post ||--o{ tb_post_like : liked
    tb_comment ||--o{ tb_comment : "parent"
    tb_comment ||--o{ tb_comment_like : liked

    tb_meeting ||--o{ tb_meeting_details : members
    tb_chatroom ||--o{ tb_chat_user : members
    tb_chatroom ||--o{ tb_chat_message : messages
    tb_user ||--o{ tb_chat_message : sends
```

`tb_user_details.profile_file_srl`은 `tb_file`을 가리키지만 FK가 없는 느슨한 참조다(공통 파일 삭제가 막히지 않게, `docs/issue-19-onboarding-profile.md`).

## 회원 (`user`)

### 🟢 `User` — `tb_user`

| 컬럼 | 필드 | 타입 | 설명 |
|---|---|---|---|
| `user_srl` | `userSrl` | BIGINT PK | |
| `user_id` | `userId` | varchar(50) | 로그인 아이디. 영문 소문자+숫자 |
| `email` | `email` | varchar | 소문자 저장 |
| `password` | `password` | varchar | BCrypt 해시 |
| `nickname` | `nickname` | varchar(50) | 프로필(U2)에서 변경 가능 |
| `user_role` | `userRole` | enum `UserRole` | `USER`, `ADMIN`. 관리자 지정은 DB에서 직접 |
| `last_login_at` | `lastLoginAt` | DATETIME | 로그인 시 갱신 |
| `onboarding_completed` | `onboardingCompleted` | BOOLEAN NOT NULL DEFAULT FALSE | 온보딩 완료 여부 (#22, `issue-19.sql`) |

- 생성은 `User.createLocalUser(...)` 팩토리로만 한다(아이디·닉네임 규칙을 엔티티에서 한 번 더 검사).
- `@DynamicUpdate`로 바뀐 컬럼만 UPDATE한다(로그인 시각 갱신과 프로필 수정이 서로 덮어쓰지 않게, PR #22).
- `user_id`·`email`에 DB unique 제약이 있는지는 코드·SQL로 알 수 없다 **[확인 필요]**. 애플리케이션은 가입 전에 중복을 조회한다.

### 🟢 `UserDetails` — `tb_user_details` (#22)

| 컬럼 | 필드 | 타입 | 설명 |
|---|---|---|---|
| `user_dtl_srl` | `userDtlSrl` | BIGINT PK | |
| `user_srl` | `user` | BIGINT NOT NULL, UNIQUE(`uk_user_details_user`) | 회원당 최대 1건 |
| `preferred_transport` | `preferredTransport` | enum `PreferredTransport` (STRING, 100) | `WALK`, `PUBLIC_TRANSIT`, `CAR`, `BICYCLE` |
| `start_point` | `startPoint` | varchar(255) | 출발지 주소 |
| `start_cd` | `startCd` | varchar(10) | 출발지 우편번호 (API 필드명은 `startCode`) |
| `latitude` | `latitude` | DECIMAL(10,7) | 출발지 위도 — 거리순 추천 기본 좌표 |
| `longitude` | `longitude` | DECIMAL(10,7) | 출발지 경도 |
| `profile_file_srl` | `profileFileSrl` | BIGINT, FK 없음 | 선택한 프로필 이미지 파일 |

### 🟢 `Preference` (값 컬렉션) — `tb_preference` (#22)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `user_details_srl` | BIGINT NOT NULL FK → `tb_user_details.user_dtl_srl` | 소유 회원 상세 |
| `preference_category` | varchar(20) | `PreferenceCategory`: `BACKGROUND`, `TIME_SLOT`, `STYLE`, `MOOD` |
| `preference_type` | varchar(40) `utf8mb4_bin` | 선택값(자유 문자열) |

UNIQUE(`user_details_srl`, `preference_category`, `preference_type`). 별도 PK 없음. 장소 도메인의 `Prefer`와는 별개 구조다. 값은 태그 추천(`sort=TAGS`)의 기본 기준 태그로 쓰인다.

### 🟢 `Bookmark` — `tb_bookmark`

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `bmk_srl` | BIGINT PK | |
| `user_srl` | BIGINT **NOT NULL** | #14 2단계에서 NOT NULL로 변경 |
| `pl_srl` | BIGINT **NOT NULL** | 같음 |
| `bmk_memo` | TEXT | 미사용 |
| `bmk_rating` | DOUBLE | 미사용 |

UNIQUE `uk_bookmark_place_user(pl_srl, user_srl)`, 인덱스 `idx_bookmark_user(user_srl)`(조건부 생성, `issue-14.sql`). 북마크가 있는 장소는 작성자가 삭제할 수 없다(409).

## 장소 (`place`)

### 🟢 `Place` — `tb_place`

| 컬럼 | 필드 | 타입 | 설명 |
|---|---|---|---|
| `pl_srl` | `plSrl` | BIGINT PK | IDENTITY. 최신순 정렬 기준 |
| `pref_srl` | `prefer` | FK → `tb_prefer` | 아직 설정하지 않음(TODO). 태그는 `tb_place_tag`로 따로 구현 |
| `pl_nm` | `plNm` | varchar | 장소 이름 (필수) |
| `pl_desc` | `plDesc` | varchar | 설명 |
| `pl_addr1` | `plAddr1` | varchar | 기본 주소 |
| `pl_addr2` | `plAddr2` | varchar(50) | 상세 주소 |
| `pl_cd` | `plCd` | varchar(10) | 우편번호 |
| `pl_lat` | `plLat` | DOUBLE | 위도 -90~90 (필수) |
| `pl_lng` | `plLng` | DOUBLE | 경도 -180~180 (필수) |
| `pl_sts` | `plSts` | varchar(20) NOT NULL DEFAULT `'ACTIVE'` | 노출 상태 `ActiveStatus` 중 `ACTIVE`/`HIDDEN`/`DELETED`만 사용 (#14 4단계) |

인덱스: `idx_place_sts_lat_lng(pl_sts, pl_lat, pl_lng)` — 지도 영역 조회용(#14 4단계).

- 생성: `new Place(PlaceRequest)` — 이름·좌표·태그를 검증한다. `plSts`는 `ACTIVE`.
- 수정: `updatePlace(PlaceRequest)` — null은 유지, 선택 항목 빈 문자열은 null로 삭제, 장소명 빈 문자열은 400, 좌표 범위 검사, 태그는 null=유지·`[]`=삭제·값=교체(남는 태그는 그대로 두어 DELETE/INSERT 최소화).
- 상태 전이(관리자):
  - `hide()`: → `HIDDEN` (DELETED면 409)
  - `restore()`: → `ACTIVE` (DELETED면 409)
  - `deleteByPolicy()`: → `DELETED` (되돌릴 수 없음, 반복 호출 허용)
  - `isActive()`: 일반 API는 이 값이 false면 404로 처리한다.
- 작성자의 삭제(`DELETE /api/places/{plSrl}`)는 여전히 **물리 삭제**다.

### 🟢 장소 태그 (값 컬렉션) — `tb_place_tag` (#14 1단계)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `pl_srl` | BIGINT NOT NULL FK → `tb_place` | |
| `tag_nm` | varchar(20) `utf8mb4_bin` NOT NULL | 정규화된 태그 |

UNIQUE `uk_place_tag(pl_srl, tag_nm)`, 인덱스 `idx_place_tag_nm(tag_nm)`. `Place.tags`(`@ElementCollection`, `Set<String>`)로 매핑한다. 규칙은 `PlaceTags`(trim, A~Z만 소문자, 중복 제거, 1~20자, 최대 10개, 쉼표 금지).

### 🟢 `PlaceLike` — `tb_place_like` (#14 2단계)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `pl_like_srl` | BIGINT PK | |
| `user_srl` | BIGINT NOT NULL FK → `tb_user` | 좋아요한 회원 |
| `pl_srl` | BIGINT NOT NULL FK → `tb_place` | |
| 감사 컬럼 4개 | | |

UNIQUE `uk_place_like(pl_srl, user_srl)`, 인덱스 `idx_place_like_user(user_srl)`. 장소 삭제 시 함께 삭제된다(FK ON DELETE 없이 애플리케이션이 먼저 지움).

### 🟢 `PlaceReport` — `tb_place_report` (#14 2·4단계)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `pl_report_srl` | BIGINT PK | 최신순 정렬 기준 |
| `reporter_srl` | BIGINT NOT NULL FK → `tb_user` | 신고한 회원 |
| `pl_srl` | BIGINT NOT NULL FK → `tb_place` | |
| `report_reason` | varchar(30) NOT NULL | `ReportReason` 이름 문자열 |
| `report_detail` | varchar(500) | 신고 상세(선택) |
| `report_sts` | varchar(20) NOT NULL DEFAULT `'PENDING'` | `ReportStatus` |
| 감사 컬럼 4개 | | 일괄 RESOLVED 처리 시 `updated_by`·`updated_at`을 직접 갱신 |

UNIQUE `uk_place_report(pl_srl, reporter_srl)`(1인 1회), 인덱스 `idx_place_report_sts(report_sts, pl_srl)`(장소별 상태 확인), `idx_place_report_sts_srl(report_sts, pl_report_srl)`(관리자 상태별 최신순 목록, 4단계).

- `process(result)`: PENDING에서만 RESOLVED/REJECTED로. 아니면 409.
- 장소 삭제(작성자): PENDING 신고가 있으면 409, 처리·반려된 신고는 함께 삭제.
- 관리자 숨김·정책 위반 삭제: 그 장소의 PENDING 신고를 일괄 RESOLVED.

### ⚪ `PlaceReview` — `tb_place_review`
`pl_review_srl` PK, `user_srl`, `pl_srl`, `pl_review_cont`(TEXT), `pl_review_rating`(Double), `pl_review_sts`(문자열 — 코드 주석 "이게 뭐더라..."), `pl_visited_at`. 이 브랜치에는 API가 없다. 팀원 PR #23은 `pl_review_sts = 'ACTIVE'`인 리뷰만 공개 조회한다. 후기가 있는 장소는 작성자가 삭제할 수 없다(409).

### ⚪ `Prefer` — `tb_prefer`
`pref_srl` PK, `pref_cate`(카테고리), `pref_type`(타입). 장소 분류 용도로 설계됐지만, #14 1단계에서 태그를 `tb_place_tag` 자유 태그로 구현하면서 쓰이지 않는다(결정: "Prefer 참조는 그대로 둔다"). 정리 여부는 [07](07-open-questions.md).

### ⚪ `PreferLike` — `tb_prefer_like`
`pref_like_srl` PK, `user_srl`, `pref_srl`. 회원 취향은 `tb_preference`(#22)로 따로 구현되어 쓰이지 않는다.

## 파일 (`file`)

### 🟡 `File` — `tb_file` (공통 파일 메타데이터)

| 컬럼 | 필드 | 설명 |
|---|---|---|
| `file_srl` | `fileSrl` | PK |
| `user_srl` | `user` | 업로더 |
| `file_nm` | `fileNm` | 원본 파일명 |
| `file_src` | `fileSrc` | 디스크 저장 경로 (`files/<uuid>/<uuid>_<seq>`) |
| `file_extension` | `fileExtension` | `.jpg`처럼 점 포함, 없으면 `""` |
| `uploaded_date` | `uploadedAt` | 업로드 시각 |
| `file_manage_srl` | `fileManageSrl` | 파일 그룹 UUID |
| `file_seq` | `fileSeq` | 그룹 안 순번 (1부터) |

한 번에 올린 파일 묶음은 같은 UUID를 공유하고 순번으로 구분한다.

### 🟡 `UserFile` — `tb_user_file`
`user_file_srl` PK, `file_srl`, `user_srl`. 일반(회원) 파일 연결. 프로필 이미지 후보(U5)는 여기서 고른다.

### 🟢 `PhotoFile` — `tb_photo_file`
`photo_file_srl` PK, `file_srl`, `user_srl`, `place`(FK). 장소 사진 연결. `place` 필드에 `@JoinColumn`이 없어 Hibernate 기본 이름(`place_pl_srl`)을 쓴다. 실제 MySQL DDL의 컬럼명과 맞는지 확인이 필요하다(PR #17 리뷰 요청 P1, "후속 PR에서 수정 예정") **[확인 필요: 실제 DDL 컬럼명]**.

## 사진 (`photo`)

### ⚪ `Photo` — `tb_photo`
`photo_srl` PK, `user_srl`, `pl_srl`, `photo_title`, `photo_desc`, `photo_visibility`(`Visibility`). `PhotoFile`과 역할이 겹쳐 **존폐를 검토 중**이다(코드 TODO, 2026-06-23). 사진첩이 장소를 참조하면 장소 삭제는 409다.

## 커뮤니티 (`post`) — 전부 ⚪

| 엔티티 | 테이블 | 주요 컬럼 |
|---|---|---|
| `Post` | `tb_post` | `post_type`(`PostType`: NOTICE/QUESTION/GENERAL), `post_title`, `post_cont`(TEXT), `post_view_cnt`(기본 0), `post_sts`(`ActiveStatus`), `is_replied`(문의글 답변 여부) |
| `Comment` | `tb_comment` | `post_srl`, `cmt_parent`(대댓글 자기참조), `cmt_cont`(TEXT), `cmt_sts` |
| `PostLike` | `tb_post_like` | `user_srl`, `post_srl` |
| `CommentLike` | `tb_comment_like` | `user_srl`, `cmt_srl` |

## 소셜·채팅 (`chat`) — 전부 ⚪

| 엔티티 | 테이블 | 주요 컬럼 |
|---|---|---|
| `Chatroom` | `tb_chatroom` | `user_srl`(개설자), `chatroom_title`, `chatroom_type`(`ChatType`: DIRECT/GROUP/OPEN) |
| `ChatUser` | `tb_chat_user` | `chatroom_srl`, `user_srl`, `chat_user_sts`(`UserStatus`) |
| `ChatMessage` | `tb_chat_message` | `chatroom_srl`, `user_srl`, `chat_msg_cont`, `chat_msg_type`(TEXT/IMAGE/FILE/SYSTEM), `chat_msg_sts` |
| `Friend` | `tb_friend` | `user_srl`(나), `frd_user_srl`(상대), `frd_nm`, `frd_sts` |

## 모임 (`meeting`) — 전부 ⚪

| 엔티티 | 테이블 | 주요 컬럼 |
|---|---|---|
| `Meeting` | `tb_meeting` | `user_srl`(개설자), `mt_title`, `mt_desc`, `mt_max_user`, `mt_sts`(`MeetingStatus`), `mt_visibility` |
| `MeetingDetails` | `tb_meeting_details` | `mt_srl`, `user_srl`(참여자), `mt_role`(HOST/MANAGER/MEMBER), `mt_user_sts`(`UserStatus`) |

이슈 #21 본문은 모임 상태(`OPEN`/`CLOSED`/`CANCELLED`), 역할(`HOST`/`MEMBER`), 채팅 타입(`DM`/`GROUP`) 등 현재 enum과 다른 값을 적고 있다. 구현 시 확정 대상이다.

## 알림 (`alert`) — ⚪

`Alert`(`tb_alert`): `user_srl`, `alert_type`(MEETING/CHAT/POST/COMMENT), `alert_target_srl`(대상 PK, FK 제약 없이 애플리케이션에서 관리), `alert_is_read`.

## Enum 모음

| Enum | 값 | 사용처 |
|---|---|---|
| `UserRole` | USER(일반회원), ADMIN(관리자) | User. `ROLE_<값>` 권한으로 변환되어 `/api/admin/**` 인가에 쓰임 |
| `PreferenceCategory` | BACKGROUND, TIME_SLOT, STYLE, MOOD | Preference (#22) |
| `PreferredTransport` | WALK, PUBLIC_TRANSIT, CAR, BICYCLE | UserDetails (#22) |
| `ActiveStatus` | ACTIVE(활성화), DEACTIVATE(비활성화), HIDDEN(숨김), DELETED(삭제됨) | Post, Comment, ChatMessage, **Place.plSts**(ACTIVE·HIDDEN·DELETED만 사용, DEACTIVATE는 장소에 쓰지 않아 400) |
| `ReportReason` | INAPPROPRIATE(부적절한 내용), WRONG_LOCATION(잘못된 위치), SPAM(스팸·광고), COPYRIGHT(저작권 침해), ETC(기타) | PlaceReport (#14) |
| `ReportStatus` | PENDING(접수), RESOLVED(처리), REJECTED(반려) | PlaceReport (#14) |
| `RecommendationType` | LATEST(최신순), POPULAR(좋아요순), DISTANCE(거리순), TAGS(태그 일치순). 기본 LATEST | 추천 API. 값마다 `PlaceRecommendationStrategy` 빈이 하나씩 있어야 기동된다 (#14) |
| `UserStatus` | JOINED, LEFT, KICKED, BANNED, WAITING | ChatUser, MeetingDetails |
| `Visibility` | PRIVATE, FRIENDS, PUBLIC | Photo, Meeting |
| `FileType` | PHOTO(사진첩), USER(회원) | FileMetadata (실제로는 항상 USER로 기록) |
| `ImageFormat` | JPEG(.jpg/.jpeg), PNG, GIF, WEBP — 확장자와 파일 시그니처 | 장소 사진 검증, 프로필 이미지 판정 |
| `PostType` | NOTICE, QUESTION, GENERAL | Post |
| `ChatType` | DIRECT, GROUP, OPEN | Chatroom |
| `ChatMessageType` | TEXT, IMAGE, FILE, SYSTEM | ChatMessage |
| `FriendStatus` | BLOCKED, HIDDEN | **사용처 없음** (`Friend.frdSts` 타입이 `FetchType`으로 잘못되어 있음 → [06](06-known-issues-and-todos.md)) |
| `MeetingRole` | HOST, MANAGER, MEMBER | MeetingDetails |
| `MeetingStatus` | RECRUITING, FULL, CLOSED, IN_PROGRESS, COMPLETED, CANCELLED | Meeting |
| `AlertType` | MEETING, CHAT, POST, COMMENT | Alert |

`GeoPoint`(위도·경도 값 객체, 하버사인 km 변환)와 `PlaceTags`(태그 규칙)는 enum이 아닌 장소 도메인 유틸이다.

## 수동 마이그레이션 적용 순서

| 순서 | 파일·단계 | 변경 | 비고 |
|---|---|---|---|
| 1 | `issue-19.sql` | `tb_user.onboarding_completed`, `tb_user_details`(NOT NULL·UNIQUE·좌표·프로필 이미지), `tb_preference` | 중복 상세·고아 행·교통수단 값 사전 조회 |
| 2 | `issue-14.sql` 1단계 | `tb_place_tag` | |
| 3 | `issue-14.sql` 2단계 | `tb_place_like`, `tb_place_report`, `tb_bookmark` NOT NULL·UNIQUE·`idx_bookmark_user` | 북마크 NULL·중복·FK 규칙 사전 조회 |
| 4 | `issue-14.sql` 3단계 | 없음 | |
| 5 | `issue-14.sql` 4단계 | `tb_place.pl_sts`(INSTANT), `idx_place_sts_lat_lng`, `idx_place_report_sts_srl`(INPLACE, LOCK=NONE) | FULLTEXT 인덱스가 있으면 COPY 절차. 사후 EXPLAIN 확인 |

각 파일은 운영 DB에 적용된 적이 없다고 적혀 있다(SQL 주석). 운영 `sql_require_primary_key` 설정 확인이 필요하다(값 컬렉션 테이블에 PK가 없음, #14 1단계 결정) **[확인 필요]**.

## 변경 이력

- 2026-10-23판 대비: `PlaceLike`·`PlaceReport` 엔티티와 `tb_place_tag`·`tb_preference` 값 컬렉션 추가, `UserDetails`·`Bookmark` ⚪→🟢, `tb_place.pl_sts`·`tb_user.onboarding_completed` 추가, `Place`의 "공개 범위 컬럼 없음" 설명을 노출 상태(`pl_sts`)로 대체, Enum 표에 #22·#14 enum 추가.
