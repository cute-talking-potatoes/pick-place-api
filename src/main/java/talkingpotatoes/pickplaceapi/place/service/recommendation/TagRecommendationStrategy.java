package talkingpotatoes.pickplaceapi.place.service.recommendation;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRecommendationRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceTagRank;

/**
 * 기준 태그와 겹치는 태그 수가 많은 순 추천(같으면 좋아요 수·최신순). 겹치는 태그가 없는 장소는 빠진다.
 * 기준 태그는 RecommendationContextResolver가 비어 있지 않게 채워서 넘긴다(없으면 POPULAR로 대체됨).
 */
@Component
@RequiredArgsConstructor
public class TagRecommendationStrategy implements PlaceRecommendationStrategy {

    private final PlaceRecommendationRepository repository;

    @Override
    public RecommendationType type() {
        return RecommendationType.TAGS;
    }

    @Override
    public List<RecommendedPlace> recommend(RecommendationContext context) {
        List<PlaceTagRank> ranks = repository.findTagRanks(context.tags(), RankedPlaces.top(context.size()));
        Map<Long, Long> matchedMap = ranks.stream()
                .collect(Collectors.toMap(PlaceTagRank::plSrl, PlaceTagRank::matchedTagCount));
        List<Long> plSrls = ranks.stream().map(PlaceTagRank::plSrl).toList();
        return RankedPlaces.load(repository, plSrls).stream()
                .map(place -> new RecommendedPlace(
                        place, null, Math.toIntExact(matchedMap.get(place.getPlSrl()))))
                .toList();
    }
}
