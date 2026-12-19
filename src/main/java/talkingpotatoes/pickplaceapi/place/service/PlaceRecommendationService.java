package talkingpotatoes.pickplaceapi.place.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.file.domain.entity.PhotoFile;
import talkingpotatoes.pickplaceapi.file.repository.PhotoFileRepository;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.PlaceListItemResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationItemResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationReason;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRecommendationResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceTagResponse;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;
import talkingpotatoes.pickplaceapi.user.domain.entity.UserDetails;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserDetailsRepository;

/** 저장된 취향과 실제 장소 태그가 겹치는 장소만 추천한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PlaceRecommendationService {
    private final UserInfoProvider userInfoProvider;
    private final UserDetailsRepository userDetailsRepository;
    private final PlaceRepository placeRepository;
    private final PhotoFileRepository photoFileRepository;

    public PlaceRecommendationResponse recommend(int size) {
        if (size < 1 || size > 50) {
            throw new IllegalArgumentException("size는 1~50으로 입력해 주세요.");
        }
        Long userSrl = userInfoProvider.getUserSrl();
        Set<PlaceTagResponse> preferences = userDetailsRepository.findByUser_UserSrl(userSrl)
                .map(this::supportedPreferences).orElseGet(Set::of);
        if (preferences.isEmpty()) {
            return new PlaceRecommendationResponse(List.of(), PlaceRecommendationReason.NO_PREFERENCES);
        }

        List<Object[]> scores = placeRepository.findRecommendationScores(userSrl, size);
        if (scores.isEmpty()) {
            return new PlaceRecommendationResponse(List.of(), PlaceRecommendationReason.NO_MATCHES);
        }
        List<Long> ids = scores.stream().map(row -> ((Number) row[0]).longValue()).toList();
        List<Place> places = placeRepository.findAllById(ids);
        Map<Long, Place> placesById = new HashMap<>();
        places.forEach(place -> placesById.put(place.getPlSrl(), place));
        Map<Long, PhotoFile> covers = coverPhotos(places);

        List<PlaceRecommendationItemResponse> items = scores.stream()
                .filter(row -> placesById.containsKey(((Number) row[0]).longValue()))
                .map(row -> {
                    Long id = ((Number) row[0]).longValue();
                    Place place = placesById.get(id);
                    List<PlaceTagResponse> matchingTags = PlaceTagResponse.fromPlace(place).stream()
                            .filter(preferences::contains).toList();
                    return new PlaceRecommendationItemResponse(
                            new PlaceListItemResponse(place, covers.get(id)),
                            ((Number) row[1]).longValue(), matchingTags);
                })
                .toList();
        return new PlaceRecommendationResponse(items, null);
    }

    private Set<PlaceTagResponse> supportedPreferences(UserDetails details) {
        Set<PlaceTagResponse> values = new HashSet<>();
        details.getPreferences().stream()
                .filter(preference -> preference.getCategory() != PreferenceCategory.MOOD)
                .forEach(preference -> values.add(new PlaceTagResponse(preference.getCategory(),
                        preference.getValue())));
        return values;
    }

    private Map<Long, PhotoFile> coverPhotos(List<Place> places) {
        if (places.isEmpty()) {
            return Map.of();
        }

        Map<Long, PhotoFile> covers = new HashMap<>();
        for (PhotoFile photo : photoFileRepository.findCoverPhotosByPlaceIn(places)) {
            covers.put(photo.getPlace().getPlSrl(), photo);
        }
        return covers;
    }
}
