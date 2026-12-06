package ca.montreal.mesmorize.configuration;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Answers 429 Too Many Requests, with a {@code Retry-After} header in seconds, to logins and signups that the
 * {@link AuthRateLimiter} blocks. It runs before the username and password are checked, so a blocked login doesn't
 * reveal whether the password was right. It also counts signup attempts; the login handlers in
 * {@link SecurityConfiguration} count failed logins.
 *
 * <p>It isn't a bean, so Spring Boot doesn't also register it as a servlet filter outside Spring Security.
 */
public class AuthRateLimitFilter extends OncePerRequestFilter {

    /** The URL that creates an account */
    public static final String SIGNUP_URL = "/api/account";

    private static final RequestMatcher LOGIN =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, SecurityConfiguration.LOGIN_URL);
    private static final RequestMatcher SIGNUP =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, SIGNUP_URL);

    private final AuthRateLimiter authRateLimiter;

    public AuthRateLimitFilter(AuthRateLimiter authRateLimiter) {
        this.authRateLimiter = authRateLimiter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String address = request.getRemoteAddr();

        if (LOGIN.matches(request)) {
            Duration wait = authRateLimiter.loginBlockedFor(request.getParameter("username"), address);
            if (!wait.isZero()) {
                tooManyRequests(response, wait, "Too many failed logins. Please try again later");
                return;
            }
        } else if (SIGNUP.matches(request)) {
            Duration wait = authRateLimiter.signupBlockedFor(address);
            if (!wait.isZero()) {
                tooManyRequests(response, wait, "Too many signups from your network. Please try again later");
                return;
            }
            authRateLimiter.signupAttempted(address);
        }

        chain.doFilter(request, response);
    }

    private static void tooManyRequests(HttpServletResponse response, Duration wait, String message)
            throws IOException {
        // round up, so a client that waits exactly this long is let in
        long seconds = wait.toSeconds() + (wait.toNanosPart() > 0 ? 1 : 0);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(seconds, 1)));
        response.setContentType(MediaType.TEXT_PLAIN_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(message);
    }
}
