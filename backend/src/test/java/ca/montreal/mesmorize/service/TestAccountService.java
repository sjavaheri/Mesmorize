package ca.montreal.mesmorize.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.password.CompromisedPasswordDecision;
import org.springframework.security.core.userdetails.UserDetails;

import ca.montreal.mesmorize.configuration.Authority;
import ca.montreal.mesmorize.dao.AccountRepository;
import ca.montreal.mesmorize.exception.GlobalException;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.model.SecurityUser;
import ca.montreal.mesmorize.util.DatabaseUtil;

/**
 * Test the Account Service
 */

@ExtendWith(MockitoExtension.class)
public class TestAccountService {

    // mock the repositories

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private DatabaseUtil databaseUtil;

    // the real rules, with a breach check that never finds a password, so no test calls the API
    @Spy
    private PasswordPolicy passwordPolicy = new PasswordPolicy(password -> new CompromisedPasswordDecision(false));

    @InjectMocks
    private AccountService accountService;

    // set the feilds you will use in the tests

    private Account validAccount;

    /**
     * Setup the valid account
     * 
     * @author Shidan Javaheri
     */
    @BeforeEach
    public void setup() {
        this.validAccount = new Account("Test1", "Lastname", "test1@gmail.com", "a Cool password1", Authority.User);
    }

    /**
     * Test creating a valid account 
     * @author Shidan Javaheri
     */

    @Test
    public void createValidAccount(){
        // setup mocks
        when(accountRepository.findAccountByUsername("test1@gmail.com")).thenAnswer((InvocationOnMock invocation) -> null); 
        when(databaseUtil.createAndSaveAccount(any(String.class), any(String.class), any(String.class), any(String.class))).thenAnswer((InvocationOnMock invocation) -> this.validAccount);

        // call the service method 
        Account account = accountService.createAccount("Test1", "Lastname", "test1@gmail.com", "a Cool password1");

        // assert on result
        assertEquals(account.getUsername(), this.validAccount.getUsername());
        assertEquals(account.getAuthorities().contains(Authority.User), this.validAccount.getAuthorities().contains(Authority.User));

        // verify the repository calls
        // the raw password goes to DatabaseUtil, which encodes it once
        verify(databaseUtil, times(1)).createAndSaveAccount("Test1", "Lastname", "test1@gmail.com", "a Cool password1");
        verify(accountRepository,times(1)).findAccountByUsername("test1@gmail.com");

    }

    /**
     * Test creating an account with an invalid password
     * @author Shidan Javaheri
     */

    @Test
    public void createAccountInvalidPassword(){

        GlobalException exception = assertThrows(GlobalException.class, () ->
        accountService.createAccount("Test1", "Lastname", "test1@gmail.com", "Sh0rt&Strong!"));

        // assertions
        assertEquals(exception.getStatus(), HttpStatus.BAD_REQUEST);
        assertEquals(exception.getMessage(), "Please enter a longer password. Passwords must be at least 15 characters long. A few unrelated words make a password that is long and easy to remember");

        // validation fails before the repository is used
        verifyNoInteractions(accountRepository, databaseUtil);
    }

    /**
     * Test creating an account with an invalid email
     * @author Shidan Javaheri
     */

    @Test
    public void createAccountInvalidEmail(){

        // setup mocks
        when(accountRepository.findAccountByUsername("test1@gmail.com")).thenAnswer((InvocationOnMock invocation) -> this.validAccount);

        GlobalException exception = assertThrows(GlobalException.class, () ->
        accountService.createAccount("Test1", "Lastname", "test1@gmail.com", "a Cool password1"));

        // assertions
        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        assertEquals(exception.getMessage(), "An account with this username already exists");
  
    }

    @Test
    public void createAccountFailsWhenNameIsTooLong() {
        GlobalException exception = assertThrows(GlobalException.class, () -> accountService.createAccount(
                "a".repeat(101), "Lastname", "test1@gmail.com", "a Cool password1"));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        verifyNoInteractions(accountRepository, databaseUtil);
    }

    @Test
    public void createAccountStoresTheUsernameInLowercase() {
        when(accountRepository.findAccountByUsername("test1@gmail.com")).thenReturn(null);
        when(databaseUtil.createAndSaveAccount("Test1", "Lastname", "test1@gmail.com", "a Cool password1"))
                .thenReturn(validAccount);

        accountService.createAccount("Test1", "Lastname", "  Test1@GMail.com ", "a Cool password1");

        verify(databaseUtil).createAndSaveAccount("Test1", "Lastname", "test1@gmail.com", "a Cool password1");
    }

    @Test
    public void createAccountChecksThePasswordAgainstTheUsername() {
        GlobalException exception = assertThrows(GlobalException.class, () -> accountService.createAccount(
                "Test1", "Lastname", "test1@gmail.com", "Test1@gmail.com"));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        verifyNoInteractions(accountRepository, databaseUtil);
    }

    @Test
    public void loadUserByUsernameIgnoresCase() {
        when(accountRepository.findAccountByUsername("test1@gmail.com")).thenReturn(validAccount);

        UserDetails user = accountService.loadUserByUsername("TEST1@gmail.com");

        assertEquals("test1@gmail.com", user.getUsername());
    }

    @Test
    public void updatePasswordSavesTheNewHash() {
        when(accountRepository.findAccountByUsername("test1@gmail.com")).thenReturn(validAccount);
        when(accountRepository.save(validAccount)).thenReturn(validAccount);

        UserDetails user = accountService.updatePassword(new SecurityUser(validAccount), "{argon2}new-hash");

        assertEquals("{argon2}new-hash", validAccount.getPassword());
        assertEquals("{argon2}new-hash", user.getPassword());
    }

    @Test
    public void getAccountReturnsTheAccount() {
        when(accountRepository.findAccountByUsername("test1@gmail.com")).thenReturn(validAccount);

        assertEquals(validAccount, accountService.getAccount("test1@gmail.com"));
    }

    @Test
    public void getAccountFailsWhenTheAccountDoesNotExist() {
        when(accountRepository.findAccountByUsername("gone@gmail.com")).thenReturn(null);

        GlobalException exception =
                assertThrows(GlobalException.class, () -> accountService.getAccount("gone@gmail.com"));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
    }
}
