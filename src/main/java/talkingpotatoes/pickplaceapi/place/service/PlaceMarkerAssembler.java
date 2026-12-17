package talkingpotatoes.pickplaceapi.place.service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.file.domain.entity.PhotoFile;
import talkingpotatoes.pickplaceapi.file.repository.PhotoFileRepository;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.repository.PlaceLikeCount;
import talkingpotatoes.pickplaceapi.place.repository.PlaceLikeRepository;

/**
 * 장소 목록을 마커 응답으로 만든다. 지도 조회(PlaceService)와 내 북마크 목록(PlaceReactionService)이 함께 쓴다.
 * 사진과 좋아요 수는 장소 수와 관계없이 각각 쿼리 한 번으로 가져온다. 호출하는 쪽의 트랜잭션 안에서 실행된다.
 */
@Component
@RequiredArgsConstructor
public class PlaceMarkerAssembler {

    private final PhotoFileRepository photoFileRepository;
    private final PlaceLikeRepository placeLikeRepository;

    /** 장소 순서를 유지한 채 사진·태그·좋아요 수를 담은 마커 응답 목록을 만든다. */
    public List<PlaceMarkerResponse> toMarkers(List<Place> places) {
        if (places.isEmpty()) {
            return List.of();
        }
        Map<Long, List<PhotoFile>> photoFileMap = findPhotoFilesByPlace(places);
        Map<Long, Long> likeCountMap = countLikesByPlace(places);

        return places.stream()
                .map(place -> new PlaceMarkerResponse(
                        place,
                        photoFileMap.getOrDefault(place.getPlSrl(), List.of()),
                        likeCountMap.getOrDefault(place.getPlSrl(), 0L)
                ))
                .toList();
    }

    private Map<Long, List<PhotoFile>> findPhotoFilesByPlace(List<Place> places) {
        return photoFileRepository.findByPlaceInWithFile(places).stream()
                .collect(Collectors.groupingBy(photoFile -> photoFile.getPlace().getPlSrl()));
    }

    private Map<Long, Long> countLikesByPlace(List<Place> places) {
        List<PlaceLikeCount> counts = placeLikeRepository.countByPlaces(places);
        if (counts.isEmpty()) {
            return Collections.emptyMap();
        }
        return counts.stream()
                .collect(Collectors.toMap(PlaceLikeCount::plSrl, PlaceLikeCount::likeCount));
    }
}
