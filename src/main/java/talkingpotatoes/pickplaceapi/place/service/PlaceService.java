package talkingpotatoes.pickplaceapi.place.service;

import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.file.domain.entity.PhotoFile;
import talkingpotatoes.pickplaceapi.file.repository.PhotoFileRepository;
import talkingpotatoes.pickplaceapi.file.service.FileDownloadService;
import talkingpotatoes.pickplaceapi.file.service.FileService;
import talkingpotatoes.pickplaceapi.global.exception.FileException;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.domain.entity.PlaceTag;
import talkingpotatoes.pickplaceapi.place.dto.MapBound;
import talkingpotatoes.pickplaceapi.place.dto.PlaceCreateResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceDetailResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceListItemResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceListResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
import talkingpotatoes.pickplaceapi.user.domain.PreferenceCategory;

/**
 * 장소 서비스
 *
 * @author : 박지혁
 * @since : 2026/06/21
 */
@Service
@RequiredArgsConstructor
public class PlaceService {

    private final UserInfoProvider userInfoProvider;
    private final PlaceRepository placeRepository;
    private final PhotoFileRepository photoFileRepository;
    private final FileService fileService;
    private final FileDownloadService fileDownloadService;

    /**
     * 장소 등록
     * <pre>
     *  - 생성된 장소 번호(plSrl)를 응답으로 돌려준다. (IDENTITY 전략이라 save 시점에 PK가 채워진다)
     * </pre>
     */
    @Transactional
    public PlaceCreateResponse createPlace(PlaceRequest request, List<MultipartFile> files) {
        Place place = new Place(request);
        placeRepository.save(place);
        if (hasFiles(files)) {
            fileService.uploadPhoto(files, place);
        }
        return new PlaceCreateResponse(place);
    }

    @Transactional
    public void updatePlace(Long plSrl, PlaceRequest request, List<MultipartFile> files) {
        Place place = getPlaceForUpdate(plSrl); // 삭제와 동시에 사진이 추가되지 않도록 장소 행 락
        userInfoProvider.checkUserAuthorization(place.getCreatedBy()); // 작성자와 수정자가 동일한지 확인
        place.updatePlace(request); // TODO: 2026/07/2 더티체킹이 정상적으로 발생하여 업데이트가 되는지 확인하기
        if (hasFiles(files)) {
            fileService.uploadPhoto(files, place);
        }
    }

    /**
     * 장소 삭제
     * <pre>
     *  - 작성자 권한을 먼저 확인한다.
     *  - 북마크·후기·사진(tb_bookmark, tb_place_review, tb_photo)이 장소를 참조하면 삭제하지 않는다. (ERR_PLACE_HAS_REFERENCES)
     *  - 장소 사진(tb_photo_file)과 파일(tb_file) 행을 삭제한 뒤 장소를 삭제한다.
     *  - 디스크 파일은 트랜잭션 커밋 이후에만 삭제된다. (롤백 시 유지)
     *  - 장소 행을 쓰기 락으로 조회해 동시에 실행되는 사진 추가(updatePlace)와 직렬화한다.
     * </pre>
     */
    @Transactional
    public void deletePlace(Long plSrl) {
        Place place = getPlaceForUpdate(plSrl);
        userInfoProvider.checkUserAuthorization(place.getCreatedBy()); // 작성자와 수정자가 동일한지 확인
        if (placeRepository.hasReferences(place)) {
            throw new PlaceException(ERR_PLACE_HAS_REFERENCES);
        }
        fileService.deletePlacePhotos(place); // 장소 사진·파일 정리 (FK 참조 행을 먼저 삭제)
        placeRepository.delete(place);
    }

    /**
     * 장소 사진 한 장 삭제
     * <pre>
     *  1. 장소 행을 쓰기 락으로 조회한다. (장소 삭제·사진 추가와 직렬화)
     *  2. 작성자 권한을 확인한다. 권한 확인 전에는 사진 존재 여부도 조회하지 않는다.
     *  3. 사진은 해당 장소 범위 안에서만 조회한다. 다른 장소의 사진 번호이거나 없으면 ERR_PLACE_PHOTO_NOT_FOUND.
     *  4. 사진·파일 행(tb_photo_file, tb_file, 연결된 tb_user_file)을 삭제한다.
     *  5. 디스크 파일은 트랜잭션 커밋 이후에만 삭제된다. (롤백 시 유지, 삭제 실패는 로그만 남긴다)
     * </pre>
     */
    @Transactional
    public void deletePlacePhoto(Long plSrl, Long photoFileSrl) {
        Place place = getPlaceForUpdate(plSrl);
        userInfoProvider.checkUserAuthorization(place.getCreatedBy()); // 작성자와 요청자가 동일한지 확인
        PhotoFile photoFile = photoFileRepository.findByPhotoFileSrlAndPlaceWithFile(photoFileSrl, place)
                .orElseThrow(() -> new PlaceException(ERR_PLACE_PHOTO_NOT_FOUND));
        fileService.deletePlacePhoto(photoFile);
    }

