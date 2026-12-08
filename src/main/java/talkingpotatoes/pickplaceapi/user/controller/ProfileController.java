package talkingpotatoes.pickplaceapi.user.controller;

import static talkingpotatoes.pickplaceapi.global.api.SuccessCode.*;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
import talkingpotatoes.pickplaceapi.user.dto.OnboardingRequest;
import talkingpotatoes.pickplaceapi.user.dto.OnboardingResponse;
import talkingpotatoes.pickplaceapi.user.dto.ProfileImageRequest;
import talkingpotatoes.pickplaceapi.user.dto.ProfileImageResponse;
import talkingpotatoes.pickplaceapi.user.dto.ProfileRequest;
import talkingpotatoes.pickplaceapi.user.dto.ProfileResponse;
import talkingpotatoes.pickplaceapi.user.service.ProfileService;

@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
public class ProfileController {
    private final ProfileService profileService;

    @GetMapping
    public ResponseEntity<ApiResponse<ProfileResponse>> profile() {
        return ApiResponse.ok(SUC_USER_PROFILE_FOUND, profileService.profile());
    }

    @PutMapping
    public ResponseEntity<ApiResponse<ProfileResponse>> update(@Valid @RequestBody ProfileRequest request) {
        return ApiResponse.ok(SUC_USER_PROFILE_UPDATED, profileService.update(request));
    }

    @GetMapping("/onboarding")
    public ResponseEntity<ApiResponse<OnboardingResponse>> onboarding() {
        return ApiResponse.ok(SUC_USER_ONBOARDING_FOUND, profileService.onboarding());
    }

    @PutMapping("/onboarding")
    public ResponseEntity<ApiResponse<OnboardingResponse>> onboarding(@Valid @RequestBody OnboardingRequest request) {
        return ApiResponse.ok(SUC_USER_ONBOARDING_COMPLETED, profileService.completeOnboarding(request));
    }

    @GetMapping("/profile-images")
    public ResponseEntity<ApiResponse<List<ProfileImageResponse>>> images() {
        return ApiResponse.ok(SUC_USER_IMAGES_FOUND, profileService.images());
    }

    @PutMapping("/profile-image")
    public ResponseEntity<ApiResponse<ProfileImageResponse>> image(@Valid @RequestBody ProfileImageRequest request) {
        return ApiResponse.ok(SUC_USER_IMAGE_UPDATED, profileService.changeImage(request.fileSrl()));
    }

    @DeleteMapping("/profile-image")
    public ResponseEntity<ApiResponse<Void>> removeImage() {
        profileService.removeImage();
        return ApiResponse.ok(SUC_USER_IMAGE_UPDATED);
    }
}
