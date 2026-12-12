package talkingpotatoes.pickplaceapi.place.dto;

import static org.junit.jupiter.api.Assertions.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_PLACE_INVALID_KEYWORD;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_PLACE_INVALID_TAG;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import talkingpotatoes.pickplaceapi.global.exception.PlaceException;

@DisplayName("지도 검색 조건 테스트")
class PlaceSearchConditionTest {

    @Test
    void 검색어와_태그가_없으면_필터가_없다() {
        PlaceSearchCondition condition = new PlaceSearchCondition(null, null);

        assertAll(
                () -> assertNull(condition.keyword()),
                () -> assertFalse(condition.hasKeyword()),
                () -> assertEquals(List.of(), condition.tags()),
                () -> assertFalse(condition.hasTags()),
                () -> assertEquals(PlaceSearchCondition.empty(), condition)
        );
    }

    @Test
    void 공백뿐인_검색어와_빈_태그는_무시한다() {
        PlaceSearchCondition condition = new PlaceSearchCondition("   ", List.of("", "  "));

        assertFalse(condition.hasKeyword());
        assertFalse(condition.hasTags());
    }

    @Test
    void 검색어는_앞뒤공백만_제거하고_대소문자는_유지한다() {
        PlaceSearchCondition condition = new PlaceSearchCondition("  Seoul 야경 ", null);

        assertEquals("Seoul 야경", condition.keyword());
        assertTrue(condition.hasKeyword());
    }

    @Test
    void 검색어는_50자까지_허용하고_51자면_ERR_PLACE_INVALID_KEYWORD다() {
        assertEquals(50, new PlaceSearchCondition(" " + "가".repeat(50) + " ", null).keyword().length());

        PlaceException exception = assertThrows(PlaceException.class,
                () -> new PlaceSearchCondition("a".repeat(51), null));
        assertEquals(ERR_PLACE_INVALID_KEYWORD.name(), exception.getCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
    }

    @Test
    void 태그는_장소태그와_같은규칙으로_정규화한다() {
        PlaceSearchCondition condition = new PlaceSearchCondition(null, List.of(" Night ", "night", "야경"));

        assertEquals(List.of("night", "야경"), condition.tags());
        assertTrue(condition.hasTags());
    }

    @Test
    void 태그가_11개면_ERR_PLACE_INVALID_TAG다() {
        List<String> eleven = IntStream.rangeClosed(1, 11).mapToObj(i -> "tag" + i).toList();

        PlaceException exception = assertThrows(PlaceException.class, () -> new PlaceSearchCondition(null, eleven));
        assertEquals(ERR_PLACE_INVALID_TAG.name(), exception.getCode());
    }

    @Test
    void 검색어의_LIKE_와일드카드와_이스케이프문자는_문자그대로_검색되도록_이스케이프한다() {
        assertEquals("%100!%!_a\\b!!%", new PlaceSearchCondition("100%_a\\b!", null).keywordPattern());
        assertEquals("%경복궁%", new PlaceSearchCondition("경복궁", null).keywordPattern());
    }
}
