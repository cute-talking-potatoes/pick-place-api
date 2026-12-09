package talkingpotatoes.pickplaceapi.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;

public record PreferenceRequest(@NotNull PreferenceCategory category,
                                @NotBlank @Size(max = 40) String value) {
    public PreferenceRequest {
        value = value == null ? null : value.trim();
    }
}
