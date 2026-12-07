package talkingpotatoes.pickplaceapi.file.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import talkingpotatoes.pickplaceapi.file.domain.entity.UserFile;

/**
 * 사용자 파일 Repository
 *
 * @author : 박지혁
 * @since : 2026/04/28
 */
public interface UserFileRepository extends JpaRepository<UserFile, Long> {

    java.util.Optional<UserFile> findByFile_FileSrlAndUser_UserSrl(Long fileSrl, Long userSrl);

    java.util.List<UserFile> findByUser_UserSrlOrderByUserFileSrlDesc(Long userSrl);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("DELETE FROM UserFile f WHERE f.file.fileSrl = :fileSrl")
    void deleteByFileSrl(Long fileSrl);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM UserFile f WHERE f.file.fileSrl IN :fileSrls")
    int deleteAllByFileSrlIn(@Param("fileSrls") List<Long> fileSrls);
}
