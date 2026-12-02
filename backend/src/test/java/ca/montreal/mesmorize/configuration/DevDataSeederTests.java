package ca.montreal.mesmorize.configuration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ca.montreal.mesmorize.dao.AccountRepository;
import ca.montreal.mesmorize.dao.ThemeRepository;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.model.Theme;
import ca.montreal.mesmorize.util.DatabaseUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Tests for seeding the local development account
 */
@ExtendWith(MockitoExtension.class)
public class DevDataSeederTests {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private ThemeRepository themeRepository;

    @Mock
    private DatabaseUtil databaseUtil;

    @Test
    public void createsNothingWithoutAPassword() {
        new DevDataSeeder(accountRepository, themeRepository, databaseUtil, "").run(null);

        verifyNoInteractions(accountRepository, themeRepository, databaseUtil);
    }

    @Test
    public void createsTheDevAccountAndItsTheme() {
        Account account = new Account();
        when(databaseUtil.createAndSaveAccount("Dev", "User", DevDataSeeder.DEV_USERNAME, "Password01"))
                .thenReturn(account);

        new DevDataSeeder(accountRepository, themeRepository, databaseUtil, "Password01").run(null);

        verify(databaseUtil).createAndSaveTheme("Unity", account);
    }

    @Test
    public void reusesAnExistingDevAccount() {
        when(accountRepository.findAccountByUsername(DevDataSeeder.DEV_USERNAME)).thenReturn(new Account());
        when(themeRepository.findThemeByNameAndAccountUsername("Unity", DevDataSeeder.DEV_USERNAME))
                .thenReturn(new Theme());

        new DevDataSeeder(accountRepository, themeRepository, databaseUtil, "Password01").run(null);

        verify(databaseUtil, never()).createAndSaveAccount(any(), any(), any(), any());
        verify(databaseUtil, never()).createAndSaveTheme(any(), any());
    }
}
