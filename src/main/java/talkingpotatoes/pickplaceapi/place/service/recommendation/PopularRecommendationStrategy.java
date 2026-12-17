package talkingpotatoes.pickplaceapi.place.service.recommendation;

import java.util.List;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRecommendationRepository;

/** 좋아요 수 내림차순(같으면 최신순) 추천. 집계와 상위 size개 자르기는 DB가 한다. */
@Component
@RequiredArgsConstructor
public class PopularRecommendationStrategy implements PlaceRecommendationStrategy {

    private final PlaceRecommendationRepository repository;

    @Override
    public RecommendationType type() {
        return RecommendationType.POPULAR;
    }

    @Override
    public List<RecommendedPlace> recommend(RecommendationContext context) {
        List<Long> plSrls = repository.findPopularPlSrls(RankedPlaces.top(context.size()));
        return RankedPlaces.load(repository, plSrls).stream()
                .map(RecommendedPlace::of)
                .toList();
    }
}
