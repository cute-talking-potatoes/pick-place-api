package talkingpotatoes.pickplaceapi.place.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;

import jakarta.persistence.EntityManager;
import talkingpotatoes.pickplaceapi.global.exception.PlaceException;
import talkingpotatoes.pickplaceapi.global.security.SessionUserPrincipal;
import talkingpotatoes.pickplaceapi.global.security.SpringSecurityAuditorAware;
import talkingpotatoes.pickplaceapi.place.domain.entity.Place;
import talkingpotatoes.pickplaceapi.place.dto.PlaceRequest;
import talkingpotatoes.pickplaceapi.place.dto.PlaceReviewPageResponse;
import talkingpotatoes.pickplaceapi.place.repository.PlaceRepository;
import talkingpotatoes.pickplaceapi.user.domain.UserRole;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;

/** 실제 후기 쿼리의 공개 상태와 페이지 경계를 검증한다. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(
        locations = "classpath:place-delete-h2.properties",
        properties = "spring.datasource.url=jdbc:h2:mem:place-review-it;MODE=MySQL;DB_CLOSE_DELAY=-1"
)
@Import({PlaceReviewService.class, PlaceReviewServiceIntegrationTest.AuditingConfig.class})
class PlaceReviewServiceIntegrationTest {

    @Autowired
    private PlaceReviewService placeReviewService;
    @Autowired
    private PlaceRepository placeRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private EntityManager entityManager;

    private Long placeSrl;
    private Long userSrl;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new SessionUserPrincipal(1L, "reviewer", UserRole.USER), null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
        User user = userRepository.saveAndFlush(User.createLocalUser(
                "reviewer", "reviewer@example.com", "hash", "리뷰어", LocalDateTime.now()
        ));
        userSrl = user.getUserSrl();
        Place place = placeRepository.saveAndFlush(new Place(new PlaceRequest(
                "한강", "촬영 장소", "서울", null, null, 37.5, 127.0
        )));
        placeSrl = place.getPlSrl();
    }

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 공개_후기만_최신순으로_페이지_조회한다() {
        insertReview("첫 번째", "ACTIVE", LocalDateTime.of(2026, 1, 1, 12, 0));
        insertReview("숨긴 후기", "HIDDEN", LocalDateTime.of(2026, 1, 2, 12, 0));
        insertReview("상태 미확정", null, LocalDateTime.of(2026, 1, 3, 12, 0));
        insertReview("두 번째", "ACTIVE", LocalDateTime.of(2026, 1, 4, 12, 0));

        PlaceReviewPageResponse first = placeReviewService.findReviews(placeSrl, 0, 1);
        PlaceReviewPageResponse second = placeReviewService.findReviews(placeSrl, 1, 1);

        assertAll(
                () -> assertEquals(2, first.totalElements()),
                () -> assertEquals(2, first.totalPages()),
                () -> assertTrue(first.hasNext()),
                () -> assertEquals("두 번째", first.content().get(0).plReviewCont()),
                () -> assertEquals("리뷰어", first.content().get(0).nickname()),
                () -> assertEquals("첫 번째", second.content().get(0).plReviewCont()),
                () -> assertFalse(second.hasNext())
        );
    }

    @Test
    void 없는_장소와_잘못된_페이지는_거부한다() {
        assertThrows(PlaceException.class, () -> placeReviewService.findReviews(placeSrl + 1000, 0, 20));
        assertThrows(IllegalArgumentException.class, () -> placeReviewService.findReviews(placeSrl, -1, 20));
        assertThrows(IllegalArgumentException.class, () -> placeReviewService.findReviews(placeSrl, 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> placeReviewService.findReviews(placeSrl, Integer.MAX_VALUE, 20));
        assertThrows(IllegalArgumentException.class,
                () -> placeReviewService.findReviews(placeSrl, Integer.MAX_VALUE, 1));
    }

    private void insertReview(String content, String status, LocalDateTime createdAt) {
        entityManager.createNativeQuery("""
                INSERT INTO tb_place_review
                  (user_srl, pl_srl, pl_review_cont, pl_review_rating, pl_review_sts, pl_visited_at, created_at)
                VALUES (:userSrl, :placeSrl, :content, 4.5, :status, :visitedAt, :createdAt)
                """)
                .setParameter("userSrl", userSrl)
                .setParameter("placeSrl", placeSrl)
                .setParameter("content", content)
                .setParameter("status", status)
                .setParameter("visitedAt", createdAt.minusDays(1))
                .setParameter("createdAt", createdAt)
                .executeUpdate();
        entityManager.flush();
    }

    /** 테스트 JPA 감사 필드 작성자 제공. */
    @TestConfiguration
    static class AuditingConfig {
        @Bean(name = "springSecurityAuditorAware")
        SpringSecurityAuditorAware springSecurityAuditorAware() {
            return new SpringSecurityAuditorAware();
        }
    }
}
