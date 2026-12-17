# 리뷰 안내 — issue14-tags-search (#14 메인 지도·장소 추천 · 1단계 태그·검색)

- 위험도: HIGH · 확인 토큰: cda52339c143
- 한 줄 요약: 장소 등록·수정 때 태그를 함께 저장하고(새 테이블 tb_place_tag), 지도 조회에서 검색어·태그로 거를 수 있게 했다.

## 구현한 기능
1. 장소 등록·수정 요청(`request` 파트)에 `tags`를 받는다. 앞뒤 공백 제거, 영문 A~Z만 소문자, 중복 제거, 각 1~20자·최대 10개, 쉼표 금지. 어기면 400 `ERR_PLACE_INVALID_TAG`. 수정은 null=유지, []=전부 삭제, 값=교체.
   - 흐름: `PlaceController.java:createPlace|updatePlace` → `PlaceService.java:createPlace|updatePlace` → `Place.java:생성자|updatePlace` → `PlaceTags.java:normalize`
   - 테스트: `PlaceTagsTest.java`, `PlaceTest.java`, `PlaceTagSearchIntegrationTest.java`(H2)
2. 지도 조회 `GET /api/places`에 선택 `keyword`(제목·설명 포함 검색, 1~50자, 공백만이면 무시)와 `tags`(하나라도 가진 장소, `tags=a&tags=b` 또는 `tags=a,b`)를 추가했다. 응답(마커·상세)에 정렬된 `tags`가 들어간다.
   - 흐름: `PlaceController.java:findPlacesInMap` → `PlaceSearchCondition` → `PlaceService.java:findPlacesInMap` → `PlaceRepository.java:findVisiblePlacesInBounds`
   - 테스트: `PlaceControllerTest.java`, `PlaceTagSearchIntegrationTest.java`(이스케이프·N+1 포함)
3. 장소를 삭제하면 태그 행이 먼저 지워져 FK 위반이 없다.
   - 흐름: `PlaceService.java:deletePlace` → Hibernate 컬렉션 삭제 → 장소 삭제
   - 테스트: `PlaceTagSearchIntegrationTest.java:태그가_있는_장소를_삭제하면_FK위반없이_태그행도_함께_삭제된다`
4. 운영 DB에 직접 적용할 마이그레이션 SQL `docs/database/issue-14.sql`(사전 조회 → CREATE TABLE, 되돌리기 주석).

