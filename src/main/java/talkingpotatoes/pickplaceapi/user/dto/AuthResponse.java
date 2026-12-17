package talkingpotatoes.pickplaceapi.user.dto;

import lombok.Builder;
import lombok.Getter;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;

/**
 * 인증 성공 응답
 * @author : 이나영
 * @since : 2026/05/19
 */
@Getter
@Builder
public class AuthResponse {
    private String userId;
    private String nickname;
    private String email;
    private boolean onboardingCompleted;

    public static AuthResponse from(User user) {
        return AuthResponse.builder()
                .userId(user.getUserId())
                .nickname(user.getNickname())
                .email(user.getEmail())
                .onboardingCompleted(user.isOnboardingCompleted())
                .build();
    }
}
