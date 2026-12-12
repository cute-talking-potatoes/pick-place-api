package talkingpotatoes.pickplaceapi.place.domain.entity;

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
import talkingpotatoes.pickplaceapi.user.domain.entity.User;

/**
 * 장소 좋아요 엔티티 (회원 1명당 장소 1개에 한 번, uk_place_like)
 */
@Table(
        name = "tb_place_like",
        uniqueConstraints = @UniqueConstraint(name = "uk_place_like", columnNames = {"pl_srl", "user_srl"})
)
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlaceLike extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "pl_like_srl")
    private Long plLikeSrl; // 장소 좋아요 NO (PK)

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_srl", nullable = false)
    private User user; // 좋아요한 회원

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pl_srl", nullable = false)
    private Place place; // 장소

    /** 회원의 장소 좋아요를 만든다. */
    public PlaceLike(User user, Place place) {
        this.user = user;
        this.place = place;
    }
}