## 꼭 직접 확인할 곳
- [x] `docs/database/issue-14.sql:1-35` — 사전 조회와 CREATE TABLE이 운영 스키마에 맞는지, 적용 순서(SQL 먼저 → 앱 배포) (이유: 운영 DB 스키마 변경, 사람이 직접 실행. 운영에 `sql_require_primary_key=ON`이면 PK 없는 테이블이 거부될 수 있음)
  ```diff
  +-- MySQL 8 수동 마이그레이션. 앱 기동 전 한 번만 사람이 직접 적용한다.
  +-- 자동 실행/Flyway 등록 스크립트가 아니다. 운영 DB에 바로 적용하지 않음(로컬·스테이징에서 먼저 확인).
  +-- 아래 사전 조회 결과가 기대와 다르면 중단하고 DDL을 먼저 맞춘다.
  +
  +-- [#14 1단계] 장소 태그 저장 테이블 tb_place_tag
  +
  +-- 사전 조회 1: tb_place.pl_srl이 bigint(부호 있음)이고 tb_place가 InnoDB여야 FK를 만들 수 있다.
  +--   기대 결과: DATA_TYPE = bigint, COLUMN_TYPE에 unsigned 없음, ENGINE = InnoDB
  +SELECT c.DATA_TYPE, c.COLUMN_TYPE, t.ENGINE
  +FROM information_schema.COLUMNS c
  +JOIN information_schema.TABLES t
  +  ON t.TABLE_SCHEMA = c.TABLE_SCHEMA AND t.TABLE_NAME = c.TABLE_NAME
  +WHERE c.TABLE_SCHEMA = DATABASE() AND c.TABLE_NAME = 'tb_place' AND c.COLUMN_NAME = 'pl_srl';
  +-- 사전 조회 2: 같은 이름의 테이블이 아직 없어야 한다. 기대 결과: 빈 결과
  +SELECT TABLE_NAME FROM information_schema.TABLES
  +WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tb_place_tag';
  +
  +-- 사전 조회가 기대와 같음을 확인한 후 아래 DDL을 별도로 실행한다.
  +-- 장소별 태그 목록(JPA @ElementCollection 컬렉션 테이블). tb_preference처럼 별도 PK 없이 UNIQUE로 중복을 막는다.
  +-- tag_nm은 utf8mb4_bin으로 대소문자·악센트를 구분해 저장·비교한다.
  +-- FK ON DELETE는 지정하지 않는다: 장소 삭제 시 애플리케이션이 컬렉션 행을 먼저 지운다.
  +-- uk_place_tag의 선두 컬럼이 pl_srl이라 FK용 인덱스를 따로 만들지 않는다.
  +CREATE TABLE tb_place_tag (
  +    pl_srl BIGINT NOT NULL,
  +    tag_nm VARCHAR(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  +    CONSTRAINT uk_place_tag UNIQUE (pl_srl, tag_nm),
  +    INDEX idx_place_tag_nm (tag_nm), -- 태그로 장소를 찾는 검색용
  +    CONSTRAINT fk_place_tag_place FOREIGN KEY (pl_srl)
  +        REFERENCES tb_place (pl_srl)
  +);
  +
  +-- 되돌리기(필요할 때만 실행, 태그 데이터가 함께 사라진다):
  +-- DROP TABLE tb_place_tag;
  +
  +-- #14 이후 단계(좋아요·신고·장소 상태)는 이 파일에 이어서 추가
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/repository/PlaceRepository.java:24-52` — 검색 JPQL이 파라미터 바인딩만 쓰는지, LIKE ESCAPE '!'와 태그 EXISTS 조건 (이유: 쿼리 변경, 인젝션·성능 위험 경로)
  ```diff
  @@ -20,14 +21,38 @@
    */
   public interface PlaceRepository extends JpaRepository<Place, Long> {
   
  +    /**
  +     * 지도 영역 안에서 검색 조건에 맞는 장소를 태그와 함께 조회한다.
  +     * <pre>
  +     *  - 조건: 영역 AND (검색어가 있으면 장소명 또는 설명에 포함) AND (태그가 있으면 그중 하나라도 가진 장소).
  +     *  - 검색어·태그는 모두 파라미터로 바인딩한다. LIKE 패턴은 PlaceSearchCondition.keywordPattern()이 '!'로 이스케이프한다.
  +     *  - 태그는 LEFT JOIN FETCH로 함께 읽어 N+1을 막는다. 태그 필터는 EXISTS 서브쿼리로 걸어
  +     *    fetch된 태그 컬렉션이 필터에 맞는 태그로 잘리지 않게 한다.
  +     * </pre>
  +     */
       @Query("""
                   SELECT DISTINCT p
                   FROM Place p
  +                LEFT JOIN FETCH p.tags
                   WHERE p.plLat BETWEEN :#{#bound.swLat} AND :#{#bound.neLat}
                     AND p.plLng BETWEEN :#{#bound.swLng} AND :#{#bound.neLng}
  +                  AND (:#{#condition.hasKeyword()} = false
  +                       OR p.plNm LIKE :#{#condition.keywordPattern()} ESCAPE '!'
  +                       OR p.plDesc LIKE :#{#condition.keywordPattern()} ESCAPE '!')
  +                  AND (:#{#condition.hasTags()} = false
  +                       OR EXISTS (
  +                           SELECT 1
  +                           FROM Place tp
  +                           JOIN tp.tags t
  +                           WHERE tp = p
  +                             AND t IN :#{#condition.tags()}
  +                       ))
                   ORDER BY p.plSrl DESC
               """)
  -    List<Place> findVisiblePlacesInBounds(@Param("bound") MapBound bound);
  +    List<Place> findVisiblePlacesInBounds(
  +            @Param("bound") MapBound bound,
  +            @Param("condition") PlaceSearchCondition condition
  +    );
   
       /**
        * 장소를 쓰기 락(SELECT ... FOR UPDATE)으로 조회한다.
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/domain/PlaceTags.java:25-68` — 태그 규칙(영문만 소문자, 쉼표 금지, 20자·10개)이 기획과 맞는지 (이유: 요구에 없어 에이전트가 정한 규칙)
  ```diff
  +    /**
  +     * 앞뒤 공백 제거·영문 소문자(A~Z만)·빈 값 제거·중복 제거(입력 순서 유지) 후 각 1~20자, 최대 10개인지 검증한다.
  +     * 쉼표가 든 태그는 거부한다. 지도 검색의 단일 tags 파라미터를 Spring이 쉼표로 나누므로 저장과 검색이 어긋나지 않게 한다.
  +     * null이면 "값 없음"을 구분할 수 있도록 null을 그대로 돌려준다. 위반 시 ERR_PLACE_INVALID_TAG.
  +     */
  +    public static List<String> normalize(List<String> rawTags) {
  +        if (rawTags == null) {
  +            return null;
  +        }
  +        Set<String> normalized = new LinkedHashSet<>();
  +        for (String raw : rawTags) {
  +            if (raw == null) {
  +                continue;
  +            }
  +            // strip()은 trim()과 달리 전각 공백 같은 유니코드 공백도 지운다.
  +            String tag = toLowerAsciiOnly(raw.strip());
  +            if (tag.isEmpty()) {
  +                continue;
  +            }
  +            if (tag.indexOf(TAG_SEPARATOR) >= 0) {
  +                throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_TAG);
  +            }
  +            // MySQL VARCHAR 길이는 문자(코드 포인트) 수라 length() 대신 codePointCount로 센다.
  +            if (tag.codePointCount(0, tag.length()) > MAX_TAG_LENGTH) {
  +                throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_TAG);
  +            }
  +            normalized.add(tag);
  +            // 매우 긴 입력 목록을 끝까지 돌지 않도록 개수 초과가 확정되면 바로 거부한다.
  +            if (normalized.size() > MAX_TAG_COUNT) {
  +                throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_TAG);
  +            }
  +        }
  +        return List.copyOf(normalized);
  +    }
  +
  +    /** 영문 대문자 A~Z만 소문자로 바꾼다. toLowerCase는 그리스·키릴 등 다른 대문자까지 바꿔 서로 다른 태그를 합치므로 쓰지 않는다. */
  +    private static String toLowerAsciiOnly(String value) {
  +        StringBuilder builder = new StringBuilder(value.length());
  +        for (int i = 0; i < value.length(); i++) {
  +            char ch = value.charAt(i);
  +            builder.append(ch >= 'A' && ch <= 'Z' ? (char)(ch + ('a' - 'A')) : ch);
  +        }
  +        return builder.toString();
  +    }
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/domain/entity/Place.java:74-90` — @ElementCollection 매핑이 SQL의 테이블·컬럼과 같은지 (이유: ddl-auto=none이라 틀리면 운영에서만 실패)
  ```diff
  @@ -64,8 +72,18 @@
       @Column(name = "pl_lng")
       private Double plLng; // 경도
   
  +    // 장소 태그 (tb_place_tag). 정규화된 값만 들어가며, 장소 삭제 시 Hibernate가 컬렉션 행을 먼저 지운다.
  +    @ElementCollection
  +    @CollectionTable(name = "tb_place_tag", joinColumns = @JoinColumn(name = "pl_srl"))
  +    @Column(name = "tag_nm", length = PlaceTags.MAX_TAG_LENGTH, nullable = false)
  +    private Set<String> tags = new LinkedHashSet<>();
  +
       public Place(PlaceRequest request) {
           validCheck(request);
  +        List<String> normalizedTags = PlaceTags.normalize(request.getTags()); // 필드를 채우기 전에 검증
  +        if (normalizedTags != null) {
  +            this.tags.addAll(normalizedTags);
  +        }
           // this.prefer = prefer; TODO: 취향 추가하기
           this.plNm = request.getPlNm();
           this.plDesc = request.getPlDesc();
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/domain/entity/Place.java:150-172` — PATCH의 태그 null/[]/교체 규칙 (이유: 웹이 따라야 하는 계약, 기존 PATCH 빈 값 규칙과 일관성)
  ```diff
  @@ -133,6 +154,20 @@
               isValidLongitude(request.getPlLng());
               this.plLng = request.getPlLng();
           }
  +        if (newTags != null) {
  +            replaceTags(newTags);
  +        }
  +    }
  +
  +    /** 태그 목록을 읽기 전용으로 돌려준다. 변경은 updatePlace로만 한다. */
  +    public Set<String> getTags() {
  +        return Collections.unmodifiableSet(tags);
  +    }
  +
  +    /** 태그를 새 목록으로 교체한다. 남는 태그는 그대로 두어 빠진 태그 DELETE와 새 태그 INSERT만 나가게 한다. */
  +    private void replaceTags(List<String> newTags) {
  +        tags.retainAll(newTags);
  +        tags.addAll(newTags);
       }
   
       private static String blankToNull(String value) {
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/controller/PlaceController.java:46-62` — 새 쿼리 파라미터 이름·형식이 웹 연동에 맞는지 (이유: 외부 API 계약, 테스트로 못 잡는 연동)
  ```diff
  @@ -42,16 +43,22 @@
   
       private final PlaceService placeService;
   
  -    /** 지도 화면 사각형 영역 안의 장소 마커를 조회한다. 좌표 검증은 MapBound 생성자가 맡는다. */
  +    /**
  +     * 지도 화면 사각형 영역 안의 장소 마커를 조회한다. 선택 파라미터 keyword, tags(tags=a&tags=b 또는 tags=a,b)로 거른다.
  +     * 좌표 검증은 MapBound, 검색어·태그 검증은 PlaceSearchCondition 생성자가 맡는다.
  +     */
       @GetMapping
       public ResponseEntity<ApiResponse<List<PlaceMarkerResponse>>> findPlacesInMap(
               @RequestParam Double swLat,
               @RequestParam Double swLng,
               @RequestParam Double neLat,
  -            @RequestParam Double neLng
  +            @RequestParam Double neLng,
  +            @RequestParam(required = false) String keyword,
  +            @RequestParam(required = false) List<String> tags
       ) {
           MapBound mapBound = new MapBound(swLat, swLng, neLat, neLng);
  -        return ApiResponse.ok(SUC_PLACE_FIND, placeService.findPlacesInMap(mapBound));
  +        PlaceSearchCondition condition = new PlaceSearchCondition(keyword, tags);
  +        return ApiResponse.ok(SUC_PLACE_FIND, placeService.findPlacesInMap(mapBound, condition));
       }
   
       /** 장소 상세를 조회한다. */
  ```

