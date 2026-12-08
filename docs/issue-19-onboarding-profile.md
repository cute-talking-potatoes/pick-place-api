# 온보딩·프로필 API (#19)

로그인 사용자 자신의 취향 및 프로필을 관리한다. 모든 경로는 세션 인증이 필요하며 PUT/DELETE는 기존 `/api/auth/csrf`에서 발급한 토큰을 헤더로 전달한다. 사용자 식별자는 세션에서만 가져온다.

## 엔드포인트

| Method | 경로 | 기능 |
|---|---|---|
| GET | `/api/users/me` | 프로필 조회 |
| PUT | `/api/users/me` | 편집 가능한 프로필 필드 전체 교체 |
| GET | `/api/users/me/onboarding` | 완료 상태·취향 조회 |
| PUT | `/api/users/me/onboarding` | 3단계 취향 최종 저장·완료 |
| GET | `/api/users/me/profile-images` | 본인 회원 파일 중 선택 가능한 이미지 목록 |
| PUT | `/api/users/me/profile-image` | 프로필 이미지 선택 |
| DELETE | `/api/users/me/profile-image` | 이미지 선택 해제(파일은 보존) |

성공은 기존 `ApiResponse`의 `success`, `message`, `data` 구조와 HTTP 200을 사용한다. 입력 오류는 400, 인증 없음은 401, CSRF 오류는 403이다. 다른 사람의 파일/없는 파일은 동일하게 404를 반환한다. 인증/CSRF 오류 응답은 기존 Security 필터 동작을 유지한다.

## 온보딩

```json
{
  "preferences": [
    {"category": "BACKGROUND", "value": "자연"},
    {"category": "TIME_SLOT", "value": "주간"},
    {"category": "STYLE", "value": "감성"}
  ]
}
```

- 중간 단계는 프론트가 보관하고 최종 제출 시 한 트랜잭션에서 취향 교체와 완료 처리를 한다. 재제출해도 회원 상세가 중복 생성되지 않는다.
- `BACKGROUND`, `TIME_SLOT`, `STYLE` 각각 한 개 이상 필요하다. `MOOD`는 선택 사항이다. 여러 값을 선택할 수 있으며 전체 최대 40개, 값은 공백 제거 후 최대 40자이다. 동일 분류/값 중복은 400이다.
- 세부 선택지 목록이 확정되지 않아 값은 문자열로 저장한다. 웹은 일관된 선택지 값을 전달해야 하며 이후 추천 기능에서도 같은 값/코드를 사용해야 한다.
- GET/PUT의 data: `{"onboardingCompleted":true,"preferences":[...]}`. 기존 회원의 최초 조회는 `false`와 빈 배열이며 조회만으로 DB 행을 생성하지 않는다.
- 로그인·회원가입·현재 사용자 응답에 `onboardingCompleted`를 추가한다. 기존 인증 응답의 `user_id`는 #18이 아직 main에 반영되지 않아 유지했다. 새 API의 필드는 camelCase다.

## 프로필 수정

```json
{
  "nickname": "나영",
  "preferredTransport": "PUBLIC_TRANSIT",
  "startPoint": "서울특별시 중구",
  "startCode": "04524",
  "latitude": 37.5665,
  "longitude": 126.9780,
  "preferences": [
    {"category": "BACKGROUND", "value": "자연"},
    {"category": "TIME_SLOT", "value": "주간"},
    {"category": "STYLE", "value": "감성"}
  ]
}
```

- 닉네임(공백 제거 후 1~50자), preferences 배열은 필수다. 나머지 편집 필드는 생략/null이면 비운다. 기존 값을 유지하려면 조회값을 함께 보낸다.
- 교통수단 초기 지원값: `WALK`, `PUBLIC_TRANSIT`, `CAR`, `BICYCLE` 또는 null. 위치·교통수단은 선택 입력이며 추천 계산은 이 이슈 범위 밖이다.
- 주소 최대 255자, 우편번호 최대 10자. 좌표는 둘 다 null 또는 한 쌍이며 위도 -90~90, 경도 -180~180, 소수 7자리 이하다.
- 온보딩 완료 전에는 취향을 빈 배열로 저장할 수 있다. 프로필 수정만으로 완료 처리되지 않는다. 완료 후에는 필수 세 분류를 제거할 수 없다.
- 로그인 ID, 이메일, 비밀번호, 권한은 편집 대상이 아니다.
- GET/PUT data는 `userSrl`, `userId`, `nickname`, `email`, `onboardingCompleted`, 위 편집 필드 및 `profileImage`를 포함한다. 비밀번호와 서버 파일 경로는 응답하지 않는다.
- 통계의 구체 항목은 아직 확정되지 않아 이번 응답에서 제외했다. 프로필 화면 요약의 통계 요구는 후속 범위로 남긴다.

