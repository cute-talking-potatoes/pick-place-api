# 리뷰 안내 — issue14-recommend (#14 메인 지도·장소 추천 · 3단계 추천 목록)

- 위험도: HIGH · 확인 토큰: 7f8fae9d9301
- 한 줄 요약: `GET /api/places/recommendations`로 최신순·인기순·거리순·취향(태그) 추천 목록을 조회하고, 추천 방식은 전략 빈으로 분리해 새 방식(AI 등)을 빈 하나로 붙일 수 있게 했다.

## 구현한 기능
1. 추천 목록 `GET /api/places/recommendations?sort=LATEST|POPULAR|DISTANCE|TAGS&size=&lat=&lng=&tags=` — 기본 LATEST, size 1~50(기본 20), 로그인 필요. 응답 `data {appliedSort, places[]}`, 각 장소는 마커 필드 + `distanceKm`·`matchedTagCount`(해당 방식이 아니면 null).
   - 흐름: `PlaceRecommendationController.java:findRecommendations` → `PlaceRecommendationRequest.java:of` → `PlaceRecommendationService.java:recommend` → `RecommendationContextResolver.java:resolve` → `{Latest|Popular|Distance|Tag}RecommendationStrategy.java:recommend` → `PlaceRecommendationRepository` → `PlaceMarkerAssembler.java:toMarkers`
   - 테스트: `PlaceRecommendationControllerTest.java`, `PlaceRecommendationRequestTest.java`
2. 최신순: 장소 번호 내림차순. 인기순: 좋아요 수 내림차순, 같으면 최신순.
   - 테스트: `PlaceRecommendationIntegrationTest.java`
3. 거리순: 요청 lat·lng → 없으면 내 프로필 출발지 좌표 → 둘 다 없으면 400. 하버사인 km, 가까운 순.
   - 테스트: `PlaceRecommendationIntegrationTest.java`(날짜변경선 포함), `PlaceRecommendationStrategyTest.java`
4. 취향 추천(TAGS): 요청 tags → 없으면 내 온보딩 취향 값(태그 규칙으로 정규화) → 둘 다 없으면 인기순으로 대체(`appliedSort=POPULAR`). 겹치는 태그 수 내림차순, 0개는 제외.
   - 테스트: `RecommendationContextResolverTest.java`, `PlaceRecommendationIntegrationTest.java`
5. 구조: `PlaceRecommendationStrategy` 인터페이스 + 방식별 빈 + EnumMap. 빠지거나 겹친 전략은 앱 시작 때 실패. 기존 장소 등록·조회·지도 코드는 바꾸지 않음.
   - 테스트: `PlaceRecommendationServiceTest.java`

