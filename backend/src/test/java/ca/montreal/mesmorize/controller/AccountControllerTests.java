package ca.montreal.mesmorize.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * Tests for signing up and logging in, through the whole security filter chain
 */
@SpringBootTest
@AutoConfigureMockMvc
public class AccountControllerTests {

    private static final String USERNAME = "new.user@mail.com";
    private static final String PASSWORD = "Password01";
    private static final String SIGNUP_BODY = """
            {"username": "%s", "password": "%s", "firstname": "New", "lastname": "User"}
            """.formatted(USERNAME, PASSWORD);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DatabaseUtil databaseUtil;

    @BeforeEach
    @AfterEach
    public void clearDatabase() {
        databaseUtil.clearDatabase();
    }

    @Test
    public void signupWorksWithoutAToken() throws Exception {
        mockMvc.perform(post("/api/account").contentType(MediaType.APPLICATION_JSON).content(SIGNUP_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(USERNAME))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    public void signupFailsWhenUsernameIsTaken() throws Exception {
        mockMvc.perform(post("/api/account").contentType(MediaType.APPLICATION_JSON).content(SIGNUP_BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/account").contentType(MediaType.APPLICATION_JSON).content(SIGNUP_BODY))
                .andExpect(status().isConflict());
    }

    @Test
    public void signupFailsWhenPasswordIsWeak() throws Exception {
        String body = """
                {"username": "weak@mail.com", "password": "weak", "firstname": "Weak", "lastname": "Password"}
                """;

        mockMvc.perform(post("/api/account").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    public void newAccountCanLogInAndUseItsToken() throws Exception {
        mockMvc.perform(post("/api/account").contentType(MediaType.APPLICATION_JSON).content(SIGNUP_BODY))
                .andExpect(status().isCreated());

        String token = mockMvc.perform(post("/api/login").with(httpBasic(USERNAME, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertFalse(token.isBlank());

        mockMvc.perform(get("/api/login").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(USERNAME))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    public void loginFailsWithWrongPassword() throws Exception {
        mockMvc.perform(post("/api/account").contentType(MediaType.APPLICATION_JSON).content(SIGNUP_BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/login").with(httpBasic(USERNAME, "WrongPassword01")))
                .andExpect(status().isUnauthorized());
    }
}
