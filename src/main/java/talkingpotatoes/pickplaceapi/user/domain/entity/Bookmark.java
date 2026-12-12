package talkingpotatoes.pickplaceapi.user.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;

/**
 * 북마크 엔티티
 * @author : 박지혁
 * @since : 2026/03/08
 */
@Table(
        name = "tb_bookmark",
        uniqueConstraints = @UniqueConstraint(name = "uk_bookmark_place_user", columnNames = {"pl_srl", "user_srl"})
)
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Bookmark extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "bmk_srl")
    private Long bmkSrl; // 북마크 NO (PK)

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_srl", nullable = false)
    private User user; // 회원

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pl_srl", nullable = false)
    private Place place; // 위치

    @Column(name = "bmk_memo", columnDefinition = "TEXT")
    private String bmkMemo; // 북마크 메모

    @Column(name = "bmk_rating")
    private Double bmkRating; // 북마크 평가

    /** 회원의 장소 북마크를 만든다. 메모·평가는 비워 둔다. */
    public Bookmark(User user, Place place) {
        this.user = user;
        this.place = place;
    }
}
