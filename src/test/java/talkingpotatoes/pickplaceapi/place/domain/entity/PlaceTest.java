package talkingpotatoes.pickplaceapi.place.domain.entity;

import static org.junit.jupiter.api.Assertions.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.ERR_PLACE_INVALID_TAG;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;

/**
 * @author : 박지혁
 * @since : 2026/06/21
 */
class PlaceTest {

    @Test
    void 장소를_생성한다() {
        PlaceRequest request = new PlaceRequest("경복궁", "", "서울 종로구 사직로 161 경복궁", "", "03045", 37.5786111111,
                126.9772222222);
        Place place = new Place(request);
        assertEquals("경복궁", place.getPlNm());
    }

    @Test
    void 장소명이유효하지않아_예외가발생한다() {
        PlaceRequest request = new PlaceRequest("", "", "서울 종로구 사직로 161 경복궁", "", "03045", 37.5786111111,
                126.9772222222);

        assertThrows(PlaceException.class, () -> new Place(request));
    }

    @Test
    void 위도가널값으로넘어와_예외가발생한다() {
        PlaceRequest request = new PlaceRequest("경복궁", "", "서울 종로구 사직로 161 경복궁", "", "03045", null,
                126.9772222222);

        assertThrows(PlaceException.class, () -> new Place(request));
    }

    @Test
    void 위도의값이최소값을넘어_예외가발생한다() {
        PlaceRequest request = new PlaceRequest("경복궁", "", "서울 종로구 사직로 161 경복궁", "", "03045", -90.1,
                126.9772222222);

        assertThrows(PlaceException.class, () -> new Place(request));
    }

    @Test
    void 위도의값이최소값으로_생성한다() {
        PlaceRequest request = new PlaceRequest("경복궁", "", "서울 종로구 사직로 161 경복궁", "", "03045", -90.0,
                126.9772222222);

        Place place = new Place(request);
        assertEquals(-90, place.getPlLat());
    }

    @Test
    void 위도의값이최대값을넘어_예외가발생한다() {
        PlaceRequest request = new PlaceRequest("경복궁", "", "서울 종로구 사직로 161 경복궁", "", "03045", 90.1,
                126.9772222222);

        assertThrows(PlaceException.class, () -> new Place(request));
    }

    @Test
    void 위도의값이최대값으로_생성한다() {
        PlaceRequest request = new PlaceRequest("경복궁", "", "서울 종로구 사직로 161 경복궁", "", "03045", 90.0,
                126.9772222222);

        Place place = new Place(request);
        assertEquals(90, place.getPlLat());
    }

    @Test
    void 경도가널값으로넘어가_예외가발생한다() {
        PlaceRequest request = new PlaceRequest("경복궁", "", "서울 종로구 사직로 161 경복궁", "", "03045", 37.5786111111,
                null);

        assertThrows(PlaceException.class, () -> new Place(request));
    }

    @Test
    void 경도의값이최소값을넘어_예외가발생한다() {
        PlaceRequest request = new PlaceRequest("경복궁", "", "서울 종로구 사직로 161 경복궁", "", "03045", 37.5786111111,
                -180.1);

        assertThrows(PlaceException.class, () -> new Place(request));
    }

    @Test
    void 경도의값이최소값으로_생성한다() {
        PlaceRequest request = new PlaceRequest("경복궁", "", "서울 종로구 사직로 161 경복궁", "", "03045", 37.5786111111,
                -180.0);

        Place place = new Place(request);
        assertEquals(-180.0, place.getPlLng());
    }

    @Test
    void 경도의값이최대값을넘어_예외가발생한다() {
        PlaceRequest request = new PlaceRequest("경복궁", "", "서울 종로구 사직로 161 경복궁", "", "03045", 37.5786111111,
                180.1);

        assertThrows(PlaceException.class, () -> new Place(request));
    }

    @Test
    void 경도의값이최대값으로_생성한다() {
        PlaceRequest request = new PlaceRequest("경복궁", "", "서울 종로구 사직로 161 경복궁", "", "03045", 37.5786111111,
                180.0);

        Place place = new Place(request);
        assertEquals(180.0, place.getPlLng());
    }

    @Test
    void 장소정보를_수정한다() {
        Place place = new Place(new PlaceRequest(
                "경복궁", "기존 설명", "서울 종로구 사직로 161 경복궁", "", "03045", 37.5786111111, 126.9772222222
        ));
        PlaceRequest updateRequest = new PlaceRequest(
                "창덕궁", "수정 설명", "서울 종로구 율곡로 99", "돈화문", "03072", 37.5794444444, 126.9911111111
        );

        place.updatePlace(updateRequest);

        assertAll(
                () -> assertEquals("창덕궁", place.getPlNm()),
                () -> assertEquals("수정 설명", place.getPlDesc()),
                () -> assertEquals("서울 종로구 율곡로 99", place.getPlAddr1()),
                () -> assertEquals("돈화문", place.getPlAddr2()),
                () -> assertEquals("03072", place.getPlCd()),
                () -> assertEquals(37.5794444444, place.getPlLat()),
                () -> assertEquals(126.9911111111, place.getPlLng())
        );
    }

