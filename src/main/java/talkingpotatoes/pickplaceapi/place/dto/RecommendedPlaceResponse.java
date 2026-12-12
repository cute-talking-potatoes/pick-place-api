package talkingpotatoes.pickplaceapi.place.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

/**
 * 추천 장소 한 곳의 응답. 지도 마커 필드를 그대로 펼치고 추천 근거 필드를 덧붙인다.
 * 근거 필드는 해당 방식이 아니면 null이며, 응답 형식이 방식마다 달라지지 않도록 null도 항상 내려준다.
 *
 * @param place           지도 마커 응답 (JSON에서는 펼쳐진다)
 * @param distanceKm      기준 좌표에서의 거리(km, DISTANCE일 때만)
 * @param matchedTagCount 기준 태그와 겹친 태그 수 (TAGS일 때만)
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record RecommendedPlaceResponse(
        @JsonUnwrapped PlaceMarkerResponse place,
        Double distanceKm,
        Integer matchedTagCount
) {
}
