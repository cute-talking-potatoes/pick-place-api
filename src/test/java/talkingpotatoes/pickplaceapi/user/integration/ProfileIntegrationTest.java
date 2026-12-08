package talkingpotatoes.pickplaceapi.user.integration;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import talkingpotatoes.pickplaceapi.file.domain.entity.File;
import talkingpotatoes.pickplaceapi.file.domain.entity.UserFile;
import talkingpotatoes.pickplaceapi.file.repository.FileRepository;
import talkingpotatoes.pickplaceapi.file.repository.UserFileRepository;
import talkingpotatoes.pickplaceapi.user.domain.entity.User;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserDetailsRepository;
import talkingpotatoes.pickplaceapi.user.domain.repository.UserRepository;
import talkingpotatoes.pickplaceapi.user.service.AuthService;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:profile-h2.properties")
@Transactional
class ProfileIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired UserDetailsRepository details;
    @Autowired FileRepository files;
    @Autowired UserFileRepository userFiles;
    @Autowired EntityManager entityManager;
    User user;
    MockHttpSession session;
    static final String PREFERENCES = """
        [{"category":"BACKGROUND","value":"자연"},
         {"category":"TIME_SLOT","value":"주간"},
         {"category":"STYLE","value":"감성"}]
        """;

    @BeforeEach
    void setUp() {
        user = users.save(User.createLocalUser("nayoung", "n@example.com", "encoded", "나영", LocalDateTime.now()));
        session = new MockHttpSession();
        session.setAttribute(AuthService.AUTH_SESSION_USER_SRL, user.getUserSrl());
    }

    @Test
    void existingUserCanReadEmptyProfileWithoutCreatingDetails() throws Exception {
        mvc.perform(get("/api/users/me").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.userId").value("nayoung"))
                .andExpect(jsonPath("$.data.onboardingCompleted").value(false))
                .andExpect(jsonPath("$.data.preferences").isEmpty())
                .andExpect(jsonPath("$.data.password").doesNotExist());
        assertTrue(details.findByUser_UserSrl(user.getUserSrl()).isEmpty());
    }

    @Test
    void onboardingPersistsAndIsVisibleInAuthResponse() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(put("/api/users/me/onboarding").session(session).with(csrf())
                    .contentType("application/json").content("{\"preferences\":" + PREFERENCES + "}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.onboardingCompleted").value(true));
            entityManager.flush();
            entityManager.clear();
        }
        assertEquals(1, details.count());
        mvc.perform(get("/api/users/me/onboarding").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.preferences.length()").value(3));
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.onboardingCompleted").value(true));
    }

    @Test
    void replacingPreferencesRemovesOldValuesAndPreservesCompletion() throws Exception {
        mvc.perform(put("/api/users/me/onboarding").session(session).with(csrf())
                .contentType("application/json").content("{\"preferences\":" + PREFERENCES + "}"))
                .andExpect(status().isOk());
        entityManager.flush();
        entityManager.clear();
        String profileBody = "{\"nickname\":\" 새 이름 \",\"preferredTransport\":\"WALK\","
                + "\"latitude\":37.5,\"longitude\":127.0,\"preferences\":"
                + PREFERENCES.replace("자연", "건물") + "}";
        mvc.perform(put("/api/users/me").session(session).with(csrf()).contentType("application/json")
                .content(profileBody))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("새 이름"));
        entityManager.flush();
        entityManager.clear();
        mvc.perform(get("/api/users/me").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.onboardingCompleted").value(true))
                .andExpect(jsonPath("$.data.preferences[0].value").value("건물"))
                .andExpect(jsonPath("$.data.preferredTransport").value("WALK"));
        assertEquals(3L, entityManager.createNativeQuery("select count(*) from tb_preference", Long.class)
                .getSingleResult());
    }

    @Test
    void missingCategoryAndDuplicatePreferencesAreRejectedAtomically() throws Exception {
        for (String values : new String[]{PREFERENCES.replace("STYLE", "BACKGROUND"),
                PREFERENCES.replace("\"STYLE\",\"value\":\"감성\"", "\"BACKGROUND\",\"value\":\" 자연 \"")}) {
            mvc.perform(put("/api/users/me/onboarding").session(session).with(csrf())
                    .contentType("application/json").content("{\"preferences\":" + values + "}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.success").value(false));
        }
        assertFalse(users.findById(user.getUserSrl()).orElseThrow().isOnboardingCompleted());
        assertEquals(0, details.count());
    }

    @Test
    void invalidProfileInputsAreRejectedBeforeMutation() throws Exception {
        String[] bodies = {
            "{\"nickname\":\" \",\"preferences\":[]}",
            "{\"nickname\":\"valid\",\"latitude\":37,\"preferences\":[]}",
            "{\"nickname\":\"valid\",\"latitude\":91,\"longitude\":127,\"preferences\":[]}",
            "{\"nickname\":\"valid\",\"preferredTransport\":\"PLANE\",\"preferences\":[]}",
            "{\"nickname\":\"valid\",\"preferences\":[null]}",
            "{\"nickname\":\"valid\",\"preferences\":[{\"category\":\"UNKNOWN\",\"value\":\"x\"}]}"
        };
        for (String body : bodies) {
            mvc.perform(put("/api/users/me").session(session).with(csrf())
                            .contentType("application/json").content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.success").value(false));
        }
        assertEquals("나영", users.findById(user.getUserSrl()).orElseThrow().getNickname());
    }

    @Test
    void authenticationAndCsrfAreRequired() throws Exception {
        for (String path : new String[]{"/api/users/me", "/api/users/me/onboarding", "/api/users/me/profile-images"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        mvc.perform(put("/api/users/me/onboarding").with(csrf()).contentType("application/json")
                .content("{\"preferences\":" + PREFERENCES + "}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/users/me/onboarding").session(session).contentType("application/json")
                .content("{\"preferences\":" + PREFERENCES + "}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/users/me/profile-image").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void onlyOwnUserImageCanBeSelectedAndRemoved() throws Exception {
        User other = users.save(User.createLocalUser(
                "other", "o@example.com", "encoded", "other", LocalDateTime.now()));
        File own = image(user, ".JPG");
        File foreign = image(other, "png");
        File document = image(user, "pdf");
        mvc.perform(get("/api/users/me/profile-images").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].fileSrc").doesNotExist());
        for (long id : new long[]{foreign.getFileSrl(), 999999}) {
            mvc.perform(put("/api/users/me/profile-image").session(session).with(csrf())
                    .contentType("application/json").content("{\"fileSrl\":" + id + "}"))
                    .andExpect(status().isNotFound());
        }
        mvc.perform(put("/api/users/me/profile-image").session(session).with(csrf())
                .contentType("application/json").content("{\"fileSrl\":" + document.getFileSrl() + "}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/users/me/profile-image").session(session).with(csrf())
                .contentType("application/json").content("{\"fileSrl\":" + own.getFileSrl() + "}"))
                .andExpect(status().isOk());
        entityManager.flush();
        entityManager.clear();
        mvc.perform(get("/api/users/me").session(session))
                .andExpect(jsonPath("$.data.profileImage.fileSrl").value(own.getFileSrl()));
        mvc.perform(delete("/api/users/me/profile-image").session(session).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/users/me").session(session)).andExpect(jsonPath("$.data.profileImage").isEmpty());
        assertTrue(files.existsById(own.getFileSrl()));
    }

    @Test
    void deletedFileReferenceFallsBackToDefaultImage() throws Exception {
        File own = image(user, ".png");
        mvc.perform(put("/api/users/me/profile-image").session(session).with(csrf())
                .contentType("application/json").content("{\"fileSrl\":" + own.getFileSrl() + "}"))
                .andExpect(status().isOk());
        userFiles.deleteByFileSrl(own.getFileSrl());
        files.deleteById(own.getFileSrl());
        entityManager.flush();
        entityManager.clear();
        mvc.perform(get("/api/users/me").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profileImage").isEmpty());
    }

    @Test
    void completedOnboardingCannotLoseRequiredPreferences() throws Exception {
        mvc.perform(put("/api/users/me/onboarding").session(session).with(csrf())
                .contentType("application/json").content("{\"preferences\":" + PREFERENCES + "}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/users/me").session(session).with(csrf()).contentType("application/json")
                .content("{\"nickname\":\"changed\",\"preferences\":[]}"))
                .andExpect(status().isBadRequest());
        assertEquals("나영", users.findById(user.getUserSrl()).orElseThrow().getNickname());
        assertEquals(3, details.findByUser_UserSrl(user.getUserSrl()).orElseThrow().getPreferences().size());
    }

    @Test
    void trimsNicknameAndPreferenceBeforeLengthValidation() throws Exception {
        String nickname = "n".repeat(50);
        String preference = "p".repeat(40);
        String values = PREFERENCES.replace("자연", preference + " ");

        mvc.perform(put("/api/users/me/onboarding").session(session).with(csrf())
                        .contentType("application/json").content("{\"preferences\":" + values + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.preferences[0].value").value(preference));

        mvc.perform(put("/api/users/me").session(session).with(csrf())
                        .contentType("application/json")
                        .content("{\"nickname\":\"" + nickname + " \",\"preferences\":" + values + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nickname").value(nickname));
    }

    @Test
    void anotherSessionCanOnlyEditItsOwnProfile() throws Exception {
        User other = users.save(User.createLocalUser(
                "other", "o@example.com", "encoded", "other", LocalDateTime.now()));
        MockHttpSession otherSession = new MockHttpSession();
        otherSession.setAttribute(AuthService.AUTH_SESSION_USER_SRL, other.getUserSrl());
        mvc.perform(put("/api/users/me").session(otherSession).with(csrf()).contentType("application/json")
                .content("{\"nickname\":\"changed\",\"preferences\":[],\"userSrl\":" + user.getUserSrl() + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.userSrl").value(other.getUserSrl()));
        assertEquals("나영", users.findById(user.getUserSrl()).orElseThrow().getNickname());
        assertEquals("changed", users.findById(other.getUserSrl()).orElseThrow().getNickname());
    }

    private File image(User owner, String extension) {
        File file = files.save(File.builder()
                .user(owner).fileExtension(extension).fileNm("test." + extension)
                .fileSrc("/private/files/test").fileManageSrl(UUID.randomUUID().toString())
                .fileSeq(1L).build());
        userFiles.save(UserFile.builder().user(owner).file(file).build());
        return file;
    }
}
