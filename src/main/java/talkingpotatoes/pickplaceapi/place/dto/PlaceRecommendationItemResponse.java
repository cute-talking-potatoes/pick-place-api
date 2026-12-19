package talkingpotatoes.pickplaceapi.place.dto;

import java.util.List;

/** 장소 목록 항목과 사용자 취향의 실제 일치 항목. */
public record PlaceRecommendationItemResponse(
        Long plSrl,
        String plNm,
        String plDesc,
        String plAddr1,
        String plAddr2,
        String plCd,
        Double plLat,
        Double plLng,
        String coverImageUrl,
        List<PlaceTagResponse> tags,
        long matchCount,
        List<PlaceTagResponse> matchingTags
) {
    public PlaceRecommendationItemResponse(PlaceListItemResponse place, long matchCount,
                                           List<PlaceTagResponse> matchingTags) {
        this(place.plSrl(), place.plNm(), place.plDesc(), place.plAddr1(), place.plAddr2(),
                place.plCd(), place.plLat(), place.plLng(), place.coverImageUrl(), place.tags(),
                matchCount, matchingTags);
    }
}