## 꼭 직접 확인할 곳
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/repository/PlaceRecommendationRepository.java:1-82` — 4가지 순위 JPQL(하버사인 식, GROUP BY, 태그 COUNT DISTINCT)이 바인딩만 쓰고 MySQL 8에서 맞게 동작할지 (이유: 새 쿼리, H2로만 실행, 전체 스캔이라 데이터 증가 시 성능)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.repository;
  +
  +import java.util.Collection;
  +import java.util.List;
  +
  +import org.springframework.data.domain.Pageable;
  +import org.springframework.data.jpa.repository.Query;
  +import org.springframework.data.repository.Repository;
  +import org.springframework.data.repository.query.Param;
  +
  +import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
  +
  +/**
  + * 추천 순위 조회 Repository
  + * <pre>
  + *  - 지도·등록·수정이 쓰는 PlaceRepository와 분리해 추천 쿼리 변경이 다른 기능에 닿지 않게 한다.
  + *  - 순위 쿼리는 장소 번호(와 근거 값)만 상위 Pageable 크기만큼 돌려주고, 장소는 findAllWithTagsByPlSrlIn으로 한 번에 읽는다.
  + *    컬렉션 fetch join과 LIMIT을 같이 쓰면 Hibernate가 메모리에서 자르므로 두 단계로 나눈다.
  + *  - 모든 순위의 마지막 기준은 plSrl 내림차순(최신순)이라 결과 순서가 항상 같다.
  + * </pre>
  + */
  +public interface PlaceRecommendationRepository extends Repository<Place, Long> {
  +
  +    /** 등록 최신순 장소 번호. IDENTITY PK는 등록 순서대로 커지고 인덱스가 있어 createdAt 대신 쓴다. */
  +    @Query("SELECT p.plSrl FROM Place p ORDER BY p.plSrl DESC")
  +    List<Long> findLatestPlSrls(Pageable pageable);
  +
  +    /** 좋아요 수 내림차순, 같으면 최신순 장소 번호. 좋아요 없는 장소도 0으로 포함한다. */
  +    @Query("""
  +                SELECT p.plSrl
  +                FROM Place p
  +                LEFT JOIN PlaceLike l ON l.place = p
  +                GROUP BY p.plSrl
  +                ORDER BY COUNT(l) DESC, p.plSrl DESC
  +            """)
  +    List<Long> findPopularPlSrls(Pageable pageable);
  +
  +    /**
  +     * 기준 좌표에서 가까운 순 장소 번호와 하버사인 중간값 a.
  +     * a는 거리와 단조 증가 관계라 a로 정렬하면 거리순이다. asin·sqrt는 정의역 오차를 피하려고 애플리케이션에서 계산한다.
  +     * cos(기준 위도)는 상수라 cosLat으로 받는다. 좌표가 없는 장소는 제외한다. (MySQL 8·H2 모두 sin·cos·radians·power 지원)
  +     */
  +    @Query("""
  +                SELECT new talkingpotatoes.pickplaceapi.place.repository.PlaceDistanceRank(
  +                    p.plSrl,
  +                    power(sin(radians(p.plLat - :lat) / 2), 2)
  +                        + :cosLat * cos(radians(p.plLat)) * power(sin(radians(p.plLng - :lng) / 2), 2)
  +                )
  +                FROM Place p
  +                WHERE p.plLat IS NOT NULL AND p.plLng IS NOT NULL
  +                ORDER BY power(sin(radians(p.plLat - :lat) / 2), 2)
  +                        + :cosLat * cos(radians(p.plLat)) * power(sin(radians(p.plLng - :lng) / 2), 2) ASC,
  +                    p.plSrl DESC
  +            """)
  +    List<PlaceDistanceRank> findNearestRanks(
  +            @Param("lat") double lat,
  +            @Param("lng") double lng,
  +            @Param("cosLat") double cosLat,
  +            Pageable pageable
  +    );
  +
  +    /**
  +     * 기준 태그와 겹치는 태그 수 내림차순, 같으면 좋아요 수·최신순. 겹치는 태그가 없는 장소는 내부 조인으로 빠진다.
  +     * 태그와 좋아요를 함께 조인하면 행이 곱해지므로 DISTINCT로 센다.
  +     */
  +    @Query("""
  +                SELECT new talkingpotatoes.pickplaceapi.place.repository.PlaceTagRank(
  +                    p.plSrl, COUNT(DISTINCT t), COUNT(DISTINCT l)
  +                )
  +                FROM Place p
  +                JOIN p.tags t
  +                LEFT JOIN PlaceLike l ON l.place = p
  +                WHERE t IN :tags
  +                GROUP BY p.plSrl
  +                ORDER BY COUNT(DISTINCT t) DESC, COUNT(DISTINCT l) DESC, p.plSrl DESC
  +            """)
  +    List<PlaceTagRank> findTagRanks(@Param("tags") Collection<String> tags, Pageable pageable);
  +
  +    /** 순위 쿼리가 고른 장소들을 태그와 함께 한 번에 읽는다. 순서는 보장하지 않는다. */
  +    @Query("SELECT DISTINCT p FROM Place p LEFT JOIN FETCH p.tags WHERE p.plSrl IN :plSrls")
  +    List<Place> findAllWithTagsByPlSrlIn(@Param("plSrls") Collection<Long> plSrls);
  +}
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/service/recommendation/RecommendationContextResolver.java:1-86` — 거리 기준 좌표·취향 태그를 세션 회원 것으로만 가져오는지, 대체 규칙(프로필 → 400 / 취향 없음 → 인기순) (이유: 회원 데이터 사용, 요청하신 기준)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.service.recommendation;
  +
  +import java.util.List;
  +import java.util.Objects;
  +import java.util.Optional;
  +
  +import org.springframework.stereotype.Component;
  +
  +import lombok.RequiredArgsConstructor;
  +import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
  +import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
  +import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
  +import talkingpotatoes.pickplaceapi.place.domain.GeoPoint;
  +import talkingpotatoes.pickplaceapi.place.domain.PlaceTags;
  +import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationRequest;
  +import talkingpotatoes.pickplaceapi.user.domain.entity.Preference;
  +import talkingpotatoes.pickplaceapi.user.domain.entity.UserDetails;
  +import talkingpotatoes.pickplaceapi.user.domain.repository.UserDetailsRepository;
  +
  +/**
  + * 요청에서 전략이 쓸 기준값(좌표·태그)을 정한다. 요청 값 → 로그인 회원 프로필 순서로 찾는다.
  + * 프로필은 요청 값이 없을 때만 읽는다(LATEST·POPULAR는 읽지 않음). 호출하는 쪽의 트랜잭션 안에서 실행된다.
  + */
  +@Component
  +@RequiredArgsConstructor
  +public class RecommendationContextResolver {
  +
  +    private final UserInfoProvider userInfoProvider;
  +    private final UserDetailsRepository userDetailsRepository;
  +
  +    /** 추천 조건을 만든다. DISTANCE 기준 좌표가 없으면 400, TAGS 기준 태그가 없으면 POPULAR로 바꾼다. */
  +    public RecommendationContext resolve(PlaceRecommendationRequest request) {
  +        return switch (request.sort()) {
  +            case DISTANCE -> new RecommendationContext(
  +                    RecommendationType.DISTANCE, request.size(), resolveOrigin(request), List.of());
  +            case TAGS -> {
  +                List<String> tags = request.tags().isEmpty() ? profileTags() : request.tags();
  +                yield tags.isEmpty()
  +                        ? new RecommendationContext(RecommendationType.POPULAR, request.size(), null, List.of())
  +                        : new RecommendationContext(RecommendationType.TAGS, request.size(), null, tags);
  +            }
  +            default -> new RecommendationContext(request.sort(), request.size(), null, List.of());
  +        };
  +    }
  +
  +    private GeoPoint resolveOrigin(PlaceRecommendationRequest request) {
  +        if (request.origin() != null) {
  +            return request.origin();
  +        }
  +        return currentUserDetails()
  +                .filter(details -> details.getLatitude() != null && details.getLongitude() != null)
  +                .map(details -> new GeoPoint(
  +                        details.getLatitude().doubleValue(), details.getLongitude().doubleValue()))
  +                .orElseThrow(() -> new PlaceException(ExceptionCode.ERR_PLACE_RECOMMENDATION_ORIGIN_REQUIRED));
  +    }
  +
  +    /**
  +     * 온보딩 취향 값을 장소 태그 규칙으로 정규화한다. 규칙 위반 값(21자 이상, 쉼표 포함)은 건너뛴다.
  +     * 취향은 온보딩 검증으로 최대 40개라 개수는 자르지 않는다. 정렬해 쿼리 파라미터 순서를 고정한다.
  +     */
  +    private List<String> profileTags() {
  +        return currentUserDetails()
  +                .map(details -> details.getPreferences().stream()
  +                        .map(Preference::getValue)
  +                        .map(RecommendationContextResolver::normalizeOrNull)
  +                        .filter(Objects::nonNull)
  +                        .distinct()
  +                        .sorted()
  +                        .toList())
  +                .orElse(List.of());
  +    }
  +
  +    private static String normalizeOrNull(String value) {
  +        try {
  +            List<String> normalized = PlaceTags.normalize(List.of(value));
  +            return normalized.isEmpty() ? null : normalized.get(0);
  +        } catch (PlaceException exception) {
  +            return null;
  +        }
  +    }
  +
  +    private Optional<UserDetails> currentUserDetails() {
  +        return userDetailsRepository.findByUser_UserSrl(userInfoProvider.getUserSrl());
  +    }
  +}
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/service/recommendation/PlaceRecommendationService.java:1-69` — 전략 선택과 하나의 읽기 전용 트랜잭션 경계 (이유: 확장 구조의 핵심, 트랜잭션 경계)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.service.recommendation;
  +
  +import java.util.ArrayList;
  +import java.util.EnumMap;
  +import java.util.List;
  +import java.util.Map;
  +
  +import org.springframework.stereotype.Service;
  +import org.springframework.transaction.annotation.Transactional;
  +
  +import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationRequest;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.RecommendedPlaceResponse;
  +import talkingpotatoes.pickplaceapi.place.service.PlaceMarkerAssembler;
  +
  +/**
  + * 추천 장소 목록 서비스. 기준값 결정(Resolver) → 방식별 전략 선택 → 마커 조립(PlaceMarkerAssembler)을 잇는다.
  + * 지도·등록 흐름(PlaceService)과 분리해 추천 방식이 바뀌어도 그쪽 코드에 닿지 않게 한다.
  + */
  +@Service
  +public class PlaceRecommendationService {
  +
  +    private final RecommendationContextResolver contextResolver;
  +    private final PlaceMarkerAssembler placeMarkerAssembler;
  +    private final Map<RecommendationType, PlaceRecommendationStrategy> strategies;
  +
  +    /** 등록된 전략 빈을 방식별 맵으로 만든다. 방식이 겹치거나 빠지면 애플리케이션 시작 시 실패한다. */
  +    public PlaceRecommendationService(
  +            RecommendationContextResolver contextResolver,
  +            PlaceMarkerAssembler placeMarkerAssembler,
  +            List<PlaceRecommendationStrategy> strategyBeans
  +    ) {
  +        this.contextResolver = contextResolver;
  +        this.placeMarkerAssembler = placeMarkerAssembler;
  +        Map<RecommendationType, PlaceRecommendationStrategy> map = new EnumMap<>(RecommendationType.class);
  +        for (PlaceRecommendationStrategy strategy : strategyBeans) {
  +            if (map.putIfAbsent(strategy.type(), strategy) != null) {
  +                throw new IllegalStateException("추천 방식 " + strategy.type() + "의 전략이 둘 이상입니다.");
  +            }
  +        }
  +        for (RecommendationType type : RecommendationType.values()) {
  +            if (!map.containsKey(type)) {
  +                throw new IllegalStateException("추천 방식 " + type + "의 전략이 없습니다.");
  +            }
  +        }
  +        this.strategies = map;
  +    }
  +
  +    /**
  +     * 추천 장소를 순서대로 조회한다. 읽기 전용 트랜잭션 하나에서 순위·장소·사진·좋아요 수를 읽어
  +     * (MySQL REPEATABLE READ의 같은 스냅샷) 순위와 응답의 likeCount가 어긋나지 않게 한다.
  +     */
  +    @Transactional(readOnly = true)
  +    public PlaceRecommendationResponse recommend(PlaceRecommendationRequest request) {
  +        RecommendationContext context = contextResolver.resolve(request);
  +        List<RecommendedPlace> recommended = strategies.get(context.type()).recommend(context);
  +        List<PlaceMarkerResponse> markers = placeMarkerAssembler.toMarkers(
  +                recommended.stream().map(RecommendedPlace::place).toList());
  +
  +        List<RecommendedPlaceResponse> places = new ArrayList<>(recommended.size());
  +        for (int i = 0; i < recommended.size(); i++) {
  +            RecommendedPlace item = recommended.get(i);
  +            places.add(new RecommendedPlaceResponse(markers.get(i), item.distanceKm(), item.matchedTagCount()));
  +        }
  +        return new PlaceRecommendationResponse(context.type(), places);
  +    }
  +}
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/dto/PlaceRecommendationRequest.java:1-41` — sort·size·좌표·태그 검증 규칙(정렬과 무관한 파라미터도 검증) (이유: 요구에 없어 에이전트가 정한 입력 규칙)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.dto;
  +
  +import java.util.List;
  +
  +import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
  +import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
  +import talkingpotatoes.pickplaceapi.place.domain.GeoPoint;
  +import talkingpotatoes.pickplaceapi.place.domain.PlaceTags;
  +import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
  +
  +/**
  + * 추천 장소 목록 요청 (GET /api/places/recommendations 의 sort, size, lat, lng, tags). 값은 of()에서 검증·정규화한다.
  + *
  + * @param sort   요청한 추천 방식 (기본 LATEST)
  + * @param size   돌려줄 최대 개수 (기본 20, 1~50)
  + * @param origin 요청 기준 좌표 (없으면 null)
  + * @param tags   정규화된 요청 태그 (없으면 빈 목록)
  + */
  +public record PlaceRecommendationRequest(
  +        RecommendationType sort,
  +        int size,
  +        GeoPoint origin,
  +        List<String> tags
  +) {
  +    public static final int DEFAULT_SIZE = 20;
  +    public static final int MIN_SIZE = 1;
  +    public static final int MAX_SIZE = 50;
  +
  +    /** 쿼리 파라미터를 검증해 요청을 만든다. 정렬과 관계없이 들어온 값은 모두 검증한다. */
  +    public static PlaceRecommendationRequest of(String sort, Integer size, Double lat, Double lng, List<String> tags) {
  +        RecommendationType type = RecommendationType.from(sort);
  +        int validSize = size == null ? DEFAULT_SIZE : size;
  +        if (validSize < MIN_SIZE || validSize > MAX_SIZE) {
  +            throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_RECOMMENDATION_SIZE);
  +        }
  +        GeoPoint origin = GeoPoint.ofNullable(lat, lng);
  +        List<String> normalizedTags = PlaceTags.normalize(tags);
  +        return new PlaceRecommendationRequest(type, validSize, origin,
  +                normalizedTags == null ? List.of() : normalizedTags);
  +    }
  +}
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/dto/RecommendedPlaceResponse.java:1-20` — 응답 모양(`data`가 객체, 마커 필드 펼침, 미해당 근거 필드는 null 유지) (이유: 웹 연동 계약)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.dto;
  +
  +import com.fasterxml.jackson.annotation.JsonInclude;
  +import com.fasterxml.jackson.annotation.JsonUnwrapped;
  +
  +/**
  + * 추천 장소 한 곳의 응답. 지도 마커 필드를 그대로 펼치고 추천 근거 필드를 덧붙인다.
  + * 근거 필드는 해당 방식이 아니면 null이며, 응답 형식이 방식마다 달라지지 않도록 null도 항상 내려준다.
  + *
  + * @param place           지도 마커 응답 (JSON에서는 펼쳐진다)
  + * @param distanceKm      기준 좌표에서의 거리(km, DISTANCE일 때만)
  + * @param matchedTagCount 기준 태그와 겹친 태그 수 (TAGS일 때만)
  + */
  +@JsonInclude(JsonInclude.Include.ALWAYS)
  +public record RecommendedPlaceResponse(
  +        @JsonUnwrapped PlaceMarkerResponse place,
  +        Double distanceKm,
  +        Integer matchedTagCount
  +) {
  +}
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/controller/PlaceRecommendationController.java:1-44` — 경로·파라미터 이름이 웹 화면과 맞는지 (이유: 외부 API 계약)
  ```diff
  +package talkingpotatoes.pickplaceapi.place.controller;
  +
  +import static talkingpotatoes.pickplaceapi.global.api.SuccessCode.*;
  +
  +import java.util.List;
  +
  +import org.springframework.http.ResponseEntity;
  +import org.springframework.web.bind.annotation.GetMapping;
  +import org.springframework.web.bind.annotation.RequestMapping;
  +import org.springframework.web.bind.annotation.RequestParam;
  +import org.springframework.web.bind.annotation.RestController;
  +
  +import lombok.RequiredArgsConstructor;
  +import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationRequest;
  +import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationResponse;
  +import talkingpotatoes.pickplaceapi.place.service.recommendation.PlaceRecommendationService;
  +
  +/**
  + * 추천 장소 목록 컨트롤러. 지도·등록 API(PlaceController)와 분리해 둔다.
  + */
  +@RestController
  +@RequiredArgsConstructor
  +@RequestMapping("/api/places")
  +public class PlaceRecommendationController {
  +
  +    private final PlaceRecommendationService recommendationService;
  +
  +    /**
  +     * 추천 장소 목록을 조회한다. sort=LATEST|POPULAR|DISTANCE|TAGS(대소문자 무시), size=1~50,
  +     * lat·lng(DISTANCE 기준 좌표), tags(TAGS 기준 태그, 반복 또는 쉼표 구분). 검증은 PlaceRecommendationRequest.of가 맡는다.
  +     */
  +    @GetMapping("/recommendations")
  +    public ResponseEntity<ApiResponse<PlaceRecommendationResponse>> findRecommendations(
  +            @RequestParam(required = false) String sort,
  +            @RequestParam(required = false) Integer size,
  +            @RequestParam(required = false) Double lat,
  +            @RequestParam(required = false) Double lng,
  +            @RequestParam(required = false) List<String> tags
  +    ) {
  +        PlaceRecommendationRequest request = PlaceRecommendationRequest.of(sort, size, lat, lng, tags);
  +        return ApiResponse.ok(SUC_PLACE_RECOMMENDATION_FIND, recommendationService.recommend(request));
  +    }
  +}
  ```

