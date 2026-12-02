package ca.montreal.mesmorize.configuration;

import ca.montreal.mesmorize.dao.AccountRepository;
import ca.montreal.mesmorize.dao.ThemeRepository;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.util.DatabaseUtil;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Seeds the data every environment needs at startup: the system account and the default themes it owns. Running it
 * again changes nothing except the system account's password.
 */
@Component
public class DataSeeder implements ApplicationRunner {

    /** Themes owned by the system account, which every user can link items to */
    public static final List<String> DEFAULT_THEMES = List.of(
            "Aid and Assistance",
            "Children",
            "Detachment",
            "Youth",
            "Joy",
            "Love",
            "Prayer",
            "Tests and Difficulties",
            "Consultation",
            "Praise and Gratitude");

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final AccountRepository accountRepository;
    private final ThemeRepository themeRepository;
    private final DatabaseUtil databaseUtil;
    private final PasswordEncoder passwordEncoder;
    private final String systemPassword;

    /**
     * @param systemPassword the system account's password, from {@code mesmorize.system-account.password} or the
     *     {@code MESMORIZE_SYSTEM_ACCOUNT_PASSWORD} environment variable. If blank, a random password is used, so
     *     nobody can log in as the system account
     */
    public DataSeeder(
            AccountRepository accountRepository,
            ThemeRepository themeRepository,
            DatabaseUtil databaseUtil,
            PasswordEncoder passwordEncoder,
            @Value("${mesmorize.system-account.password:}") String systemPassword) {
        this.accountRepository = accountRepository;
        this.themeRepository = themeRepository;
        this.databaseUtil = databaseUtil;
        this.passwordEncoder = passwordEncoder;
        this.systemPassword = systemPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        Account systemAccount = seedSystemAccount();
        for (String theme : DEFAULT_THEMES) {
            if (themeRepository.findThemeByNameAndAccountUsername(theme, Account.SYSTEM_USERNAME) == null) {
                databaseUtil.createAndSaveTheme(theme, systemAccount);
            }
        }
    }

    /**
     * Creates the system account, or resets its password if it exists, so a password that was set before (or
     * committed to the repository in the past) stops working.
     */
    private Account seedSystemAccount() {
        String password = systemPassword.isBlank() ? randomPassword() : systemPassword;

        Account account = accountRepository.findAccountByUsername(Account.SYSTEM_USERNAME);
        if (account == null) {
            return databaseUtil.createAndSaveAccount("Server", "Local", Account.SYSTEM_USERNAME, password);
        }
        account.setPassword(passwordEncoder.encode(password));
        log.debug("Reset the password of the system account {}", Account.SYSTEM_USERNAME);
        return accountRepository.save(account);
    }

    private static String randomPassword() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
