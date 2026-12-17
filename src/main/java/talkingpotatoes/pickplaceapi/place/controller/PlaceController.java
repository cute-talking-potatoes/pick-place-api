package talkingpotatoes.pickplaceapi.place.controller;

import static talkingpotatoes.pickplaceapi.global.api.SuccessCode.*;

import java.net.URI;
import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.global.api.ApiResponse;
import talkingpotatoes.pickplaceapi.place.dto.MapBound;
import talkingpotatoes.pickplaceapi.place.dto.PlaceCreateResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceDetailResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceSearchCondition;
import talkingpotatoes.pickplaceapi.place.service.PlaceService;

/**
 * 장소 컨트롤러
 *
 * @author : 박지혁
 * @since : 2026/07/05
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/places")
public class PlaceController {

    private final PlaceService placeService;

    /**
     * 지도 화면 사각형 영역 안의 장소 마커를 조회한다. 선택 파라미터 keyword, tags(tags=a&tags=b 또는 tags=a,b)로 거른다.
     * 좌표 검증은 MapBound, 검색어·태그 검증은 PlaceSearchCondition 생성자가 맡는다.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<PlaceMarkerResponse>>> findPlacesInMap(
            @RequestParam Double swLat,
            @RequestParam Double swLng,
            @RequestParam Double neLat,
            @RequestParam Double neLng,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) List<String> tags
    ) {
        MapBound mapBound = new MapBound(swLat, swLng, neLat, neLng);
        PlaceSearchCondition condition = new PlaceSearchCondition(keyword, tags);
        return ApiResponse.ok(SUC_PLACE_FIND, placeService.findPlacesInMap(mapBound, condition));
    }

    /** 장소 상세를 조회한다. */
    @GetMapping("/{plSrl}")
    public ResponseEntity<ApiResponse<PlaceDetailResponse>> findPlaceDetail(@PathVariable Long plSrl) {
        return ApiResponse.ok(SUC_PLACE_FIND, placeService.findPlaceDetail(plSrl));
    }

    /** 장소를 등록하고 201 Created와 생성된 장소 경로(Location)를 돌려준다. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<PlaceCreateResponse>> createPlace(
            @RequestPart("request") PlaceRequest request,
            @RequestPart(value = "files", required = false) List<MultipartFile> files
    ) {
        PlaceCreateResponse response = placeService.createPlace(request, files);
        URI location = URI.create("/api/places/" + response.plSrl());
        return ApiResponse.created(location, SUC_PLACE_CREATE, response);
    }

    @PatchMapping(value = "/{plSrl}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Void>> updatePlace(
            @PathVariable Long plSrl,
            @RequestPart("request") PlaceRequest request,
            @RequestPart(value = "files", required = false) List<MultipartFile> files
    ) {
        placeService.updatePlace(plSrl, request, files);
        return ApiResponse.ok(SUC_PLACE_UPDATE);
    }

    @DeleteMapping("/{plSrl}")
    public ResponseEntity<ApiResponse<Void>> deletePlace(
            @PathVariable Long plSrl
    ) {
        placeService.deletePlace(plSrl);
        return ApiResponse.ok(SUC_PLACE_DELETE);
    }

    @DeleteMapping("/{plSrl}/photos/{photoFileSrl}")
    public ResponseEntity<ApiResponse<Void>> deletePlacePhoto(
            @PathVariable Long plSrl,
            @PathVariable Long photoFileSrl
    ) {
        placeService.deletePlacePhoto(plSrl, photoFileSrl);
        return ApiResponse.ok(SUC_PLACE_PHOTO_DELETE);
    }

    /** 장소에 속한 사진 한 장을 이미지로 내려준다. 다른 장소의 사진 번호면 404. */
    @GetMapping("/{plSrl}/photos/{photoFileSrl}")
    public ResponseEntity<Resource> displayPhoto(
            @PathVariable Long plSrl,
            @PathVariable Long photoFileSrl
    ) {
        HttpHeaders headers = new HttpHeaders();
        Resource resource = placeService.displayPhoto(plSrl, photoFileSrl, headers);

        return ResponseEntity.ok()
                .headers(headers)
                .body(resource);
    }

}