## 훑어보면 되는 곳
- `GeoPoint.java`(좌표 검증·하버사인), `RecommendationType.java`, `RankedPlaces.java`, `RecommendationContext.java`, `RecommendedPlace.java`, 각 전략 클래스
- `PlaceDistanceRank`, `PlaceTagRank`, `PlaceRecommendationResponse`
- `ExceptionCode`(추천 400 코드 4개), `SuccessCode`

## 자동으로 확인한 것
- unit-tests: passed (343건) · lint: passed · build: passed
- integration-tests: passed (H2, 쿼리 수 고정 4/5/6회로 N+1 없음 확인) · api-contract-tests: passed
- concurrency-review: passed (읽기 전용 단일 트랜잭션)
- sast: passed · injection-review: passed
- dependency-scan: waived (#24) · secrets-scan: waived (docs/project 오탐)
- cross-review: Codex 3건(근거 필드 null 노출, 최신순 기준, H2 격리) → 확인자 2명 모두 기각(원 계약이 허용한 동작, 운영 MySQL RR에서는 발생 안 함)
- 남은 minor: 추천 쿼리 전체 스캔(규모 증가 시 bounding box·인덱스·좋아요 수 캐시), MySQL 실행 미검증

## 에이전트가 정한 것
- 최신순은 등록 시각이 아니라 장소 번호 내림차순 — 인덱스가 있고 같은 시각 동률이 없음 — createdAt으로 바꾸려면 쿼리 ORDER BY만
- 거리는 DB에서 하버사인 중간값으로 정렬하고 km 변환은 Java에서 — 후보 축소 방식은 반경 추정·재조회가 필요해서 — 데이터가 커지면 bounding box 추가
- 응답 `data`를 `{appliedSort, places}` 객체로 — 취향 없음 시 인기순 대체를 웹에 알리기 위해
- 정렬과 무관한 파라미터도 검증(`sort=latest&lat=999`는 400) — 잘못된 입력을 조용히 무시하지 않음
- 순위 조회에 Pageable 사용(Limit 대신) — @Query 메서드의 Limit 지원을 문서로 확인하지 못해서
