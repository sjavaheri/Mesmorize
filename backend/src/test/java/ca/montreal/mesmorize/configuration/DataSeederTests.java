package ca.montreal.mesmorize.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ca.montreal.mesmorize.dao.AccountRepository;
import ca.montreal.mesmorize.dao.ThemeRepository;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.util.DatabaseUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Tests for seeding the system account and the default themes
 */
@SpringBootTest(properties = "mesmorize.system-account.password=" + DataSeederTests.SYSTEM_PASSWORD)
public class DataSeederTests {

    static final String SYSTEM_PASSWORD = "SystemPassword01";

    @Autowired
    private DataSeeder dataSeeder;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private ThemeRepository themeRepository;

    @Autowired
    private DatabaseUtil databaseUtil;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ApplicationContext applicationContext;

    @BeforeEach
    public void seed() {
        // other test classes clear the database, so seed it again
        databaseUtil.clearDatabase();
        dataSeeder.run(null);
    }

    @AfterEach
    public void clearDatabase() {
        databaseUtil.clearDatabase();
    }

    @Test
    public void seedsTheSystemAccountWithTheConfiguredPassword() {
        Account system = accountRepository.findAccountByUsername(Account.SYSTEM_USERNAME);

        assertNotNull(system);
        assertTrue(passwordEncoder.matches(SYSTEM_PASSWORD, system.getPassword()));
    }

    @Test
    public void seedsEveryDefaultTheme() {
        for (String theme : DataSeeder.DEFAULT_THEMES) {
            assertNotNull(themeRepository.findThemeByNameAndAccountUsername(theme, Account.SYSTEM_USERNAME), theme);
        }
    }

    @Test
    public void seedingTwiceCreatesNoDuplicates() {
        dataSeeder.run(null);

        assertEquals(1, accountRepository.count());
        assertEquals(DataSeeder.DEFAULT_THEMES.size(), themeRepository.count());
    }

    @Test
    public void withoutAConfiguredPasswordTheSystemPasswordIsReplacedByARandomOne() {
        new DataSeeder(accountRepository, themeRepository, databaseUtil, passwordEncoder, "").run(null);

        Account system = accountRepository.findAccountByUsername(Account.SYSTEM_USERNAME);
        assertFalse(passwordEncoder.matches(SYSTEM_PASSWORD, system.getPassword()));
        assertFalse(passwordEncoder.matches("", system.getPassword()));
    }

    @Test
    public void devSeederIsOffWithoutTheDevProfile() {
        assertNull(applicationContext.getBeanProvider(DevDataSeeder.class).getIfAvailable());
    }
}
