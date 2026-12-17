# 03. API 명세

> 기준: `feature/#14-recommend` HEAD `2fb0ad6` (2026-12-12). PR #25(#18)·PR #26(#14)이 **머지 전**이라, 아래 경로·형식 중 `/api/places`·`/api/auth/sign-up`·camelCase 인증 JSON·태그·반응·추천·관리자 API는 아직 `main`에 없다.
> Base URL은 로컬 기준 `http://localhost:8080`. 컨트롤러, DTO, 서비스, 보안 설정, 컨트롤러 테스트 코드를 읽고 작성했다. 실제 서버를 띄워 호출해 보지는 않았다.
> 팀원 PR #23의 API(`/api/places/search`, `/api/places/recommendations`, `/api/places/{plSrl}/reviews`)는 맨 아래 [미머지 PR의 API](#미머지-pr의-api) 절에 따로 적었다.
> 예시의 비밀번호·토큰·쿠키 값은 모두 `<…>` 자리표시자다.

## 엔드포인트 목록

| # | Method | Path | 설명 | 인증 | CSRF | 성공 상태 |
|---|---|---|---|---|---|---|
| A1 | `GET` | `/api/auth/csrf` | CSRF 토큰 발급 | 불필요 | – | 200 |
| A2 | `POST` | `/api/auth/sign-up` | 회원가입 (가입 즉시 로그인) | 불필요 | **필요** | 200 |
| A3 | `POST` | `/api/auth/login` | 로그인 | 불필요 | **필요** | 200 |
| A4 | `GET` | `/api/auth/me` | 현재 로그인 사용자 조회 | 필요 | – | 200 |
| A5 | `POST` | `/api/auth/logout` | 로그아웃 | 필요 | **필요** | 200 |
| U1 | `GET` | `/api/users/me` | 내 프로필 조회 | 필요 | – | 200 |
| U2 | `PUT` | `/api/users/me` | 내 프로필 전체 교체 | 필요 | **필요** | 200 |
| U3 | `GET` | `/api/users/me/onboarding` | 온보딩 완료 상태·취향 조회 | 필요 | – | 200 |
| U4 | `PUT` | `/api/users/me/onboarding` | 온보딩 취향 저장·완료 | 필요 | **필요** | 200 |
| U5 | `GET` | `/api/users/me/profile-images` | 프로필로 고를 수 있는 내 이미지 목록 | 필요 | – | 200 |
| U6 | `PUT` | `/api/users/me/profile-image` | 프로필 이미지 선택 | 필요 | **필요** | 200 |
| U7 | `DELETE` | `/api/users/me/profile-image` | 프로필 이미지 선택 해제 | 필요 | **필요** | 200 |
| P1 | `GET` | `/api/places` | 지도 영역 안 장소 목록(검색어·태그 필터) | 필요 | – | 200 |
| P2 | `GET` | `/api/places/{plSrl}` | 장소 상세 | 필요 | – | 200 |
| P3 | `POST` | `/api/places` | 장소 등록 (+사진·태그) | 필요 | **필요** | **201** + `Location` |
| P4 | `PATCH` | `/api/places/{plSrl}` | 장소 수정 (+사진 추가) — 작성자만 | 필요 | **필요** | 200 |
| P5 | `DELETE` | `/api/places/{plSrl}` | 장소 삭제 — 작성자만 | 필요 | **필요** | 200 |
| P6 | `GET` | `/api/places/{plSrl}/photos/{photoFileSrl}` | 장소 사진 이미지(인라인) | 필요 | – | 200 (`image/*`) |
| P7 | `DELETE` | `/api/places/{plSrl}/photos/{photoFileSrl}` | 장소 사진 한 장 삭제 — 작성자만 | 필요 | **필요** | 200 |
| R1 | `PUT` | `/api/places/{plSrl}/like` | 좋아요 (멱등) | 필요 | **필요** | 200 |
| R2 | `DELETE` | `/api/places/{plSrl}/like` | 좋아요 취소 (멱등) | 필요 | **필요** | 200 |
| R3 | `PUT` | `/api/places/{plSrl}/bookmark` | 북마크 (멱등) | 필요 | **필요** | 200 |
| R4 | `DELETE` | `/api/places/{plSrl}/bookmark` | 북마크 취소 (멱등) | 필요 | **필요** | 200 |
| R5 | `POST` | `/api/places/{plSrl}/reports` | 장소 신고 (1인 1회) | 필요 | **필요** | **201** + `Location` |
| B1 | `GET` | `/api/users/me/bookmarks` | 내 북마크 장소 목록 | 필요 | – | 200 |
| C1 | `GET` | `/api/places/recommendations` | 추천 장소 목록 | 필요 | – | 200 |
| M1 | `GET` | `/api/admin/reports` | 신고 목록(상태별 페이지) | **ADMIN** | – | 200 |
| M2 | `GET` | `/api/admin/reports/{plReportSrl}` | 신고 상세 | **ADMIN** | – | 200 |
| M3 | `PATCH` | `/api/admin/reports/{plReportSrl}` | 신고 처리(RESOLVED/REJECTED) | **ADMIN** | **필요** | 200 |
| M4 | `PATCH` | `/api/admin/places/{plSrl}/status` | 장소 숨김(HIDDEN)·복구(ACTIVE) | **ADMIN** | **필요** | 200 |
| M5 | `DELETE` | `/api/admin/places/{plSrl}` | 장소 정책 위반 삭제(논리 삭제) | **ADMIN** | **필요** | 200 |

- 공개 API는 31개다. 파일 API(`/api/files/...`)는 없다(`FileController`가 비어 있다). 파일 기능은 장소 API 안에서만 쓰인다.
- **인증**: `JSESSIONID` 세션 쿠키. 미인증 요청은 `401` + **빈 본문**(공통 응답 형식이 아님).
- **인가**: `/api/admin/**`는 `ROLE_ADMIN`만. 로그인했지만 일반 회원이면 `403 ERR_AUTH_ACCESS_DENIED`(공통 형식). 역할은 요청마다 DB의 `tb_user.user_role`에서 다시 읽는다.
- **CSRF**: `GET`/`HEAD`/`OPTIONS`가 아닌 모든 요청에 필요하다(로그인·회원가입 포함). 토큰이 없거나 틀리면 `403 ERR_AUTH_INVALID_CSRF`(공통 형식).
- 위에 없는 경로는 전부 `anyRequest().authenticated()`가 적용된다. `OPTIONS /**`는 허용된다.
- **노출 상태**: 관리자가 숨김(`HIDDEN`)·정책 위반 삭제(`DELETED`)한 장소는 일반 API에서 **없는 장소와 같이 404**다(작성자 본인 포함). 지도·추천·내 북마크 목록에서는 빠진다. 관리자 API(M1~M5)만 이런 장소를 다룬다.

---

## 공통 규칙

### 응답 형식

모든 JSON 응답은 `ApiResponse<T>`로 감싼다. `ApiResponse`의 `null` 필드는 JSON에서 빠진다(`@JsonInclude(NON_NULL)`). 단, 안쪽 DTO(`PlaceMarkerResponse` 등)의 `null` 필드는 그대로 `null`로 나온다.

```jsonc
// 성공
{ "success": true, "message": "로그인 성공", "data": { ... } }

// 성공 (데이터 없음)
{ "success": true, "message": "장소 수정 성공" }

// 실패 (도메인 예외 / 요청 형식 오류 / 403)
{ "success": false, "code": "ERR_PLACE_NOT_FOUND", "message": "요청한 장소를 찾을 수 없습니다." }

// 실패 (DTO 검증 실패 / 본문 파싱 실패 / IllegalArgumentException) — code 없음
{ "success": false, "message": "아이디를 입력해 주세요." }
```

| 필드 | 타입 | 설명 |
|---|---|---|
| `success` | boolean | 성공 여부 |
| `code` | string? | 실패 시 `ExceptionCode` 이름. 클라이언트 분기 기준 |
| `message` | string | 사용자 표시용 메시지 |
| `data` | T? | 응답 데이터 |

### 에러 처리 매핑 (`GlobalExceptionHandler`, `JsonAccessDeniedHandler`)

