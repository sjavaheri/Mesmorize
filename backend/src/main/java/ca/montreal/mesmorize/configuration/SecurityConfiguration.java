package ca.montreal.mesmorize.configuration;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import jakarta.servlet.http.HttpServletRequest;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.session.autoconfigure.DefaultCookieSerializerCustomizer;
import org.springframework.boot.session.autoconfigure.SessionTimeout;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationEntryPointFailureHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HeaderWriterLogoutHandler;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.header.writers.ClearSiteDataHeaderWriter;
import org.springframework.security.web.header.writers.ClearSiteDataHeaderWriter.Directive;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Configuration for all Spring Security settings.
 *
 * <p>Browsers log in with a session: {@code POST /api/auth/login} checks the username and password and stores the
 * login in a server-side session (kept in Postgres by Spring Session), identified by an {@code HttpOnly} cookie.
 * Because browsers send that cookie automatically, every state-changing request must also carry a CSRF token.
 *
 * <p>The API also still accepts JWTs signed with {@link JWTKey} ({@code Authorization: Bearer <token>}), for clients
 * that are not browsers, such as a future native app. No endpoint issues tokens yet: {@code LoginService} can create
 * them once one is needed.
 */
@EnableMethodSecurity
@Configuration
public class SecurityConfiguration {

    public static final String LOGIN_URL = "/api/auth/login";
    public static final String LOGOUT_URL = "/api/auth/logout";
    public static final String CSRF_URL = "/api/auth/csrf";

    private static final String ARGON2_ID = "argon2";

    private static final Logger log = LoggerFactory.getLogger(SecurityConfiguration.class);