    public List<PlaceMarkerResponse> findPlacesInMap(MapBound bound) {
        List<Place> places = placeRepository.findVisiblePlacesInBounds(bound);
        Map<Long, List<PhotoFile>> photoFileMap = findPhotoFilesByPlace(places);

        return places.stream()
                .map(place -> new PlaceMarkerResponse(
                        place,
                        photoFileMap.getOrDefault(place.getPlSrl(), List.of())
                ))
                .toList();
    }

    /**
     * 장소 목록 조회. 사진은 조회된 페이지의 장소에 대해서만 한 번에 읽는다.
     */
    @Transactional(readOnly = true)
    public PlaceListResponse findPlaceList(String keyword, String region, String sort, int page, int size) {
        return findPlaceList(keyword, region, null, null, null, sort, page, size);
    }

    /** 카테고리 안에서는 OR, 다른 카테고리 사이에서는 AND로 태그를 필터링한다. */
    @Transactional(readOnly = true)
    public PlaceListResponse findPlaceList(String keyword, String region, List<String> background,
                                           List<String> timeSlot, List<String> style,
                                           String sort, int page, int size) {
        if (page < 0 || size < 1 || size > 50 || (long) page * size >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException("page는 0 이상, size는 1~50으로 입력해 주세요.");
        }

        Page<Place> places = placeRepository.findAll(
                listFilter(searchPattern(keyword), searchPattern(region), normalizeTagValues(background),
                        normalizeTagValues(timeSlot), normalizeTagValues(style)),
                PageRequest.of(page, size, listSort(sort))
        );
        Map<Long, PhotoFile> coverPhotos = findCoverPhotosByPlace(places.getContent());
        List<PlaceListItemResponse> items = places.getContent().stream()
                .map(place -> new PlaceListItemResponse(place, coverPhotos.get(place.getPlSrl())))
                .toList();

        return new PlaceListResponse(items, page, size, places.getTotalElements(),
                places.getTotalPages(), places.hasNext());
    }

    /**
     * 장소 상세 조회
     * <pre>
     *  - 락 없이 조회한다. (읽기 전용 트랜잭션)
     *  - 사진은 장소 1건 기준 JOIN FETCH 쿼리 1회로 photoFileSrl 오름차순 조회한다.
     *  - 작성자 아이디는 응답에 넣지 않고, 현재 사용자가 작성자인지만 isOwner로 내려준다.
     * </pre>
     */
    @Transactional(readOnly = true)
    public PlaceDetailResponse findPlaceDetail(Long plSrl) {
        Place place = getPlace(plSrl);
        List<PhotoFile> photoFiles = photoFileRepository.findByPlaceWithFile(place);
        boolean isOwner = userInfoProvider.getUserId().equals(place.getCreatedBy());
        return new PlaceDetailResponse(place, photoFiles, isOwner);
    }

    /**
     * 장소 사진을 화면 표시용 리소스로 조회한다. 사진은 해당 장소 범위 안에서만 찾는다(다른 장소 사진 번호·원본 파일 부재면 404).
     */
    @Transactional(readOnly = true)
    public Resource displayPhoto(Long plSrl, Long photoFileSrl, HttpHeaders headers) {
        Place place = getPlace(plSrl);
        PhotoFile photoFile = photoFileRepository.findByPhotoFileSrlAndPlaceWithFile(photoFileSrl, place)
                .orElseThrow(() -> new PlaceException(ERR_PLACE_PHOTO_NOT_FOUND));
        try {
            return fileDownloadService.displayImage(photoFile.getFile(), headers);
        } catch (FileException exception) {
            // 사진 행은 있으나 디스크 원본이 없으면 공통 코드(400) 대신 404로 응답한다. 그 외 파일 예외는 그대로 전파한다.
            if (ERR_FILE_NOT_EXIST.name().equals(exception.getCode())) {
                throw new PlaceException(ERR_PLACE_PHOTO_NOT_FOUND);
            }
            throw exception;
        }
    }

