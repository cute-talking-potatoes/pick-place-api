# 장소 탐색 조회 계약 (이슈 #20 진행분)

모든 경로는 로그인 세션이 필요하며 기존 `ApiResponse`의 `data`에 아래 값을 담는다. 페이지 번호는 0부터 시작한다. 현재 장소 모델에 별도 공개/삭제 상태가 없어 조회 시 상태 필터를 적용할 수 없다.

| 경로 | 입력 | `data` |
| --- | --- | --- |
| `GET /api/places/search` | `keyword`(선택, 이름·설명·주소 부분 일치), `region`(선택, 기본 주소 부분 일치), `sort`(`NEWEST`·`OLDEST`·`NAME`, 기본 `NEWEST`), `page`(기본 0), `size`(기본 20, 1~50) | `items`, `page`, `size`, `totalElements`, `totalPages`, `hasNext` |
| `GET /api/place/{plSrl}` | 장소 번호 | 기존 장소 상세 정보와 `photos` |
| `GET /api/places/{plSrl}/reviews` | `page`(기본 0), `size`(기본 20, 1~100) | `content`, `page`, `size`, `totalElements`, `totalPages`, `hasNext` |

목록의 각 항목은 `plSrl`, `plNm`, `plDesc`, `plAddr1`, `plAddr2`, `plCd`, `plLat`, `plLng`, `coverImageUrl`을 반환한다. 표지 사진은 장소의 `photoFileSrl`이 가장 작은 사진이고, 사진이 없으면 `null`이다. `coverImageUrl`은 기존 `/api/place/photos/{photoFileSrl}` 경로다. 리뷰 항목은 `plReviewSrl`, `nickname`, `plReviewCont`, `plReviewRating`, `plVisitedAt`, `createdAt`을 반환한다. 리뷰는 `plReviewSts = ACTIVE`인 항목만 공개하며 상태가 `NULL`인 기존 데이터도 제외한다. 없는 장소는 기존 `ERR_PLACE_NOT_FOUND` 응답을 따른다.

## 남은 계약

- 취향 추천/태그 필터: 온보딩의 `tb_preference`와 장소의 `tb_prefer`는 별도 구조이고 장소 등록 시 `tb_prefer`가 채워지지 않는다. 배경·시간대·스타일 태그를 장소에 저장하고 두 모델의 매핑을 확정한 뒤 추천 기준과 미설정/후보 부족 정책을 구현해야 한다. 현재 응답에 추천 점수나 태그를 넣지 않는다.
- 장소 공개/삭제 상태: `tb_place`에 상태 필드가 없다. 숨김·삭제 정책과 기존 장소의 초기 상태를 정한 뒤 목록·상세·지도 조회에 함께 적용해야 한다.
- 사용자 촬영 사진 공개 범위: 기존 장소 사진(`tb_photo_file`)에는 `PRIVATE`/`FRIENDS`/`PUBLIC` 구분이 없다. 사용자 사진 및 친구 권한 계약이 마련되면 장소 사진 조회와 원본 제공 경로에도 동일한 서버 검사를 적용해야 한다.
- 장소 리뷰와 커뮤니티 `REVIEW` 게시글의 관계는 미확정이다. 현재 API는 기존 `tb_place_review`를 읽기만 한다.
- `/api/places` 경로 정리는 지도/API 경로 작업(#18)과 조율한다. 현재 검색 경로는 지도 경로와 겹치지 않도록 `/api/places/search`를 사용한다.
