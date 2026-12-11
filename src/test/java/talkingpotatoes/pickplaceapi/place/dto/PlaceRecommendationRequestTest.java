package talkingpotatoes.pickplaceapi.place.dto;

import static org.junit.jupiter.api.Assertions.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.domain.GeoPoint;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;

@DisplayName("추천 요청 파라미터 정규화·검증 테스트")
class PlaceRecommendationRequestTest {

    @Test
    void 파라미터가_없으면_LATEST_20개_기준좌표_태그없음이다() {
        // When
        PlaceRecommendationRequest request = PlaceRecommendationRequest.of(null, null, null, null, null);

        // Then
        assertAll(
                () -> assertEquals(RecommendationType.LATEST, request.sort()),
                () -> assertEquals(20, request.size()),
                () -> assertNull(request.origin()),
                () -> assertEquals(List.of(), request.tags())
        );
    }

    @Test
    void 정렬은_대소문자와_앞뒤공백을_무시하고_빈값은_기본값이다() {
        assertEquals(RecommendationType.POPULAR,
                PlaceRecommendationRequest.of("popular", null, null, null, null).sort());
        assertEquals(RecommendationType.DISTANCE, PlaceRecommendationRequest.of(" DiStAnCe ", null, null, null, null)
                .sort());
        assertEquals(RecommendationType.TAGS, PlaceRecommendationRequest.of("TAGS", null, null, null, null).sort());
        assertEquals(RecommendationType.LATEST, PlaceRecommendationRequest.of("  ", null, null, null, null).sort());
    }

    @Test
    void 모르는_정렬이면_400_ERR_PLACE_INVALID_RECOMMENDATION_SORT다() {
        assertError(ERR_PLACE_INVALID_RECOMMENDATION_SORT,
                () -> PlaceRecommendationRequest.of("random", null, null, null, null));
        assertError(ERR_PLACE_INVALID_RECOMMENDATION_SORT,
                () -> PlaceRecommendationRequest.of("latest,popular", null, null, null, null));
    }

    @Test
    void 개수는_1부터_50까지만_허용한다() {
        assertEquals(1, PlaceRecommendationRequest.of(null, 1, null, null, null).size());
        assertEquals(50, PlaceRecommendationRequest.of(null, 50, null, null, null).size());
        assertError(ERR_PLACE_INVALID_RECOMMENDATION_SIZE,
                () -> PlaceRecommendationRequest.of(null, 0, null, null, null));
        assertError(ERR_PLACE_INVALID_RECOMMENDATION_SIZE,
                () -> PlaceRecommendationRequest.of(null, 51, null, null, null));
        assertError(ERR_PLACE_INVALID_RECOMMENDATION_SIZE,
                () -> PlaceRecommendationRequest.of(null, -1, null, null, null));
    }

    @Test
    void 위도경도가_모두있으면_기준좌표가_된다() {
        // When
        PlaceRecommendationRequest request = PlaceRecommendationRequest.of("distance", null, 37.5, 127.0, null);

        // Then
        assertEquals(new GeoPoint(37.5, 127.0), request.origin());
    }

    @Test
    void 위도경도중_하나만있으면_400_ERR_PLACE_INVALID_RECOMMENDATION_ORIGIN이다() {
        assertError(ERR_PLACE_INVALID_RECOMMENDATION_ORIGIN,
                () -> PlaceRecommendationRequest.of("distance", null, 37.5, null, null));
        assertError(ERR_PLACE_INVALID_RECOMMENDATION_ORIGIN,
                () -> PlaceRecommendationRequest.of("distance", null, null, 127.0, null));
    }

    @Test
    void 좌표범위를_벗어나거나_NaN이면_400이다() {
        assertError(ERR_PLACE_INVALID_LATITUDE, () -> PlaceRecommendationRequest.of(null, null, 90.1, 0.0, null));
        assertError(ERR_PLACE_INVALID_LATITUDE, () -> PlaceRecommendationRequest.of(null, null, Double.NaN, 0.0, null));
        assertError(ERR_PLACE_INVALID_LONGITUDE, () -> PlaceRecommendationRequest.of(null, null, 0.0, -180.1, null));
        assertError(ERR_PLACE_INVALID_LONGITUDE,
                () -> PlaceRecommendationRequest.of(null, null, 0.0, Double.NaN, null));
        assertError(ERR_PLACE_INVALID_LONGITUDE,
                () -> PlaceRecommendationRequest.of(null, null, 0.0, Double.POSITIVE_INFINITY, null));
    }

    @Test
    void 태그는_장소태그규칙으로_정규화하고_규칙위반이면_400이다() {
        // When
        PlaceRecommendationRequest request = PlaceRecommendationRequest.of("tags", null, null, null,
                List.of(" Night ", "night", "", "야경"));

        // Then
        assertEquals(List.of("night", "야경"), request.tags());
        List<String> eleven = IntStream.rangeClosed(1, 11).mapToObj(i -> "tag" + i).toList();
        assertError(ERR_PLACE_INVALID_TAG, () -> PlaceRecommendationRequest.of("tags", null, null, null, eleven));
        assertError(ERR_PLACE_INVALID_TAG,
                () -> PlaceRecommendationRequest.of("tags", null, null, null, List.of("a".repeat(21))));
    }

    private static void assertError(ExceptionCode code, Executable executable) {
        PlaceException exception = assertThrows(PlaceException.class, executable);
        assertEquals(code.name(), exception.getCode());
        assertEquals(code.getStatus(), exception.getStatus());
    }
}
