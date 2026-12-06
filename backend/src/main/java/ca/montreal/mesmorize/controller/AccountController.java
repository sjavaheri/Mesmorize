package ca.montreal.mesmorize.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ca.montreal.mesmorize.dto.AccountDto;
import ca.montreal.mesmorize.exception.GlobalException;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * API endpoints for all Account related methods
 */

@RestController
@RequestMapping({ "api/account" })
@Tag(name="Account API", description="API endpoints for all Account related methods")
public class AccountController {

    @Autowired
    AccountService accountService;

    /**
     * Endpoint to create an account with a User Authority. It is public, so anyone can sign up. For now, Admin
     * accounts cannot be created from the frontend.
     *
     * @param accountDto the new account's username, password, first name and last name
     * @return a response entity with HTTP status created and the account dto, without the password
     * @throws GlobalException 400 if a field is missing or invalid, 409 if the username is taken. Too many signups
     *     from one address get a 429 from {@link ca.montreal.mesmorize.configuration.AuthRateLimitFilter}
     * @author Apated from ECSE 428 Group Project, credit Siger Ma
     */
    @PostMapping
    @Operation(
            summary = "Create an Account",
            description = "Public endpoint to sign up for an account with User Authority. For now, Admin accounts "
                    + "cannot be created from the frontend. Leave the id field empty. The username (an email address) "
                    + "is stored in lowercase. The password needs 15 to 128 characters, of any kind, and must not "
                    + "appear in a known data breach")
    @ApiResponse(responseCode = "201", description = "Returns the account DTO, without the password")
    @ApiResponse(responseCode = "400", description = "A field is missing or invalid")
    @ApiResponse(responseCode = "409", description = "An account with this username already exists")
    @ApiResponse(
            responseCode = "429",
            description = "Too many signups from this address. The Retry-After header says how many seconds to wait")
    public ResponseEntity<AccountDto> createAccount(@RequestBody AccountDto accountDto) {
        if (accountDto == null) {
            throw new GlobalException(HttpStatus.BAD_REQUEST, "The account dto is null");
        }

        Account account = accountService.createAccount(
                accountDto.getFirstname(),
                accountDto.getLastname(),
                accountDto.getUsername(),
                accountDto.getPassword());

        return new ResponseEntity<AccountDto>(new AccountDto(account), HttpStatus.CREATED);
    }
}
