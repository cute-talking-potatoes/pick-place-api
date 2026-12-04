# 리뷰 안내 — pr17-review-fixes (장소 PR#17 리뷰 대응)

- 위험도: MEDIUM · 확인 토큰: ce6fa771a357
- 한 줄 요약: 참조 데이터가 있는 장소 삭제를 409로 거부하고, PATCH에서 선택 항목을 빈 문자열로 지울 수 있게 했다.

## 구현한 기능
1. 장소 삭제 시 북마크·후기·사진(tb_bookmark, tb_place_review, tb_photo)이 참조하면 409 ERR_PLACE_HAS_REFERENCES, 장소·사진·파일은 그대로 유지
   - 흐름: `PlaceController:deletePlace` → `PlaceService:deletePlace`(락 → 권한 → `PlaceRepository:hasReferences`) → `FileService:deletePlacePhotos` → `PlaceRepository:delete`
   - 테스트: `PlaceDeleteIntegrationTest:북마크_후기_사진이_참조하는_장소는_삭제되지않고_DB행과_디스크파일이_남아있다`, `PlaceServiceTest:북마크_후기_사진이_참조하는_장소를_삭제하면_예외가발생한다`
2. 장소 수정(PATCH): 선택 항목 null=유지, 빈 문자열=삭제(null 저장) / 장소명 null=유지, 빈 문자열=ERR_PLACE_INVALID_TITLE
   - 흐름: `PlaceService:updatePlace` → `Place:updatePlace` → `Place:blankToNull`
   - 테스트: `PlaceTest:장소수정시_선택항목이_빈문자열이면_값을_지운다`, `PlaceTest:장소수정시_빈장소명이면_예외가발생한다`, `PlaceDeleteIntegrationTest:장소수정시_선택항목을_빈문자열로보내면_DB에서_값이_지워진다`