## 훑어보면 되는 곳
- `PlaceSearchCondition.java`: keyword·tags 정규화와 LIKE 이스케이프
- `PlaceMarkerResponse.java`, `PlaceDetailResponse.java`: 정렬된 tags 응답
- `PlaceRequest.java`: tags 필드 추가
- `ExceptionCode.java`: `ERR_PLACE_INVALID_TAG`, `ERR_PLACE_INVALID_KEYWORD`(400, 고정 메시지)

## 자동으로 확인한 것
- unit-tests: passed (place·file·global·user 247건, `PickPlaceApiApplicationTests`는 localhost MySQL이라 제외)
- lint: passed
- build: passed
- integration-tests: passed (H2 MySQL 모드)
- api-contract-tests: passed (MockMvc)
- concurrency-review: passed (태그 교체는 기존 장소 행 락 안에서 실행)
- db-review: passed (매핑·DDL 일치, Σ/σ 등 UNIQUE 충돌 없음)
- sast: passed · injection-review: passed
- dependency-scan: waived — 기존 Spring Boot 취약점(#24) (사용자 승인)
- secrets-scan: waived — 커밋 안 된 docs/project/·증거 파일 오탐 (사용자 승인)
- cross-review: Codex 지적 3건 → 확인자 2명: F4 확인(쉼표 태그 검색 오류, 수정), F5 기각(공백 keyword 무시는 의도), F6 확인(영문 외 대소문자, 수정)
- 남은 minor: F1 — 앞 와일드카드 LIKE는 인덱스를 못 써서 넓은 영역 검색이 느릴 수 있음(실DB에서 `SHOW INDEX FROM tb_place`·`EXPLAIN` 확인 필요)

## 에이전트가 정한 것
- 태그 규칙(1~20자, 최대 10개, 영문만 소문자, 쉼표 금지) — 기존 취향 길이(40자)·관례와 검색 정확성 — 기획과 다르면 규칙 상수만 바꾸면 됨
- 태그 필터는 OR(하나라도) — 지도 탐색에서 결과가 너무 줄지 않게 — AND가 필요하면 쿼리 조건 변경
- 공백만인 keyword는 400이 아니라 무시 — 선택 파라미터라 생략과 같게 처리 — 엄격 검증 원하면 조건 한 줄
- 키워드 오류 코드 `ERR_PLACE_INVALID_KEYWORD` 새로 추가 — 태그 오류와 구분 — 웹이 코드로 분기
