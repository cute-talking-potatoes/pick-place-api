package talkingpotatoes.pickplaceapi.place.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import talkingpotatoes.pickplaceapi.global.domain.entity.BaseEntity;
import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.domain.ReportReason;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;

/**
 * 장소 신고 엔티티 (회원 1명당 장소 1개에 한 번, uk_place_report)
 */
@Table(
        name = "tb_place_report",
        uniqueConstraints = @UniqueConstraint(name = "uk_place_report", columnNames = {"pl_srl", "reporter_srl"})
)
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlaceReport extends BaseEntity {

    public static final int MAX_DETAIL_LENGTH = 500; // 신고 상세 최대 길이 (report_detail)

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "pl_report_srl")
    private Long plReportSrl; // 장소 신고 NO (PK)

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_srl", nullable = false)
    private User reporter; // 신고한 회원

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pl_srl", nullable = false)
    private Place place; // 신고 대상 장소

    @Enumerated(EnumType.STRING)
    @Column(name = "report_reason", length = 30, nullable = false)
    private ReportReason reportReason; // 신고 사유

    @Column(name = "report_detail", length = MAX_DETAIL_LENGTH)
    private String reportDetail; // 신고 상세 (선택)

    @Enumerated(EnumType.STRING)
    @Column(name = "report_sts", length = 20, nullable = false)
    private ReportStatus reportStatus = ReportStatus.PENDING; // 처리 상태 (접수 시 PENDING)

    /** 처리 대기(PENDING) 상태의 새 신고를 만든다. */
    public PlaceReport(User reporter, Place place, ReportReason reportReason, String reportDetail) {
        this.reporter = reporter;
        this.place = place;
        this.reportReason = reportReason;
        this.reportDetail = reportDetail;
    }

    /**
     * 관리자가 신고를 처리(RESOLVED)하거나 반려(REJECTED)한다. PENDING에서만 바꿀 수 있고, 이미 처리됐으면 409.
     * 동시 처리 경합을 막으려면 PlaceReportRepository.findByIdForUpdate로 읽은 엔티티에서 호출한다.
     */
    public void process(ReportStatus result) {
        if (result == null || result == ReportStatus.PENDING) {
            throw new IllegalArgumentException("신고 처리 결과는 RESOLVED 또는 REJECTED여야 합니다.");
        }
        if (reportStatus != ReportStatus.PENDING) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_REPORT_ALREADY_PROCESSED);
        }
        this.reportStatus = result;
    }
}
