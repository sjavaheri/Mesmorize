package ca.montreal.mesmorize.service;

import ca.montreal.mesmorize.exception.GlobalException;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.authentication.password.CompromisedPasswordChecker;
import org.springframework.security.authentication.password.CompromisedPasswordDecision;
import org.springframework.security.web.authentication.password.HaveIBeenPwnedRestApiPasswordChecker;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * The rules a new password must follow, from NIST SP 800-63B: a minimum length instead of rules about which kinds of
 * characters to use, and no passwords that are known to have leaked.
 *
 * <ul>
 *   <li>At least {@value #MIN_LENGTH} characters, because the password is the only thing needed to log in. Any
 *       characters are allowed, spaces and emoji included, and each Unicode character counts as one.
 *   <li>At most {@value #MAX_LENGTH} characters.
 *   <li>Not the username.
 *   <li>Not in a known data breach, checked with the Have I Been Pwned API. Only the first 5 characters of the
 *       password's SHA-1 hash are sent, never the password. If the API can't be reached, the password is accepted, so
 *       signing up still works offline.
 * </ul>
 *
 * <p>The rules apply when a password is chosen, not when logging in, so existing accounts keep working.
 *
 * <p>The breach checker is kept here rather than as a bean: Spring Security would find a
 * {@link CompromisedPasswordChecker} bean and also check passwords at every login, which would lock out existing
 * accounts with a leaked password, since there is no way to reset a password yet.
 */
@Component
public class PasswordPolicy {

    /** The minimum number of characters in a password */
    public static final int MIN_LENGTH = 15;

    /** The maximum number of characters in a password */
    public static final int MAX_LENGTH = 128;

    private static final String HAVE_I_BEEN_PWNED_URL = "https://api.pwnedpasswords.com/range/";

    private final CompromisedPasswordChecker breachedPasswordChecker;

    /**
     * @param breachedPasswordCheckEnabled whether to check passwords against known data breaches, from
     *     {@code mesmorize.breached-password-check.enabled} (true by default). Tests turn it off, so they don't call
     *     the API
     */
    @Autowired
    public PasswordPolicy(
            @Value("${mesmorize.breached-password-check.enabled:true}") boolean breachedPasswordCheckEnabled) {
        this(
                breachedPasswordCheckEnabled
                        ? haveIBeenPwnedChecker()
                        : password -> new CompromisedPasswordDecision(false));
    }

    /**
     * @param breachedPasswordChecker decides whether a password is known to have leaked
     */
    public PasswordPolicy(CompromisedPasswordChecker breachedPasswordChecker) {
        this.breachedPasswordChecker = breachedPasswordChecker;
    }

    /**
     * Checks that a new password follows the rules
     *
     * @param password the raw password
     * @param username the username of the account, which the password must not be
     * @throws GlobalException 400 with a message for the user if the password breaks a rule
     */
    public void validate(String password, String username) {
        if (password == null || password.isEmpty()) {
            throw new GlobalException(
                    HttpStatus.BAD_REQUEST, "Please enter a valid password. Password cannot be left empty");
        }
        int length = password.codePointCount(0, password.length());
        if (length < MIN_LENGTH) {
            throw new GlobalException(
                    HttpStatus.BAD_REQUEST,
                    "Please enter a longer password. Passwords must be at least " + MIN_LENGTH + " characters long. A"
                            + " few unrelated words make a password that is long and easy to remember");
        }
        if (length > MAX_LENGTH) {
            throw new GlobalException(
                    HttpStatus.BAD_REQUEST, "Passwords can be at most " + MAX_LENGTH + " characters long");
        }
        if (password.equalsIgnoreCase(username)) {
            throw new GlobalException(HttpStatus.BAD_REQUEST, "Your password cannot be your username");
        }
        if (breachedPasswordChecker.check(password).isCompromised()) {
            throw new GlobalException(
                    HttpStatus.BAD_REQUEST,
                    "This password has appeared in a data breach, so attackers try it first. Please choose another"
                            + " one");
        }
    }

    /** Checks passwords with the Have I Been Pwned API, giving up after a few seconds so signup never hangs */
    private static CompromisedPasswordChecker haveIBeenPwnedChecker() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(3));

        HaveIBeenPwnedRestApiPasswordChecker checker = new HaveIBeenPwnedRestApiPasswordChecker();
        // a client set here replaces the checker's own, so it needs the API's address too
        checker.setRestClient(RestClient.builder()
                .baseUrl(HAVE_I_BEEN_PWNED_URL)
                .requestFactory(requestFactory)
                .build());
        return checker;
    }
}
