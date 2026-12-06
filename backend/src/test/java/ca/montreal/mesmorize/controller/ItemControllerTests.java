package ca.montreal.mesmorize.controller;

import static ca.montreal.mesmorize.util.CsrfTestUtil.csrfToken;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ca.montreal.mesmorize.dao.ItemRepository;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.model.Item;
import ca.montreal.mesmorize.model.Item.ItemType;
import ca.montreal.mesmorize.model.Source;
import ca.montreal.mesmorize.model.Theme;
import ca.montreal.mesmorize.util.DatabaseUtil;
import java.util.HashSet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Tests for the Item API, through the whole stack against the database
 */
@SpringBootTest
@AutoConfigureMockMvc
public class ItemControllerTests {

    private static final String OWNER = "owner@mail.com";
    private static final String OTHER_USER = "other@mail.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DatabaseUtil databaseUtil;

    @Autowired
    private ItemRepository itemRepository;

    private Account owner;
    private Account otherUser;

    @BeforeEach
    public void setup() {
        databaseUtil.clearDatabase();
        owner = databaseUtil.createAndSaveAccount("Owner", "User", OWNER, "Password01");
        otherUser = databaseUtil.createAndSaveAccount("Other", "User", OTHER_USER, "Password01");
    }

    @AfterEach
    public void clearDatabase() {
        databaseUtil.clearDatabase();
    }

    /** Logged in as the given user with the User authority, and sending a CSRF token, like a browser */
    private static RequestPostProcessor loggedIn(String username) {
        return request -> csrfToken().postProcessRequest(
                user(username).authorities(new SimpleGrantedAuthority("User")).postProcessRequest(request));
    }

    private Item saveItem(Account account, String name) {
        return databaseUtil.createAndSaveItem(
                name, "Some words", ItemType.Prayer, false, false, account, new HashSet<>(), null, "English", "", 0,
                null);
    }

    @Test
    public void recommendReturnsADtoWithoutTheAccount() throws Exception {
        Item item = saveItem(owner, "Morning Prayer");

        mockMvc.perform(post("/api/item/recommend")
                        .with(loggedIn(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(item.getId()))
                .andExpect(jsonPath("$.username").value(OWNER))
                .andExpect(jsonPath("$.account").doesNotExist())
                .andExpect(content().string(not(containsString("password"))))
                .andExpect(content().string(not(containsString(owner.getPassword()))));
    }

    @Test
    public void recommendWithNoItemsIsNotFound() throws Exception {
        mockMvc.perform(post("/api/item/recommend")
                        .with(loggedIn(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    public void practiceReturnsTheUpdatedItemAsADto() throws Exception {
        Item item = saveItem(owner, "Morning Prayer");

        mockMvc.perform(put("/api/item/recommend").with(loggedIn(OWNER)).param("itemId", item.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(item.getId()))
                .andExpect(jsonPath("$.secretTimesPracticed").value(1))
                .andExpect(jsonPath("$.account").doesNotExist())
                .andExpect(content().string(not(containsString(owner.getPassword()))));
    }

    @Test
    public void practicingAnotherUsersItemIsNotFound() throws Exception {
        Item item = saveItem(otherUser, "Their Prayer");

        mockMvc.perform(put("/api/item/recommend").with(loggedIn(OWNER)).param("itemId", item.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    public void searchWithNoMatchesReturnsAnEmptyList() throws Exception {
        mockMvc.perform(post("/api/item/search")
                        .with(loggedIn(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Nothing\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    public void createItemReusesAnExistingSource() throws Exception {
        Source source = databaseUtil.createAndSaveSource("Book 1", "Reflections", "Ruhi Institute");
        String body = """
                {"name": "Quote", "words": "Some words", "itemType": "Quote", "language": "English", "chords": "",
                 "source": {"title": "Book 1"}}
                """;

        mockMvc.perform(post("/api/item")
                        .with(loggedIn(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source.id").value(source.getId()))
                .andExpect(jsonPath("$.source.author").value("Ruhi Institute"));
    }

    @Test
    public void createItemCreatesANewSource() throws Exception {
        String body = """
                {"name": "Quote", "words": "Some words", "itemType": "Quote", "language": "English", "chords": "",
                 "source": {"title": "Book 2", "description": "Arising to Serve", "author": "Ruhi Institute"}}
                """;

        mockMvc.perform(post("/api/item")
                        .with(loggedIn(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source.id").isNotEmpty())
                .andExpect(jsonPath("$.source.title").value("Book 2"));
    }

    @Test
    public void createItemCanUseADefaultTheme() throws Exception {
        Account system = databaseUtil.createAndSaveAccount("Server", "Local", Account.SYSTEM_USERNAME, "Password01");
        Theme defaultTheme = databaseUtil.createAndSaveTheme("Joy", system);
        String body = """
                {"name": "Song", "words": "Some words", "itemType": "Song", "language": "English", "chords": "C G",
                 "themeIds": ["%s"]}
                """.formatted(defaultTheme.getId());

        mockMvc.perform(post("/api/item")
                        .with(loggedIn(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.themeIds[0]").value(defaultTheme.getId()));
    }

    @Test
    public void createItemCannotUseAnotherUsersTheme() throws Exception {
        Theme theirTheme = databaseUtil.createAndSaveTheme("Private", otherUser);
        String body = """
                {"name": "Song", "words": "Some words", "itemType": "Song", "language": "English", "chords": "C G",
                 "themeIds": ["%s"]}
                """.formatted(theirTheme.getId());

        mockMvc.perform(post("/api/item")
                        .with(loggedIn(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound());
        assertNoItems();
    }

    @Test
    public void createItemWithoutLanguageIsBadRequest() throws Exception {
        String body = """
                {"name": "Song", "words": "Some words", "itemType": "Song", "chords": "C G"}
                """;

        mockMvc.perform(post("/api/item")
                        .with(loggedIn(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("One or more input fields are null"));
        assertNoItems();
    }

    private void assertNoItems() {
        assertEquals(0, itemRepository.count());
    }
}
