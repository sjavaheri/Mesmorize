package ca.montreal.mesmorize.controller;

import static ca.montreal.mesmorize.util.CsrfTestUtil.csrfToken;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ca.montreal.mesmorize.configuration.AuthRateLimiter;
import ca.montreal.mesmorize.service.PasswordPolicy;
import ca.montreal.mesmorize.util.DatabaseUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tests for signing up, through the whole security filter chain. Logging in is tested in {@link AuthControllerTests}
 */
@SpringBootTest
@AutoConfigureMockMvc
public class AccountControllerTests {

    private static final String USERNAME = "new.user@mail.com";
    private static final String PASSWORD = "violet harbor kettle";
    private static final String SIGNUP_BODY = """
            {"username": "%s", "password": "%s", "firstname": "New", "lastname": "User"}
            """.formatted(USERNAME, PASSWORD);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DatabaseUtil databaseUtil;

    @Autowired
    private AuthRateLimiter authRateLimiter;

    @BeforeEach
    public void setup() {
        authRateLimiter.clear();
        databaseUtil.clearDatabase();
    }

    @AfterEach
    public void clearDatabase() {
        databaseUtil.clearDatabase();
    }

    @Test
    public void signupWorksWithoutALogin() throws Exception {
        mockMvc.perform(post("/api/account")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGNUP_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(USERNAME))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    public void signupNeedsACsrfToken() throws Exception {
        mockMvc.perform(post("/api/account").contentType(MediaType.APPLICATION_JSON).content(SIGNUP_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    public void signupFailsWhenUsernameIsTaken() throws Exception {
        mockMvc.perform(post("/api/account")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGNUP_BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/account")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGNUP_BODY))
                .andExpect(status().isConflict());
    }

    @Test
    public void signupFailsWhenPasswordIsWeak() throws Exception {
        String body = """
                {"username": "weak@mail.com", "password": "weak", "firstname": "Weak", "lastname": "Password"}
                """;

        mockMvc.perform(post("/api/account")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    public void signupFailsWhenPasswordIsTooLong() throws Exception {
        String body = """
                {"username": "long@mail.com", "password": "%s", "firstname": "Long", "lastname": "Password"}
                """.formatted("x".repeat(PasswordPolicy.MAX_LENGTH + 1));

        mockMvc.perform(post("/api/account")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    public void signupStoresTheUsernameInLowercase() throws Exception {
        mockMvc.perform(post("/api/account")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGNUP_BODY.replace(USERNAME, "New.User@Mail.com")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(USERNAME));

        // the same address in another case is the same account
        mockMvc.perform(post("/api/account")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGNUP_BODY))
                .andExpect(status().isConflict());
    }

    @Test
    public void tooManySignupsFromOneAddressAreRefused() throws Exception {
        String weakBody = """
                {"username": "weak@mail.com", "password": "weak", "firstname": "Weak", "lastname": "Password"}
                """;
        // failed signups count too, so a script can't probe which usernames exist
        for (int i = 0; i < AuthRateLimiter.MAX_SIGNUPS_PER_ADDRESS; i++) {
            mockMvc.perform(post("/api/account")
                            .with(csrfToken())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(weakBody))
                    .andExpect(status().isBadRequest());
        }

        mockMvc.perform(post("/api/account")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGNUP_BODY))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    }
}
