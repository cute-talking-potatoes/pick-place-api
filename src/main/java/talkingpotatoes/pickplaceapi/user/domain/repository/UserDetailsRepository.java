package talkingpotatoes.pickplaceapi.user.domain.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import talkingpotatoes.pickplaceapi.user.domain.entity.UserDetails;

public interface UserDetailsRepository extends JpaRepository<UserDetails, Long> {
    Optional<UserDetails> findByUser_UserSrl(Long userSrl);
}
