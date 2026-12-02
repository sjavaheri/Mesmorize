package ca.montreal.mesmorize.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ca.montreal.mesmorize.dao.AccountRepository;
import ca.montreal.mesmorize.dao.ThemeRepository;
import ca.montreal.mesmorize.exception.GlobalException;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.model.Theme;
import ca.montreal.mesmorize.util.DatabaseUtil;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/**
 * Tests for the theme methods of the Simple Service
 */
@ExtendWith(MockitoExtension.class)
public class SimpleServiceTests {

    private static final String USERNAME = "user@mail.com";

    @Mock
    private ThemeRepository themeRepository;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private DatabaseUtil databaseUtil;

    @InjectMocks
    private SimpleService simpleService;

    @Test
    public void getThemesReturnsAnEmptyListWhenNothingMatches() {
        when(themeRepository.findThemeByNameStartingWithIgnoreCaseAndAccountUsernameOrAccountUsername(
                        "Zzz", USERNAME, Account.SYSTEM_USERNAME))
                .thenReturn(new ArrayList<>());

        ArrayList<Theme> themes = simpleService.getThemes("Zzz", USERNAME);

        assertTrue(themes.isEmpty());
    }

    @Test
    public void getThemesWithoutANameReturnsEveryVisibleTheme() {
        ArrayList<Theme> visible = new ArrayList<>();
        visible.add(new Theme());
        when(themeRepository.findThemeByAccountUsernameOrAccountUsername(USERNAME, Account.SYSTEM_USERNAME))
                .thenReturn(visible);

        assertEquals(visible, simpleService.getThemes(null, USERNAME));
        assertEquals(visible, simpleService.getThemes("  ", USERNAME));
    }

    @Test
    public void createThemeFailsWhenNameIsNull() {
        GlobalException exception =
                assertThrows(GlobalException.class, () -> simpleService.createTheme(null, USERNAME));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        verifyNoInteractions(themeRepository, databaseUtil);
    }

    @Test
    public void createThemeFailsWhenTheUserHasThatTheme() {
        when(themeRepository.findThemeByNameAndAccountUsername("Joy", USERNAME)).thenReturn(new Theme());

        GlobalException exception =
                assertThrows(GlobalException.class, () -> simpleService.createTheme("Joy", USERNAME));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verifyNoInteractions(databaseUtil);
    }

    @Test
    public void createThemeFailsWhenADefaultThemeHasThatName() {
        when(themeRepository.findThemeByNameAndAccountUsername("Joy", USERNAME)).thenReturn(null);
        when(themeRepository.findThemeByNameAndAccountUsername("Joy", Account.SYSTEM_USERNAME))
                .thenReturn(new Theme());

        GlobalException exception =
                assertThrows(GlobalException.class, () -> simpleService.createTheme("Joy", USERNAME));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verifyNoInteractions(databaseUtil);
    }
}
