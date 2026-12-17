package talkingpotatoes.pickplaceapi.place.controller;

import static talkingpotatoes.pickplaceapi.global.api.SuccessCode.*;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationResponse;
import talkingpotatoes.pickplaceapi.place.service.recommendation.PlaceRecommendationService;

/**
 * 추천 장소 목록 컨트롤러. 지도·등록 API(PlaceController)와 분리해 둔다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/places")
public class PlaceRecommendationController {

    private final PlaceRecommendationService recommendationService;

    /**
     * 추천 장소 목록을 조회한다. sort=LATEST|POPULAR|DISTANCE|TAGS(대소문자 무시), size=1~50,
     * lat·lng(DISTANCE 기준 좌표), tags(TAGS 기준 태그, 반복 또는 쉼표 구분). 검증은 PlaceRecommendationRequest.of가 맡는다.
     */
    @GetMapping("/recommendations")
    public ResponseEntity<ApiResponse<PlaceRecommendationResponse>> findRecommendations(
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(required = false) List<String> tags
    ) {
        PlaceRecommendationRequest request = PlaceRecommendationRequest.of(sort, size, lat, lng, tags);
        return ApiResponse.ok(SUC_PLACE_RECOMMENDATION_FIND, recommendationService.recommend(request));
    }
}
