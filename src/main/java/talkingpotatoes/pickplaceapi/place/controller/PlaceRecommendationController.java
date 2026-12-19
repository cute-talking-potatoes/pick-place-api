package talkingpotatoes.pickplaceapi.place.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
import talkingpotatoes.pickplaceapi.global.api.SuccessCode;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationResponse;
import talkingpotatoes.pickplaceapi.place.service.PlaceRecommendationService;

/** 로그인 사용자의 저장된 취향으로 장소를 추천한다. */
@RestController
@RequiredArgsConstructor
public class PlaceRecommendationController {
    private final PlaceRecommendationService recommendationService;

    @GetMapping("/api/places/recommendations")
    public ResponseEntity<ApiResponse<PlaceRecommendationResponse>> recommend(
            @RequestParam(defaultValue = "12") int size) {
        return ApiResponse.ok(SuccessCode.SUC_PLACE_FIND, recommendationService.recommend(size));
    }
}
