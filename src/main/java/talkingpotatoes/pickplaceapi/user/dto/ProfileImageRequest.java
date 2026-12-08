package talkingpotatoes.pickplaceapi.user.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ProfileImageRequest(@NotNull @Positive Long fileSrl) {
}
