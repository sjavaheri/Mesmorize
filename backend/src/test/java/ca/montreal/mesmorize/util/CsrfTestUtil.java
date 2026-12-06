package ca.montreal.mesmorize.util;

import jakarta.servlet.http.Cookie;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Sends a CSRF token the way the frontend does, for MockMvc tests.
 *
 * <p>Use this instead of spring-security-test's {@code csrf()}: that replaces the application's CSRF token repository
 * with one that keeps tokens in a server session, and the replacement stays for every later test that shares the
 * application context.
 */
public final class CsrfTestUtil {

    private CsrfTestUtil() {}

    /**
     * Adds an {@code XSRF-TOKEN} cookie and an {@code X-XSRF-TOKEN} header with the same value, which is what the
     * application checks. Keeps the request's other cookies, such as the session cookie.
     *
     * @return the request post processor
     */
    public static RequestPostProcessor csrfToken() {
        return request -> {
            String token = UUID.randomUUID().toString();
            Cookie[] cookies = request.getCookies() == null ? new Cookie[0] : request.getCookies();
            request.setCookies(Stream.concat(Arrays.stream(cookies), Stream.of(new Cookie("XSRF-TOKEN", token)))
                    .toArray(Cookie[]::new));
            request.addHeader("X-XSRF-TOKEN", token);
            return request;
        };
    }
}
