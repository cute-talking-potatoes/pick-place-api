package talkingpotatoes.pickplaceapi.place.dto;

import java.util.List;

/** 0부터 시작하는 장소 목록 페이지. */
public record PlaceListResponse(
        List<PlaceListItemResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {
}
