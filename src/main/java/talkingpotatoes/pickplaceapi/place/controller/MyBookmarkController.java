package talkingpotatoes.pickplaceapi.place.controller;

import static talkingpotatoes.pickplaceapi.global.api.SuccessCode.*;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.service.PlaceReactionService;

/**
 * 내 북마크 목록 컨트롤러. 경로는 회원 하위(/api/users/me)지만 장소 도메인이라 place 패키지에 둔다.
 */
@RestController
@RequiredArgsConstructor
public class MyBookmarkController {

    private final PlaceReactionService placeReactionService;

    /** 내가 북마크한 장소를 최근 북마크순으로 조회한다. */
    @GetMapping("/api/users/me/bookmarks")
    public ResponseEntity<ApiResponse<List<PlaceMarkerResponse>>> findMyBookmarks() {
        return ApiResponse.ok(SUC_PLACE_BOOKMARK_FIND, placeReactionService.findMyBookmarks());
    }
}
