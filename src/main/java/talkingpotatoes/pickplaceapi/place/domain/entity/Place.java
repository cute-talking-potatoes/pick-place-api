package talkingpotatoes.pickplaceapi.place.domain.entity;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import talkingpotatoes.pickplaceapi.global.domain.ActiveStatus;
import talkingpotatoes.pickplaceapi.global.domain.entity.BaseEntity;
import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.domain.PlaceTags;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;

/**
 * 위치 엔티티
 *
 * @author : 박지혁
 * @since : 2026/03/08
 */
@Table(name = "tb_place")
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Place extends BaseEntity {

    private static final double MIN_LATITUDE = -90; // 최소 위도
    private static final double MAX_LATITUDE = 90; // 최대 위도
    private static final double MIN_LONGITUDE = -180; // 최소 경도
    private static final double MAX_LONGITUDE = 180; // 최대 경도

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "pl_srl")
    private Long plSrl; // 위치 NO (PK)

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pref_srl")
    private Prefer prefer; // 취향 (이 위치가 어떤 타입인지) / 위치별 여러 취향이 가능하다면 위치 <-> 취향 사이에 테이블 하나 더 추가 필요

    @Column(name = "pl_nm")
    private String plNm; // 위치 이름

    @Column(name = "pl_desc")
    private String plDesc; // 위치 설명

    @Column(name = "pl_addr1")
    private String plAddr1; // 위치 주소 1 (기본)

    @Column(name = "pl_addr2", length = 50)
    private String plAddr2; // 위치 주소 2 (상세)

    @Column(name = "pl_cd", length = 10)
    private String plCd; // 위치 우편번호

    @Column(name = "pl_lat")
    private Double plLat; // 위도

    @Column(name = "pl_lng")
    private Double plLng; // 경도

    // 장소 태그 (tb_place_tag). 정규화된 값만 들어가며, 장소 삭제 시 Hibernate가 컬렉션 행을 먼저 지운다.
    @ElementCollection
    @CollectionTable(name = "tb_place_tag", joinColumns = @JoinColumn(name = "pl_srl"))
    @Column(name = "tag_nm", length = PlaceTags.MAX_TAG_LENGTH, nullable = false)
    private Set<String> tags = new LinkedHashSet<>();

    // 노출 상태. ACTIVE(노출)·HIDDEN(관리자 숨김)·DELETED(정책 위반 논리 삭제)만 쓴다. 바꾸는 것은 아래 상태 전이 메서드뿐이다.
    @Enumerated(EnumType.STRING)
    @Column(name = "pl_sts", length = 20, nullable = false)
    private ActiveStatus plSts = ActiveStatus.ACTIVE;

    public Place(PlaceRequest request) {
        validCheck(request);
        List<String> normalizedTags = PlaceTags.normalize(request.getTags()); // 필드를 채우기 전에 검증
        if (normalizedTags != null) {
            this.tags.addAll(normalizedTags);
        }
        // this.prefer = prefer; TODO: 취향 추가하기
        this.plNm = request.getPlNm();
        this.plDesc = request.getPlDesc();
        this.plAddr1 = request.getPlAddr1();
        this.plAddr2 = request.getPlAddr2();
        this.plCd = request.getPlCd();
        this.plLat = request.getPlLat();
        this.plLng = request.getPlLng();
    }

    public void validCheck(PlaceRequest request) {
        validTitle(request.getPlNm());
        isValidLatitude(request.getPlLat());
        isValidLongitude(request.getPlLng());
    }

    private static void validTitle(String plNm) {
        if (plNm == null || plNm.isBlank()) { // TODO: 글자수도 여기서 넣기 or 요청에서 검증하기?
            throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_TITLE);
        }
    }

    public static void isValidLatitude(Double latitude) {
        if (latitude == null || latitude < MIN_LATITUDE || latitude > MAX_LATITUDE) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_LATITUDE);
        }
    }

    public static void isValidLongitude(Double longitude) {
        if (longitude == null || longitude < MIN_LONGITUDE || longitude > MAX_LONGITUDE) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_LONGITUDE);
        }
    }

    /**
     * 장소 수정 (PATCH)
     * <pre>
     *  - null은 변경 없음이다.
     *  - 장소명은 필수라 빈 문자열이면 ERR_PLACE_INVALID_TITLE.
     *  - 선택 항목(설명·주소·상세주소·우편번호)은 빈 문자열이면 값을 지운다. (null로 저장)
     *  - 태그는 null이면 유지, []이면 전부 삭제, 값이 있으면 그 목록으로 교체한다.
     * </pre>
     */
    public void updatePlace(PlaceRequest request) {
        // 태그를 먼저 검증해 잘못된 요청이면 어떤 필드도 바뀌지 않게 한다.
        List<String> newTags = PlaceTags.normalize(request.getTags());
        if (request.getPlNm() != null) {
            validTitle(request.getPlNm());
            this.plNm = request.getPlNm();
        }
        if (request.getPlDesc() != null) {
            this.plDesc = blankToNull(request.getPlDesc());
        }
        if (request.getPlAddr1() != null) {
            this.plAddr1 = blankToNull(request.getPlAddr1());
        }
        if (request.getPlAddr2() != null) {
            this.plAddr2 = blankToNull(request.getPlAddr2());
        }
        if (request.getPlCd() != null) {
            this.plCd = blankToNull(request.getPlCd());
        }
        if (request.getPlLat() != null) {
            isValidLatitude(request.getPlLat());
            this.plLat = request.getPlLat();
        }
        if (request.getPlLng() != null) {
            isValidLongitude(request.getPlLng());
            this.plLng = request.getPlLng();
        }
        if (newTags != null) {
            replaceTags(newTags);
        }
    }

    /** 태그 목록을 읽기 전용으로 돌려준다. 변경은 updatePlace로만 한다. */
    public Set<String> getTags() {
        return Collections.unmodifiableSet(tags);
    }

    /** 태그를 새 목록으로 교체한다. 남는 태그는 그대로 두어 빠진 태그 DELETE와 새 태그 INSERT만 나가게 한다. */
    private void replaceTags(List<String> newTags) {
        tags.retainAll(newTags);
        tags.addAll(newTags);
    }

    private static String blankToNull(String value) {
        return value.isBlank() ? null : value;
    }

    /** 일반 사용자에게 노출되는 장소인지 확인한다. ACTIVE가 아니면 조회·반응·작성자 수정이 모두 404다. */
    public boolean isActive() {
        return plSts == ActiveStatus.ACTIVE;
    }

    /** 관리자 숨김. 이미 숨김이면 그대로 두고, 정책 위반 삭제된 장소면 409. */
    public void hide() {
        checkNotDeleted();
        this.plSts = ActiveStatus.HIDDEN;
    }

    /** 관리자 숨김 해제(복구). 이미 노출 중이면 그대로 두고, 정책 위반 삭제된 장소면 409. */
    public void restore() {
        checkNotDeleted();
        this.plSts = ActiveStatus.ACTIVE;
    }

    /** 정책 위반 삭제(논리 삭제). 행은 남기고 상태만 DELETED로 바꾸며 되돌릴 수 없다. 반복 호출해도 그대로다. */
    public void deleteByPolicy() {
        this.plSts = ActiveStatus.DELETED;
    }

    private void checkNotDeleted() {
        if (plSts == ActiveStatus.DELETED) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_DELETED_STATUS_LOCKED);
        }
    }
}
