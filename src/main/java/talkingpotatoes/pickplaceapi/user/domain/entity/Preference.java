package talkingpotatoes.pickplaceapi.user.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;

@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Preference {
    @Enumerated(EnumType.STRING)
    @Column(name = "preference_category", nullable = false, length = 20)
    private PreferenceCategory category;
    @Column(name = "preference_type", nullable = false, length = 40)
    private String value;

    public Preference(PreferenceCategory category, String value) {
        if (category == null || value == null || value.isBlank() || value.trim().length() > 40) {
            throw new IllegalArgumentException("취향 분류와 40자 이하의 값을 입력해 주세요.");
        }
        this.category = category;
        this.value = value.trim();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Preference p && category == p.category && value.equals(p.value);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(category, value);
    }
}
