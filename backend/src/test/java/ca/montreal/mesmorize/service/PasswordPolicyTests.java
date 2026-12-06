package ca.montreal.mesmorize.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ca.montreal.mesmorize.exception.GlobalException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.password.CompromisedPasswordDecision;

/**
 * Tests the rules for new passwords, with a breach checker that knows a single leaked password
 */
public class PasswordPolicyTests {

    private static final String USERNAME = "policy.user@mail.com";
    private static final String LEAKED_PASSWORD = "correct horse battery staple";

    private final List<String> checkedPasswords = new ArrayList<>();
    private final PasswordPolicy policy = new PasswordPolicy(password -> {
        checkedPasswords.add(password);
        return new CompromisedPasswordDecision(password.equals(LEAKED_PASSWORD));
    });

    private void assertRejected(String password, String messageStart) {
        GlobalException exception = assertThrows(GlobalException.class, () -> policy.validate(password, USERNAME));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        assertTrue(exception.getMessage().startsWith(messageStart), exception.getMessage());
    }

    @Test
    public void longPasswordsWithoutDigitsOrCapitalsAreAccepted() {
        assertDoesNotThrow(() -> policy.validate("purple lanterns drift", USERNAME));
    }

    @Test
    public void passwordsShorterThan15CharactersAreRejected() {
        assertRejected("Sh0rt&Strong!", "Please enter a longer password");
        assertDoesNotThrow(() -> policy.validate("a".repeat(14) + "b", USERNAME));
    }

    @Test
    public void eachUnicodeCharacterCountsOnce() {
        // 14 emoji are 28 Java chars, but only 14 characters
        assertRejected("🌙".repeat(14), "Please enter a longer password");
        assertDoesNotThrow(() -> policy.validate("🌙".repeat(15), USERNAME));
    }

    @Test
    public void passwordsLongerThan128CharactersAreRejected() {
        assertDoesNotThrow(() -> policy.validate("x".repeat(PasswordPolicy.MAX_LENGTH), USERNAME));
        assertRejected("x".repeat(PasswordPolicy.MAX_LENGTH + 1), "Passwords can be at most");
    }

    @Test
    public void emptyPasswordsAreRejected() {
        assertRejected(null, "Please enter a valid password");
        assertRejected("", "Please enter a valid password");
    }

    @Test
    public void theUsernameIsRejected() {
        assertRejected("Policy.User@mail.com", "Your password cannot be your username");
    }

    @Test
    public void leakedPasswordsAreRejected() {
        assertRejected(LEAKED_PASSWORD, "This password has appeared in a data breach");
    }

    @Test
    public void passwordsThatBreakAnotherRuleAreNotSentToTheBreachChecker() {
        assertRejected("short", "Please enter a longer password");

        assertTrue(checkedPasswords.isEmpty());
    }

    @Test
    public void theBreachCheckCanBeTurnedOff() {
        PasswordPolicy withoutBreachCheck = new PasswordPolicy(false);

        assertDoesNotThrow(() -> withoutBreachCheck.validate(LEAKED_PASSWORD, USERNAME));
    }
}
