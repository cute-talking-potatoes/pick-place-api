package talkingpotatoes.pickplaceapi.place.dto;

import java.util.List;

import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.domain.PlaceTags;

/**
 * 지도 조회 검색 조건 (GET /api/places 의 keyword, tags)
 * <pre>
 *  - keyword: 앞뒤 공백 제거 후 빈 값이면 null(필터 없음), 50자 초과면 ERR_PLACE_INVALID_KEYWORD.
 *  - tags: 장소 태그와 같은 규칙으로 정규화한다. 없으면 빈 목록(필터 없음).
 * </pre>
 *
 * @param keyword 정규화된 검색어 (없으면 null)
 * @param tags    정규화된 태그 목록 (없으면 빈 목록)
 */
public record PlaceSearchCondition(
        String keyword,
        List<String> tags
) {
    public static final int MAX_KEYWORD_LENGTH = 50;
    public static final char LIKE_ESCAPE = '!'; // PlaceRepository JPQL의 ESCAPE '!'와 같아야 한다

    public PlaceSearchCondition {
        keyword = normalizeKeyword(keyword);
        List<String> normalizedTags = PlaceTags.normalize(tags);
        tags = normalizedTags == null ? List.of() : normalizedTags;
    }

    /** 검색 조건이 없는 지도 조회용 조건을 만든다. */
    public static PlaceSearchCondition empty() {
        return new PlaceSearchCondition(null, null);
    }

    /** 검색어 필터를 적용할지 여부. */
    public boolean hasKeyword() {
        return keyword != null;
    }

    /** 태그 필터를 적용할지 여부. */
    public boolean hasTags() {
        return !tags.isEmpty();
    }

    /**
     * LIKE 부분 일치 패턴을 만든다. 검색어 없으면 빈 문자열(쿼리에서 hasKeyword로 건너뜀).
     * '\'는 기본 이스케이프 문자라 MySQL 문자열 리터럴과 충돌하므로 '!'를 이스케이프 문자로 쓰고,
     * '!'·'%'·'_'를 이스케이프해 문자 그대로 검색되게 한다. ('\'는 ESCAPE '!' 아래에서 일반 문자다)
     */
    public String keywordPattern() {
        if (keyword == null) {
            return "";
        }
        String escaped = keyword
                .replace(String.valueOf(LIKE_ESCAPE), "" + LIKE_ESCAPE + LIKE_ESCAPE)
                .replace("%", LIKE_ESCAPE + "%")
                .replace("_", LIKE_ESCAPE + "_");
        return "%" + escaped + "%";
    }

    private static String normalizeKeyword(String rawKeyword) {
        if (rawKeyword == null) {
            return null;
        }
        String stripped = rawKeyword.strip();
        if (stripped.isEmpty()) {
            return null;
        }
        if (stripped.codePointCount(0, stripped.length()) > MAX_KEYWORD_LENGTH) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_KEYWORD);
        }
        return stripped;
    }
}
