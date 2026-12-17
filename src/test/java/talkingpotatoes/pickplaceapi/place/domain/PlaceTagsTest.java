package talkingpotatoes.pickplaceapi.place.domain;

import static org.junit.jupiter.api.Assertions.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_PLACE_INVALID_TAG;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import talkingpotatoes.pickplaceapi.global.exception.PlaceException;

@DisplayName("장소 태그 정규화 테스트")
class PlaceTagsTest {

    @Test
    void 널이면_널을_반환한다() {
        assertNull(PlaceTags.normalize(null));
    }

    @Test
    void 빈목록이면_빈목록을_반환한다() {
        assertEquals(List.of(), PlaceTags.normalize(List.of()));
    }

    @Test
    void 앞뒤공백제거_영문소문자_빈값제거_중복제거를_하고_입력순서를_유지한다() {
        List<String> raw = Arrays.asList("  Night ", "", "   ", null, "야경", "NIGHT", "Sunset", "야경");

        assertEquals(List.of("night", "야경", "sunset"), PlaceTags.normalize(raw));
    }

    @Test
    void 소문자변환은_로케일에_영향받지않는다() {
        assertEquals(List.of("title"), PlaceTags.normalize(List.of("TITLE")));
    }

    @Test
    void 영문대문자만_소문자로_바꾼다() {
        assertEquals(List.of("seoul"), PlaceTags.normalize(List.of("Seoul")));
    }

    @Test
    void 영문외_대소문자는_변환하지않아_서로다른_태그로_남는다() {
        assertEquals(List.of("Σ", "σ"), PlaceTags.normalize(List.of("Σ", "σ")));
        // 키릴·전각 영문·터키 İ도 그대로 둔다.
        assertEquals(List.of("Дом", "ＡＢＣ", "İstanbul"), PlaceTags.normalize(List.of("Дом", "ＡＢＣ", "İstanbul")));
    }

    @Test
    void 쉼표가_든_태그는_ERR_PLACE_INVALID_TAG다() {
        for (String tag : List.of("서울,야경", ",", " a, ")) {
            PlaceException exception = assertThrows(PlaceException.class,
                    () -> PlaceTags.normalize(List.of("night", tag)));
            assertEquals(ERR_PLACE_INVALID_TAG.name(), exception.getCode());
            assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        }
    }

    @Test
    void 정규화후_20자는_허용하고_21자는_ERR_PLACE_INVALID_TAG다() {
        String twenty = "가".repeat(20);

        assertEquals(List.of(twenty), PlaceTags.normalize(List.of("  " + twenty + "  ")));
        PlaceException exception = assertThrows(PlaceException.class,
                () -> PlaceTags.normalize(List.of("a".repeat(21))));
        assertEquals(ERR_PLACE_INVALID_TAG.name(), exception.getCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
    }

    @Test
    void 중복제거후_10개는_허용하고_11개는_ERR_PLACE_INVALID_TAG다() {
        List<String> ten = IntStream.rangeClosed(1, 10).mapToObj(i -> "tag" + i).toList();
        List<String> tenWithDuplicates = new ArrayList<>(ten);
        tenWithDuplicates.addAll(List.of("TAG1", " tag2 ", ""));
        List<String> eleven = IntStream.rangeClosed(1, 11).mapToObj(i -> "tag" + i).toList();

        assertEquals(ten, PlaceTags.normalize(tenWithDuplicates));
        PlaceException exception = assertThrows(PlaceException.class, () -> PlaceTags.normalize(eleven));
        assertEquals(ERR_PLACE_INVALID_TAG.name(), exception.getCode());
    }
}
