package ca.montreal.mesmorize.controller;

import ca.montreal.mesmorize.dto.AccountDto;
import ca.montreal.mesmorize.exception.GlobalException;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API for the logged-in account and the CSRF token. Logging in and out are handled by Spring Security (see
 * {@link ca.montreal.mesmorize.configuration.SecurityConfiguration}): {@code POST /api/auth/login} and
 * {@code POST /api/auth/logout}.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth API", description = "API endpoints for the logged-in account and the CSRF token")
public class AuthController {

    private final AccountService accountService;

    public AuthController(AccountService accountService) {
        this.accountService = accountService;
    }

    /**
     * Returns the account that is logged in. The frontend calls it to check whether its session is still valid.
     *
     * @return a response entity with HTTP status ok and the account dto, without the password
     * @throws GlobalException 404 if the account no longer exists
     */
    @GetMapping("/me")
    @Operation(summary = "Get the logged-in account", description = "Checks that the session is still valid")
    @ApiResponse(responseCode = "200", description = "Returns the account DTO, without the password")
    @ApiResponse(responseCode = "401", description = "Not logged in, or the session has expired")
    @ApiResponse(responseCode = "404", description = "The account no longer exists")
    public ResponseEntity<AccountDto> getCurrentAccount() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        Account account = accountService.getAccount(username);
        return new ResponseEntity<AccountDto>(new AccountDto(account), HttpStatus.OK);
    }

    /**
     * Sets the {@code XSRF-TOKEN} cookie. Every POST, PUT and DELETE (logging in included) must send the cookie's
     * value back in the {@code X-XSRF-TOKEN} header. Call this before the first such request.
     *
     * @param csrfToken the CSRF token of this request, or null for requests with a bearer token, which need none
     * @return a response entity with HTTP status no content
     */
    @GetMapping("/csrf")
    @Operation(
            summary = "Get a CSRF token",
            description = "Public endpoint that sets the XSRF-TOKEN cookie. Send its value in the X-XSRF-TOKEN header"
                    + " of every POST, PUT and DELETE request")
    @ApiResponse(responseCode = "204", description = "The XSRF-TOKEN cookie is set")
    public ResponseEntity<Void> getCsrfToken(@Parameter(hidden = true) CsrfToken csrfToken) {
        if (csrfToken != null) {
            // the token is created lazily: loading it is what writes it to the cookie
            csrfToken.getToken();
        }
        return ResponseEntity.noContent().build();
    }
}
