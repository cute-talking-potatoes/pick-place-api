package talkingpotatoes.pickplaceapi.place.dto;

import java.util.List;

import talkingpotatoes.pickplaceapi.file.domain.entity.PhotoFile;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse.PlacePhotoResponse;

/** 장소 목록의 한 항목. */
public record PlaceListItemResponse(
        Long plSrl,
        String plNm,
        String plDesc,
        String plAddr1,
        String plAddr2,
        String plCd,
        Double plLat,
        Double plLng,
        String coverImageUrl,
        List<PlaceTagResponse> tags
) {
    public PlaceListItemResponse(Long plSrl, String plNm, String plDesc, String plAddr1,
                                 String plAddr2, String plCd, Double plLat, Double plLng,
                                 String coverImageUrl) {
        this(plSrl, plNm, plDesc, plAddr1, plAddr2, plCd, plLat, plLng, coverImageUrl, List.of());
    }

    public PlaceListItemResponse(Place place, PhotoFile coverPhoto) {
        this(
                place.getPlSrl(),
                place.getPlNm(),
                place.getPlDesc(),
                place.getPlAddr1(),
                place.getPlAddr2(),
                place.getPlCd(),
                place.getPlLat(),
                place.getPlLng(),
                coverPhoto == null ? null : new PlacePhotoResponse(coverPhoto).imageUrl(),
                PlaceTagResponse.fromPlace(place)
        );
    }
}
