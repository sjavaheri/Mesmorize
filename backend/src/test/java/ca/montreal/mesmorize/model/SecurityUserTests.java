package ca.montreal.mesmorize.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import ca.montreal.mesmorize.configuration.Authority;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Tests for the user that Spring Security keeps in the login session
 */
public class SecurityUserTests {

    private final Account account = new Account("Test", "User", "test@mail.com", "hashed-password", Authority.User);

    @Test
    public void copiesTheUsernamePasswordAndAuthorities() {
        SecurityUser user = new SecurityUser(account);

        assertEquals("test@mail.com", user.getUsername());
        assertEquals("hashed-password", user.getPassword());
        assertEquals(List.of(new SimpleGrantedAuthority("User")), user.getAuthorities());
    }

    @Test
    public void eraseCredentialsForgetsThePasswordHash() {
        SecurityUser user = new SecurityUser(account);

        user.eraseCredentials();

        assertNull(user.getPassword());
    }

    /** The session stores the user with Java serialization, which fails if it holds an entity such as Account */
    @Test
    public void canBeSerializedForTheSession() throws IOException {
        try (ObjectOutputStream out = new ObjectOutputStream(new ByteArrayOutputStream())) {
            out.writeObject(new SecurityUser(account));
        }
    }
}