    /**
     * Handles requests that carry a bearer token. They are stateless: the token is checked on every request and no
     * session is created. CSRF protection is off because a browser never attaches the token by itself, so a request
     * from another site can't use it.
     *
     * @param http the security builder
     * @return the filter chain for requests with an {@code Authorization: Bearer} header
     * @throws Exception if the chain can't be built
     */
    @Bean
    @Order(1)
    SecurityFilterChain bearerTokenFilterChain(HttpSecurity http, AuthRateLimiter authRateLimiter) throws Exception {
        return http.securityMatcher(SecurityConfiguration::hasBearerToken)
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeHttpRequests(SecurityConfiguration::authorizeRequests)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .addFilterBefore(new AuthRateLimitFilter(authRateLimiter), UsernamePasswordAuthenticationFilter.class)
                .oauth2ResourceServer(
                        oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(new AuthenticationConverter())))
                .build();
    }

    /**
     * Handles every other request, which is how browsers use the API: logging in creates a session, and the session
     * cookie authenticates later requests.
     *
     * <ul>
     *   <li>{@code POST /api/auth/login} takes the form fields {@code username} and {@code password}. It answers 204
     *       and sets the session cookie, or 401 for any wrong username or password. After too many failed logins it
     *       answers 429 (see {@link AuthRateLimiter}).
     *   <li>{@code POST /api/auth/logout} ends the session on the server and answers 204. Over HTTPS it also tells the
     *       browser to delete its cookies, cache and storage (offline data included) with {@code Clear-Site-Data}.
     *   <li>Unsafe methods (POST, PUT, DELETE...) need the CSRF token: read the {@code XSRF-TOKEN} cookie and send it
     *       back in the {@code X-XSRF-TOKEN} header. {@code GET /api/auth/csrf} sets the cookie, and logging in
     *       replaces it.
     * </ul>
     *
     * @param http the security builder
     * @param authRateLimiter counts failed logins and signups
     * @return the filter chain for requests without a bearer token
     * @throws Exception if the chain can't be built
     */
    @Bean
    @Order(2)
    SecurityFilterChain sessionFilterChain(HttpSecurity http, AuthRateLimiter authRateLimiter) throws Exception {
        AuthenticationFailureHandler unauthorized =
                new AuthenticationEntryPointFailureHandler(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED));

        return http.csrf(csrf -> csrf.spa())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeHttpRequests(SecurityConfiguration::authorizeRequests)
                // after the CSRF check, so requests without a CSRF token aren't counted
                .addFilterBefore(new AuthRateLimitFilter(authRateLimiter), UsernamePasswordAuthenticationFilter.class)
                .formLogin(login -> login.loginProcessingUrl(LOGIN_URL)
                        .successHandler((request, response, authentication) -> {
                            authRateLimiter.loginSucceeded(authentication.getName());
                            // logging in replaces the CSRF token. Loading the new one writes it to the cookie
                            CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
                            if (csrfToken != null) {
                                csrfToken.getToken();
                            }
                            response.setStatus(HttpStatus.NO_CONTENT.value());
                        })
                        .failureHandler((request, response, exception) -> {
                            authRateLimiter.loginFailed(request.getParameter("username"), request.getRemoteAddr());
                            unauthorized.onAuthenticationFailure(request, response, exception);
                        }))
                .logout(logout -> logout.logoutUrl(LOGOUT_URL)
                        .addLogoutHandler(new HeaderWriterLogoutHandler(
                                new ClearSiteDataHeaderWriter(Directive.CACHE, Directive.COOKIES, Directive.STORAGE)))
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                // a new session id at login, so an id an attacker planted before login is useless after it
                .sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()))
                // without this, a request that needs a login would create a session to remember the request
                .requestCache(cache -> cache.disable())
                // answer 401 instead of redirecting to a login page
                .exceptionHandling(exceptions ->
                        exceptions.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .build();
    }

    /**
     * The rules shared by both filter chains: everything needs a login except the Swagger UI, signup, the CSRF token
     * and the error page. The rest of {@code /api/**} also needs the {@code User} authority, so an endpoint that
     * forgets its {@code @PreAuthorize} check isn't open to every account. Endpoints add their own checks on top.
     */
    private static void authorizeRequests(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**", "/v3/api-docs/")
                .permitAll()
                .requestMatchers(HttpMethod.POST, "/api/account")
                .permitAll()
                .requestMatchers(HttpMethod.GET, CSRF_URL)
                .permitAll()
                // errors are rendered by forwarding to /error. If it needed a login, every error for a caller who
                // isn't logged in would turn into a 401
                .requestMatchers("/error")
                .permitAll()
                .requestMatchers("/api/**")
                .hasAuthority(Authority.User.name())
                .anyRequest()
                .authenticated();
    }

    private static boolean hasBearerToken(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        return authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7);
    }

    /**
     * Makes the session cookie {@code HttpOnly} (JavaScript can't read it), {@code Secure} (only sent over HTTPS;
     * browsers treat http://localhost as secure too) and {@code SameSite=Lax} (not sent with requests that other
     * sites make in the background). The cookie lasts as long as a session ({@code spring.session.timeout}), so a
     * login survives closing the browser.
     *
     * @param sessionTimeout how long a session lasts without being used
     * @return the customizer applied to Spring Session's cookie
     */
    @Bean
    DefaultCookieSerializerCustomizer sessionCookieCustomizer(SessionTimeout sessionTimeout) {
        return cookieSerializer -> {
            cookieSerializer.setUseHttpOnlyCookie(true);
            cookieSerializer.setUseSecureCookie(true);
            cookieSerializer.setSameSite("Lax");
            cookieSerializer.setCookieMaxAge((int) sessionTimeout.getTimeout().toSeconds());
        };
    }

    /**
     * Hashes passwords with Argon2id, using OWASP's recommended minimum settings: 19 MiB of memory, 2 iterations and
     * 1 thread. New hashes are stored with an {@code {argon2}} prefix.
     *
     * <p>Older accounts have bcrypt hashes without a prefix, and still log in. When one does, Spring Security rehashes
     * the password with Argon2id and saves it through {@code AccountService.updatePassword}.
     *
     * @return the encoder that hashes and checks passwords
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();
        Map<String, PasswordEncoder> encoders = Map.of(
                ARGON2_ID, new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2),
                "bcrypt", bcrypt);
        DelegatingPasswordEncoder encoder = new DelegatingPasswordEncoder(ARGON2_ID, encoders);
        encoder.setDefaultPasswordEncoderForMatches(bcrypt);
        return encoder;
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
     * Takes in public key, and uses it to decode the JWT. Decoded from base64 to ascii so that it can be validated
     *
     * @param keys the key pair whose public key validates the tokens
     * @return a Nimbus JWT Decoder object
     */
    @Bean
    JwtDecoder jwtDecoder(JWTKey keys) {
        return NimbusJwtDecoder.withPublicKey(keys.getPublicKey()).build();
    }

    /**
     * Allows the frontend dev servers on localhost:3000 and localhost:8080 to call the API with cookies, using GET,
     * POST, PUT and DELETE, and the Authorization, Content-Type and X-XSRF-TOKEN headers.
     *
     * @return the CORS configuration for every path
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.asList("http://localhost:3000/", "http://localhost:8080/"));
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE"));
        configuration.addAllowedHeader("Authorization");
        configuration.addAllowedHeader("Content-Type");
        configuration.addAllowedHeader("X-XSRF-TOKEN");
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
