package talkingpotatoes.pickplaceapi.place.domain.entity;

import java.util.Objects;
import java.util.Optional;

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
        String message = "장소 태그는 배경·시간대·스타일과 40자 이하의 값이어야 합니다.";
        if (category == null || category == PreferenceCategory.MOOD) {
            throw new IllegalArgumentException(message);
        }
        this.category = category;
        this.value = normalizeValue(value).orElseThrow(() -> new IllegalArgumentException(message));
    }

    /** 장소 태그 저장과 필터가 동일한 앞뒤 공백 및 길이 규칙을 사용한다. */
    public static Optional<String> normalizeValue(String value) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty() || normalized.length() > 40
                || normalized.codePoints().anyMatch(Character::isISOControl)) {
            return Optional.empty();
        }
        return Optional.of(normalized);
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
