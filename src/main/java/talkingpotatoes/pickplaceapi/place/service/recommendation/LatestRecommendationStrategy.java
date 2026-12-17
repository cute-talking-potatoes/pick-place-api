package talkingpotatoes.pickplaceapi.place.service.recommendation;

import java.util.List;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRecommendationRepository;

/** 등록 최신순 추천. */
@Component
@RequiredArgsConstructor
public class LatestRecommendationStrategy implements PlaceRecommendationStrategy {

    private final PlaceRecommendationRepository repository;

    @Override
    public RecommendationType type() {
        return RecommendationType.LATEST;
    }

    @Override
    public List<RecommendedPlace> recommend(RecommendationContext context) {
        List<Long> plSrls = repository.findLatestPlSrls(RankedPlaces.top(context.size()));
        return RankedPlaces.load(repository, plSrls).stream()
                .map(RecommendedPlace::of)
                .toList();
    }
}
