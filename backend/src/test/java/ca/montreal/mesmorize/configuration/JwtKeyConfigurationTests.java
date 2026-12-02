package ca.montreal.mesmorize.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ca.montreal.mesmorize.service.LoginService;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Tests that JWTs are signed with the configured RSA keys, so tokens survive a restart
 */
@SpringBootTest
public class JwtKeyConfigurationTests {

    private static final KeyPair CONFIGURED_KEYS = generateKeyPair();

    @Autowired
    private JWTKey jwtKey;

    @Autowired
    private LoginService loginService;

    @Autowired
    private JwtDecoder jwtDecoder;

    /** Passes the keys as PEM text, the way the MESMORIZE_JWT_* environment variables would */
    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        registry.add("mesmorize.jwt.public-key", () -> pem("PUBLIC KEY", CONFIGURED_KEYS.getPublic().getEncoded()));
        registry.add("mesmorize.jwt.private-key", () -> pem("PRIVATE KEY", CONFIGURED_KEYS.getPrivate().getEncoded()));
    }

    @Test
    public void usesTheConfiguredKeys() {
        assertEquals(CONFIGURED_KEYS.getPublic(), jwtKey.getPublicKey());
        assertEquals(CONFIGURED_KEYS.getPrivate(), jwtKey.getPrivateKey());
    }

    @Test
    public void issuedTokensValidateWithTheConfiguredPublicKey() {
        var authentication = new UsernamePasswordAuthenticationToken(
                "user@mail.com", null, List.of(new SimpleGrantedAuthority("User")));

        Jwt jwt = jwtDecoder.decode(loginService.generateToken(authentication));

        assertEquals("user@mail.com", jwt.getSubject());
        assertEquals(List.of("User"), jwt.getClaimAsStringList("grantedAuthorities"));
    }

    @Test
    public void generatesKeysWhenNoneAreConfigured() throws NoSuchAlgorithmException {
        JWTKey generated = new SecurityConfiguration().rsaKeys(null, null);

        assertNotNull(generated.getPublicKey());
        assertNotNull(generated.getPrivateKey());
    }

    @Test
    public void failsWhenOnlyOneKeyIsConfigured() {
        assertThrows(
                IllegalStateException.class,
                () -> new SecurityConfiguration().rsaKeys((RSAPublicKey) CONFIGURED_KEYS.getPublic(), null));
        assertThrows(
                IllegalStateException.class,
                () -> new SecurityConfiguration().rsaKeys(null, (RSAPrivateKey) CONFIGURED_KEYS.getPrivate()));
    }

    private static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String pem(String type, byte[] der) {
        String body = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der);
        return "-----BEGIN " + type + "-----\n" + body + "\n-----END " + type + "-----\n";
    }
}