## 꼭 직접 확인할 곳
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/repository/PlaceRepository.java:45-58` — 참조 확인 쿼리가 세 테이블을 모두 보는지 (이유: 새 쿼리, 운영 MySQL에서 실행)
  ```diff
  @@ -39,4 +39,21 @@
       @Lock(LockModeType.PESSIMISTIC_WRITE)
       @Query("SELECT p FROM Place p WHERE p.plSrl = :plSrl")
       Optional<Place> findByIdForUpdate(@Param("plSrl") Long plSrl);
  +
  +    /**
  +     * 장소를 참조하는 북마크·후기·사진(tb_bookmark, tb_place_review, tb_photo)이 하나라도 있는지 확인한다.
  +     * <pre>
  +     *  - 참조 데이터가 있는 장소는 삭제하지 않는다. (PlaceService.deletePlace)
  +     * </pre>
  +     */
  +    @Query("""
  +                SELECT CASE WHEN
  +                    EXISTS (SELECT 1 FROM Bookmark b WHERE b.place = :place)
  +                    OR EXISTS (SELECT 1 FROM PlaceReview r WHERE r.place = :place)
  +                    OR EXISTS (SELECT 1 FROM Photo ph WHERE ph.place = :place)
  +                THEN true ELSE false END
  +                FROM Place p
  +                WHERE p = :place
  +            """)
  +    boolean hasReferences(@Param("place") Place place);
   }
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/service/PlaceService.java:83-92` — 락 → 권한 → 참조 확인 → 사진 정리 순서 (이유: 트랜잭션 안 순서, 권한 없는 사용자에게 참조 여부 비노출)
  ```diff
  @@ -83,6 +84,9 @@
       public void deletePlace(Long plSrl) {
           Place place = getPlaceForUpdate(plSrl);
           userInfoProvider.checkUserAuthorization(place.getCreatedBy()); // 작성자와 수정자가 동일한지 확인
  +        if (placeRepository.hasReferences(place)) {
  +            throw new PlaceException(ERR_PLACE_HAS_REFERENCES);
  +        }
           fileService.deletePlacePhotos(place); // 장소 사진·파일 정리 (FK 참조 행을 먼저 삭제)
           placeRepository.delete(place);
       }
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/domain/entity/Place.java:103-140` — 장소명 빈 문자열을 이제 오류로 응답하는 것(이전엔 무시), 선택 항목 빈 값을 null로 저장하는 것 (이유: 프론트가 보내는 값에 따라 동작이 바뀜, 에이전트가 정한 동작)
  ```diff
  @@ -96,21 +100,30 @@
           }
       }
   
  +    /**
  +     * 장소 수정 (PATCH)
  +     * <pre>
  +     *  - null은 변경 없음이다.
  +     *  - 장소명은 필수라 빈 문자열이면 ERR_PLACE_INVALID_TITLE.
  +     *  - 선택 항목(설명·주소·상세주소·우편번호)은 빈 문자열이면 값을 지운다. (null로 저장)
  +     * </pre>
  +     */
       public void updatePlace(PlaceRequest request) {
  -        if (request.getPlNm() != null && !request.getPlNm().isBlank()) {
  +        if (request.getPlNm() != null) {
  +            validTitle(request.getPlNm());
               this.plNm = request.getPlNm();
           }
  -        if (request.getPlDesc() != null && !request.getPlDesc().isBlank()) {
  -            this.plDesc = request.getPlDesc();
  +        if (request.getPlDesc() != null) {
  +            this.plDesc = blankToNull(request.getPlDesc());
           }
  -        if (request.getPlAddr1() != null && !request.getPlAddr1().isBlank()) {
  -            this.plAddr1 = request.getPlAddr1();
  +        if (request.getPlAddr1() != null) {
  +            this.plAddr1 = blankToNull(request.getPlAddr1());
           }
  -        if (request.getPlAddr2() != null && !request.getPlAddr2().isBlank()) {
  -            this.plAddr2 = request.getPlAddr2();
  +        if (request.getPlAddr2() != null) {
  +            this.plAddr2 = blankToNull(request.getPlAddr2());
           }
  -        if (request.getPlCd() != null && !request.getPlCd().isBlank()) {
  -            this.plCd = request.getPlCd();
  +        if (request.getPlCd() != null) {
  +            this.plCd = blankToNull(request.getPlCd());
           }
           if (request.getPlLat() != null) {
               isValidLatitude(request.getPlLat());
  @@ -121,4 +134,8 @@
               this.plLng = request.getPlLng();
           }
       }
  +
  +    private static String blankToNull(String value) {
  +        return value.isBlank() ? null : value;
  +    }
   }
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/global/exception/ExceptionCode.java:50` — 409 상태와 사용자 문구 (이유: 화면에 보이는 문구)
  ```diff
  @@ -47,6 +47,7 @@
       ERR_PLACE_INVALID_LONGITUDE(HttpStatus.BAD_REQUEST, "경도가 유효한 범위가 아닙니다."),
       ERR_PLACE_NOT_FOUND(HttpStatus.BAD_REQUEST, "요청한 장소를 찾을 수 없습니다."),
       ERR_PLACE_PHOTO_NOT_FOUND(HttpStatus.BAD_REQUEST, "요청한 장소 사진을 찾을 수 없습니다."),
  +    ERR_PLACE_HAS_REFERENCES(HttpStatus.CONFLICT, "북마크·후기·사진이 등록된 장소는 삭제할 수 없습니다."),
       ;
       private final HttpStatus status;
       private final String korErrorMessage;
  ```

## 훑어보면 되는 곳
- `src/test/java/talkingpotatoes/pickplaceapi/place/**` — 단위·H2 통합 테스트 추가/수정

## 자동으로 확인한 것
- unit-tests, lint, build, integration-tests, api-contract-tests, dependency-scan: passed (`docs/agent-context/evidence/pr17-review-fixes/`)
- 리뷰: finding 2건, 모두 minor (컨트롤러 409 계약 테스트 없음, 생성 시 "" / 수정 시 null로 빈 값 표현이 다름)

## 에이전트가 정한 것
- 선택 항목 빈 문자열은 null로 저장 — 리뷰가 말한 "내용 삭제"를 DB의 "값 없음"으로 통일 — 프론트가 ""를 기대하면 표시만 영향
- 참조 확인을 엔티티별 리포지토리 3개가 아니라 PlaceRepository의 쿼리 1개로 — 생성자·테스트 변경 최소화 — 낮음
