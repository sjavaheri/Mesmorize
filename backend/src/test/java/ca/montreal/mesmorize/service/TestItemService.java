package ca.montreal.mesmorize.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import ca.montreal.mesmorize.configuration.Authority;
import ca.montreal.mesmorize.dao.AccountRepository;
import ca.montreal.mesmorize.dao.ItemRepository;
import ca.montreal.mesmorize.dao.SourceRepository;
import ca.montreal.mesmorize.dao.ThemeRepository;
import ca.montreal.mesmorize.dto.SourceDto;
import ca.montreal.mesmorize.exception.GlobalException;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.model.Item;
import ca.montreal.mesmorize.model.PracticeSession;
import ca.montreal.mesmorize.model.Source;
import ca.montreal.mesmorize.model.Theme;
import ca.montreal.mesmorize.model.Item.ItemType;
import ca.montreal.mesmorize.util.DatabaseUtil;

/**
 * Tests for the Item Service
 */
@ExtendWith(MockitoExtension.class)
public class TestItemService {

    @InjectMocks
    private ItemService itemService;

    @Mock
    private DatabaseUtil databaseUtil;

    @Mock
    private ItemRepository itemRepository;

    @Mock
    private AccountRepository accountRepository;

    @Mock SourceRepository sourceRepository;

    @Mock
    private ThemeRepository themeRepository;

    // create feilds
    private Item validItem;
    private Account validAccount;
    private Set<Theme> themes;
    private Set<PracticeSession> practiceSessions;

    // set feilds
    /**
     * Setup the valid item
     * 
     * @author Shidan Javaheri
     */
    @BeforeEach
    public void setup() {

        this.themes = new HashSet<Theme>();
        this.practiceSessions = new HashSet<PracticeSession>();
        this.validAccount = new Account("Test1", "Lastname", "test1@gmail.com", "a Cool password1", Authority.User);
        this.validItem = new Item("Hello", "It's Me", Date.from(Instant.now()),Date.from(Instant.now()), ItemType.Prayer, false, true,
                validAccount, themes, practiceSessions, "English", "C G F Am", 0, null);
    }

    /**
     * Test creating a valid Item
     * @author Shidan Javaheri
     */

     @Test
     public void testCreateValidItem(){

        // setup mocks
        // no need to mock itemRepository because we want it to return null
        when(accountRepository.findAccountByUsername("test1@gmail.com")).thenAnswer((InvocationOnMock invocation) -> validAccount); 
        lenient().when(sourceRepository.findSourceByTitle(any(String.class))).thenAnswer((InvocationOnMock invocation) -> null); 
        lenient().when(databaseUtil.createAndSaveItem(any(String.class), any(String.class), any(ItemType.class), any(Boolean.class), any(Boolean.class), any(Account.class),any(), any(), any(String.class), any(String.class), any (Integer.class),any())).thenAnswer((InvocationOnMock invocation) -> validItem); 

        // call method
        Item createdItem = itemService.createItem("Hello", "It's Me", ItemType.Prayer, false, true, null,"English", "Am C F G", null,"test1@gmail.com");

        // assertions
        assertEquals(validItem.getName(), createdItem.getName());
        assertEquals(validItem.getAccount().getUsername(), createdItem.getAccount().getUsername());
        assertEquals(validItem.getWords(), createdItem.getWords());

     }

    @Test
    public void createItemFailsWhenLanguageIsNull() {
        GlobalException exception = assertThrows(GlobalException.class, () -> itemService.createItem(
                "Hello", "It's Me", ItemType.Prayer, false, true, null, null, "Am", null, "test1@gmail.com"));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        verifyNoInteractions(databaseUtil);
    }

    @Test
    public void createItemFailsWhenChordsAreNull() {
        GlobalException exception = assertThrows(GlobalException.class, () -> itemService.createItem(
                "Hello", "It's Me", ItemType.Prayer, false, true, null, "English", null, null, "test1@gmail.com"));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
    }

    @Test
    public void createItemFailsWhenLanguageIsUnsupported() {
        GlobalException exception = assertThrows(GlobalException.class, () -> itemService.createItem(
                "Hello", "It's Me", ItemType.Prayer, false, true, null, "Klingon", "Am", null, "test1@gmail.com"));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
    }

    @Test
    public void createItemFailsWhenNameIsTaken() {
        when(itemRepository.findItemByNameAndAccountUsername("Hello", "test1@gmail.com")).thenReturn(validItem);

        GlobalException exception = assertThrows(GlobalException.class, () -> itemService.createItem(
                "Hello", "It's Me", ItemType.Prayer, false, true, null, "English", "Am", null, "test1@gmail.com"));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
    }

