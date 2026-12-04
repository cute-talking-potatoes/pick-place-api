package talkingpotatoes.pickplaceapi.user.dto;

import jakarta.validation.constraints.*;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;

public record PreferenceRequest(@NotNull PreferenceCategory category,
                                @NotBlank @Size(max = 40) String value) {}
