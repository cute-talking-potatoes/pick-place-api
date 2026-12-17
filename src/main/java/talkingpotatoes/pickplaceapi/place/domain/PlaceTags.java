package talkingpotatoes.pickplaceapi.place.domain;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;

/**
 * 장소 태그 정규화·검증 규칙
 * <pre>
 *  - 장소 등록·수정(Place)과 지도 검색 조건(PlaceSearchCondition)이 같은 규칙을 쓰도록 한곳에 둔다.
 * </pre>
 */
public final class PlaceTags {

    public static final int MAX_TAG_LENGTH = 20; // tb_place_tag.tag_nm VARCHAR(20)
    public static final int MAX_TAG_COUNT = 10;
    public static final char TAG_SEPARATOR = ','; // 검색 파라미터 구분자라 태그 값에 쓸 수 없다

    private PlaceTags() {
    }

    /**
     * 앞뒤 공백 제거·영문 소문자(A~Z만)·빈 값 제거·중복 제거(입력 순서 유지) 후 각 1~20자, 최대 10개인지 검증한다.
     * 쉼표가 든 태그는 거부한다. 지도 검색의 단일 tags 파라미터를 Spring이 쉼표로 나누므로 저장과 검색이 어긋나지 않게 한다.
     * null이면 "값 없음"을 구분할 수 있도록 null을 그대로 돌려준다. 위반 시 ERR_PLACE_INVALID_TAG.
     */
    public static List<String> normalize(List<String> rawTags) {
        if (rawTags == null) {
            return null;
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String raw : rawTags) {
            if (raw == null) {
                continue;
            }
            // strip()은 trim()과 달리 전각 공백 같은 유니코드 공백도 지운다.
            String tag = toLowerAsciiOnly(raw.strip());
            if (tag.isEmpty()) {
                continue;
            }
            if (tag.indexOf(TAG_SEPARATOR) >= 0) {
                throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_TAG);
            }
            // MySQL VARCHAR 길이는 문자(코드 포인트) 수라 length() 대신 codePointCount로 센다.
            if (tag.codePointCount(0, tag.length()) > MAX_TAG_LENGTH) {
                throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_TAG);
            }
            normalized.add(tag);
            // 매우 긴 입력 목록을 끝까지 돌지 않도록 개수 초과가 확정되면 바로 거부한다.
            if (normalized.size() > MAX_TAG_COUNT) {
                throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_TAG);
            }
        }
        return List.copyOf(normalized);
    }

    /** 영문 대문자 A~Z만 소문자로 바꾼다. toLowerCase는 그리스·키릴 등 다른 대문자까지 바꿔 서로 다른 태그를 합치므로 쓰지 않는다. */
    private static String toLowerAsciiOnly(String value) {
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            builder.append(ch >= 'A' && ch <= 'Z' ? (char)(ch + ('a' - 'A')) : ch);
        }
        return builder.toString();
    }
}
