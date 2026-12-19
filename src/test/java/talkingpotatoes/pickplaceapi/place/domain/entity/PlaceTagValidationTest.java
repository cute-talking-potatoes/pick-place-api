package talkingpotatoes.pickplaceapi.place.domain.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceTagRequest;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;

class PlaceTagValidationTest {

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidTags")
    void 유효하지_않은_태그로_장소를_등록할_수_없다(String scenario, List<PlaceTagRequest> tags) {
        assertThrows(IllegalArgumentException.class, () -> new Place(createRequest(tags)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidTags")
    void 유효하지_않은_태그로_수정하면_기존_태그가_유지된다(String scenario, List<PlaceTagRequest> tags) {
        Place place = new Place(createRequest(List.of(
                new PlaceTagRequest(PreferenceCategory.BACKGROUND, "자연"),
                new PlaceTagRequest(PreferenceCategory.TIME_SLOT, "야간")
        )));
        Set<PlaceTag> existingTags = Set.copyOf(place.getTags());

        assertThrows(IllegalArgumentException.class,
                () -> place.updatePlace(new PlaceRequest(null, null, null, null, null, null, null, tags)));

        assertEquals(existingTags, place.getTags());
    }

    @Test
    void 최대_40개의_태그와_앞뒤_공백을_제외한_40자_값은_허용한다() {
        List<PlaceTagRequest> tags = distinctTags(39);
        String maxLengthValue = "가".repeat(40);
        List<PlaceTagRequest> boundaryTags = Stream.concat(tags.stream(),
                Stream.of(new PlaceTagRequest(PreferenceCategory.STYLE, "\u3000" + maxLengthValue + "\u3000")))
                .toList();

        Place place = new Place(createRequest(boundaryTags));

        assertEquals(40, place.getTags().size());
        assertTrue(place.getTags().contains(new PlaceTag(PreferenceCategory.STYLE, maxLengthValue)));
    }

    private static Stream<Arguments> invalidTags() {
        PlaceTagRequest valid = new PlaceTagRequest(PreferenceCategory.STYLE, "감성");
        return Stream.of(
                Arguments.of("MOOD 분류", List.of(valid, new PlaceTagRequest(PreferenceCategory.MOOD, "차분"))),
                Arguments.of("공백 제거 후 중복", List.of(valid, new PlaceTagRequest(PreferenceCategory.STYLE, " 감성 "))),
                Arguments.of("태그 41개", distinctTags(41)),
                Arguments.of("null 태그", Arrays.asList(valid, null)),
                Arguments.of("null 분류", List.of(valid, new PlaceTagRequest(null, "차분"))),
                Arguments.of("null 값", List.of(valid, new PlaceTagRequest(PreferenceCategory.STYLE, null))),
                Arguments.of("공백 값", List.of(valid, new PlaceTagRequest(PreferenceCategory.STYLE, " "))),
                Arguments.of("41자 값", List.of(valid, new PlaceTagRequest(PreferenceCategory.STYLE, "가".repeat(41))))
        );
    }

    private static List<PlaceTagRequest> distinctTags(int count) {
        return IntStream.range(0, count)
                .mapToObj(index -> new PlaceTagRequest(PreferenceCategory.BACKGROUND, "태그" + index))
                .toList();
    }

    private static PlaceRequest createRequest(List<PlaceTagRequest> tags) {
        return new PlaceRequest("장소", "설명", "서울", null, null, 37.5, 127.0, tags);
    }
}
