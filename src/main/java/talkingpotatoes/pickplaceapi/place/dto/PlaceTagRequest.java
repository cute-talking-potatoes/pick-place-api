package talkingpotatoes.pickplaceapi.place.dto;

import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceTag;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;

/** 장소 등록·수정 시 입력하는 분류가 있는 태그. */
public record PlaceTagRequest(PreferenceCategory category, String value) {
    public PlaceTag toEntity() {
        return new PlaceTag(category, value);
    }
}
