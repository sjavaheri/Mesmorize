package ca.montreal.mesmorize.controller;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.util.DatabaseUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tests for the Theme endpoints, through the whole stack against the database
 */
@SpringBootTest
@AutoConfigureMockMvc
public class SimpleControllerTests {

    private static final String USERNAME = "user@mail.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DatabaseUtil databaseUtil;

    @BeforeEach
    public void setup() {
        databaseUtil.clearDatabase();
        Account user = databaseUtil.createAndSaveAccount("Theme", "User", USERNAME, "Password01");
        Account system = databaseUtil.createAndSaveAccount("Server", "Local", Account.SYSTEM_USERNAME, "Password01");
        Account other = databaseUtil.createAndSaveAccount("Other", "User", "other@mail.com", "Password01");
        databaseUtil.createAndSaveTheme("Unity", user);
        databaseUtil.createAndSaveTheme("Joy", system);
        databaseUtil.createAndSaveTheme("Private", other);
    }

    @AfterEach
    public void clearDatabase() {
        databaseUtil.clearDatabase();
    }

    private static JwtRequestPostProcessor userToken() {
        return jwt().jwt(jwt -> jwt.subject(USERNAME)).authorities(new SimpleGrantedAuthority("User"));
    }

    @Test
    public void getThemesWithoutANameReturnsOwnAndDefaultThemes() throws Exception {
        mockMvc.perform(get("/api/theme").with(userToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", containsInAnyOrder("Unity", "Joy")));
    }

    @Test
    public void getThemesFiltersDefaultThemesByName() throws Exception {
        mockMvc.perform(get("/api/theme").with(userToken()).param("name", "un"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", containsInAnyOrder("Unity")));
    }

    @Test
    public void getThemesWithNoMatchesReturnsAnEmptyList() throws Exception {
        mockMvc.perform(get("/api/theme").with(userToken()).param("name", "Nothing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    public void createThemeWithADefaultThemesNameIsAConflict() throws Exception {
        mockMvc.perform(post("/api/theme").with(userToken()).param("name", "Joy"))
                .andExpect(status().isConflict());
    }

    @Test
    public void createThemeReturnsCreated() throws Exception {
        mockMvc.perform(post("/api/theme").with(userToken()).param("name", "Patience"))
                .andExpect(status().isCreated());
    }
}
