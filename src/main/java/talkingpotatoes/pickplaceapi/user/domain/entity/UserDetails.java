package talkingpotatoes.pickplaceapi.user.domain.entity;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import talkingpotatoes.pickplaceapi.global.domain.entity.BaseEntity;
import talkingpotatoes.pickplaceapi.user.domain.PreferredTransport;

@Table(
        name = "tb_user_details",
        uniqueConstraints = @UniqueConstraint(name = "uk_user_details_user", columnNames = "user_srl")
)
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserDetails extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_dtl_srl")
    private Long userDtlSrl;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_srl", nullable = false)
    private User user;
    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_transport", length = 100)
    private PreferredTransport preferredTransport;
    @Column(name = "start_point")
    private String startPoint;
    @Column(name = "start_cd", length = 10)
    private String startCd;
    @Column(name = "latitude", precision = 10, scale = 7)
    private BigDecimal latitude;
    @Column(name = "longitude", precision = 10, scale = 7)
    private BigDecimal longitude;
    // 파일 삭제 시 오래된 참조는 조회에서 null로 처리한다. 파일 생명주기는 공통 파일 기능이 소유한다.
    @Column(name = "profile_file_srl")
    private Long profileFileSrl;
    @ElementCollection
    @CollectionTable(name = "tb_preference", joinColumns = @JoinColumn(name = "user_details_srl"),
            uniqueConstraints = @UniqueConstraint(name = "uk_user_preference",
                    columnNames = {"user_details_srl", "preference_category", "preference_type"}))
    private Set<Preference> preferences = new LinkedHashSet<>();

    public static UserDetails create(User user) {
        UserDetails details = new UserDetails();
        details.user = user;
        return details;
    }

    public Set<Preference> getPreferences() {
        return Collections.unmodifiableSet(preferences);
    }

    public void replacePreferences(Set<Preference> values) {
        preferences.clear();
        preferences.addAll(values);
    }

    public void update(PreferredTransport transport, String startPoint, String startCode,
                       BigDecimal latitude, BigDecimal longitude) {
        this.preferredTransport = transport;
        this.startPoint = startPoint;
        this.startCd = startCode;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public void changeProfileImage(Long fileSrl) {
        this.profileFileSrl = fileSrl;
    }
}
