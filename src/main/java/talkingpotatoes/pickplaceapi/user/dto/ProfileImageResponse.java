package talkingpotatoes.pickplaceapi.user.dto;

import talkingpotatoes.pickplaceapi.file.domain.entity.File;

public record ProfileImageResponse(Long fileSrl, String fileName, String fileManageSrl, Long fileSeq) {
    public static ProfileImageResponse from(File file) {
        return new ProfileImageResponse(
                file.getFileSrl(), file.getFileNm(), file.getFileManageSrl(), file.getFileSeq()
        );
    }
}
