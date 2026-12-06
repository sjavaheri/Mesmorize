package ca.montreal.mesmorize.configuration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ca.montreal.mesmorize.service.LoginService;
import ca.montreal.mesmorize.util.DatabaseUtil;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Tests that endpoints require authentication, that {@code @PreAuthorize} is enforced, and that requests with a
 * session need a CSRF token while requests with a bearer token don't. It uses the dev profile for the demo endpoint,
 * which checks {@code @PreAuthorize} outside {@code /api/**}
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("dev")
public class SecurityConfigurationTests {

    private static final String USERNAME = "security.user@mail.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LoginService loginService;

    @Autowired
    private DatabaseUtil databaseUtil;

    @LocalServerPort
    private int port;

    @AfterEach
    public void clearDatabase() {
        databaseUtil.clearDatabase();
    }

    /** A real token, signed with the application's key, for a user with the User authority */
    private String bearerToken() {
        return "Bearer "
                + loginService.generateToken(new UsernamePasswordAuthenticationToken(
                        USERNAME, null, List.of(new SimpleGrantedAuthority("User"))));
    }

    /** True if the response sets the session cookie */
    private static boolean setsSessionCookie(MvcResult result) {
        return result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .anyMatch(header -> header.startsWith("SESSION="));
    }

    @Test
    public void requestWithoutLoginIsUnauthorized() throws Exception {
        mockMvc.perform(get("/demo")).andExpect(status().isUnauthorized());
    }

    @Test
    public void loginWithoutUserAuthorityIsForbidden() throws Exception {
        mockMvc.perform(get("/demo").with(user(USERNAME).authorities(new SimpleGrantedAuthority("Server"))))
                .andExpect(status().isForbidden());
    }

    @Test
    public void loginWithUserAuthorityReachesTheEndpoint() throws Exception {
        // the demo endpoint always answers 418 once a request gets past @PreAuthorize
        mockMvc.perform(get("/demo").with(user(USERNAME).authorities(new SimpleGrantedAuthority("User"))))
                .andExpect(status().isIAmATeapot());
    }

    @Test
    public void apiEndpointsNeedTheUserAuthority() throws Exception {
        // /api/auth/me has no @PreAuthorize check of its own
        mockMvc.perform(get("/api/auth/me").with(user(USERNAME).authorities(new SimpleGrantedAuthority("Server"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/auth/me").with(jwt().authorities(new SimpleGrantedAuthority("Server"))))
                .andExpect(status().isForbidden());
    }

    @Test
    public void tokenWithoutUserAuthorityIsForbidden() throws Exception {
        mockMvc.perform(get("/demo").with(jwt().authorities(new SimpleGrantedAuthority("Server"))))
                .andExpect(status().isForbidden());
    }

    @Test
    public void bearerTokenFromLoginServiceIsAccepted() throws Exception {
        mockMvc.perform(get("/demo").header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isIAmATeapot());
    }

    @Test
    public void invalidBearerTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/demo").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    public void requestsWithASessionNeedACsrfToken() throws Exception {
        databaseUtil.createAndSaveAccount("Security", "User", USERNAME, "Password01");

        mockMvc.perform(post("/api/theme")
                        .with(user(USERNAME).authorities(new SimpleGrantedAuthority("User")))
                        .param("name", "Patience"))
                .andExpect(status().isForbidden());
    }

    @Test
    public void requestsWithABearerTokenNeedNoCsrfTokenAndCreateNoSession() throws Exception {
        databaseUtil.createAndSaveAccount("Security", "User", USERNAME, "Password01");

        MvcResult result = mockMvc.perform(post("/api/theme")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .param("name", "Patience"))
                .andExpect(status().isCreated())
                .andReturn();

        assertFalse(setsSessionCookie(result));
    }

    @Test
    public void requestsWithoutLoginCreateNoSession() throws Exception {
        assertFalse(setsSessionCookie(mockMvc.perform(get("/demo")).andReturn()));
        assertFalse(setsSessionCookie(mockMvc.perform(get("/api/auth/csrf")).andReturn()));
    }

    /**
     * Errors are rendered by forwarding to /error. MockMvc doesn't forward, so this goes through a real server: if
     * /error needed a login, a caller who isn't logged in would get a 401 instead of the real error. The error page
     * may set the CSRF cookie, but must not start a session.
     */
    @Test
    public void errorPageDoesNotNeedALogin() throws Exception {
        HttpResponse<String> response;
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/error"))
                    .build();
            response = client.send(request, HttpResponse.BodyHandlers.ofString());
        }

        assertNotEquals(401, response.statusCode());
        assertFalse(response.headers().allValues("Set-Cookie").stream()
                .anyMatch(header -> header.startsWith("SESSION=")));
    }
}
