package talkingpotatoes.pickplaceapi.place.service.recommendation;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRecommendationRepository;

/**
 * 전략들이 함께 쓰는 순위 → 장소 변환 도우미.
 */
final class RankedPlaces {

    private RankedPlaces() {
    }

    /** 상위 size개만 읽는 첫 페이지. 순위 쿼리는 자체 ORDER BY를 가진다. */
    static Pageable top(int size) {
        return PageRequest.of(0, size);
    }

    /**
     * 순위 순서대로 장소를 태그와 함께 읽는다(쿼리 1회). 로딩 쿼리에 없는 번호는 건너뛴다.
     * 이 건너뛰기는 방어용이다. MySQL REPEATABLE READ에서는 순위 조회와 같은 스냅샷이라 그 사이 숨김·삭제는 반영되지 않는다.
     */
    static List<Place> load(PlaceRecommendationRepository repository, List<Long> rankedPlSrls) {
        if (rankedPlSrls.isEmpty()) {
            return List.of();
        }
        Map<Long, Place> placeMap = repository.findAllWithTagsByPlSrlIn(rankedPlSrls).stream()
                .collect(Collectors.toMap(Place::getPlSrl, Function.identity()));
        return rankedPlSrls.stream()
                .map(placeMap::get)
                .filter(Objects::nonNull)
                .toList();
    }
}
