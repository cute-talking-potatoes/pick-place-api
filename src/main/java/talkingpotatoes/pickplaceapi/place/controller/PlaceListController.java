package talkingpotatoes.pickplaceapi.place.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
import talkingpotatoes.pickplaceapi.global.api.SuccessCode;
import talkingpotatoes.pickplaceapi.place.dto.PlaceListResponse;
import talkingpotatoes.pickplaceapi.place.service.PlaceService;

/** 장소 목록 조회. 지도 조회의 예정 경로와 겹치지 않도록 검색 경로를 별도로 둔다. */
@RestController
@RequiredArgsConstructor
public class PlaceListController {

    private final PlaceService placeService;

    @GetMapping("/api/places/search")
    public ResponseEntity<ApiResponse<PlaceListResponse>> findPlaceList(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String region,
            @RequestParam MultiValueMap<String, String> parameters,
            @RequestParam(defaultValue = "NEWEST") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(SuccessCode.SUC_PLACE_FIND,
                placeService.findPlaceList(keyword, region, parameters.get("background"), parameters.get("timeSlot"),
                        parameters.get("style"), sort, page, size));
    }
}