    @Test
    void 장소수정시_널값은_기존값을_유지한다() {
        Place place = new Place(new PlaceRequest(
                "경복궁", "기존 설명", "서울 종로구 사직로 161 경복궁", "상세", "03045", 37.5786111111, 126.9772222222
        ));
        PlaceRequest updateRequest = new PlaceRequest(
                "창덕궁", null, null, null, null, null, null
        );

        place.updatePlace(updateRequest);

        assertAll(
                () -> assertEquals("창덕궁", place.getPlNm()),
                () -> assertEquals("기존 설명", place.getPlDesc()),
                () -> assertEquals("서울 종로구 사직로 161 경복궁", place.getPlAddr1()),
                () -> assertEquals("상세", place.getPlAddr2()),
                () -> assertEquals("03045", place.getPlCd()),
                () -> assertEquals(37.5786111111, place.getPlLat()),
                () -> assertEquals(126.9772222222, place.getPlLng())
        );
    }

    @Test
    void 장소수정시_빈장소명이면_예외가발생한다() {
        Place place = new Place(new PlaceRequest(
                "경복궁", "기존 설명", "서울 종로구 사직로 161 경복궁", "", "03045", 37.5786111111, 126.9772222222
        ));
        PlaceRequest updateRequest = new PlaceRequest(
                " ", null, null, null, null, null, null
        );

        assertThrows(PlaceException.class, () -> place.updatePlace(updateRequest));
        assertEquals("경복궁", place.getPlNm());
    }

    @Test
    void 장소수정시_선택항목이_빈문자열이면_값을_지운다() {
        Place place = new Place(new PlaceRequest(
                "경복궁", "기존 설명", "서울 종로구 사직로 161 경복궁", "상세", "03045", 37.5786111111, 126.9772222222
        ));
        PlaceRequest updateRequest = new PlaceRequest(
                null, "", "", " ", "", null, null
        );

        place.updatePlace(updateRequest);

        assertAll(
                () -> assertEquals("경복궁", place.getPlNm()),
                () -> assertNull(place.getPlDesc()),
                () -> assertNull(place.getPlAddr1()),
                () -> assertNull(place.getPlAddr2()),
                () -> assertNull(place.getPlCd()),
                () -> assertEquals(37.5786111111, place.getPlLat()),
                () -> assertEquals(126.9772222222, place.getPlLng())
        );
    }

    @Test
    void 장소생성시_태그가_널이면_태그가_없다() {
        Place place = new Place(tagRequest("경복궁", null));

        assertTrue(place.getTags().isEmpty());
    }

    @Test
    void 장소생성시_태그를_정규화해서_저장한다() {
        Place place = new Place(tagRequest("경복궁", List.of(" Night ", "night", "", "야경")));

        assertEquals(Set.of("night", "야경"), place.getTags());
    }

    @Test
    void 장소생성시_태그가_11개면_ERR_PLACE_INVALID_TAG다() {
        List<String> eleven = IntStream.rangeClosed(1, 11).mapToObj(i -> "tag" + i).toList();

        PlaceException exception = assertThrows(PlaceException.class, () -> new Place(tagRequest("경복궁", eleven)));
        assertEquals(ERR_PLACE_INVALID_TAG.name(), exception.getCode());
    }

    @Test
    void 장소생성과_수정에서_쉼표가_든_태그는_ERR_PLACE_INVALID_TAG다() {
        PlaceException createException = assertThrows(PlaceException.class,
                () -> new Place(tagRequest("경복궁", List.of("서울,야경"))));
        Place place = new Place(tagRequest("경복궁", List.of("night")));
        PlaceException updateException = assertThrows(PlaceException.class,
                () -> place.updatePlace(tagRequest(null, List.of("서울,야경"))));

        assertEquals(ERR_PLACE_INVALID_TAG.name(), createException.getCode());
        assertEquals(ERR_PLACE_INVALID_TAG.name(), updateException.getCode());
        assertEquals(Set.of("night"), place.getTags());
    }

    @Test
    void 장소수정시_태그가_널이면_기존태그를_유지한다() {
        Place place = new Place(tagRequest("경복궁", List.of("night", "palace")));

        place.updatePlace(tagRequest(null, null));

        assertEquals(Set.of("night", "palace"), place.getTags());
    }

    @Test
    void 장소수정시_빈태그목록이면_태그를_모두_지운다() {
        Place place = new Place(tagRequest("경복궁", List.of("night", "palace")));

        place.updatePlace(tagRequest(null, List.of()));

        assertTrue(place.getTags().isEmpty());
    }

    @Test
    void 장소수정시_태그목록이_있으면_그목록으로_교체한다() {
        Place place = new Place(tagRequest("경복궁", List.of("night", "palace")));

        place.updatePlace(tagRequest(null, List.of("PALACE", "sunset")));

        assertEquals(Set.of("palace", "sunset"), place.getTags());
    }

    @Test
    void 장소수정시_태그가_잘못되면_예외가발생하고_다른값과_태그가_바뀌지않는다() {
        Place place = new Place(tagRequest("경복궁", List.of("night")));

        assertThrows(PlaceException.class,
                () -> place.updatePlace(tagRequest("창덕궁", List.of("a".repeat(21)))));
        assertEquals("경복궁", place.getPlNm());
        assertEquals(Set.of("night"), place.getTags());
    }

    @Test
    void 엔티티의_태그목록은_밖에서_직접_수정할수없다() {
        Place place = new Place(tagRequest("경복궁", List.of("night")));

        assertThrows(UnsupportedOperationException.class, () -> place.getTags().add("hack"));
    }

    private PlaceRequest tagRequest(String name, List<String> tags) {
        Double lat = name == null ? null : 37.5786111111;
        Double lng = name == null ? null : 126.9772222222;
        return new PlaceRequest(name, null, null, null, null, lat, lng, tags);
    }
}
