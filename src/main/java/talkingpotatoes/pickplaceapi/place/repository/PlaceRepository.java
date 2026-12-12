package talkingpotatoes.pickplaceapi.place.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.MapBound;
import talkingpotatoes.pickplaceapi.place.dto.PlaceSearchCondition;

/**
 * 장소 Repository
 *
 * @author : 박지혁
 * @since : 2026/06/21
 */
public interface PlaceRepository extends JpaRepository<Place, Long> {

    /**
     * 지도 영역 안에서 검색 조건에 맞는 장소를 태그와 함께 조회한다.
     * <pre>
     *  - 조건: 노출 상태(ACTIVE) AND 영역 AND (검색어가 있으면 장소명 또는 설명에 포함) AND (태그가 있으면 그중 하나라도 가진 장소).
     *  - 검색어·태그는 모두 파라미터로 바인딩한다. LIKE 패턴은 PlaceSearchCondition.keywordPattern()이 '!'로 이스케이프한다.
     *  - 태그는 LEFT JOIN FETCH로 함께 읽어 N+1을 막는다. 태그 필터는 EXISTS 서브쿼리로 걸어
     *    fetch된 태그 컬렉션이 필터에 맞는 태그로 잘리지 않게 한다.
     * </pre>
     */
    @Query("""
                SELECT DISTINCT p
                FROM Place p
                LEFT JOIN FETCH p.tags
                WHERE p.plSts = ACTIVE
                  AND p.plLat BETWEEN :#{#bound.swLat} AND :#{#bound.neLat}
                  AND p.plLng BETWEEN :#{#bound.swLng} AND :#{#bound.neLng}
                  AND (:#{#condition.hasKeyword()} = false
                       OR p.plNm LIKE :#{#condition.keywordPattern()} ESCAPE '!'
                       OR p.plDesc LIKE :#{#condition.keywordPattern()} ESCAPE '!')
                  AND (:#{#condition.hasTags()} = false
                       OR EXISTS (
                           SELECT 1
                           FROM Place tp
                           JOIN tp.tags t
                           WHERE tp = p
                             AND t IN :#{#condition.tags()}
                       ))
                ORDER BY p.plSrl DESC
            """)
    List<Place> findVisiblePlacesInBounds(
            @Param("bound") MapBound bound,
            @Param("condition") PlaceSearchCondition condition
    );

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
     * 장소를 공유 락(MySQL 8: SELECT ... FOR SHARE)으로 조회한다.
     * 반응(좋아요·북마크·신고) 추가가 장소 삭제의 쓰기 락과 직렬화되게 하고, 반응 추가끼리는 서로 막지 않는다.
     * 공유 락을 지원하지 않는 DB(H2 등)에서는 Hibernate가 쓰기 락으로 대신한다. 트랜잭션 안에서만 호출한다.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT p FROM Place p WHERE p.plSrl = :plSrl")
    Optional<Place> findByIdForShare(@Param("plSrl") Long plSrl);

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