| 예외 | HTTP | `code` | `message` |
|---|---|---|---|
| `PickPlaceException` 계열 (`AuthException`, `PlaceException`, `FileException`) | `ExceptionCode`에 지정된 상태 | 있음 | 예외 코드 메시지 |
| `MissingServletRequestParameterException`(필수 쿼리 파라미터 누락), `MissingServletRequestPartException`(multipart `request` 파트 누락) | 400 | `ERR_REQUEST_MISSING_PARAMETER` | 고정 메시지 |
| `MethodArgumentTypeMismatchException`(`/api/places/abc`, `swLat=abc` 등) | 400 | `ERR_REQUEST_TYPE_MISMATCH` | 고정 메시지 |
| `MethodArgumentNotValidException` (`@Valid` 실패) | 400 | 없음 | 첫 번째 필드 에러 메시지 |
| `HttpMessageNotReadableException` (JSON 파싱 실패, 잘못된 enum 값) | 400 | 없음 | "요청 본문 또는 입력값 형식이 올바르지 않습니다." |
| `IllegalArgumentException` (엔티티 규칙 위반) | 400 | 없음 | 예외 메시지 |
| `ResponseStatusException` | 지정 상태 | 없음 | reason |
| Spring Security 미인증 | 401 | – | **빈 본문** |
| Spring Security 권한 부족 | 403 | `ERR_AUTH_ACCESS_DENIED` | 고정 메시지 |
| CSRF 토큰 누락·불일치 | 403 | `ERR_AUTH_INVALID_CSRF` | 고정 메시지(새로고침 후 재시도 안내) |
| 그 밖의 예외 (DB 오류, 락 타임아웃·데드락 등) | Spring 기본 (주로 500) | – | **공통 형식 아님** |

요청 형식 오류·태그·검색어·추천·관리자 파라미터 오류는 입력값을 응답에 되돌려 주지 않도록 고정 메시지만 쓴다.

### CSRF 사용 방법

1. `GET /api/auth/csrf` 호출 → 응답 `data.headerName`, `data.token`을 저장한다. 같은 응답에 `XSRF-TOKEN` 쿠키도 내려온다.
2. 이후 상태를 바꾸는 요청마다 `headerName` 헤더(기본 `X-XSRF-TOKEN`)에 `token` 값을 넣고, `XSRF-TOKEN` 쿠키도 함께 보낸다.
3. 쿠키는 `HttpOnly=false`, `SameSite=Lax`.
4. 403 응답의 `code`가 `ERR_AUTH_INVALID_CSRF`면 토큰을 다시 받아 재시도하고, `ERR_AUTH_ACCESS_DENIED`면 권한 문제다.

> 헤더에는 **응답 본문의 `token`** 을 쓴다. Spring Security 6+ 기본 처리기(`XorCsrfTokenRequestAttributeHandler`)는 마스킹된 토큰을 기대한다. 쿠키 원본 값을 헤더에 그대로 넣었을 때의 동작은 실제 호출로 확인하지 않았다.

### 네이밍

