package talkingpotatoes.pickplaceapi.place.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.user.domain.entity.Bookmark;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;

/**
 * 장소 북마크 Repository (tb_bookmark)
 */
public interface BookmarkRepository extends JpaRepository<Bookmark, Long> {

    /** 회원이 장소를 북마크했는지 확인한다. */
    boolean existsByPlaceAndUser(Place place, User user);

    /** 로그인 아이디 기준으로 장소 북마크 여부를 확인한다. (상세 조회의 bookmarked) */
    boolean existsByPlaceAndUserUserId(Place place, String userId);

    /** 회원의 장소 북마크를 지운다. 없으면 0건이다. */
    @Modifying
    @Query("DELETE FROM Bookmark b WHERE b.place = :place AND b.user = :user")
    int deleteByPlaceAndUser(@Param("place") Place place, @Param("user") User user);

    /**
     * 회원의 북마크를 장소·태그와 함께 최근 북마크순(bmkSrl 내림차순, IDENTITY라 등록 순서와 같다)으로 조회한다.
     * 장소와 태그를 fetch join해 N+1을 막는다. 숨김·삭제된 장소의 북마크는 행을 남긴 채 목록에서만 뺀다(복구 시 다시 보임).
     */
    @Query("""
                SELECT b
                FROM Bookmark b
                JOIN FETCH b.place p
                LEFT JOIN FETCH p.tags
                WHERE b.user.userId = :userId
                  AND p.plSts = ACTIVE
                ORDER BY b.bmkSrl DESC
            """)
    List<Bookmark> findAllByUserIdWithPlace(@Param("userId") String userId);
}
