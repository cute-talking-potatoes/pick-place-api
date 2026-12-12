package talkingpotatoes.pickplaceapi.place.service;

import static talkingpotatoes.pickplaceapi.global.exception.ExceptionCode.*;

import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import talkingpotatoes.pickplaceapi.file.domain.entity.PhotoFile;
import talkingpotatoes.pickplaceapi.file.repository.PhotoFileRepository;
import talkingpotatoes.pickplaceapi.file.service.FileDownloadService;
import talkingpotatoes.pickplaceapi.file.service.FileService;
import talkingpotatoes.pickplaceapi.global.exception.FileException;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.UserInfoProvider;
import talkingpotatoes.pickplaceapi.place.domain.ReportStatus;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.MapBound;
import talkingpotatoes.pickplaceapi.place.dto.PlaceCreateResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceDetailResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceMarkerResponse;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceSearchCondition;
import talkingpotatoes.pickplaceapi.place.repository.BookmarkRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceLikeRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceReportRepository;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;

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
    private final PlaceMarkerAssembler placeMarkerAssembler;
    private final PlaceLikeRepository placeLikeRepository;
    private final PlaceReportRepository placeReportRepository;
    private final BookmarkRepository bookmarkRepository;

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
     *  - 처리 대기(PENDING) 신고가 있으면 삭제하지 않는다. (ERR_PLACE_HAS_PENDING_REPORTS)
     *  - 좋아요와 처리·반려된 신고는 장소와 함께 삭제한다.
     *  - 장소 사진(tb_photo_file)과 파일(tb_file) 행을 삭제한 뒤 장소를 삭제한다.
     *  - 디스크 파일은 트랜잭션 커밋 이후에만 삭제된다. (롤백 시 유지)
     *  - 장소 행을 쓰기 락으로 조회해 동시에 실행되는 사진 추가(updatePlace), 반응 추가(공유 락)와 직렬화한다.
     * </pre>
     */
    @Transactional
    public void deletePlace(Long plSrl) {
        Place place = getPlaceForUpdate(plSrl);
        userInfoProvider.checkUserAuthorization(place.getCreatedBy()); // 작성자와 수정자가 동일한지 확인
        if (placeRepository.hasReferences(place)) {
            throw new PlaceException(ERR_PLACE_HAS_REFERENCES);
        }
        if (placeReportRepository.existsByPlaceAndReportStatus(place, ReportStatus.PENDING)) {
            throw new PlaceException(ERR_PLACE_HAS_PENDING_REPORTS);
        }
        placeLikeRepository.deleteAllByPlace(place);
        placeReportRepository.deleteAllByPlaceAndReportStatusNot(place, ReportStatus.PENDING); // 위에서 PENDING 없음을 확인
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

    /** 지도 영역과 검색 조건(검색어·태그)에 맞는 장소 마커를 태그·사진·좋아요 수와 함께 조회한다. */
    @Transactional(readOnly = true)
    public List<PlaceMarkerResponse> findPlacesInMap(MapBound bound, PlaceSearchCondition condition) {
        List<Place> places = placeRepository.findVisiblePlacesInBounds(bound, condition);
        return placeMarkerAssembler.toMarkers(places);
    }

    /**
     * 장소 상세 조회
     * <pre>
     *  - 락 없이 조회한다. (읽기 전용 트랜잭션)
     *  - 사진은 장소 1건 기준 JOIN FETCH 쿼리 1회로 photoFileSrl 오름차순 조회한다.
     *  - 작성자 아이디는 응답에 넣지 않고, 현재 사용자가 작성자인지만 isOwner로 내려준다.
     *  - 좋아요 수와 현재 사용자의 좋아요·북마크 여부를 함께 내려준다.
     * </pre>
     */
    @Transactional(readOnly = true)
    public PlaceDetailResponse findPlaceDetail(Long plSrl) {
        Place place = getPlace(plSrl);
        List<PhotoFile> photoFiles = photoFileRepository.findByPlaceWithFile(place);
        String userId = userInfoProvider.getUserId();
        boolean isOwner = userId.equals(place.getCreatedBy());
        return new PlaceDetailResponse(
                place,
                photoFiles,
                isOwner,
                placeLikeRepository.countByPlace(place),
                placeLikeRepository.existsByPlaceAndUserUserId(place, userId),
                bookmarkRepository.existsByPlaceAndUserUserId(place, userId)
        );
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

    /** 노출 중(ACTIVE)인 장소를 읽는다. 없거나 숨김·삭제된 장소는 작성자에게도 404다. */
    private Place getPlace(Long placeId) {
        return placeRepository.findById(placeId)
                .filter(Place::isActive)
                .orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
    }

    /** 노출 중(ACTIVE)인 장소를 쓰기 락으로 읽는다. 관리자 숨김·삭제가 먼저 커밋됐으면 락을 얻은 뒤 404다. */
    private Place getPlaceForUpdate(Long placeId) {
        return placeRepository.findByIdForUpdate(placeId)
                .filter(Place::isActive)
                .orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
    }

    private boolean hasFiles(List<MultipartFile> files) {
        return files != null && !files.isEmpty();
    }
}
