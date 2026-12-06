package ca.montreal.mesmorize.service;

import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsPasswordService;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import ca.montreal.mesmorize.dao.AccountRepository;
import ca.montreal.mesmorize.exception.GlobalException;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.model.SecurityUser;
import ca.montreal.mesmorize.util.DatabaseUtil;
import jakarta.transaction.Transactional;

/**
 * Service for the Account Class
 */
@Service
public class AccountService implements UserDetailsService, UserDetailsPasswordService {

    @Autowired
    AccountRepository accountRepository;

    @Autowired
    DatabaseUtil databaseUtil;

    @Autowired
    PasswordPolicy passwordPolicy;

    /**
     * Usernames are email addresses, which are stored and looked up in lowercase, so the same address can't make two
     * accounts and logging in doesn't depend on case
     *
     * @param username the username as it was typed
     * @return the username without surrounding spaces, in lowercase, or null if it is null
     */
    public static String normalizeUsername(String username) {
        return username == null ? null : username.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * Shows spring how to find the accounts in the database, so it verify the
     * username and password
     * 
     * @param username the username of the account
     * @author Shidan Javaheri
     */
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {

        // look for user in database. Tell spring how to get the user
        Account account = accountRepository.findAccountByUsername(normalizeUsername(username));
        if (account == null) {
            throw new UsernameNotFoundException("User not found");
        }
        // security user is an implementation of UserDetails which already knows how to
        // check the password and whether it matches the given username
        return new SecurityUser(account);

    }

    /**
     * Saves a password hash made with a newer algorithm. Spring Security calls this after a successful login when the
     * stored hash is outdated, for example a bcrypt hash now that passwords are hashed with Argon2id.
     *
     * @param user the user who just logged in
     * @param newPassword the new hash of the same password, already encoded
     * @return the user with the new hash
     */
    @Override
    @Transactional
    public UserDetails updatePassword(UserDetails user, String newPassword) {
        Account account = getAccount(user.getUsername());
        account.setPassword(newPassword);
        return new SecurityUser(accountRepository.save(account));
    }

    /**
     * Finds an account by its username
     *
     * @param username the username of the account
     * @return the account
     * @throws GlobalException 404 if no account has this username
     */
    public Account getAccount(String username) {
        Account account = accountRepository.findAccountByUsername(username);
        if (account == null) {
            throw new GlobalException(HttpStatus.NOT_FOUND, "Account not found");
        }
        return account;
    }

    /**
     * Method to save an account with the User authority. The username and password must both be valid.
     *
     * @param firstname
     * @param lastname
     * @param username - must be unique and a valid email address. It is stored in lowercase
     * @param password - the raw password, which must follow the {@link PasswordPolicy}. It is encoded once, by
     *     {@link DatabaseUtil}
     * @return the account
     * @throws GlobalException 400 if a field is missing or invalid, 409 if the username is taken
     * @author Code adapted from ECSE 428 group project, written by Siger Ma
     */
    @Transactional
    public Account createAccount(String firstname, String lastname, String username, String password) {

        username = normalizeUsername(username);

        // Error validation
        if (username == null || username.isEmpty()) {
            throw new GlobalException(
                    HttpStatus.BAD_REQUEST, "Please enter a valid username. Username cannot be left empty");
        }
        if (firstname == null || firstname.isEmpty()) {
            throw new GlobalException(
                    HttpStatus.BAD_REQUEST, "Please enter a valid first name. First name cannot be left empty");
        }
        if (lastname == null || lastname.isEmpty()) {
            throw new GlobalException(
                    HttpStatus.BAD_REQUEST, "Please enter a valid last name. Last name cannot be left empty");
        }
        if (username.length() > 254 || firstname.length() > 100 || lastname.length() > 100) {
            throw new GlobalException(
                    HttpStatus.BAD_REQUEST,
                    "Usernames can be at most 254 characters, and first and last names at most 100 characters");
        }
        if (!username.matches("^[a-zA-Z0-9._%-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,4}$")) {
            throw new GlobalException(
                    HttpStatus.BAD_REQUEST, "Please enter a valid username. The username you entered is not valid");
        }
        passwordPolicy.validate(password, username);

        // make sure no other account exists
        if (accountRepository.findAccountByUsername(username) != null) {
            throw new GlobalException(HttpStatus.CONFLICT, "An account with this username already exists");
        }

        // DatabaseUtil encodes the password, so pass it the raw one
        return databaseUtil.createAndSaveAccount(firstname, lastname, username, password);
    }
}
