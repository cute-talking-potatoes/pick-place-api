package talkingpotatoes.pickplaceapi.place.dto;

import java.util.List;

import talkingpotatoes.pickplaceapi.file.domain.entity.PhotoFile;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;

/**
 * 지도 마커 표시용 응답
 *
 * @author : 박지혁
 * @since : 2026/07/02
 */
public record PlaceMarkerResponse(
        Long plSrl, // 위치 NO (PK)
        String plNm, // 위치 이름
        String plDesc, // 위치 설명
        String plAddr1, // 위치 주소 1 (기본)
        String plAddr2, // 위치 주소 2 (상세)
        String plCd, // 위치 우편번호
        Double plLat, // 위도
        Double plLng, // 경도
        List<PlacePhotoResponse> photos, // 등록 사진
        List<String> tags, // 태그 (정렬)
        long likeCount // 좋아요 수
        // TODO: 2026/07/2 취향 추가 필요
) {
    public PlaceMarkerResponse(Place place) {
        this(place, List.of(), 0L);
    }

    /** 장소·사진·좋아요 수로 마커 응답을 만든다. 좋아요 수는 PlaceMarkerAssembler가 집계해 넘긴다. */
    public PlaceMarkerResponse(Place place, List<PhotoFile> photoFiles, long likeCount) {
        this(
                place.getPlSrl(),
                place.getPlNm(),
                place.getPlDesc(),
                place.getPlAddr1(),
                place.getPlAddr2(),
                place.getPlCd(),
                place.getPlLat(),
                place.getPlLng(),
                photoFiles.stream()
                        .map(PlacePhotoResponse::new)
                        .toList(),
                sortedTagsOf(place),
                likeCount
        );
    }

    /** 응답 순서가 매번 같도록 장소 태그를 정렬된 목록으로 만든다. (상세 응답도 사용) */
    static List<String> sortedTagsOf(Place place) {
        return place.getTags().stream()
                .sorted()
                .toList();
    }

    public record PlacePhotoResponse(
            Long photoFileSrl,
            Long fileSrl,
            String fileName,
            String fileExtension,
            String imageUrl
    ) {
        public PlacePhotoResponse(PhotoFile photoFile) {
            this(
                    photoFile.getPhotoFileSrl(),
                    photoFile.getFile().getFileSrl(),
                    photoFile.getFile().getFileNm(),
                    photoFile.getFile().getFileExtension(),
                    imageUrlOf(photoFile)
            );
        }

        /** 장소 범위 사진 조회 경로(GET /api/places/{plSrl}/photos/{photoFileSrl})를 만든다. */
        private static String imageUrlOf(PhotoFile photoFile) {
            return "/api/places/" + photoFile.getPlace().getPlSrl() + "/photos/" + photoFile.getPhotoFileSrl();
        }
    }
}
