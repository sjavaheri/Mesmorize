package ca.montreal.mesmorize.configuration;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

@EnableMethodSecurity
@Configuration

/**
 * Configuration for all Spring Security Setttings
 */
public class SecurityConfiguration {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfiguration.class);

    /**
     * Configures the filters between ther server layer and the controller
     * 
     * @author Shidan Javaheri
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                // csrf protection is an extra security layer - prevent cross site request
                // forgery. Adds extra complexity. For post requests, you need extra actions
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                // by default, all endpoints are authenticated, except the Swagger UI and signup
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**", "/v3/api-docs/")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/account")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                // configuring your project to accept jwt tokens as a method of authentication.
                // Jwt (Json Web Token) tokens are json objects as strings, with no spaces,
                // base64 encoded: headers, payhold, signature
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(new AuthenticationConverter())))
                // another way - in the http request that the frontend sends, in headers there is
                // "Authorization":"Basic encodeBase64(username:password)" ( encodebase64 is a
                // method in javascript method that does base 64 encoding )
                .httpBasic(Customizer.withDefaults())
                .build(); // you build the object and return a securityFilterChain object
    }

    /**
     * This Bean is used for encoding user passwords
     * 
     * @return an object that can encrypt passwords
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * The RSA key pair that signs and validates JWTs. Set {@code mesmorize.jwt.public-key} and
     * {@code mesmorize.jwt.private-key} (or the {@code MESMORIZE_JWT_PUBLIC_KEY} and {@code MESMORIZE_JWT_PRIVATE_KEY}
     * environment variables) to the PEM keys, or to their locations ({@code file:/path/private.pem}). The private key
     * must be PKCS#8 ({@code -----BEGIN PRIVATE KEY-----}).
     *
     * <p>If neither is set, a new key pair is generated at startup. That is fine for local development, but every
     * restart then invalidates every issued token.
     *
     * @param publicKey the configured public key, or null
     * @param privateKey the configured private key, or null
     * @return the public and private keys
     * @throws IllegalStateException if only one of the two keys is set
     */
    @Bean
    JWTKey rsaKeys(
            @Value("${mesmorize.jwt.public-key:#{null}}") RSAPublicKey publicKey,
            @Value("${mesmorize.jwt.private-key:#{null}}") RSAPrivateKey privateKey)
            throws NoSuchAlgorithmException {
        if (publicKey != null && privateKey != null) {
            return new JWTKey(privateKey, publicKey);
        }
        if (publicKey != null || privateKey != null) {
            throw new IllegalStateException(
                    "Set both mesmorize.jwt.public-key and mesmorize.jwt.private-key, or neither");
        }

        log.warn("No JWT keys are configured (mesmorize.jwt.public-key and mesmorize.jwt.private-key), so a new key"
                + " pair was generated. Tokens will stop working when the application restarts.");
        KeyPairGenerator keyGenerator = KeyPairGenerator.getInstance("RSA");
        keyGenerator.initialize(2048);
        KeyPair keyPair = keyGenerator.generateKeyPair();
        return new JWTKey((RSAPrivateKey) keyPair.getPrivate(), (RSAPublicKey) keyPair.getPublic());
    }

    /**
     * Takes json objects and converts it to JWT token format - with a signature and base64 encoding
     *
     * @param keys the key pair that signs the tokens
     * @return a NimbusJWT Encoder object
     */
    @Bean
    JwtEncoder jwtEncoder(JWTKey keys) {
        JWK jwk = new RSAKey.Builder(keys.getPublicKey())
                .privateKey(keys.getPrivateKey())
                .build();
        JWKSource<SecurityContext> jwks = new ImmutableJWKSet<>(new JWKSet(jwk));
        return new NimbusJwtEncoder(jwks);
    }

    /**
     * Takes in public key, and uses it to decode the JWT. Decoded from base64 to
     * ascii so that it can be validated
     * 
     * @param keys the key pair whose public key validates the tokens
     * @return a Nimbus JWT Decoder object
     */
    @Bean
    JwtDecoder jwtDecoder(JWTKey keys) {
        return NimbusJwtDecoder.withPublicKey(keys.getPublicKey()).build();
    }


  /**
   * Allows localhost:3000 to access the backend, Allows GET, POST, PUT, DELETE Allows Authorization
   * header (Basic, Bearer)
   *
   * @return
   */
  @Bean
  CorsConfigurationSource corsConfigurationSource() {
    CorsConfiguration configuration = new CorsConfiguration();
    configuration.setAllowedOrigins(Arrays.asList("http://localhost:3000/", "http://localhost:8080/"));
    configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE"));
    configuration.addAllowedHeader("Authorization");
    configuration.addAllowedHeader("Content-Type");
    configuration.setAllowCredentials(true);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", configuration);
    return source;
  }

    /*
     * If we use javascript, this is the code for the frontend to encode the
     * username and password upon sending to get the token
     * import * as crypto from 'crypto-js';
     * import Base64 from 'crypto-js/enc-base64';
     * const base64Url = (str) => {
     * return str.toString(Base64).replace(/=/g, '').replace(/\+/g,
     * '-').replace(/\//g, '_');
     * }
     * const encodeBase64 = (str) => {
     * let encodedWord = crypto.enc.Utf8.parse(str)
     * return base64Url(crypto.enc.Base64.stringify(encodedWord));
     * }
     */

}