package talkingpotatoes.pickplaceapi.user.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import talkingpotatoes.pickplaceapi.user.domain.entity.UserDetails;
import java.util.Optional;

public interface UserDetailsRepository extends JpaRepository<UserDetails, Long> {
    Optional<UserDetails> findByUser_UserSrl(Long userSrl);
}
