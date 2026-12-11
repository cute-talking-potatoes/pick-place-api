package talkingpotatoes.pickplaceapi.place.domain;

import talkingpotatoes.pickplaceapi.global.exception.ExceptionCode;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;

/**
 * 위도·경도 한 점 (거리순 추천의 기준 좌표)
 *
 * @param latitude  위도 (-90 ~ 90)
 * @param longitude 경도 (-180 ~ 180)
 */
public record GeoPoint(
        double latitude,
        double longitude
) {
    private static final double EARTH_RADIUS_KM = 6371.0; // 평균 지구 반지름
    private static final double KM_SCALE = 1000.0; // 거리 응답을 소수 셋째 자리(m 단위)까지 반올림

    public GeoPoint {
        // NaN은 범위 비교(<, >)를 모두 통과하므로 따로 막는다. 무한대는 범위 검사에서 걸린다.
        if (Double.isNaN(latitude)) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_LATITUDE);
        }
        if (Double.isNaN(longitude)) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_LONGITUDE);
        }
        Place.isValidLatitude(latitude);
        Place.isValidLongitude(longitude);
    }

    /** 요청의 위도·경도로 점을 만든다. 둘 다 없으면 null, 하나만 있으면 ERR_PLACE_INVALID_RECOMMENDATION_ORIGIN. */
    public static GeoPoint ofNullable(Double latitude, Double longitude) {
        if (latitude == null && longitude == null) {
            return null;
        }
        if (latitude == null || longitude == null) {
            throw new PlaceException(ExceptionCode.ERR_PLACE_INVALID_RECOMMENDATION_ORIGIN);
        }
        return new GeoPoint(latitude, longitude);
    }

    /**
     * 하버사인 공식의 중간값 a(= sin²(Δφ/2) + cosφ1·cosφ2·sin²(Δλ/2))를 km 거리로 바꾼다.
     * DB는 a로만 정렬하고(거리와 단조 증가 관계) asin·sqrt는 여기서 계산한다. 부동소수 오차로 1을 넘으면 1로 자른다.
     */
    public static double kmFromHaversine(double haversine) {
        double clamped = Math.min(1.0, Math.max(0.0, haversine));
        double km = 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(clamped));
        return Math.round(km * KM_SCALE) / KM_SCALE;
    }
}
