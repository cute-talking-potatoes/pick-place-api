package talkingpotatoes.pickplaceapi.place.domain.entity;

import static org.junit.jupiter.api.Assertions.*;
import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import talkingpotatoes.pickplaceapi.global.domain.ActiveStatus;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;

/**
 * 장소 노출 상태(plSts) 전이 단위 테스트
 */
@DisplayName("장소 노출 상태 전이 단위 테스트")
class PlaceStatusTest {

    @Test
    void 새장소는_ACTIVE로_노출된다() {
        Place place = newPlace();

        assertEquals(ActiveStatus.ACTIVE, place.getPlSts());
        assertTrue(place.isActive());
    }

    @Test
    void 숨기면_HIDDEN이고_다시숨겨도_HIDDEN이다() {
        Place place = newPlace();

        place.hide();
        assertEquals(ActiveStatus.HIDDEN, place.getPlSts());
        assertFalse(place.isActive());

        place.hide();
        assertEquals(ActiveStatus.HIDDEN, place.getPlSts());
    }

    @Test
    void 숨긴장소를_복구하면_ACTIVE이고_ACTIVE장소의_복구도_그대로다() {
        Place place = newPlace();
        place.hide();

        place.restore();
        assertEquals(ActiveStatus.ACTIVE, place.getPlSts());
        assertTrue(place.isActive());

        place.restore();
        assertEquals(ActiveStatus.ACTIVE, place.getPlSts());
    }

    @Test
    void 정책위반삭제는_ACTIVE_HIDDEN_어디서든_DELETED이고_반복해도_DELETED다() {
        Place active = newPlace();
        Place hidden = newPlace();
        hidden.hide();

        active.deleteByPolicy();
        hidden.deleteByPolicy();
        hidden.deleteByPolicy();

        assertEquals(ActiveStatus.DELETED, active.getPlSts());
        assertEquals(ActiveStatus.DELETED, hidden.getPlSts());
        assertFalse(active.isActive());
    }

    @Test
    void 삭제된장소는_숨김도_복구도_409_ERR_PLACE_DELETED_STATUS_LOCKED다() {
        Place place = newPlace();
        place.deleteByPolicy();

        PlaceException restore = assertThrows(PlaceException.class, place::restore);
        PlaceException hide = assertThrows(PlaceException.class, place::hide);

        assertEquals(ERR_PLACE_DELETED_STATUS_LOCKED.name(), restore.getCode());
        assertEquals(ERR_PLACE_DELETED_STATUS_LOCKED.name(), hide.getCode());
        assertEquals(409, ERR_PLACE_DELETED_STATUS_LOCKED.getStatus().value());
        assertEquals(ActiveStatus.DELETED, place.getPlSts());
    }

    private Place newPlace() {
        return new Place(new PlaceRequest("경복궁", null, null, null, null, 37.5786111111, 126.9772222222));
    }
}
