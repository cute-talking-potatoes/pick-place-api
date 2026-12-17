package talkingpotatoes.pickplaceapi.place.service.recommendation;

import java.util.List;

import talkingpotatoes.pickplaceapi.place.domain.RecommendationType;

/**
 * 추천 방식 하나의 구현. Spring 빈으로 등록하면 PlaceRecommendationService가 type()으로 골라 쓴다.
 * 새 방식(AI 등)은 RecommendationType 값과 이 인터페이스의 빈 하나로 추가한다.
 */
public interface PlaceRecommendationStrategy {

    /** 이 전략이 맡는 추천 방식. */
    RecommendationType type();

    /** 추천 순서대로 최대 context.size()개를 돌려준다. 호출하는 쪽의 읽기 전용 트랜잭션 안에서 실행된다. */
    List<RecommendedPlace> recommend(RecommendationContext context);
}
