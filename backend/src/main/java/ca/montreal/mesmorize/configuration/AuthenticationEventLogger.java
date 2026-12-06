package ca.montreal.mesmorize.configuration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Component;

/**
 * Logs every login attempt, so that attacks such as password guessing show up in the logs. Never logs passwords.
 */
@Component
public class AuthenticationEventLogger {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationEventLogger.class);

    /**
     * Logs a successful login
     *
     * @param event the event Spring Security publishes when a username and password are correct
     */
    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        log.info("Login succeeded for {}", event.getAuthentication().getName());
    }

    /**
     * Logs a failed login
     *
     * @param event the event Spring Security publishes when a login fails, for example with a wrong password
     */
    @EventListener
    public void onFailure(AbstractAuthenticationFailureEvent event) {
        log.warn(
                "Login failed for {}: {}",
                event.getAuthentication().getName(),
                event.getException().getClass().getSimpleName());
    }
}
