# 장소 탐색 조회 계약 (이슈 #20 진행분)

모든 경로는 로그인 세션이 필요하며 기존 `ApiResponse`의 `data`에 아래 값을 담는다. 페이지 번호는 0부터 시작한다. 현재 장소 모델에 별도 공개/삭제 상태가 없어 조회 시 상태 필터를 적용할 수 없다.

| 경로 | 입력 | `data` |
| --- | --- | --- |
| `GET /api/places/search` | `keyword`(선택, 이름·설명·주소 부분 일치, 50자 이하), `region`(선택, 기본 주소 부분 일치, 50자 이하), `background`·`timeSlot`·`style`(선택, 분류당 반복값 최대 40개·값당 40자 이하), `sort`(`NEWEST`·`OLDEST`·`NAME`, 기본 `NEWEST`), `page`(기본 0), `size`(기본 20, 1~50) | `items`, `page`, `size`, `totalElements`, `totalPages`, `hasNext` |
| `GET /api/places/recommendations` | 로그인 사용자의 저장 취향, `size`(기본 12, 1~50) | `items`, `reason` |
| `GET /api/places/{plSrl}` | 장소 번호 | 기존 장소 상세 정보와 `photos` |
| `GET /api/places/{plSrl}/reviews` | `page`(기본 0), `size`(기본 20, 1~100) | `content`, `page`, `size`, `totalElements`, `totalPages`, `hasNext` |

목록의 각 항목은 `plSrl`, `plNm`, `plDesc`, `plAddr1`, `plAddr2`, `plCd`, `plLat`, `plLng`, `coverImageUrl`, `tags`를 반환한다. 상세 응답에도 `tags`를 포함한다. 표지 사진은 장소의 `photoFileSrl`이 가장 작은 사진이고, 사진이 없으면 `null`이다. `coverImageUrl`은 `/api/places/{plSrl}/photos/{photoFileSrl}` 경로다. 리뷰 항목은 `plReviewSrl`, `nickname`, `plReviewCont`, `plReviewRating`, `plVisitedAt`, `createdAt`을 반환한다. 리뷰는 `plReviewSts = ACTIVE`인 항목만 공개하며 상태가 `NULL`인 기존 데이터도 제외한다. 없는 장소는 기존 `ERR_PLACE_NOT_FOUND` 응답을 따른다.

## 장소 태그·취향 추천

- 장소 생성의 multipart `request` JSON에 `tags:[{"category":"BACKGROUND","value":"자연"}]`를 선택적으로 전달한다. 기존 7개 장소 필드만 보내도 등록된다. PATCH의 `tags:null`/생략은 태그 유지, `[]`는 전체 삭제, 배열은 전체 교체다. 기존 장소 수정과 동일하게 작성자만 변경할 수 있다.
- 태그 분류는 `BACKGROUND`, `TIME_SLOT`, `STYLE`만 허용한다. `MOOD`는 취향에 저장될 수 있으나 장소 태그/추천에는 아직 반영하지 않는다. 장소당 최대 40개이며 같은 분류·값 중복, 빈 값, 40자 초과 값은 400이다. 값은 앞뒤 공백을 제거하고 저장한다.
- 목록은 `background`, `timeSlot`, `style` 반복 쿼리 파라미터로 정확히 일치하는 태그를 필터링한다. 같은 분류 내 여러 값은 OR, 분류 간은 AND다. 값에 쉼표가 있어도 분리하지 않는다. 기존 검색·지역·정렬·페이지 조건과 함께 적용되며 태그별 결과 중복 없이 페이지 수를 센다.
- 추천은 세션 사용자 자신의 `tb_preference`와 장소의 `tb_place_tag`에서 분류·값이 정확히 같은 항목만 센다. **일치 태그 수 내림차순 → `plSrl` 내림차순**으로 최대 `size`개를 반환한다. 각 항목은 기존 목록 필드와 `matchCount`, 실제 `matchingTags` 배열을 제공한다. 위치·거리·조회수·추정 태그는 점수에 넣지 않는다.
- 지원 분류 취향이 없거나 회원 상세가 아직 없으면 `HTTP 200`, `data:{"items":[],"reason":"NO_PREFERENCES"}`다. 취향은 있지만 매칭 장소가 없으면 `reason:"NO_MATCHES"`다. 후보가 있으면 `reason:null`; 후보가 `size`보다 적어도 다른 장소로 채우지 않는다. 모든 조회에는 세션 인증이 필요하다.
- 회원 취향과 장소 태그의 값은 현재 자유 문자열이며, 예를 들어 한국어 `자연`은 정확히 같은 값일 때만 매칭된다. 웹 선택지와 장소 입력에서 같은 값을 사용해야 한다. 기존 `tb_prefer`/`pref_srl`은 사용하지 않으며 자동으로 유추해 새 태그로 옮기지 않는다.
- [수동 MySQL DDL](database/issue-20-place-tag.sql)을 `ddl-auto=none` 환경의 API 배포 전에 적용해야 한다. `tb_place_tag`는 분류·값에 이진 콜레이션을 적용해 회원 취향의 정확한 값 매칭을 유지한다. 기존 장소는 태그를 별도 등록하기 전까지 추천에서 제외된다.

## 남은 계약

- 장소 공개/삭제 상태: `tb_place`에 상태 필드가 없다. 숨김·삭제 정책과 기존 장소의 초기 상태를 정한 뒤 목록·상세·지도 조회에 함께 적용해야 한다.
- 사용자 촬영 사진 공개 범위: 기존 장소 사진(`tb_photo_file`)에는 `PRIVATE`/`FRIENDS`/`PUBLIC` 구분이 없다. 사용자 사진 및 친구 권한 계약이 마련되면 장소 사진 조회와 원본 제공 경로에도 동일한 서버 검사를 적용해야 한다.
- 장소 리뷰와 커뮤니티 `REVIEW` 게시글의 관계는 미확정이다. 현재 API는 기존 `tb_place_review`를 읽기만 한다.
- `/api/places` 경로 정리는 지도/API 경로 작업(#18)과 조율한다. 현재 검색 경로는 지도 경로와 겹치지 않도록 `/api/places/search`를 사용한다.