- 요청·응답 JSON 필드는 모두 **camelCase**다(#18에서 인증 API의 snake_case를 없앴다).
- 경로는 복수 명사·kebab-case(`/api/places`, `/api/auth/sign-up`, `/profile-images`)다.
- enum 값은 이름 문자열 그대로 주고받는다(`"PENDING"`, `"HIDDEN"`, `"BACKGROUND"`).

---

## A. 인증 (`/api/auth`)

### 공통 객체: `AuthResponse`

```json
{ "userId": "photolover01", "nickname": "출사러", "email": "user@example.com", "onboardingCompleted": false }
```

| 필드 | 설명 |
|---|---|
| `userId` | 로그인 아이디(`tb_user.user_id`, 문자열). 회원 PK(`userSrl`)가 아니다 |
| `onboardingCompleted` | 온보딩(U4) 완료 여부. PR #22에서 추가 |

### A1. CSRF 토큰 발급

`GET /api/auth/csrf` · 인증 불필요

**응답 200**

```json
{
  "success": true,
  "message": "CSRF 토큰을 발급했습니다.",
  "data": {
    "headerName": "X-XSRF-TOKEN",
    "parameterName": "_csrf"
  }
}
```

> `data`에는 위 두 필드와 함께 토큰 값 필드(아래 표의 세 번째 행)가 들어온다. 예시에서는 값을 생략했다.

| 필드 | 설명 |
|---|---|
| `headerName` | 토큰을 실어 보낼 헤더 이름 |
| `parameterName` | form 파라미터로 보낼 때 이름 |
| `token` | 헤더에 넣을 값 |

---

### A2. 회원가입

`POST /api/auth/sign-up` · 인증 불필요 · CSRF 필요

가입이 성공하면 바로 세션을 만들어 **로그인 상태가 된다**(`Set-Cookie: JSESSIONID=<JSESSIONID>`).

**요청 본문**

```json
{
  "userId": "photolover01",
  "email": "user@example.com",
  "nickname": "출사러"
}
```

> 위 예시에 아래 필드 표의 비밀번호·비밀번호 확인 필드를 더해 보낸다(예시 값 생략).

| 필드 | 타입 | 필수 | 규칙 |
|---|---|---|---|
| `userId` | string | ✅ | 50자 이하, `^[a-z0-9]+$` (영문 소문자·숫자). 서버에서 trim + 소문자 변환 |
| `email` | string | ✅ | 이메일 형식. trim + 소문자 변환 |
| `nickname` | string | ✅ | 50자 이하. trim |
| `password` | string | ✅ | 8~72자, 영문과 숫자를 **모두** 포함, 허용 문자 `a-zA-Z0-9` 및 `` `~!@#$%^&*()_=+|{};:,.<>/? `` |
| `passwordConfirm` | string | ✅ | `password`와 동일 |

**응답 200** — `data`: `AuthResponse`, `message: "회원가입이 완료되었습니다."`

**에러**

| HTTP | code | 상황 |
|---|---|---|
| 400 | (없음) | `@Valid` 실패 — 필수값 누락, 길이·형식 위반 (필드별 메시지) |
| 400 | `ERR_AUTH_PASSWORD_CONFIRM_MISMATCH` | 비밀번호 확인 불일치 |
| 400 | `ERR_AUTH_PASSWORD_TOO_SHORT` | 비밀번호 8자 미만 |
| 400 | `ERR_AUTH_PASSWORD_RULE_NOT_MATCH` | 영문 또는 숫자 누락 |
| 400 | `ERR_AUTH_USER_ID_REQUIRED` / `ERR_AUTH_EMAIL_REQUIRED` / `ERR_AUTH_NICKNAME_REQUIRED` | 정규화 단계에서 빈 값 |
| 403 | `ERR_AUTH_INVALID_CSRF` | CSRF 토큰 누락·불일치 |
| 409 | `ERR_AUTH_DUPLICATED_USER_ID` | 아이디 중복 |
| 409 | `ERR_AUTH_DUPLICATED_EMAIL` | 이메일 중복 |

---

### A3. 로그인

`POST /api/auth/login` · 인증 불필요 · CSRF 필요

기존 세션이 있으면 무효화하고 새 세션을 만든다(세션 고정 방지). 세션 유지 시간은 7일이며, 마지막 로그인 시각(`last_login_at`)을 갱신한다.

**요청 본문**

```json
{ "userId": "photolover01" }
```

> 위 예시에 아래 필드 표의 비밀번호 필드를 더해 보낸다(예시 값 생략).

| 필드 | 타입 | 필수 | 비고 |
|---|---|---|---|
| `userId` | string | ✅ | 대소문자 구분 없음(소문자로 변환해 조회) |
| `password` | string | ✅ | |

**응답 200** — `data`: `AuthResponse`, `message: "로그인 성공"`

**에러**

| HTTP | code | 상황 |
|---|---|---|
| 400 | (없음) | 필수값 누락 |
| 401 | `ERR_AUTH_INVALID_CREDENTIALS` | 아이디 없음 또는 비밀번호 불일치 (계정 존재 여부를 숨기려고 같은 메시지 사용) |
| 403 | `ERR_AUTH_INVALID_CSRF` | CSRF 토큰 누락·불일치 |

---

### A4. 현재 사용자 조회

`GET /api/auth/me` · 인증 필요

**응답 200** — `data`: `AuthResponse`, `message: "현재 사용자 조회 성공"`

**에러**

| HTTP | code | 상황 |
|---|---|---|
| 401 | (빈 본문) | 세션 없음 — Security 필터에서 차단 |
| 401 | `ERR_AUTH_USER_NOT_FOUND` | 세션의 사용자가 DB에서 삭제됨 |

---

### A5. 로그아웃

`POST /api/auth/logout` · 인증 필요 · CSRF 필요

세션을 무효화하고 만료된 `JSESSIONID` 쿠키(`Max-Age=0`)를 내려준다.

**응답 200**

```json
{ "success": true, "message": "로그아웃 성공" }
```

---

## U. 프로필·온보딩 (`/api/users/me`, PR #22)

모든 경로는 세션 인증이 필요하고, 사용자는 세션에서만 결정된다. 상세 계약은 `docs/issue-19-onboarding-profile.md`에 있다.

### 공통 객체: `PreferenceRequest` (취향 한 개)

```json
{ "category": "BACKGROUND", "value": "자연" }
```

| 필드 | 타입 | 규칙 |
|---|---|---|
| `category` | enum | `BACKGROUND`, `TIME_SLOT`, `STYLE`, `MOOD` |
| `value` | string | 필수, trim 후 1~40자. 선택지 목록이 확정되지 않아 자유 문자열 |

### 공통 객체: `ProfileResponse`

```json
{
  "userSrl": 3,
  "userId": "photolover01",
  "nickname": "출사러",
  "email": "user@example.com",
  "onboardingCompleted": true,
  "preferredTransport": "PUBLIC_TRANSIT",
  "startPoint": "서울특별시 중구",
  "startCode": "04524",
  "latitude": 37.5665000,
  "longitude": 126.9780000,
  "preferences": [ { "category": "BACKGROUND", "value": "자연" } ],
  "profileImage": { "fileSrl": 123, "fileName": "me.png", "fileManageSrl": "<UUID>", "fileSeq": 1 }
}
```

- `preferences`는 분류 → 값 순으로 정렬된다.
- `profileImage`는 선택한 이미지가 없거나, 참조한 파일·회원 파일 매핑이 사라졌으면 `null`(기본 이미지).
- 비밀번호·서버 파일 경로는 응답하지 않는다. 통계 항목은 미정이라 없다.

### U1. 내 프로필 조회

`GET /api/users/me` · 인증 필요 → `data`: `ProfileResponse`, `message: "프로필 조회 성공"`

회원 상세가 없는 기존 회원도 빈 값으로 조회된다. 조회만으로 DB 행을 만들지 않는다.

### U2. 내 프로필 전체 교체

`PUT /api/users/me` · 인증 필요 · CSRF 필요

```json
{
  "nickname": "출사러",
  "preferredTransport": "PUBLIC_TRANSIT",
  "startPoint": "서울특별시 중구",
  "startCode": "04524",
  "latitude": 37.5665,
  "longitude": 126.9780,
  "preferences": [
    { "category": "BACKGROUND", "value": "자연" },
    { "category": "TIME_SLOT", "value": "주간" },
    { "category": "STYLE", "value": "감성" }
  ]
}
```

| 필드 | 필수 | 규칙 |
|---|---|---|
| `nickname` | ✅ | trim 후 1~50자 |
| `preferredTransport` | | `WALK`, `PUBLIC_TRANSIT`, `CAR`, `BICYCLE` 또는 null |
| `startPoint` | | 255자 이하 |
| `startCode` | | 10자 이하 |
| `latitude` / `longitude` | | 둘 다 null이거나 함께 입력. 위도 -90~90, 경도 -180~180, 소수 7자리 이하 |
| `preferences` | ✅ | 배열(빈 배열 가능), 최대 40개, 중복 불가. 온보딩 완료 후에는 `BACKGROUND`·`TIME_SLOT`·`STYLE`을 모두 포함해야 한다 |

- **전체 교체**다. 생략하거나 null인 선택 필드는 비워진다. 유지하려면 조회값을 함께 보낸다.
- 로그인 아이디·이메일·비밀번호·권한은 바꿀 수 없다. 프로필 수정만으로 온보딩이 완료되지 않는다.
- `latitude`·`longitude`는 거리순 추천(C1)의 기본 기준 좌표로 쓰인다.

**응답 200** — `data`: `ProfileResponse`, `message: "프로필 수정 성공"`

### U3. 온보딩 조회

`GET /api/users/me/onboarding` · 인증 필요

```json
{ "success": true, "message": "온보딩 조회 성공", "data": { "onboardingCompleted": false, "preferences": [] } }
```

### U4. 온보딩 저장·완료

`PUT /api/users/me/onboarding` · 인증 필요 · CSRF 필요

```json
{ "preferences": [
  { "category": "BACKGROUND", "value": "자연" },
  { "category": "TIME_SLOT", "value": "주간" },
  { "category": "STYLE", "value": "감성" }
] }
```

- 3~40개, `BACKGROUND`·`TIME_SLOT`·`STYLE` 각각 1개 이상 필수, `MOOD`는 선택. 같은 분류·값 중복은 400.
- 한 트랜잭션에서 취향을 교체하고 `onboardingCompleted=true`로 만든다. 다시 제출해도 회원 상세가 중복 생성되지 않는다.
- 저장된 취향 값은 태그 추천(C1 `sort=TAGS`)의 기본 기준 태그로 쓰인다.

**응답 200** — `data`: `{ onboardingCompleted: true, preferences: [...] }`, `message: "온보딩 저장 완료"`

### U5. 프로필 이미지 후보 목록

`GET /api/users/me/profile-images` · 인증 필요 → `data`: `[ { fileSrl, fileName, fileManageSrl, fileSeq } ]`

본인이 업로드한 회원 파일(`tb_user_file`) 중 이미지 확장자(jpg/jpeg/png/gif/webp)만 최신순으로 돌려준다.

### U6. 프로필 이미지 선택

`PUT /api/users/me/profile-image` · 인증 필요 · CSRF 필요

```json
{ "fileSrl": 123 }
```

**응답 200** — `data`: `{ fileSrl, fileName, fileManageSrl, fileSeq }`, `message: "프로필 이미지 변경 성공"`

### U7. 프로필 이미지 선택 해제

`DELETE /api/users/me/profile-image` · 인증 필요 · CSRF 필요 → `{ "success": true, "message": "프로필 이미지 변경 성공" }`. 파일 자체는 지우지 않는다.

> 프로필 이미지를 **업로드**하는 HTTP 경로는 아직 없다(`FileController`가 비어 있음, 이슈 #19 남은 항목).

**U 공통 에러**

| HTTP | code | 상황 |
|---|---|---|
| 400 | (없음) | `@Valid` 실패(닉네임·길이·좌표 범위, 좌표 한쪽만 입력은 "위도와 경도는 함께 입력해 주세요."), 잘못된 enum 값 |
| 400 | `ERR_USER_INVALID_PREFERENCE` | 취향 중복, 40개 초과, 필수 세 분류 누락 |
| 400 | `ERR_USER_INVALID_IMAGE` | 이미지가 아닌 파일 선택 |
| 401 | `ERR_AUTH_USER_NOT_FOUND` / (빈 본문) | 세션 사용자 없음 / 미인증 |
| 403 | `ERR_AUTH_INVALID_CSRF` | CSRF 토큰 누락·불일치 |
| 404 | `ERR_USER_IMAGE_NOT_FOUND` | 없는 파일 또는 다른 사람의 파일(구분하지 않음) |

---

## P. 장소 (`/api/places`)

### 공통 객체: `PlaceRequest`

| 필드 | 타입 | 등록 시 | 수정 시 | 설명 |
|---|---|---|---|---|
| `plNm` | string | ✅ 필수 (공백 불가) | 선택, 빈 문자열이면 400 | 장소 이름 |
| `plDesc` | string | 선택 | 선택, 빈 문자열이면 값 삭제 | 장소 설명 |
| `plAddr1` | string | 선택 | 선택, 빈 문자열이면 값 삭제 | 기본 주소 |
| `plAddr2` | string | 선택 (50자) | 선택, 빈 문자열이면 값 삭제 | 상세 주소 |
| `plCd` | string | 선택 (10자) | 선택, 빈 문자열이면 값 삭제 | 우편번호 |
| `plLat` | number | ✅ 필수, -90 ~ 90 | 선택, 범위 검사 | 위도 |
| `plLng` | number | ✅ 필수, -180 ~ 180 | 선택, 범위 검사 | 경도 |
| `tags` | string[] | 선택 (null이면 없음) | null=유지, `[]`=전부 삭제, 값=교체 | 태그 |

- 수정 시 `null`인 필드는 **변경하지 않는다**. 선택 항목은 빈 문자열을 보내면 `null`로 지워진다(PR #17 리뷰 대응).
- **태그 규칙**(`PlaceTags`): 앞뒤 공백 제거 → 영문 대문자 A~Z만 소문자로 → 빈 값·중복 제거(입력 순서 유지) → 각 1~20자(코드 포인트 기준), 최대 10개, **쉼표 금지**. 위반 시 `400 ERR_PLACE_INVALID_TAG`.

### 공통 객체: `PlaceMarkerResponse`

지도(P1), 내 북마크(B1), 추천(C1) 응답의 장소 항목이다.

```json
{
  "plSrl": 12,
  "plNm": "서울숲 은행나무길",
  "plDesc": "가을 단풍 출사 명소",
  "plAddr1": "서울 성동구 뚝섬로 273",
  "plAddr2": null,
  "plCd": "04770",
  "plLat": 37.5443,
  "plLng": 127.0374,
  "photos": [
    {
      "photoFileSrl": 31,
      "fileSrl": 88,
      "fileName": "IMG_0012.jpg",
      "fileExtension": ".jpg",
      "imageUrl": "/api/places/12/photos/31"
    }
  ],
  "tags": ["autumn", "nature"],
  "likeCount": 4
}
```

| 필드 | 설명 |
|---|---|
| `plSrl` | 장소 PK |
| `photos[].photoFileSrl` | 사진 PK — P6·P7 호출에 사용 |
| `photos[].fileSrl` | 공통 파일 PK |
| `photos[].fileName` | 원본 파일명 |
| `photos[].fileExtension` | `.jpg` 처럼 점 포함 |
| `photos[].imageUrl` | 이미지 표시용 상대 URL (`/api/places/{plSrl}/photos/{photoFileSrl}`) |
| `tags` | 정렬된 태그 목록 |
| `likeCount` | 좋아요 수 (목록 전체를 한 번의 집계 쿼리로 계산) |

---

### P1. 지도 영역 장소 조회

`GET /api/places?swLat=&swLng=&neLat=&neLng=&keyword=&tags=` · 인증 필요

지도 화면의 사각형 영역(남서·북동 꼭짓점) 안에 있는 **노출 중(ACTIVE)** 장소를 **최신 등록순(`plSrl` 내림차순)** 으로 모두 돌려준다. 페이지네이션과 개수 제한은 없다.

| 파라미터 | 타입 | 필수 | 규칙 |
|---|---|---|---|
| `swLat` | number | ✅ | -90 ~ 90, `swLat ≤ neLat`, `NaN` 불가 |
| `swLng` | number | ✅ | -180 ~ 180, `swLng ≤ neLng` |
| `neLat` | number | ✅ | -90 ~ 90 |
| `neLng` | number | ✅ | -180 ~ 180 |
| `keyword` | string | | trim 후 빈 값이면 무시, 50자 이하. 장소명·설명 부분 일치(LIKE, `%`·`_`는 문자 그대로) |
| `tags` | string[] | | `tags=a&tags=b` 또는 `tags=a,b`. 태그 규칙으로 정규화. 하나라도 가진 장소(OR) |

```bash
curl "http://localhost:8080/api/places?swLat=37.50&swLng=126.90&neLat=37.60&neLng=127.10&keyword=서울숲&tags=nature" \
  -b "JSESSIONID=<JSESSIONID>"
```

**응답 200**

```json
{ "success": true, "message": "장소 조회 성공", "data": [ /* PlaceMarkerResponse[] */ ] }
```

**에러**

| HTTP | code | 상황 |
|---|---|---|
| 400 | `ERR_REQUEST_MISSING_PARAMETER` | 좌표 파라미터 누락 |
| 400 | `ERR_REQUEST_TYPE_MISMATCH` | 숫자가 아닌 좌표 |
| 400 | `ERR_PLACE_INVALID_MAP` | 좌표가 `NaN` |
| 400 | `ERR_PLACE_INVALID_LATITUDE` | 위도 범위 밖 또는 `swLat > neLat` |
| 400 | `ERR_PLACE_INVALID_LONGITUDE` | 경도 범위 밖 또는 `swLng > neLng` |
| 400 | `ERR_PLACE_INVALID_KEYWORD` | 검색어 50자 초과 |
| 400 | `ERR_PLACE_INVALID_TAG` | 태그 규칙 위반 |

날짜변경선을 넘는 영역(`swLng > neLng`)은 지원하지 않는다.

---

### P2. 장소 상세

`GET /api/places/{plSrl}` · 인증 필요

**응답 200** — `message: "장소 조회 성공"`

```json
{
  "plSrl": 12, "plNm": "서울숲 은행나무길", "plDesc": "…", "plAddr1": "…", "plAddr2": null, "plCd": "04770",
  "plLat": 37.5443, "plLng": 127.0374,
  "photos": [ /* PlacePhotoResponse[], photoFileSrl 오름차순 */ ],
  "tags": ["autumn", "nature"],
  "createdAt": "2026-12-11T10:00:00", "updatedAt": "2026-12-11T10:00:00",
  "isOwner": true,
  "likeCount": 4, "liked": false, "bookmarked": true
}
```

- 작성자 아이디는 응답하지 않고, 현재 사용자가 작성자인지만 `isOwner`로 알린다.
- `liked`·`bookmarked`는 현재 로그인 사용자 기준이다.

**에러**: 404 `ERR_PLACE_NOT_FOUND`(없음 또는 HIDDEN·DELETED), 400 `ERR_REQUEST_TYPE_MISMATCH`.

---

### P3. 장소 등록

`POST /api/places` · 인증 필요 · CSRF 필요 · `multipart/form-data`

| 파트 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `request` | JSON (`PlaceRequest`) | ✅ | 파트의 Content-Type은 반드시 `application/json` |
| `files` | 파일 (여러 개) | 선택 | 장소 사진. 허용 확장자 `.jpg .jpeg .png .gif .webp`(대소문자 무시) + 파일 내용 시그니처 검사. 1개 50MB, 요청 전체 300MB |

**요청 예시 (curl)**

```bash
curl -X POST http://localhost:8080/api/places \
  -b "$SESSION_COOKIES" \
  -H "$CSRF_HEADER" \
  -F 'request={"plNm":"서울숲","plLat":37.5443,"plLng":127.0374,"tags":["nature","Autumn"]};type=application/json' \
  -F 'files=@IMG_0012.jpg' -F 'files=@IMG_0013.jpg'
```

> `SESSION_COOKIES`는 로그인 응답으로 받은 세션 쿠키와 CSRF 쿠키, `CSRF_HEADER`는 `A1`에서 받은 헤더 이름과 토큰 값으로 만든 헤더다(예시 값 생략).

**응답 201** — 헤더 `Location: /api/places/{plSrl}`

```json
{ "success": true, "message": "장소 등록 성공", "data": { "plSrl": 12 } }
```

**에러**

| HTTP | code | 상황 |
|---|---|---|
| 400 | `ERR_REQUEST_MISSING_PARAMETER` | `request` 파트 누락 |
| 400 | `ERR_PLACE_INVALID_TITLE` | `plNm` 누락·공백 |
| 400 | `ERR_PLACE_INVALID_LATITUDE` / `ERR_PLACE_INVALID_LONGITUDE` | 좌표 누락·범위 밖 |
| 400 | `ERR_PLACE_INVALID_TAG` | 태그 규칙 위반 |
| 400 | `ERR_FILE_EXTENSION_NOT_MATCH` / `ERR_FILE_INVALID_IMAGE` | 허용되지 않은 확장자 / 이미지 시그니처 불일치 |
| 400 | `ERR_FILE_CREATE_DIRECTORY` / `ERR_FILE_SAVE` | 디스크 저장 실패 |

사진 저장 중 하나라도 실패하면 DB 트랜잭션이 롤백되고, 그때까지 디스크에 쓴 파일도 삭제된다.

---

### P4. 장소 수정

`PATCH /api/places/{plSrl}` · 인증 필요 · CSRF 필요 · `multipart/form-data` · **작성자만**

| 위치 | 이름 | 타입 | 필수 | 설명 |
|---|---|---|---|---|
| path | `plSrl` | long | ✅ | 장소 PK |
| part | `request` | JSON (`PlaceRequest`) | ✅ | 바꿀 필드만 넣는다 |
| part | `files` | 파일 (여러 개) | 선택 | 사진 **추가**. 기존 사진은 그대로 두고 새 UUID 그룹으로 저장한다 |

작성자 판별은 장소의 `created_by`(감사 필드, 등록자 `userId`)와 현재 로그인 사용자의 `userId`를 비교한다. 장소 행을 쓰기 락으로 잡은 뒤 판별한다.

**응답 200** — `{ "success": true, "message": "장소 수정 성공" }`

**에러**

| HTTP | code | 상황 |
|---|---|---|
| 404 | `ERR_PLACE_NOT_FOUND` | 장소 없음, 또는 HIDDEN·DELETED(작성자도) |
| 403 | `ERR_AUTH_ACCESS_DENIED` | 작성자가 아님 |
| 400 | `ERR_PLACE_INVALID_TITLE` / `ERR_PLACE_INVALID_LATITUDE` / `ERR_PLACE_INVALID_LONGITUDE` / `ERR_PLACE_INVALID_TAG` | 값 오류 |
| 400 | `ERR_FILE_*` | P3과 같음 |

---

### P5. 장소 삭제

`DELETE /api/places/{plSrl}` · 인증 필요 · CSRF 필요 · **작성자만**

처리 순서: 장소 쓰기 락 → 작성자 확인 → 참조 확인(409) → 처리 대기 신고 확인(409) → 좋아요·처리된 신고 삭제 → 사진·파일 행 삭제 → 장소 삭제 → **커밋 후** 디스크 파일 삭제. 이 삭제는 물리 삭제다(관리자의 정책 위반 삭제 M5는 논리 삭제).

**응답 200** — `{ "success": true, "message": "장소 삭제 성공" }`

**에러**

| HTTP | code | 상황 |
|---|---|---|
| 404 | `ERR_PLACE_NOT_FOUND` | 장소 없음, 또는 HIDDEN·DELETED |
| 403 | `ERR_AUTH_ACCESS_DENIED` | 작성자가 아님 |
| 409 | `ERR_PLACE_HAS_REFERENCES` | 북마크·후기(`tb_place_review`)·사진첩(`tb_photo`)이 이 장소를 참조함(먼저 검사) |
| 409 | `ERR_PLACE_HAS_PENDING_REPORTS` | 처리 대기(PENDING) 신고가 있음 |

---

### P6. 장소 사진 표시

`GET /api/places/{plSrl}/photos/{photoFileSrl}` · 인증 필요

`<img src="/api/places/12/photos/31">`처럼 브라우저에서 바로 표시하는 용도다. 세션 쿠키가 필요하므로 **같은 출처(same-origin)에서 로그인한 상태**여야 이미지가 보인다. 사진은 그 장소 범위 안에서만 찾는다.

**응답 200** — 이미지 바이너리

| 헤더 | 값 |
|---|---|
| `Content-Type` | 확장자 기준 `image/jpeg`, `image/png`, `image/gif`, `image/webp`. 그 외에는 내용으로 추정하고, 이미지가 아니면 `application/octet-stream` |
| `Content-Disposition` | `inline; filename="<URL 인코딩된 원본 파일명>"` |
| `Content-Length` | 파일 크기 |

**에러**

| HTTP | code | 상황 |
|---|---|---|
| 404 | `ERR_PLACE_NOT_FOUND` | 장소 없음, 또는 HIDDEN·DELETED |
| 404 | `ERR_PLACE_PHOTO_NOT_FOUND` | 사진 없음, 다른 장소의 사진 번호, DB 행은 있으나 디스크 원본 없음 |

---

### P7. 장소 사진 한 장 삭제

`DELETE /api/places/{plSrl}/photos/{photoFileSrl}` · 인증 필요 · CSRF 필요 · **작성자만**

장소 쓰기 락 → 작성자 확인(확인 전에는 사진 존재 여부도 조회하지 않음) → 그 장소 범위의 사진 조회 → 사진·파일 행 삭제 → 커밋 후 디스크 삭제.

**응답 200** — `{ "success": true, "message": "장소 사진 삭제 성공" }`

**에러**: 404 `ERR_PLACE_NOT_FOUND`, 403 `ERR_AUTH_ACCESS_DENIED`, 404 `ERR_PLACE_PHOTO_NOT_FOUND`(없음·다른 장소 사진, 구분하지 않음).

---

## R. 장소 반응 (`/api/places/{plSrl}/...`, PR #26 2단계)

좋아요·북마크 PUT/DELETE는 **멱등**이다. 이미 한 상태에서 PUT, 안 한 상태에서 DELETE도 200이다. 동시 요청은 [05](05-architecture.md)의 "반응 동시성" 참고.

### R1·R2. 좋아요 / 좋아요 취소

`PUT /api/places/{plSrl}/like`, `DELETE /api/places/{plSrl}/like` · 인증 필요 · CSRF 필요

```json
{ "success": true, "message": "장소 좋아요 성공", "data": { "liked": true, "likeCount": 5 } }
```

| 필드 | 설명 |
|---|---|
| `liked` | 요청 후 현재 사용자의 좋아요 상태 (PUT이면 true, DELETE면 false) |
| `likeCount` | 장소 전체 좋아요 수 |

취소 메시지는 "장소 좋아요 취소 성공".

### R3·R4. 북마크 / 북마크 취소

`PUT /api/places/{plSrl}/bookmark`, `DELETE /api/places/{plSrl}/bookmark` · 인증 필요 · CSRF 필요

```json
{ "success": true, "message": "장소 북마크 성공", "data": { "bookmarked": true } }
```

북마크 메모(`bmk_memo`)·평가(`bmk_rating`)는 이 API에서 쓰지 않는다(빈 값으로 저장).

### R5. 장소 신고

`POST /api/places/{plSrl}/reports` · 인증 필요 · CSRF 필요

```json
{ "reason": "WRONG_LOCATION", "detail": "지도 위치가 실제와 200m 정도 다릅니다." }
```

| 필드 | 필수 | 규칙 |
|---|---|---|
| `reason` | ✅ | `INAPPROPRIATE`, `WRONG_LOCATION`, `SPAM`, `COPYRIGHT`, `ETC` 중 **이름 문자열**만. 숫자·숫자 문자열(enum 순번)·소문자는 400 |
| `detail` | | trim 후 500자(코드 포인트) 이하. 공백만이면 null |

**응답 201** — 헤더 `Location: /api/admin/reports/{plReportSrl}` (관리자 신고 상세 경로)

```json
{ "success": true, "message": "장소 신고 접수 성공", "data": { "plReportSrl": 7 } }
```

검사 순서: 장소 없음 404 → 본인 장소 403 → 중복 409.

**R 공통 에러**

| HTTP | code | 상황 |
|---|---|---|
| 400 | (없음) | 신고 사유 누락("신고 사유를 선택해 주세요."), 상세 500자 초과, 잘못된 사유 값(본문 파싱 400) |
| 403 | `ERR_PLACE_REPORT_OWN_PLACE` | 본인이 등록한 장소 신고 |
| 403 | `ERR_AUTH_INVALID_CSRF` | CSRF 토큰 누락·불일치 |
| 404 | `ERR_PLACE_NOT_FOUND` | 장소 없음, 또는 HIDDEN·DELETED (좋아요·북마크 **취소**도 404) |
| 409 | `ERR_PLACE_ALREADY_REPORTED` | 이미 신고한 장소(동시 중복 신고 포함) |

---

## B. 내 북마크

### B1. 내 북마크 목록

`GET /api/users/me/bookmarks` · 인증 필요

**응답 200** — `data`: `PlaceMarkerResponse[]`, 최근 북마크순, `message: "내 북마크 목록 조회 성공"`

숨김·삭제된 장소의 북마크는 행을 남긴 채 목록에서만 빠진다(관리자가 복구하면 다시 보인다). 페이지네이션은 없다.

---

## C. 추천 (PR #26 3단계)

### C1. 추천 장소 목록

`GET /api/places/recommendations?sort=&size=&lat=&lng=&tags=` · 인증 필요

| 파라미터 | 기본값 | 규칙 |
|---|---|---|
| `sort` | `LATEST` | `LATEST`·`POPULAR`·`DISTANCE`·`TAGS` (대소문자·앞뒤 공백 무시) |
| `size` | 20 | 1~50 |
| `lat`, `lng` | – | `DISTANCE` 기준 좌표. 둘 다 주거나 둘 다 생략. 범위 검사 |
| `tags` | – | `TAGS` 기준 태그. 반복 또는 쉼표 구분, 태그 규칙으로 정규화 |

정렬과 관계없이 들어온 파라미터는 모두 검증한다.

| `sort` | 순서 | 기준값을 찾는 순서 |
|---|---|---|
| `LATEST` | `plSrl` 내림차순(등록 최신순) | – |
| `POPULAR` | 좋아요 수 내림차순 → 최신순 | – |
| `DISTANCE` | 기준 좌표에서 가까운 순(하버사인) → 최신순 | 요청 `lat`·`lng` → 내 프로필(U2)의 `latitude`·`longitude` → 없으면 **400** |
| `TAGS` | 겹치는 태그 수 → 좋아요 수 → 최신순. 겹치는 태그가 없는 장소는 제외 | 요청 `tags` → 내 온보딩 취향 값(태그 규칙으로 정규화, 21자 이상·쉼표 포함 값은 건너뜀) → 없으면 **`POPULAR`로 대체** |

모든 방식은 노출 중(ACTIVE) 장소만 대상으로 한다.

**응답 200** — `message: "추천 장소 조회 성공"`

```json
{
  "success": true,
  "message": "추천 장소 조회 성공",
  "data": {
    "appliedSort": "DISTANCE",
    "places": [
      { /* PlaceMarkerResponse 필드가 그대로 펼쳐짐 */ "plSrl": 12, "plNm": "…", "tags": [], "likeCount": 4,
        "distanceKm": 1.234, "matchedTagCount": null }
    ]
  }
}
```

| 필드 | 설명 |
|---|---|
| `appliedSort` | 실제 적용된 방식. `TAGS`인데 기준 태그가 없으면 `POPULAR` |
| `places[]` | 추천 순서대로. 마커 필드 + 근거 필드 |
| `places[].distanceKm` | `DISTANCE`일 때 km(소수 셋째 자리), 아니면 `null` |
| `places[].matchedTagCount` | `TAGS`일 때 겹친 태그 수, 아니면 `null` |

근거 필드는 응답 형식이 방식마다 달라지지 않도록 `null`이어도 항상 내려온다. 웹은 `data.places`를 읽어야 한다(PR #26 본문).

**에러**

| HTTP | code | 상황 |
|---|---|---|
| 400 | `ERR_PLACE_INVALID_RECOMMENDATION_SORT` | 모르는 `sort` |
| 400 | `ERR_PLACE_INVALID_RECOMMENDATION_SIZE` | `size`가 1~50 밖 |
| 400 | `ERR_PLACE_INVALID_RECOMMENDATION_ORIGIN` | `lat`·`lng` 중 하나만 입력 |
| 400 | `ERR_PLACE_INVALID_LATITUDE` / `ERR_PLACE_INVALID_LONGITUDE` | 좌표 범위 밖·`NaN` |
| 400 | `ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED` | `DISTANCE`인데 요청 좌표도 프로필 좌표도 없음 |
| 400 | `ERR_PLACE_INVALID_TAG` | 태그 규칙 위반 |
| 400 | `ERR_REQUEST_TYPE_MISMATCH` | 숫자가 아닌 `size`·`lat`·`lng` |

---

## M. 관리자 (`/api/admin`, PR #26 4단계)

`ROLE_ADMIN`만 호출할 수 있다. 미인증 401(빈 본문), 일반 회원 403 `ERR_AUTH_ACCESS_DENIED`. 관리자 계정은 DB에서 `tb_user.user_role = 'ADMIN'`으로 지정한다(API 없음). 관리자 API는 HIDDEN·DELETED 장소도 다룬다.

### 공통 객체: `AdminReportResponse`

```json
{
  "plReportSrl": 7,
  "plSrl": 12,
  "plNm": "서울숲 은행나무길",
  "plSts": "ACTIVE",
  "reporterUserId": "reporter01",
  "reason": "WRONG_LOCATION",
  "detail": "지도 위치가 실제와 200m 정도 다릅니다.",
  "status": "PENDING",
  "createdAt": "2026-12-12T09:30:00"
}
```

### M1. 신고 목록

`GET /api/admin/reports?status=&page=&size=` · ADMIN

| 파라미터 | 기본값 | 규칙 |
|---|---|---|
| `status` | `PENDING` | `PENDING`·`RESOLVED`·`REJECTED` (대소문자·앞뒤 공백 무시) |
| `page` | 0 | 0 이상 |
| `size` | 20 | 1~50 |

정렬은 최신 신고순(`plReportSrl` 내림차순)이다.

**응답 200** — `message: "신고 목록 조회 성공"`

```json
{ "reports": [ /* AdminReportResponse[] */ ], "page": 0, "size": 20, "totalElements": 3, "totalPages": 1, "hasNext": false }
```

**에러**: 400 `ERR_PLACE_INVALID_REPORT_STATUS`, 400 `ERR_PLACE_INVALID_PAGE`(페이지·크기 범위 밖, `page × size`가 2,147,483,647 이상 — 예: `page=2147483647&size=1`도 400).

### M2. 신고 상세

`GET /api/admin/reports/{plReportSrl}` · ADMIN → `data`: `AdminReportResponse`, `message: "신고 상세 조회 성공"`. 숨김·삭제된 장소의 신고도 보인다.

**에러**: 404 `ERR_PLACE_REPORT_NOT_FOUND`.

### M3. 신고 처리

`PATCH /api/admin/reports/{plReportSrl}` · ADMIN · CSRF 필요

```json
{ "status": "RESOLVED" }
```

`status`는 `RESOLVED`(처리) 또는 `REJECTED`(반려) 이름 그대로만. `PENDING` 상태 신고만 처리할 수 있다.

**응답 200** — `data`: 처리 후 `AdminReportResponse`, `message: "신고 처리 성공"`

**에러**

| HTTP | code | 상황 |
|---|---|---|
| 400 | `ERR_PLACE_INVALID_REPORT_PROCESS_STATUS` | `status`가 없거나 RESOLVED/REJECTED가 아님(소문자·PENDING 포함) |
| 404 | `ERR_PLACE_REPORT_NOT_FOUND` | 신고 없음 |
| 409 | `ERR_PLACE_REPORT_ALREADY_PROCESSED` | 이미 처리된 신고(다른 관리자·숨김 일괄 처리 포함) |

### M4. 장소 숨김·복구

`PATCH /api/admin/places/{plSrl}/status` · ADMIN · CSRF 필요

```json
{ "status": "HIDDEN" }
```

- `HIDDEN`: 숨김. 그 장소의 PENDING 신고를 모두 `RESOLVED`로 일괄 처리한다.
- `ACTIVE`: 복구.
- 같은 상태로 다시 요청해도 성공이다.

**응답 200** — `message: "장소 상태 변경 성공"`

```json
{ "plSrl": 12, "plSts": "HIDDEN", "resolvedReportCount": 2 }
```

**에러**

| HTTP | code | 상황 |
|---|---|---|
| 400 | `ERR_PLACE_INVALID_STATUS_CHANGE` | `status`가 HIDDEN/ACTIVE가 아님(`DELETED`, `DEACTIVATE` 포함) |
| 404 | `ERR_PLACE_NOT_FOUND` | 장소 없음 |
| 409 | `ERR_PLACE_DELETED_STATUS_LOCKED` | 정책 위반 삭제된 장소는 숨기거나 복구할 수 없음 |

### M5. 장소 정책 위반 삭제

`DELETE /api/admin/places/{plSrl}` · ADMIN · CSRF 필요

장소 행을 지우지 않고 `pl_sts = DELETED`로 바꾼다(되돌릴 수 없음). PENDING 신고는 `RESOLVED`로 일괄 처리한다. 이미 DELETED여도 성공이다.

**응답 200** — `data`: `{ plSrl, plSts: "DELETED", resolvedReportCount }`, `message: "장소 정책 위반 삭제 성공"`

**에러**: 404 `ERR_PLACE_NOT_FOUND`.

---

## 성공 메시지 코드 (`SuccessCode`)

| 코드 | 메시지 | 사용처 |
|---|---|---|
| `SUC_AUTH_CSRF_TOKEN_ISSUED` | CSRF 토큰을 발급했습니다. | A1 |
| `SUC_AUTH_SIGNUP` | 회원가입이 완료되었습니다. | A2 |
| `SUC_AUTH_LOGIN` | 로그인 성공 | A3 |
| `SUC_AUTH_CURRENT_USER_FOUND` | 현재 사용자 조회 성공 | A4 |
| `SUC_AUTH_LOGOUT` | 로그아웃 성공 | A5 |
| `SUC_USER_PROFILE_FOUND` | 프로필 조회 성공 | U1 |
| `SUC_USER_PROFILE_UPDATED` | 프로필 수정 성공 | U2 |
| `SUC_USER_ONBOARDING_FOUND` | 온보딩 조회 성공 | U3 |
| `SUC_USER_ONBOARDING_COMPLETED` | 온보딩 저장 완료 | U4 |
| `SUC_USER_IMAGES_FOUND` | 프로필 이미지 목록 조회 성공 | U5 |
| `SUC_USER_IMAGE_UPDATED` | 프로필 이미지 변경 성공 | U6, U7 |
| `SUC_PLACE_FIND` | 장소 조회 성공 | P1, P2 |
| `SUC_PLACE_CREATE` | 장소 등록 성공 | P3 |
| `SUC_PLACE_UPDATE` | 장소 수정 성공 | P4 |
| `SUC_PLACE_DELETE` | 장소 삭제 성공 | P5 |
| `SUC_PLACE_PHOTO_DELETE` | 장소 사진 삭제 성공 | P7 |
| `SUC_PLACE_LIKE` / `SUC_PLACE_UNLIKE` | 장소 좋아요 성공 / 장소 좋아요 취소 성공 | R1 / R2 |
| `SUC_PLACE_BOOKMARK` / `SUC_PLACE_UNBOOKMARK` | 장소 북마크 성공 / 장소 북마크 취소 성공 | R3 / R4 |
| `SUC_PLACE_REPORT_CREATE` | 장소 신고 접수 성공 | R5 |
| `SUC_PLACE_BOOKMARK_FIND` | 내 북마크 목록 조회 성공 | B1 |
| `SUC_PLACE_RECOMMENDATION_FIND` | 추천 장소 조회 성공 | C1 |
| `SUC_ADMIN_REPORT_FIND` | 신고 목록 조회 성공 | M1 |
| `SUC_ADMIN_REPORT_DETAIL_FIND` | 신고 상세 조회 성공 | M2 |
| `SUC_ADMIN_REPORT_PROCESS` | 신고 처리 성공 | M3 |
| `SUC_ADMIN_PLACE_STATUS_UPDATE` | 장소 상태 변경 성공 | M4 |
| `SUC_ADMIN_PLACE_DELETE` | 장소 정책 위반 삭제 성공 | M5 |

성공 응답에는 `code`가 실리지 않는다(메시지만 사용). P6은 이미지 바이너리라 `ApiResponse`가 아니다.

## 에러 코드 전체 (`ExceptionCode`)

| 코드 | HTTP | 메시지 |
|---|---|---|
| `ERR_USER_INVALID_PREFERENCE` | 400 | 취향은 중복 없이 입력하고 온보딩 완료 시 배경·시간대·스타일을 각각 선택해 주세요. |
| `ERR_USER_IMAGE_NOT_FOUND` | 404 | 본인이 업로드한 프로필 이미지를 찾을 수 없습니다. |
| `ERR_USER_INVALID_IMAGE` | 400 | 프로필에 사용할 수 없는 이미지 형식입니다. |
| `ERR_FILE_CREATE_DIRECTORY` | 400 | 파일 폴더 생성에 실패했습니다. |
| `ERR_FILE_SAVE` | 400 | 파일 저장에 실패했습니다. |
| `ERR_FILE_UPDATE` | 400 | 파일 수정에 실패했습니다. |
| `ERR_FILE_DELETE` | 400 | 파일 삭제에 실패했습니다. |
| `ERR_FILE_EXTENSION_NOT_MATCH` | 400 | 업로드할 수 없는 파일 확장자입니다. |
| `ERR_FILE_CANNOT_DOWNLOAD` | 400 | 다운로드 할 수 없는 파일입니다. |
| `ERR_FILE_NOT_EXIST` | 400 | 존재하지 않는 파일입니다. |
| `ERR_FILE_FAIL_DOWNLOAD` | 400 | 파일 다운로드에 실패했습니다. |
| `ERR_FILE_SAVE_INCORRECT_TRANSACTION` | 400 | 파일 저장은 트랜잭션 안에서만 수행되어야 합니다. |
| `ERR_FILE_DELETE_INCORRECT_TRANSACTION` | 400 | 파일 삭제는 트랜잭션 안에서만 수행되어야 합니다. |
| `ERR_FILE_INVALID_IMAGE` | 400 | 올바른 이미지 파일이 아닙니다. JPEG, PNG, GIF, WEBP 이미지만 업로드할 수 있습니다. |
| `ERR_REQUEST_MISSING_PARAMETER` | 400 | 필수 요청 값이 누락되었습니다. |
| `ERR_REQUEST_TYPE_MISMATCH` | 400 | 요청 값의 형식이 올바르지 않습니다. |
| `ERR_AUTH_REQUIRED` | 401 | 로그인이 필요합니다. |
| `ERR_AUTH_INVALID_SESSION` | 401 | 인증 정보가 올바르지 않습니다. |
| `ERR_AUTH_USER_NOT_FOUND` | 401 | 현재 사용자 정보를 찾을 수 없습니다. |
| `ERR_AUTH_INVALID_CREDENTIALS` | 401 | 아이디 또는 비밀번호가 올바르지 않습니다. |
| `ERR_AUTH_DUPLICATED_USER_ID` | 409 | 이미 사용 중인 아이디입니다. |
| `ERR_AUTH_DUPLICATED_EMAIL` | 409 | 이미 가입된 이메일입니다. |
| `ERR_AUTH_PASSWORD_CONFIRM_MISMATCH` | 400 | 비밀번호 확인이 일치하지 않습니다. |
| `ERR_AUTH_PASSWORD_TOO_SHORT` | 400 | 비밀번호는 8자 이상으로 입력해 주세요. |
| `ERR_AUTH_PASSWORD_RULE_NOT_MATCH` | 400 | 비밀번호는 영문과 숫자를 모두 포함해 주세요. |
| `ERR_AUTH_USER_ID_REQUIRED` | 400 | 아이디를 입력해 주세요. |
| `ERR_AUTH_EMAIL_REQUIRED` | 400 | 이메일을 입력해 주세요. |
| `ERR_AUTH_NICKNAME_REQUIRED` | 400 | 닉네임을 입력해 주세요. |
| `ERR_AUTH_ACCESS_DENIED` | 403 | 해당 작업에 대한 권한이 없습니다. |
| `ERR_AUTH_INVALID_CSRF` | 403 | 보안 토큰이 없거나 만료되었습니다. 페이지를 새로고침한 뒤 다시 시도해 주세요. |
| `ERR_PLACE_INVALID_TITLE` | 400 | 장소명이 유효하지 않습니다. |
| `ERR_PLACE_INVALID_MAP` | 400 | 장소의 좌표가 유효하지 않습니다. |
| `ERR_PLACE_INVALID_LATITUDE` | 400 | 위도가 유효한 범위가 아닙니다. |
| `ERR_PLACE_INVALID_LONGITUDE` | 400 | 경도가 유효한 범위가 아닙니다. |
| `ERR_PLACE_NOT_FOUND` | 404 | 요청한 장소를 찾을 수 없습니다. |
| `ERR_PLACE_PHOTO_NOT_FOUND` | 404 | 요청한 장소 사진을 찾을 수 없습니다. |
| `ERR_PLACE_HAS_REFERENCES` | 409 | 북마크·후기·사진이 등록된 장소는 삭제할 수 없습니다. |
| `ERR_PLACE_INVALID_TAG` | 400 | 태그는 쉼표 없이 1~20자로 최대 10개까지 입력할 수 있습니다. |
| `ERR_PLACE_INVALID_KEYWORD` | 400 | 검색어는 50자 이하로 입력해 주세요. |
| `ERR_PLACE_HAS_PENDING_REPORTS` | 409 | 처리 대기 중인 신고가 있는 장소는 삭제할 수 없습니다. |
| `ERR_PLACE_ALREADY_REPORTED` | 409 | 이미 신고한 장소입니다. |
| `ERR_PLACE_REPORT_OWN_PLACE` | 403 | 본인이 등록한 장소는 신고할 수 없습니다. |
| `ERR_PLACE_INVALID_RECOMMENDATION_SORT` | 400 | 추천 방식은 LATEST, POPULAR, DISTANCE, TAGS 중 하나로 입력해 주세요. |
| `ERR_PLACE_INVALID_RECOMMENDATION_SIZE` | 400 | 추천 개수는 1~50 사이로 입력해 주세요. |
| `ERR_PLACE_INVALID_RECOMMENDATION_ORIGIN` | 400 | 기준 위치는 위도와 경도를 함께 입력해 주세요. |
| `ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED` | 400 | 거리순 추천에는 기준 위치가 필요합니다. 위도·경도를 입력하거나 프로필에 출발 위치를 등록해 주세요. |
| `ERR_PLACE_REPORT_NOT_FOUND` | 404 | 요청한 신고를 찾을 수 없습니다. |
| `ERR_PLACE_REPORT_ALREADY_PROCESSED` | 409 | 이미 처리된 신고입니다. |
| `ERR_PLACE_DELETED_STATUS_LOCKED` | 409 | 정책 위반으로 삭제된 장소는 숨기거나 복구할 수 없습니다. |
| `ERR_PLACE_INVALID_REPORT_STATUS` | 400 | 신고 상태는 PENDING, RESOLVED, REJECTED 중 하나로 입력해 주세요. |
| `ERR_PLACE_INVALID_REPORT_PROCESS_STATUS` | 400 | 신고 처리 결과는 RESOLVED 또는 REJECTED로 입력해 주세요. |
| `ERR_PLACE_INVALID_STATUS_CHANGE` | 400 | 장소 상태는 HIDDEN 또는 ACTIVE로만 바꿀 수 있습니다. |
| `ERR_PLACE_INVALID_PAGE` | 400 | 페이지는 0 이상, 페이지 크기는 1~50 사이로 입력해 주세요. |

파일 계열은 디스크 I/O 실패(서버 문제)까지 모두 400이다(→ [07](07-open-questions.md) Q8).

## 클라이언트 호출 순서 예시

```mermaid
sequenceDiagram
    participant C as Client
    participant S as API
    C->>S: GET /api/auth/csrf
    S-->>C: 200 data.token + Set-Cookie XSRF-TOKEN
    C->>S: POST /api/auth/login (X-XSRF-TOKEN)
    S-->>C: 200 AuthResponse(onboardingCompleted) + Set-Cookie JSESSIONID
    alt onboardingCompleted = false
        C->>S: PUT /api/users/me/onboarding {preferences}
        S-->>C: 200
    end
    C->>S: GET /api/places?swLat=..&neLng=..&tags=..
    S-->>C: 200 data: PlaceMarkerResponse[]
    C->>S: GET /api/places/{plSrl}
    S-->>C: 200 PlaceDetailResponse(liked, bookmarked)
    C->>S: GET /api/places/{plSrl}/photos/{photoFileSrl}
    S-->>C: 200 image/jpeg
    C->>S: PUT /api/places/{plSrl}/like
    S-->>C: 200 {liked, likeCount}
    C->>S: GET /api/places/recommendations?sort=TAGS
    S-->>C: 200 {appliedSort, places}
```

---

## 미머지 PR의 API

아래는 팀원 PR #23(`feature/issue-20`, 이슈 #20, 이나영)에만 있고 **이 브랜치와 `main`에는 없다.** PR #23 HEAD `483bc41`(2026-12-14)의 `docs/issue-20-place-discovery.md`와 코드를 옮겼다. PR #23은 `main`(`b430073`) 기준이라 #18 이전 경로를 일부 쓴다.

| Method | Path | 입력 | `data` |
|---|---|---|---|
| `GET` | `/api/places/search` | `keyword`(선택, 이름·설명·주소 부분 일치, 50자 이하), `region`(선택, 기본 주소 부분 일치, 50자 이하), `background`·`timeSlot`·`style`(선택, 반복 파라미터, 분류당 최대 40개·값당 40자 이하, 같은 분류는 OR·분류 간 AND), `sort`(`NEWEST`·`OLDEST`·`NAME`, 기본 `NEWEST`), `page`(기본 0), `size`(기본 20, 1~50) | `items`, `page`, `size`, `totalElements`, `totalPages`, `hasNext` |
| `GET` | `/api/places/recommendations` | 세션 사용자의 저장 취향(`tb_preference`), `size`(기본 12, 1~50) | `items`, `reason` |
| `GET` | `/api/places/{plSrl}/reviews` | `page`(기본 0), `size`(기본 20, 1~100) | `content`, `page`, `size`, `totalElements`, `totalPages`, `hasNext` |

- 목록 항목: `plSrl`, `plNm`, `plDesc`, `plAddr1`, `plAddr2`, `plCd`, `plLat`, `plLng`, `coverImageUrl`(`photoFileSrl`이 가장 작은 사진, 없으면 `null`), `tags`(`[{category, value}]`). 장소 상세 응답에도 `tags`를 더한다.
- 장소 태그: 생성·수정 `request` JSON의 `tags:[{"category":"BACKGROUND","value":"자연"}]`. 분류는 `BACKGROUND`·`TIME_SLOT`·`STYLE`, 장소당 최대 40개, 값 40자 이하. PATCH에서 `null`·생략은 유지, `[]`는 전체 삭제.
- 추천 항목: 목록 항목 필드 + `matchCount`, `matchingTags`. 취향 태그와 장소 태그의 분류·값이 정확히 같은 수 내림차순 → `plSrl` 내림차순. 취향이 없으면 `items:[]`·`reason:"NO_PREFERENCES"`, 일치 장소가 없으면 `reason:"NO_MATCHES"`, 후보가 있으면 `reason:null`.
- 수동 DDL `docs/database/issue-20-place-tag.sql`: `tb_place_tag(pl_srl, preference_category, preference_type)`, UNIQUE `(pl_srl, preference_category, preference_type)`, 인덱스 `idx_place_tag_preference`.
- 리뷰 항목: `plReviewSrl`, `nickname`, `plReviewCont`, `plReviewRating`, `plVisitedAt`, `createdAt`. `plReviewSts = ACTIVE`인 리뷰만(상태 `NULL` 제외), 최신순.
- 머지 시 맞춰야 할 점(코드 비교로 확인한 것):
  - **추천 경로 충돌:** #26과 #23이 같은 `GET /api/places/recommendations`를 다른 컨트롤러와 다른 응답(#26 `data.places`·`appliedSort`, #23 `data.items`·`reason`)으로 제공한다. 그대로 합치면 클래스·경로가 충돌하고 웹 추천 화면 계약도 하나로 정할 수 없다. 한 계약으로 통합할지, 위치 추천과 취향 추천 경로를 나눌지 정해야 한다 **[확인 필요]**.
  - **`tb_place_tag` 스키마 충돌:** #26은 `(pl_srl, tag_nm)` 자유 태그(`Set<String>`), #23은 `(pl_srl, preference_category, preference_type)` 분류 태그다. 두 DDL은 함께 적용할 수 없고 JPA 매핑(`Place.tags`)도 양립하지 않는다. 한 스키마로 합치고, 이미 적용한 쪽이 있으면 데이터 이전 절차를 정해야 한다 **[확인 필요]**.
  - 태그 필터 입력도 다르다. #26 지도 조회는 `tags`(자유 태그, `tags=a&tags=b` 또는 `tags=a,b`, OR), #23 검색은 `background`·`timeSlot`·`style` 분류별 반복 파라미터(쉼표를 나누지 않음)다.
  - PR #23의 `coverImageUrl`은 `/api/place/photos/{photoFileSrl}` 형식인데, #18 이후 사진 경로는 `/api/places/{plSrl}/photos/{photoFileSrl}`이다.
  - PR #23에는 `tb_place.pl_sts` 노출 상태 필터가 없다. #14 4단계 규칙(비ACTIVE 장소 404·목록 제외)을 검색·추천·리뷰에 적용해야 한다 **[확인 필요]**.
  - 목록 페이지 응답의 목록 키가 `items`(검색·#23 추천)·`places`(#26 추천)·`content`(리뷰)·`reports`(관리자 신고)로 서로 다르다 **[확인 필요]**.

## 변경 이력

| 시점 | 변경 |
|---|---|
| PR #25 (#18) | `/api/place` → `/api/places`, `POST /api/place/map` → `GET /api/places?...`, 사진 표시 `GET /api/place/photos/{id}` → `GET /api/places/{plSrl}/photos/{id}`, `/api/auth/signup` → `/api/auth/sign-up`, 인증 JSON snake_case(`user_id`, `password_confirm`) → camelCase, 등록 200 → 201 + `Location`, 장소·사진 없음 400 → 404, 요청 형식 오류 공통 400 |
| PR #22 | `/api/users/me/**` 7개 추가, 인증 응답에 `onboardingCompleted` |
| PR #26 | 태그(`tags`), 지도 `keyword`·`tags`, 반응 5개, 내 북마크, 추천, 관리자 5개, 마커 `likeCount`, 상세 `likeCount`·`liked`·`bookmarked`, 403 공통 형식, 비노출 장소 404 |
| 2026-10-23판에서 없어진 것 | 테스트 페이지 `GET /test/place`(T1) 삭제, `MapBound` 역직렬화 400 형식 문제(GET 쿼리 파라미터로 바뀌며 해소), 장소 삭제 500(사진 정리·409 처리로 해소) |