    private Place getPlace(Long placeId) {
        return placeRepository.findById(placeId).orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
    }

    private Place getPlaceForUpdate(Long placeId) {
        return placeRepository.findByIdForUpdate(placeId)
                .orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
    }

    private boolean hasFiles(List<MultipartFile> files) {
        return files != null && !files.isEmpty();
    }

    private Map<Long, List<PhotoFile>> findPhotoFilesByPlace(List<Place> places) {
        if (places.isEmpty()) {
            return Collections.emptyMap();
        }

        return photoFileRepository.findByPlaceInWithFile(places).stream()
                .collect(Collectors.groupingBy(photoFile -> photoFile.getPlace().getPlSrl()));
    }

    private Map<Long, PhotoFile> findCoverPhotosByPlace(List<Place> places) {
        if (places.isEmpty()) {
            return Map.of();
        }

        Map<Long, PhotoFile> coverPhotos = new HashMap<>();
        for (PhotoFile photoFile : photoFileRepository.findByPlaceInWithFile(places)) {
            coverPhotos.putIfAbsent(photoFile.getPlace().getPlSrl(), photoFile);
        }
        return coverPhotos;
    }

    private Specification<Place> listFilter(String keywordPattern, String regionPattern,
                                            List<String> background, List<String> timeSlot, List<String> style) {
        return (root, query, builder) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (keywordPattern != null) {
                conditions.add(builder.or(
                        builder.like(builder.lower(root.get("plNm")), keywordPattern, '!'),
                        builder.like(builder.lower(root.get("plDesc")), keywordPattern, '!'),
                        builder.like(builder.lower(root.get("plAddr1")), keywordPattern, '!'),
                        builder.like(builder.lower(root.get("plAddr2")), keywordPattern, '!')
                ));
            }
            if (regionPattern != null) {
                conditions.add(builder.like(builder.lower(root.get("plAddr1")), regionPattern, '!'));
            }
            if (!background.isEmpty()) {
                conditions.add(hasTag(root, query, builder, PreferenceCategory.BACKGROUND, background));
            }
            if (!timeSlot.isEmpty()) {
                conditions.add(hasTag(root, query, builder, PreferenceCategory.TIME_SLOT, timeSlot));
            }
            if (!style.isEmpty()) {
                conditions.add(hasTag(root, query, builder, PreferenceCategory.STYLE, style));
            }
            return builder.and(conditions.toArray(Predicate[]::new));
        };
    }

    private Predicate hasTag(Root<Place> root, CriteriaQuery<?> query, CriteriaBuilder builder,
                             PreferenceCategory category, List<String> values) {
        Subquery<Long> subquery = query.subquery(Long.class);
        Root<Place> correlated = subquery.correlate(root);
        Join<Place, PlaceTag> tag = correlated.join("tags");
        subquery.select(builder.literal(1L)).where(
                builder.equal(tag.get("category"), category), tag.get("value").in(values));
        return builder.exists(subquery);
    }

    private List<String> normalizeTagValues(List<String> values) {
        if (values == null) {
            return List.of();
        }
        String message = "태그 필터는 분류당 최대 40개, 각 40자 이하로 입력해 주세요.";
        if (values.size() > 40) {
            throw new IllegalArgumentException(message);
        }
        return values.stream()
                .map(PlaceTag::normalizeValue)
                .map(value -> value.orElseThrow(() -> new IllegalArgumentException(message)))
                .distinct()
                .toList();
    }

    private String searchPattern(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.strip();
        if (normalized.length() > 50) {
            throw new IllegalArgumentException("검색어와 지역은 50자 이하로 입력해 주세요.");
        }
        String escaped = normalized.toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }

    private Sort listSort(String value) {
        String normalized = value == null ? "NEWEST" : value.strip().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "NEWEST" -> Sort.by(Sort.Order.desc("plSrl"));
            case "OLDEST" -> Sort.by(Sort.Order.asc("plSrl"));
            case "NAME" -> Sort.by(Sort.Order.asc("plNm"), Sort.Order.asc("plSrl"));
            default -> throw new IllegalArgumentException("sort는 NEWEST, OLDEST, NAME 중 하나여야 합니다.");
        };
    }
}
