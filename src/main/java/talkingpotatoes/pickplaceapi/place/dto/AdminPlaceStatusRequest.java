package talkingpotatoes.pickplaceapi.place.dto;

import talkingpotatoes.pickplaceapi.global.domain.ActiveStatus;
import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;

/**
 * 관리자 장소 숨김·복구 요청 (PATCH /api/admin/places/{plSrl}/status). status는 HIDDEN 또는 ACTIVE 이름 그대로만 받는다.
 * DELETED는 DELETE API로만 바꾸고, DEACTIVATE는 장소에 쓰지 않으므로 400이다.
 */
public record AdminPlaceStatusRequest(
        String status // 바꿀 상태 (HIDDEN | ACTIVE)
) {
    /** 바꿀 노출 상태로 바꾼다. 허용되지 않은 값이면 ERR_PLACE_INVALID_STATUS_CHANGE. */
    public ActiveStatus targetStatus() {
        if (ActiveStatus.HIDDEN.name().equals(status)) {
            return ActiveStatus.HIDDEN;
        }
        if (ActiveStatus.ACTIVE.name().equals(status)) {
            return ActiveStatus.ACTIVE;
        }
        throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_STATUS_CHANGE);
    }
}
