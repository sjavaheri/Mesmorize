package ca.montreal.mesmorize.configuration;

import ca.montreal.mesmorize.service.AccountService;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Limits how often someone can guess passwords or create accounts, so that a script can't try thousands of them.
 *
 * <ul>
 *   <li>After {@value #MAX_FAILED_LOGINS_PER_USERNAME} failed logins for one username, that username can't log in
 *       for the rest of the {@link #LOGIN_WINDOW}, wherever the attempts come from. A successful login starts the
 *       count again.
 *   <li>After {@value #MAX_FAILED_LOGINS_PER_ADDRESS} failed logins from one IP address, for any usernames, that
 *       address can't log in for the rest of the {@link #LOGIN_WINDOW}. This stops one address from trying a common
 *       password against many usernames.
 *   <li>One IP address can try to sign up {@value #MAX_SIGNUPS_PER_ADDRESS} times per {@link #SIGNUP_WINDOW}.
 * </ul>
 *
 * <p>The window starts with the first attempt, so nobody is blocked for longer than one window. The counts are kept
 * in memory (see {@link AttemptLimit}).
 */
@Component
public class AuthRateLimiter {

    /** Failed logins one username may have in one {@link #LOGIN_WINDOW} */
    public static final int MAX_FAILED_LOGINS_PER_USERNAME = 10;

    /** Failed logins one IP address may have in one {@link #LOGIN_WINDOW} */
    public static final int MAX_FAILED_LOGINS_PER_ADDRESS = 30;

    /** Signups one IP address may try in one {@link #SIGNUP_WINDOW} */
    public static final int MAX_SIGNUPS_PER_ADDRESS = 10;

    public static final Duration LOGIN_WINDOW = Duration.ofMinutes(15);
    public static final Duration SIGNUP_WINDOW = Duration.ofHours(1);

    private static final Logger log = LoggerFactory.getLogger(AuthRateLimiter.class);

    private final AttemptLimit failedLoginsPerUsername =
            new AttemptLimit(MAX_FAILED_LOGINS_PER_USERNAME, LOGIN_WINDOW);
    private final AttemptLimit failedLoginsPerAddress = new AttemptLimit(MAX_FAILED_LOGINS_PER_ADDRESS, LOGIN_WINDOW);
    private final AttemptLimit signupsPerAddress = new AttemptLimit(MAX_SIGNUPS_PER_ADDRESS, SIGNUP_WINDOW);

    /**
     * Tells how long a login must wait
     *
     * @param username the username being logged in to, as it was typed
     * @param address the IP address the login comes from
     * @return how long until the login may be tried, or {@link Duration#ZERO} if it may be tried now
     */
    public Duration loginBlockedFor(String username, String address) {
        Duration forUsername = failedLoginsPerUsername.blockedFor(AccountService.normalizeUsername(username));
        Duration forAddress = failedLoginsPerAddress.blockedFor(address);
        return forUsername.compareTo(forAddress) >= 0 ? forUsername : forAddress;
    }

    /**
     * Counts a failed login
     *
     * @param username the username that was tried, as it was typed
     * @param address the IP address the login came from
     */
    public void loginFailed(String username, String address) {
        String normalizedUsername = AccountService.normalizeUsername(username);
        failedLoginsPerUsername.record(normalizedUsername);
        failedLoginsPerAddress.record(address);
        if (!failedLoginsPerUsername.blockedFor(normalizedUsername).isZero()) {
            log.warn(
                    "Too many failed logins for {}: blocking it for up to {} minutes",
                    normalizedUsername,
                    LOGIN_WINDOW.toMinutes());
        }
        if (!failedLoginsPerAddress.blockedFor(address).isZero()) {
            log.warn(
                    "Too many failed logins from {}: blocking it for up to {} minutes",
                    address,
                    LOGIN_WINDOW.toMinutes());
        }
    }

    /**
     * Forgets the failed logins of a username once its password is entered correctly
     *
     * @param username the username that logged in
     */
    public void loginSucceeded(String username) {
        failedLoginsPerUsername.reset(AccountService.normalizeUsername(username));
    }

    /**
     * Tells how long a signup must wait
     *
     * @param address the IP address the signup comes from
     * @return how long until the address may sign up again, or {@link Duration#ZERO} if it may sign up now
     */
    public Duration signupBlockedFor(String address) {
        return signupsPerAddress.blockedFor(address);
    }

    /**
     * Counts a signup attempt, whether or not it succeeds
     *
     * @param address the IP address the signup comes from
     */
    public void signupAttempted(String address) {
        signupsPerAddress.record(address);
    }

    /** Forgets every count, as a restart does. Tests use it so that they don't block each other */
    public void clear() {
        failedLoginsPerUsername.clear();
        failedLoginsPerAddress.clear();
        signupsPerAddress.clear();
    }
}
