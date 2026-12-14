package talkingpotatoes.pickplaceapi.place.domain.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;

/** 회원 취향과 동일한 분류·값으로 저장하는 장소 태그. */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlaceTag {
    @Enumerated(value = EnumType.STRING)
    @Column(name = "preference_category", nullable = false, length = 20)
    private PreferenceCategory category;

    @Column(name = "preference_type", nullable = false, length = 40)
    private String value;

    public PlaceTag(PreferenceCategory category, String value) {
        if (category == null || category == PreferenceCategory.MOOD
                || value == null || value.isBlank() || value.trim().length() > 40) {
            throw new IllegalArgumentException("장소 태그는 배경·시간대·스타일과 40자 이하의 값이어야 합니다.");
        }
        this.category = category;
        this.value = value.trim();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PlaceTag tag && category == tag.category && value.equals(tag.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(category, value);
    }
}
