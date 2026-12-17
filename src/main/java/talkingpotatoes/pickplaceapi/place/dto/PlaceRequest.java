package talkingpotatoes.pickplaceapi.place.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 장소 요청
 *
 * @author : 박지혁
 * @since : 2026/06/21
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class PlaceRequest {
    private String plNm; // 장소 제목
    private String plDesc; // 장소 설명
    private String plAddr1; // 위치 주소 1 (기본)
    private String plAddr2; // 위치 주소 2 (상세)
    private String plCd; // 위치 우편번호
    private Double plLat; // 위도
    private Double plLng; // 경도
    private List<String> tags; // 태그 (등록: null이면 없음 / 수정: null이면 변경 없음, []이면 전부 삭제)

    /** 태그 없이 장소 정보만 담는 요청을 만든다. (태그 도입 전 호출부 호환) */
    public PlaceRequest(String plNm, String plDesc, String plAddr1, String plAddr2, String plCd,
            Double plLat, Double plLng) {
        this(plNm, plDesc, plAddr1, plAddr2, plCd, plLat, plLng, null);
    }
}