    @Test
    public void createItemFailsWhenThemeBelongsToAnotherUser() {
        Account otherAccount = new Account("Other", "User", "other@gmail.com", "encoded", Authority.User);
        Theme otherTheme = new Theme();
        otherTheme.setName("Private");
        otherTheme.setAccount(otherAccount);
        when(themeRepository.findThemeById("theme-1")).thenReturn(otherTheme);

        GlobalException exception = assertThrows(GlobalException.class, () -> itemService.createItem(
                "Hello", "It's Me", ItemType.Prayer, false, true, Set.of("theme-1"), "English", "Am", null,
                "test1@gmail.com"));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        verifyNoInteractions(databaseUtil);
    }

    @Test
    public void createItemCanUseADefaultTheme() {
        Account systemAccount = new Account("Server", "Local", Account.SYSTEM_USERNAME, "encoded", Authority.User);
        Theme defaultTheme = new Theme();
        defaultTheme.setName("Joy");
        defaultTheme.setAccount(systemAccount);
        when(themeRepository.findThemeById("theme-1")).thenReturn(defaultTheme);
        when(accountRepository.findAccountByUsername("test1@gmail.com")).thenReturn(validAccount);
        stubCreateAndSaveItem();

        itemService.createItem(
                "Hello", "It's Me", ItemType.Prayer, false, true, Set.of("theme-1"), "English", "Am", null,
                "test1@gmail.com");

        verify(databaseUtil)
                .createAndSaveItem(
                        any(),
                        any(),
                        any(),
                        anyBoolean(),
                        anyBoolean(),
                        any(),
                        eq(Set.of(defaultTheme)),
                        any(),
                        any(),
                        any(),
                        any(),
                        any());
    }

    @Test
    public void createItemReusesAnExistingSource() {
        Source existing = new Source();
        existing.setTitle("Book 1");
        when(sourceRepository.findSourceByTitle("Book 1")).thenReturn(existing);
        when(accountRepository.findAccountByUsername("test1@gmail.com")).thenReturn(validAccount);
        stubCreateAndSaveItem();

        itemService.createItem(
                "Hello", "It's Me", ItemType.Prayer, false, true, null, "English", "Am",
                new SourceDto(null, "Book 1", null, null), "test1@gmail.com");

        // the managed source is attached, and no duplicate is created
        verify(databaseUtil)
                .createAndSaveItem(
                        any(),
                        any(),
                        any(),
                        anyBoolean(),
                        anyBoolean(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        same(existing));
        verify(databaseUtil, never()).createAndSaveSource(any(), any(), any());
    }

    @Test
    public void createItemFailsWhenNewSourceHasNoAuthor() {
        GlobalException exception = assertThrows(GlobalException.class, () -> itemService.createItem(
                "Hello", "It's Me", ItemType.Prayer, false, true, null, "English", "Am",
                new SourceDto(null, "New Book", "A description", null), "test1@gmail.com"));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        verifyNoInteractions(databaseUtil);
    }

    @Test
    public void filterItemsReturnsAnEmptyListWhenNothingMatches() {
        when(itemRepository.findItemByAccountUsername("test1@gmail.com")).thenReturn(new ArrayList<>());

        ArrayList<Item> items = itemService.filterItems(null, null, null, null, null, null, "test1@gmail.com");

        assertTrue(items.isEmpty());
    }

    @Test
    public void recommendItemFailsWhenNothingMatches() {
        when(itemRepository.findItemByAccountUsername("test1@gmail.com")).thenReturn(new ArrayList<>());

        GlobalException exception = assertThrows(
                GlobalException.class, () -> itemService.recommendItem("test1@gmail.com", null, null, null, null));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
    }

    @Test
    public void practiceItemFailsWhenItemBelongsToAnotherUser() {
        when(itemRepository.findById("item-1")).thenReturn(Optional.of(validItem));

        GlobalException exception =
                assertThrows(GlobalException.class, () -> itemService.practiceItem("item-1", "other@gmail.com"));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        verify(itemRepository, never()).save(any());
    }

    @Test
    public void practiceItemUpdatesTheItem() {
        when(itemRepository.findById("item-1")).thenReturn(Optional.of(validItem));

        Item item = itemService.practiceItem("item-1", "test1@gmail.com");

        assertEquals(1, item.getSecretTimesPracticed());
        verify(itemRepository).save(validItem);
    }

    private void stubCreateAndSaveItem() {
        when(databaseUtil.createAndSaveItem(
                        any(), any(), any(), anyBoolean(), anyBoolean(), any(), any(), any(), any(), any(), any(),
                        any()))
                .thenReturn(validItem);
    }
}
