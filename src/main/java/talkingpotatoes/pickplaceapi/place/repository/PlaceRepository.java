package talkingpotatoes.pickplaceapi.place.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.MapBound;

/**
 * 장소 Repository
 *
 * @author : 박지혁
 * @since : 2026/06/21
 */
public interface PlaceRepository extends JpaRepository<Place, Long>, JpaSpecificationExecutor<Place> {

    @Query("""
                SELECT DISTINCT p
                FROM Place p
                WHERE p.plLat BETWEEN :#{#bound.swLat} AND :#{#bound.neLat}
                  AND p.plLng BETWEEN :#{#bound.swLng} AND :#{#bound.neLng}
                ORDER BY p.plSrl DESC
            """)
    List<Place> findVisiblePlacesInBounds(@Param("bound") MapBound bound);

    /** 사용자 취향과 장소 태그가 정확히 일치하는 개수로 후보를 정렬한다. */
    @Query(value = """
            SELECT tag.pl_srl, COUNT(*) AS match_count
            FROM tb_place_tag tag
            JOIN tb_preference preference
              ON preference.preference_category = tag.preference_category
             AND preference.preference_type = tag.preference_type
            JOIN tb_user_details details ON details.user_dtl_srl = preference.user_details_srl
            WHERE details.user_srl = :userSrl
              AND tag.preference_category IN ('BACKGROUND', 'TIME_SLOT', 'STYLE')
            GROUP BY tag.pl_srl
            ORDER BY match_count DESC, tag.pl_srl DESC
            LIMIT :size
            """, nativeQuery = true)
    List<Object[]> findRecommendationScores(@Param("userSrl") Long userSrl, @Param("size") int size);

    /**
     * 장소를 쓰기 락(SELECT ... FOR UPDATE)으로 조회한다.
     * <pre>
     *  - 장소 수정(사진 추가)과 삭제가 동시에 실행될 때 한쪽이 대기하도록 해 고아 사진 행·파일을 막는다.
     *  - 트랜잭션 안에서만 호출해야 한다.
     * </pre>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Place p WHERE p.plSrl = :plSrl")
    Optional<Place> findByIdForUpdate(@Param("plSrl") Long plSrl);

    /**
     * 장소를 참조하는 북마크·후기·사진(tb_bookmark, tb_place_review, tb_photo)이 하나라도 있는지 확인한다.
     * <pre>
     *  - 참조 데이터가 있는 장소는 삭제하지 않는다. (PlaceService.deletePlace)
     * </pre>
     */
    @Query("""
                SELECT CASE WHEN
                    EXISTS (SELECT 1 FROM Bookmark b WHERE b.place = :place)
                    OR EXISTS (SELECT 1 FROM PlaceReview r WHERE r.place = :place)
                    OR EXISTS (SELECT 1 FROM Photo ph WHERE ph.place = :place)
                THEN true ELSE false END
                FROM Place p
                WHERE p = :place
            """)
    boolean hasReferences(@Param("place") Place place);
}
