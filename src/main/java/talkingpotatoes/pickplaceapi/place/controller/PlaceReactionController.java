package talkingpotatoes.pickplaceapi.place.controller;

import static talkingpotatoes.pickplaceapi.global.api.SuccessCode.*;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceBookmarkResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceLikeResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportCreateResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReportRequest;
import talkingpotatoes.pickplaceapi.place.service.PlaceReactionService;

/**
 * 장소 좋아요·북마크·신고 컨트롤러. 모두 로그인이 필요하다(SecurityConfig anyRequest().authenticated()).
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/places/{plSrl}")
public class PlaceReactionController {

    private final PlaceReactionService placeReactionService;

    /** 좋아요 (이미 했으면 그대로 200). */
    @PutMapping("/like")
    public ResponseEntity<ApiResponse<PlaceLikeResponse>> like(@PathVariable Long plSrl) {
        return ApiResponse.ok(SUC_PLACE_LIKE, placeReactionService.like(plSrl));
    }

    /** 좋아요 취소 (안 했어도 200). */
    @DeleteMapping("/like")
    public ResponseEntity<ApiResponse<PlaceLikeResponse>> unlike(@PathVariable Long plSrl) {
        return ApiResponse.ok(SUC_PLACE_UNLIKE, placeReactionService.unlike(plSrl));
    }

    /** 북마크 (이미 했으면 그대로 200). */
    @PutMapping("/bookmark")
    public ResponseEntity<ApiResponse<PlaceBookmarkResponse>> bookmark(@PathVariable Long plSrl) {
        return ApiResponse.ok(SUC_PLACE_BOOKMARK, placeReactionService.bookmark(plSrl));
    }

    /** 북마크 취소 (안 했어도 200). */
    @DeleteMapping("/bookmark")
    public ResponseEntity<ApiResponse<PlaceBookmarkResponse>> unbookmark(@PathVariable Long plSrl) {
        return ApiResponse.ok(SUC_PLACE_UNBOOKMARK, placeReactionService.unbookmark(plSrl));
    }

    /** 신고를 접수하고 201 Created와 신고 경로(Location, 관리자 신고 상세 GET /api/admin/reports/{plReportSrl})를 돌려준다. */
    @PostMapping("/reports")
    public ResponseEntity<ApiResponse<PlaceReportCreateResponse>> report(
            @PathVariable Long plSrl,
            @Valid @RequestBody PlaceReportRequest request
    ) {
        PlaceReportCreateResponse response = placeReactionService.report(plSrl, request);
        URI location = URI.create("/api/admin/reports/" + response.plReportSrl());
        return ApiResponse.created(location, SUC_PLACE_REPORT_CREATE, response);
    }
}
