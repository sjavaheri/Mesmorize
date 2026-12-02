package ca.montreal.mesmorize.configuration;

import ca.montreal.mesmorize.dao.AccountRepository;
import ca.montreal.mesmorize.dao.ThemeRepository;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.util.DatabaseUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Seeds a local development account and its own theme. Only runs with the {@code dev} profile, and only if
 * {@code mesmorize.dev-account.password} is set.
 */
@Component
@Profile("dev")
public class DevDataSeeder implements ApplicationRunner {

    /** Username of the development account */
    public static final String DEV_USERNAME = "dev@local.com";

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    private final AccountRepository accountRepository;
    private final ThemeRepository themeRepository;
    private final DatabaseUtil databaseUtil;
    private final String devPassword;

    public DevDataSeeder(
            AccountRepository accountRepository,
            ThemeRepository themeRepository,
            DatabaseUtil databaseUtil,
            @Value("${mesmorize.dev-account.password:}") String devPassword) {
        this.accountRepository = accountRepository;
        this.themeRepository = themeRepository;
        this.databaseUtil = databaseUtil;
        this.devPassword = devPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (devPassword.isBlank()) {
            log.warn("The dev profile is active but mesmorize.dev-account.password is not set, so no dev account was"
                    + " created");
            return;
        }

        Account account = accountRepository.findAccountByUsername(DEV_USERNAME);
        if (account == null) {
            account = databaseUtil.createAndSaveAccount("Dev", "User", DEV_USERNAME, devPassword);
            log.info("Created the dev account {}", DEV_USERNAME);
        }
        if (themeRepository.findThemeByNameAndAccountUsername("Unity", DEV_USERNAME) == null) {
            databaseUtil.createAndSaveTheme("Unity", account);
        }
    }
}
