package talkingpotatoes.pickplaceapi.place.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReviewPageResponse;
import talkingpotatoes.pickplaceapi.place.service.PlaceReviewService;

/** 장소별 후기 목록 API. 인증 정책은 SecurityConfig의 기본 인증 규칙을 따른다. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/places/{plSrl}/reviews")
public class PlaceReviewController {

    private final PlaceReviewService placeReviewService;

    @GetMapping
    public ResponseEntity<ApiResponse<PlaceReviewPageResponse>> findReviews(
            @PathVariable Long plSrl,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok("장소 후기 조회 성공", placeReviewService.findReviews(plSrl, page, size));
    }
}
