package ca.montreal.mesmorize.controller;

import static ca.montreal.mesmorize.util.CsrfTestUtil.csrfToken;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ca.montreal.mesmorize.configuration.AuthRateLimiter;
import ca.montreal.mesmorize.configuration.SecurityConfiguration;
import ca.montreal.mesmorize.dao.AccountRepository;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.util.DatabaseUtil;
import jakarta.servlet.http.Cookie;
import java.util.Arrays;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.session.autoconfigure.SessionTimeout;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Tests for logging in and out with a session, and for the CSRF token, through the whole security filter chain
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
public class AuthControllerTests {

    private static final String USERNAME = "auth.user@mail.com";
    private static final String PASSWORD = "Password01";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DatabaseUtil databaseUtil;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthRateLimiter authRateLimiter;

    @Autowired
    private SessionTimeout sessionTimeout;

    @Autowired
    private FindByIndexNameSessionRepository<? extends Session> sessionRepository;

    @BeforeEach
    public void setup() {
        authRateLimiter.clear();
        databaseUtil.clearDatabase();
        databaseUtil.createAndSaveAccount("Auth", "User", USERNAME, PASSWORD);
    }

    @AfterEach
    public void clearDatabase() {
        databaseUtil.clearDatabase();
    }

    private MvcResult logIn(String username, String password) throws Exception {
        return logIn(username, password, "127.0.0.1");
    }

    private MvcResult logIn(String username, String password, String address) throws Exception {
        return mockMvc.perform(post(SecurityConfiguration.LOGIN_URL)
                        .with(csrfToken())
                        .with(fromAddress(address))
                        .param("username", username)
                        .param("password", password))
                .andReturn();
    }

