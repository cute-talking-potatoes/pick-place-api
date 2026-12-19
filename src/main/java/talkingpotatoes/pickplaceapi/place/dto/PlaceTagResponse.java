package talkingpotatoes.pickplaceapi.place.dto;

import java.util.Comparator;
import java.util.List;

import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceTag;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;

/** 장소에 실제 저장된 태그. */
public record PlaceTagResponse(PreferenceCategory category, String value) {
    public PlaceTagResponse(PlaceTag tag) {
        this(tag.getCategory(), tag.getValue());
    }

    public static List<PlaceTagResponse> fromPlace(Place place) {
        return place.getTags().stream()
                .sorted(Comparator.comparing(PlaceTag::getCategory).thenComparing(PlaceTag::getValue))
                .map(PlaceTagResponse::new)
                .toList();
    }
}
