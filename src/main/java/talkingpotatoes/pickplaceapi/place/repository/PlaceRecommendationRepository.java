package talkingpotatoes.pickplaceapi.place.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import talkingpotatoes.pickplaceapi.place.domain.entity.Place;

/**
 * 추천 순위 조회 Repository
 * <pre>
 *  - 지도·등록·수정이 쓰는 PlaceRepository와 분리해 추천 쿼리 변경이 다른 기능에 닿지 않게 한다.
 *  - 순위 쿼리는 장소 번호(와 근거 값)만 상위 Pageable 크기만큼 돌려주고, 장소는 findAllWithTagsByPlSrlIn으로 한 번에 읽는다.
 *    컬렉션 fetch join과 LIMIT을 같이 쓰면 Hibernate가 메모리에서 자르므로 두 단계로 나눈다.
 *  - 모든 순위의 마지막 기준은 plSrl 내림차순(최신순)이라 결과 순서가 항상 같다.
 *  - 모든 쿼리는 노출 상태(ACTIVE) 장소만 대상으로 한다.
 * </pre>
 */
public interface PlaceRecommendationRepository extends Repository<Place, Long> {

    /** 등록 최신순 장소 번호. IDENTITY PK는 등록 순서대로 커지고 인덱스가 있어 createdAt 대신 쓴다. */
    @Query("SELECT p.plSrl FROM Place p WHERE p.plSts = ACTIVE ORDER BY p.plSrl DESC")
    List<Long> findLatestPlSrls(Pageable pageable);

    /** 좋아요 수 내림차순, 같으면 최신순 장소 번호. 좋아요 없는 장소도 0으로 포함한다. */
    @Query("""
                SELECT p.plSrl
                FROM Place p
                LEFT JOIN PlaceLike l ON l.place = p
                WHERE p.plSts = ACTIVE
                GROUP BY p.plSrl
                ORDER BY COUNT(l) DESC, p.plSrl DESC
            """)
    List<Long> findPopularPlSrls(Pageable pageable);

    /**
     * 기준 좌표에서 가까운 순 장소 번호와 하버사인 중간값 a.
     * a는 거리와 단조 증가 관계라 a로 정렬하면 거리순이다. asin·sqrt는 정의역 오차를 피하려고 애플리케이션에서 계산한다.
     * cos(기준 위도)는 상수라 cosLat으로 받는다. 좌표가 없는 장소는 제외한다. (MySQL 8·H2 모두 sin·cos·radians·power 지원)
     */
    @Query("""
                SELECT new talkingpotatoes.pickplaceapi.place.repository.PlaceDistanceRank(
                    p.plSrl,
                    power(sin(radians(p.plLat - :lat) / 2), 2)
                        + :cosLat * cos(radians(p.plLat)) * power(sin(radians(p.plLng - :lng) / 2), 2)
                )
                FROM Place p
                WHERE p.plSts = ACTIVE AND p.plLat IS NOT NULL AND p.plLng IS NOT NULL
                ORDER BY power(sin(radians(p.plLat - :lat) / 2), 2)
                        + :cosLat * cos(radians(p.plLat)) * power(sin(radians(p.plLng - :lng) / 2), 2) ASC,
                    p.plSrl DESC
            """)
    List<PlaceDistanceRank> findNearestRanks(
            @Param("lat") double lat,
            @Param("lng") double lng,
            @Param("cosLat") double cosLat,
            Pageable pageable
    );

    /**
     * 기준 태그와 겹치는 태그 수 내림차순, 같으면 좋아요 수·최신순. 겹치는 태그가 없는 장소는 내부 조인으로 빠진다.
     * 태그와 좋아요를 함께 조인하면 행이 곱해지므로 DISTINCT로 센다.
     */
    @Query("""
                SELECT new talkingpotatoes.pickplaceapi.place.repository.PlaceTagRank(
                    p.plSrl, COUNT(DISTINCT t), COUNT(DISTINCT l)
                )
                FROM Place p
                JOIN p.tags t
                LEFT JOIN PlaceLike l ON l.place = p
                WHERE t IN :tags
                  AND p.plSts = ACTIVE
                GROUP BY p.plSrl
                ORDER BY COUNT(DISTINCT t) DESC, COUNT(DISTINCT l) DESC, p.plSrl DESC
            """)
    List<PlaceTagRank> findTagRanks(@Param("tags") Collection<String> tags, Pageable pageable);

    /**
     * 순위 쿼리가 고른 장소들을 태그와 함께 한 번에 읽는다. 순서는 보장하지 않는다.
     * ACTIVE 조건은 방어용이다. 순위 조회와 한 읽기 트랜잭션이라 MySQL REPEATABLE READ에서는 같은 스냅샷을 보므로,
     * 두 조회 사이에 커밋된 숨김·삭제는 여기서도 보이지 않는다(READ COMMITTED에서만 걸러낸다).
     */
    @Query("SELECT DISTINCT p FROM Place p LEFT JOIN FETCH p.tags WHERE p.plSrl IN :plSrls AND p.plSts = ACTIVE")
    List<Place> findAllWithTagsByPlSrlIn(@Param("plSrls") Collection<Long> plSrls);
}
