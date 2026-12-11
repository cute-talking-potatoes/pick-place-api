package talkingpotatoes.pickplaceapi.place.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceLike;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;

/**
 * 장소 좋아요 Repository
 */
public interface PlaceLikeRepository extends JpaRepository<PlaceLike, Long> {

    /** 회원이 장소를 좋아요했는지 확인한다. */
    boolean existsByPlaceAndUser(Place place, User user);

    /** 로그인 아이디 기준으로 장소 좋아요 여부를 확인한다. (상세 조회의 liked) */
    boolean existsByPlaceAndUserUserId(Place place, String userId);

    /** 장소 한 곳의 좋아요 수를 센다. */
    long countByPlace(Place place);

    /** 여러 장소의 좋아요 수를 GROUP BY 쿼리 한 번으로 센다. 좋아요가 없는 장소는 결과에 없다. */
    @Query("""
                SELECT new talkingpotatoes.pickplaceapi.place.repository.PlaceLikeCount(l.place.plSrl, COUNT(l))
                FROM PlaceLike l
                WHERE l.place IN :places
                GROUP BY l.place.plSrl
            """)
    List<PlaceLikeCount> countByPlaces(@Param("places") Collection<Place> places);

    /** 회원의 장소 좋아요를 지운다. 없으면 0건이다. */
    @Modifying
    @Query("DELETE FROM PlaceLike l WHERE l.place = :place AND l.user = :user")
    int deleteByPlaceAndUser(@Param("place") Place place, @Param("user") User user);

    /**
     * 로그인 아이디로 회원의 장소 좋아요를 지운다. 없으면 0건이다.
     * 회원을 일반 SELECT로 먼저 읽지 않도록 서브쿼리로 찾는다(좋아요 취소의 일관성 읽기 스냅샷 시점, removeLike 참고).
     */
    @Modifying
    @Query("""
                DELETE FROM PlaceLike l
                WHERE l.place = :place
                  AND l.user IN (SELECT u FROM User u WHERE u.userId = :userId)
            """)
    int deleteByPlaceAndUserId(@Param("place") Place place, @Param("userId") String userId);

    /** 장소 삭제 전에 그 장소의 좋아요를 모두 지운다. */
    @Modifying
    @Query("DELETE FROM PlaceLike l WHERE l.place = :place")
    int deleteAllByPlace(@Param("place") Place place);
}
