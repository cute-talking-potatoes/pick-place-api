package talkingpotatoes.pickplaceapi.place.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceReport;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;

/**
 * 장소 신고 Repository
 */
public interface PlaceReportRepository extends JpaRepository<PlaceReport, Long> {

    /** 회원이 이미 장소를 신고했는지 확인한다. */
    boolean existsByPlaceAndReporter(Place place, User reporter);

    /** 장소에 해당 상태의 신고가 있는지 확인한다. (삭제 전 PENDING 확인) */
    boolean existsByPlaceAndReportStatus(Place place, ReportStatus reportStatus);

    /** 장소 삭제 전에 지정한 상태가 아닌 신고(처리·반려)를 지운다. */
    @Modifying
    @Query("DELETE FROM PlaceReport r WHERE r.place = :place AND r.reportStatus <> :keepStatus")
    int deleteAllByPlaceAndReportStatusNot(@Param("place") Place place, @Param("keepStatus") ReportStatus keepStatus);

    /**
     * 관리자 신고 목록: 상태별 최신 신고순(pl_report_srl 내림차순, idx_place_report_sts_srl).
     * 장소·신고자는 ManyToOne fetch join으로 함께 읽어 N+1을 막고, 개수는 조인 없는 countQuery로 센다.
     */
    @Query(value = """
                SELECT r
                FROM PlaceReport r
                JOIN FETCH r.place
                JOIN FETCH r.reporter
                WHERE r.reportStatus = :status
                ORDER BY r.plReportSrl DESC
            """,
            countQuery = "SELECT COUNT(r) FROM PlaceReport r WHERE r.reportStatus = :status")
    Page<PlaceReport> findPageByStatus(@Param("status") ReportStatus status, Pageable pageable);

    /** 관리자 신고 상세: 장소·신고자와 함께 읽는다. */
    @Query("""
                SELECT r
                FROM PlaceReport r
                JOIN FETCH r.place
                JOIN FETCH r.reporter
                WHERE r.plReportSrl = :plReportSrl
            """)
    Optional<PlaceReport> findDetailById(@Param("plReportSrl") Long plReportSrl);

    /** 신고 대상 장소 번호를 락 없이 읽는다. 신고 처리 전에 장소 락을 먼저 잡기 위해 쓴다. (AdminReportService.processReport) */
    @Query("SELECT r.place.plSrl FROM PlaceReport r WHERE r.plReportSrl = :plReportSrl")
    Optional<Long> findPlSrlById(@Param("plReportSrl") Long plReportSrl);

    /**
     * 신고 행만 쓰기 락(SELECT ... FOR UPDATE)으로 조회한다. 같은 신고의 동시 처리와 장소 숨김의 일괄 처리를 직렬화한다.
     * 조인하면 MySQL이 장소·회원 행까지 잠그므로 신고만 읽는다. 트랜잭션 안에서만 호출한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM PlaceReport r WHERE r.plReportSrl = :plReportSrl")
    Optional<PlaceReport> findByIdForUpdate(@Param("plReportSrl") Long plReportSrl);

    /**
     * 장소의 PENDING 신고를 한 번에 RESOLVED로 바꾸고 바뀐 건수를 돌려준다. (관리자 숨김·정책 위반 삭제)
     * 조건부 UPDATE라 다른 트랜잭션이 먼저 처리(반려)한 행은 락 대기 후 최신 상태로 다시 비교되어 덮어쓰지 않는다.
     * 벌크 UPDATE는 Auditing을 거치지 않으므로 수정자·수정일시를 직접 넣는다.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
                UPDATE PlaceReport r
                SET r.reportStatus = RESOLVED, r.updatedBy = :updatedBy, r.updatedAt = :updatedAt
                WHERE r.place = :place
                  AND r.reportStatus = PENDING
            """)
    int resolveAllPendingByPlace(
            @Param("place") Place place,
            @Param("updatedBy") String updatedBy,
            @Param("updatedAt") LocalDateTime updatedAt
    );
}
