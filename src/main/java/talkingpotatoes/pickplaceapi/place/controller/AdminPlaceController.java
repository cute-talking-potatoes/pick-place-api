package talkingpotatoes.pickplaceapi.place.controller;

import static talkingpotatoes.pickplaceapi.global.api.SuccessCode.*;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
import talkingpotatoes.pickplaceapi.place.dto.AdminPlaceStatusRequest;
import talkingpotatoes.pickplaceapi.place.dto.AdminPlaceStatusResponse;
import talkingpotatoes.pickplaceapi.place.service.AdminPlaceService;

/**
 * 관리자 장소 숨김·복구·정책 위반 삭제 컨트롤러. /api/admin/** 는 SecurityConfig가 ROLE_ADMIN만 허용한다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/places/{plSrl}")
public class AdminPlaceController {

    private final AdminPlaceService adminPlaceService;

    /** 장소를 숨기거나(HIDDEN) 복구한다(ACTIVE). */
    @PatchMapping("/status")
    public ResponseEntity<ApiResponse<AdminPlaceStatusResponse>> changeStatus(
            @PathVariable Long plSrl,
            @RequestBody AdminPlaceStatusRequest request
    ) {
        return ApiResponse.ok(SUC_ADMIN_PLACE_STATUS_UPDATE,
                adminPlaceService.changeStatus(plSrl, request.targetStatus()));
    }

    /** 장소를 정책 위반으로 논리 삭제(DELETED)한다. 이미 삭제됐어도 성공이다. */
    @DeleteMapping
    public ResponseEntity<ApiResponse<AdminPlaceStatusResponse>> deleteByPolicy(@PathVariable Long plSrl) {
        return ApiResponse.ok(SUC_ADMIN_PLACE_DELETE, adminPlaceService.deleteByPolicy(plSrl));
    }
}
