package talkingpotatoes.pickplaceapi.user.domain.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import talkingpotatoes.pickplaceapi.user.domain.entity.User;

/**
 * 회원 Repository
 * @author : 이나영
 * @since : 2026/05/19
 */
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUserId(String userId);

    Optional<User> findByEmail(String email);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u where u.userSrl = :id")
    Optional<User> findForUpdateById(@org.springframework.data.repository.query.Param("id") Long id);
}