## 이미지 연동

1. 공통 파일 기능에서 USER 타입으로 업로드한다.
2. `/profile-images`에서 선택 가능한 `fileSrl`을 조회한다.
3. `/profile-image`에 `{"fileSrl":123}`을 PUT한다.

이미지 응답은 `fileSrl`, `fileName`, `fileManageSrl`, `fileSeq`만 제공한다. 회원 파일 매핑과 실제 파일 업로더가 모두 현재 사용자여야 한다. 지원 확장자는 jpg/jpeg/png/gif/webp이며 기존 FileMetadata의 `.jpg` 형식과 점 없는 값 모두 처리한다. 파일 내용 검증은 업로드 담당 기능이 수행해야 한다.

**현재 main의 연동 제한:** `FileController`에 업로드/다운로드 엔드포인트가 없다. `file.yml`의 USER 업로드 허용 형식은 jpg/jpeg/png이며 gif/webp는 장소 사진 설정에만 포함된다. 공통 파일 기능에서 HTTP 업로드·이미지 표시 경로를 제공해야 웹의 업로드부터 표시까지 연결할 수 있다. 이 변경은 저장된 USER 파일의 선택/해제 계약을 제공하며 임의의 이미지 URL을 만들지 않는다.

공통 파일 삭제가 프로필 FK 때문에 실패하지 않도록 이미지 ID는 느슨한 참조로 저장한다. 참조된 파일/회원 매핑이 없어지면 조회 응답은 `profileImage:null`로 기본 이미지를 사용한다. 선택 해제는 실제 파일을 삭제하지 않는다.

## 데이터·배포

- 기존 `tb_user.user_srl`은 bigint PK, `tb_user.user_id`는 로그인 문자열이다. 기획의 `user_id`(PK)/`username`과 의미가 다르므로 이번 작업에서 기존 컬럼을 재명명하지 않는다. 새 응답 `userSrl`/`userId`도 이 기존 의미를 따른다.
- `tb_user_details`는 사용자당 최대 한 건(UNIQUE). 쓰기는 세션의 회원 번호를 사용해 트랜잭션의 첫 DB 조회에서 사용자 행을 잠근 뒤 상세를 조회한다. MySQL REPEATABLE READ에서도 최초 상세 생성과 취향 교체를 직렬화한다.
- `tb_preference`는 회원 상세가 소유하는 값 컬렉션이다. 분류는 STRING enum, 값은 문자열이고 독립 CRUD 엔드포인트를 제공하지 않는다. 기존 장소 도메인의 `Prefer`를 회원 취향으로 재사용하지 않는다.
- 신규 테이블/클래스/패키지는 전체 영문명, 기존 테이블 접두어 `tb_`와 기존 필드 매핑은 유지한다. enum은 STRING, 엔티티 기본 생성자는 protected, 클래스 Setter는 사용하지 않는다.
- `ddl-auto=none`이므로 앱 배포 전에 [수동 SQL](database/issue-19.sql)을 검토·적용해야 한다. 중복 회원 상세, 고아 행, 기존 자유형 교통수단을 사전 확인하고 업무 기준으로 정리한 뒤 DDL만 적용한다. SQL은 운영 DB에 실행하지 않았다.
- MySQL DDL은 자동 롤백되지 않는다. 기존 DB 스키마와 맞는지 확인하고 배포 절차에서 적용한다. H2 테스트는 엔티티 생성/조회 검증이며 MySQL 마이그레이션 실행 검증을 대체하지 않는다.

## 검증

`./gradlew build` — 최신 main 병합 상태에서 Checkstyle과 전체 테스트 166개를 통과했다. 프로필 통합 테스트에만 H2(MySQL 모드)와 create-drop 설정을 적용하며 실행 DB 설정에는 영향이 없다.

통합 테스트: 기존 회원 기본 응답, 온보딩 반복 저장·현재 사용자 상태, 취향 교체, 필수 분류/중복 검증, 좌표·enum 입력 검증, 본인 프로필만 수정, 세션/CSRF, 이미지 소유권·형식·삭제 후 기본 이미지 처리.
