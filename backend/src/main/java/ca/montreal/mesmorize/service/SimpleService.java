package ca.montreal.mesmorize.service;

import java.util.ArrayList;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import ca.montreal.mesmorize.dao.AccountRepository;
import ca.montreal.mesmorize.dao.ThemeRepository;
import ca.montreal.mesmorize.exception.GlobalException;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.model.Theme;
import ca.montreal.mesmorize.util.DatabaseUtil;
import jakarta.transaction.Transactional;

/**
 * Service Class for very simple short methods
 * Includes Theme Class Services
 */
@Service
public class SimpleService {
    
    @Autowired
    ThemeRepository themeRepository;

    @Autowired 
    DatabaseUtil databaseUtil;

    @Autowired
    AccountRepository accountRepository;

    /**
     * Method to create a theme
     *
     * @param name of the theme
     * @param username of the account creating the theme
     * @return the {@link Theme} object
     * @throws GlobalException 400 if the name is blank, 409 if the user or the default themes already have a theme
     *     with this name
     * @author Shidan Javaheri
     */
    @Transactional
    public Theme createTheme(String name, String username) {

        // check if name is blank
        if (name == null || name.isBlank()) {
            throw new GlobalException(HttpStatus.BAD_REQUEST, "The theme name cannot be blank");
        }

        // check if a theme of the user or a default theme has this name
        if (themeRepository.findThemeByNameAndAccountUsername(name, username) != null
                || themeRepository.findThemeByNameAndAccountUsername(name, Account.SYSTEM_USERNAME) != null) {
            throw new GlobalException(HttpStatus.CONFLICT, "A Theme with this name already exists");
        }

        return databaseUtil.createAndSaveTheme(name, accountRepository.findAccountByUsername(username));
    }

    /**
     * Method to return the user's own and the default themes, optionally only those whose name starts with a prefix
     *
     * @param name optional prefix of the theme names, ignoring case. Null or blank returns every theme
     * @param username
     * @return an array list of {@link Theme} objects, which is empty if none match
     * @author Shidan Javaheri
     */
    @Transactional
    public ArrayList<Theme> getThemes(String name, String username) {
        if (name == null || name.isBlank()) {
            return themeRepository.findThemeByAccountUsernameOrAccountUsername(username, Account.SYSTEM_USERNAME);
        }
        return themeRepository.findThemeByNameStartingWithIgnoreCaseAndAccountUsernameOrAccountUsername(
                name, username, Account.SYSTEM_USERNAME);
    }
}