    /** Sends the request from the given IP address */
    private static RequestPostProcessor fromAddress(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private void failLogins(String username, int times, String address) throws Exception {
        for (int i = 0; i < times; i++) {
            assertEquals(401, logIn(username, "WrongPassword" + i, address).getResponse().getStatus());
        }
    }

    /** The Set-Cookie header for the given cookie, or null if the response doesn't set it */
    private static String setCookieHeader(MvcResult result, String cookieName) {
        return result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(header -> header.startsWith(cookieName + "="))
                .findFirst()
                .orElse(null);
    }

    /** The last cookie the response sets with this name. Logging in first clears the old CSRF cookie, then sets one */
    private static Cookie lastCookie(MvcResult result, String cookieName) {
        return Arrays.stream(result.getResponse().getCookies())
                .filter(cookie -> cookie.getName().equals(cookieName))
                .reduce((first, second) -> second)
                .orElse(null);
    }

    @Test
    public void csrfEndpointSetsATokenCookieThatJavaScriptCanRead() throws Exception {
        MvcResult result = mockMvc.perform(get(SecurityConfiguration.CSRF_URL))
                .andExpect(status().isNoContent())
                .andReturn();

        Cookie csrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(csrfCookie);
        assertFalse(csrfCookie.isHttpOnly());
        assertNull(setCookieHeader(result, "SESSION"));
    }

    @Test
    public void browserCanLogInWithTheTokenFromTheCsrfEndpoint() throws Exception {
        Cookie csrfCookie =
                mockMvc.perform(get(SecurityConfiguration.CSRF_URL)).andReturn().getResponse().getCookie("XSRF-TOKEN");

        MvcResult login = mockMvc.perform(post(SecurityConfiguration.LOGIN_URL)
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .param("username", USERNAME)
                        .param("password", PASSWORD))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie sessionCookie = login.getResponse().getCookie("SESSION");
        assertNotNull(sessionCookie);

        mockMvc.perform(get("/api/auth/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(USERNAME))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    public void sessionCookieIsHttpOnlySecureAndLax() throws Exception {
        String sessionCookie = setCookieHeader(logIn(USERNAME, PASSWORD), "SESSION");

        assertNotNull(sessionCookie);
        assertTrue(sessionCookie.contains("HttpOnly"), sessionCookie);
        assertTrue(sessionCookie.contains("Secure"), sessionCookie);
        assertTrue(sessionCookie.contains("SameSite=Lax"), sessionCookie);
        assertTrue(
                sessionCookie.contains("Max-Age=" + sessionTimeout.getTimeout().toSeconds()), sessionCookie);
    }

    @Test
    public void sessionIsStoredWithoutThePasswordHash() throws Exception {
        logIn(USERNAME, PASSWORD);

        Map<String, ? extends Session> sessions = sessionRepository.findByPrincipalName(USERNAME);
        assertFalse(sessions.isEmpty());
        for (Session session : sessions.values()) {
            SecurityContext context =
                    session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
            assertNull(((UserDetails) context.getAuthentication().getPrincipal()).getPassword());
            assertEquals(sessionTimeout.getTimeout(), session.getMaxInactiveInterval());
        }
    }

    @Test
    public void loginSendsANewCsrfTokenThatWorksWithTheSession() throws Exception {
        Cookie oldCsrfCookie =
                mockMvc.perform(get(SecurityConfiguration.CSRF_URL)).andReturn().getResponse().getCookie("XSRF-TOKEN");
        MvcResult login = mockMvc.perform(post(SecurityConfiguration.LOGIN_URL)
                        .cookie(oldCsrfCookie)
                        .header("X-XSRF-TOKEN", oldCsrfCookie.getValue())
                        .param("username", USERNAME)
                        .param("password", PASSWORD))
                .andReturn();
        Cookie sessionCookie = login.getResponse().getCookie("SESSION");
        Cookie newCsrfCookie = lastCookie(login, "XSRF-TOKEN");
        assertNotNull(newCsrfCookie);
        assertFalse(newCsrfCookie.getValue().isEmpty());
        assertNotEquals(oldCsrfCookie.getValue(), newCsrfCookie.getValue());

        mockMvc.perform(post("/api/theme")
                        .cookie(sessionCookie, newCsrfCookie)
                        .header("X-XSRF-TOKEN", newCsrfCookie.getValue())
                        .param("name", "Patience"))
                .andExpect(status().isCreated());
    }

    @Test
    public void requestsWithTheSessionNeedTheCsrfHeaderToMatchTheCookie() throws Exception {
        Cookie sessionCookie = logIn(USERNAME, PASSWORD).getResponse().getCookie("SESSION");

        mockMvc.perform(post("/api/theme")
                        .cookie(sessionCookie, new Cookie("XSRF-TOKEN", "the-real-token"))
                        .header("X-XSRF-TOKEN", "a-guessed-token")
                        .param("name", "Patience"))
                .andExpect(status().isForbidden());
    }

    @Test
    public void loginFailsWithWrongPassword() throws Exception {
        MvcResult result = logIn(USERNAME, "WrongPassword01");

        assertEquals(401, result.getResponse().getStatus());
        assertNull(setCookieHeader(result, "SESSION"));
    }

    @Test
    public void loginFailsForAnUnknownUsername() throws Exception {
        MvcResult result = logIn("nobody@mail.com", PASSWORD);

        assertEquals(401, result.getResponse().getStatus());
        assertNull(setCookieHeader(result, "SESSION"));
    }

    @Test
    public void loginNeedsACsrfToken() throws Exception {
        MvcResult result = mockMvc.perform(post(SecurityConfiguration.LOGIN_URL)
                        .param("username", USERNAME)
                        .param("password", PASSWORD))
                .andExpect(status().isForbidden())
                .andReturn();

        assertNull(setCookieHeader(result, "SESSION"));
    }

    @Test
    public void usernamesUpTo254CharactersCanLogIn() throws Exception {
        String longUsername = "a".repeat(245) + "@mail.com";
        databaseUtil.createAndSaveAccount("Long", "Username", longUsername, PASSWORD);

        MvcResult login = logIn(longUsername, PASSWORD);

        assertEquals(204, login.getResponse().getStatus());
        mockMvc.perform(get("/api/auth/me").cookie(login.getResponse().getCookie("SESSION")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(longUsername));
    }

    @Test
    public void logoutEndsTheSessionOnTheServer() throws Exception {
        Cookie sessionCookie = logIn(USERNAME, PASSWORD).getResponse().getCookie("SESSION");

        mockMvc.perform(post(SecurityConfiguration.LOGOUT_URL).with(csrfToken()).cookie(sessionCookie))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/auth/me").cookie(sessionCookie)).andExpect(status().isUnauthorized());
    }

    @Test
    public void logoutOverHttpsTellsTheBrowserToDeleteItsData() throws Exception {
        Cookie sessionCookie = logIn(USERNAME, PASSWORD).getResponse().getCookie("SESSION");

        MvcResult logout = mockMvc.perform(post(SecurityConfiguration.LOGOUT_URL)
                        .secure(true)
                        .with(csrfToken())
                        .cookie(sessionCookie))
                .andExpect(status().isNoContent())
                .andReturn();

        String clearSiteData = logout.getResponse().getHeader("Clear-Site-Data");
        assertNotNull(clearSiteData);
        assertTrue(clearSiteData.contains("\"cache\""), clearSiteData);
        assertTrue(clearSiteData.contains("\"cookies\""), clearSiteData);
        assertTrue(clearSiteData.contains("\"storage\""), clearSiteData);
    }

    @Test
    public void meNeedsALogin() throws Exception {
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    public void httpBasicIsNotAccepted() throws Exception {
        mockMvc.perform(get("/api/auth/me").with(httpBasic(USERNAME, PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    public void loginsAreLoggedWithoutThePassword(CapturedOutput output) throws Exception {
        logIn(USERNAME, "WrongPassword99");
        logIn(USERNAME, PASSWORD);

        assertTrue(output.getOut().contains("Login failed for " + USERNAME));
        assertTrue(output.getOut().contains("Login succeeded for " + USERNAME));
        assertFalse(output.getOut().contains("WrongPassword99"));
    }

    @Test
    public void usernamesAreNotCaseSensitive() throws Exception {
        MvcResult login = logIn("  Auth.User@MAIL.com", PASSWORD);

        assertEquals(204, login.getResponse().getStatus());
        mockMvc.perform(get("/api/auth/me").cookie(login.getResponse().getCookie("SESSION")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(USERNAME));
    }

    @Test
    public void newPasswordsAreHashedWithArgon2() {
        assertTrue(accountRepository.findAccountByUsername(USERNAME).getPassword().startsWith("{argon2}$argon2id$"));
    }

    @Test
    public void loggingInUpgradesABcryptHashToArgon2() throws Exception {
        // accounts created before Argon2 have a bcrypt hash without a prefix
        Account account = accountRepository.findAccountByUsername(USERNAME);
        account.setPassword(new BCryptPasswordEncoder().encode(PASSWORD));
        accountRepository.save(account);

        assertEquals(204, logIn(USERNAME, PASSWORD).getResponse().getStatus());

        String newHash = accountRepository.findAccountByUsername(USERNAME).getPassword();
        assertTrue(newHash.startsWith("{argon2}$argon2id$"), newHash);
        assertTrue(passwordEncoder.matches(PASSWORD, newHash));
        assertEquals(204, logIn(USERNAME, PASSWORD).getResponse().getStatus());
    }

    @Test
    public void tooManyFailedLoginsBlockTheUsername() throws Exception {
        failLogins(USERNAME, AuthRateLimiter.MAX_FAILED_LOGINS_PER_USERNAME, "127.0.0.1");

        // even the right password, from another address, must wait
        MvcResult blocked = logIn(USERNAME, PASSWORD, "10.0.0.2");

        assertEquals(429, blocked.getResponse().getStatus());
        assertNull(setCookieHeader(blocked, "SESSION"));
        long retryAfter = Long.parseLong(blocked.getResponse().getHeader(HttpHeaders.RETRY_AFTER));
        assertTrue(retryAfter > 0 && retryAfter <= AuthRateLimiter.LOGIN_WINDOW.toSeconds(), "" + retryAfter);
    }

    @Test
    public void failedLoginsCountForAUsernameWhateverItsCase() throws Exception {
        failLogins("AUTH.USER@mail.com", AuthRateLimiter.MAX_FAILED_LOGINS_PER_USERNAME, "127.0.0.1");

        assertEquals(429, logIn(USERNAME, PASSWORD).getResponse().getStatus());
    }

    @Test
    public void aSuccessfulLoginForgetsTheFailedOnes() throws Exception {
        failLogins(USERNAME, AuthRateLimiter.MAX_FAILED_LOGINS_PER_USERNAME - 1, "127.0.0.1");
        assertEquals(204, logIn(USERNAME, PASSWORD).getResponse().getStatus());

        failLogins(USERNAME, AuthRateLimiter.MAX_FAILED_LOGINS_PER_USERNAME - 1, "127.0.0.1");
        assertEquals(204, logIn(USERNAME, PASSWORD).getResponse().getStatus());
    }

    @Test
    public void tooManyFailedLoginsBlockTheAddressForEveryUsername() throws Exception {
        String address = "10.0.0.3";
        // a few guesses at many usernames, staying under the limit for each username
        for (int i = 0; i < AuthRateLimiter.MAX_FAILED_LOGINS_PER_ADDRESS; i++) {
            assertEquals(401, logIn("user" + i + "@mail.com", "WrongPassword01", address).getResponse().getStatus());
        }

        assertEquals(429, logIn(USERNAME, PASSWORD, address).getResponse().getStatus());
        assertEquals(204, logIn(USERNAME, PASSWORD, "10.0.0.4").getResponse().getStatus());
    }
}
