package ca.montreal.mesmorize.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import ca.montreal.mesmorize.dao.AccountRepository;
import ca.montreal.mesmorize.dao.ItemRepository;
import ca.montreal.mesmorize.dao.SourceRepository;
import ca.montreal.mesmorize.dao.ThemeRepository;
import ca.montreal.mesmorize.dto.SourceDto;
import ca.montreal.mesmorize.exception.GlobalException;
import ca.montreal.mesmorize.model.Account;
import ca.montreal.mesmorize.model.Item;
import ca.montreal.mesmorize.model.Source;
import ca.montreal.mesmorize.model.Theme;
import ca.montreal.mesmorize.model.Item.ItemType;
import ca.montreal.mesmorize.util.DatabaseUtil;
import jakarta.transaction.Transactional;

/**
 * Service method for the item class
 */
@Service
public class ItemService {

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private DatabaseUtil databaseUtil;

    @Autowired
    private ThemeRepository themeRepository;

    @Autowired
    private SourceRepository sourceRepository;

    @Autowired
    private AccountRepository accountRepository;

    /** Languages an item can be in */
    public static final Set<String> SUPPORTED_LANGUAGES = Set.of("English", "French", "Other");

    /**
     * Method to create an item
     *
     * @param name the item's name, unique among the user's items, at most 100 characters
     * @param words
     * @param itemType
     * @param favorite
     * @param learnt
     * @param themeIds optional ids of themes, each one the user's own or a default theme
     * @param language one of {@link #SUPPORTED_LANGUAGES}
     * @param chords at most 100 characters
     * @param source optional. An existing source with the same title is reused, otherwise a new one is created
     * @param username the logged in user
     * @return an {@link Item} object
     * @throws GlobalException 400 if a field is missing or invalid, 404 if a theme doesn't exist or belongs to another
     *     user, 409 if the user already has an item with this name
     * @author Shidan Javaheri
     */
    @Transactional
    public Item createItem(
            String name,
            String words,
            ItemType itemType,
            boolean favorite,
            boolean learnt,
            Set<String> themeIds,
            String language,
            String chords,
            SourceDto source,
            String username) {

        // validate the input before touching the database
        if (name == null || words == null || itemType == null || username == null || language == null
                || chords == null) {
            throw new GlobalException(HttpStatus.BAD_REQUEST, "One or more input fields are null");
        }
        if (name.isBlank()) {
            throw new GlobalException(HttpStatus.BAD_REQUEST, "Item name cannot be blank");
        }
        if (name.length() > 100) {
            throw new GlobalException(HttpStatus.BAD_REQUEST, "Item name cannot be more than 100 characters");
        }
        if (!SUPPORTED_LANGUAGES.contains(language)) {
            throw new GlobalException(
                    HttpStatus.BAD_REQUEST, "Currently, the only supported languages are English, French and Other");
        }
        if (chords.length() > 100) {
            throw new GlobalException(HttpStatus.BAD_REQUEST, "Item chords cannot be more than 100 characters");
        }
        if (source != null && (source.title() == null || source.title().isBlank())) {
            throw new GlobalException(HttpStatus.BAD_REQUEST, "A source needs a title");
        }

        // make sure account doesn't already have another item of same name
        if (itemRepository.findItemByNameAndAccountUsername(name, username) != null) {
            throw new GlobalException(HttpStatus.CONFLICT, "An Item with this name already exists");
        }

        // get themes: only the user's own themes and the default themes can be used
        Set<Theme> themes = new HashSet<Theme>();
        if (themeIds != null) {
            for (String themeId : themeIds) {
                Theme theme = themeRepository.findThemeById(themeId);
                if (theme == null || !isVisibleTo(theme, username)) {
                    throw new GlobalException(HttpStatus.NOT_FOUND, "Theme with id " + themeId + " does not exist");
                }
                themes.add(theme);
            }
        }

        // reuse the saved source with this title, or create one
        Source itemSource = null;
        if (source != null) {
            itemSource = sourceRepository.findSourceByTitle(source.title());
            if (itemSource == null) {
                if (source.description() == null || source.author() == null) {
                    throw new GlobalException(
                            HttpStatus.BAD_REQUEST, "A new source needs a title, a description and an author");
                }
                itemSource = databaseUtil.createAndSaveSource(source.title(), source.description(), source.author());
            }
        }

        return databaseUtil.createAndSaveItem(
                name,
                words,
                itemType,
                favorite,
                learnt,
                accountRepository.findAccountByUsername(username),
                themes,
                null,
                language,
                chords,
                0,
                itemSource);
    }

    /** A theme is visible to a user if they own it or it is a default theme. */
    private static boolean isVisibleTo(Theme theme, String username) {
        String owner = theme.getAccount().getUsername();
        return owner.equals(username) || owner.equals(Account.SYSTEM_USERNAME);
    }

    /**
     * Filter items in the database. Name, Itemtype, Theme, Words and Boolean are
     * optional
     * 
     * @param name
     * @param itemType
     * @param themeName
     * @param words
     * @param favorite
     * @param language
     * @param username
     * @return an array list with {@link Item} objects, least recently revised first. Empty if none match
     * @author Shidan Javaheri
     */
    @Transactional
    public ArrayList<Item> filterItems(String name, ItemType itemType, String themeName, String words, Boolean favorite, String language, 
            String username) {

        ArrayList<Item> items = new ArrayList<Item>();

        // depending on which feilds are present, call the right function

        // null name
        if (name == null) {
            // not null itemtype
            if (itemType != null) {
                if (words == null) {
                    items = itemRepository.findItemByAccountUsernameAndItemType(username, itemType);
                } else {
                    items = itemRepository.findItemByAccountUsernameAndItemTypeAndWordsContainingIgnoreCase(username,
                            itemType, words);
                }
                // null itemtype
            } else {
                if (words == null) {
                    items = itemRepository.findItemByAccountUsername(username);
                } else {
                    items = itemRepository.findItemByAccountUsernameAndWordsContainingIgnoreCase(username, words);
                }
            }
            // not null name
        } else {
            // not null itemtype
            if (itemType != null) {
                if (words == null) {
                    items = itemRepository.findItemByAccountUsernameAndItemTypeAndNameStartingWithIgnoreCase(username,
                            itemType, name);
                } else {
                    items = itemRepository
                            .findItemByAccountUsernameAndItemTypeAndNameStartingWithIgnoreCaseAndWordsContainingIgnoreCase(
                                    username, itemType, name, words);
                }
                // null itemtype
            } else {
                if (words == null) {
                    items = itemRepository.findItemByAccountUsernameAndNameStartingWithIgnoreCase(username, name);
                } else {
                    items = itemRepository
                            .findItemByAccountUsernameAndNameStartingWithIgnoreCaseAndWordsContainingIgnoreCase(
                                    username, name, words);
                }
            }
        }

        // if theme is present, filter items by theme
        if (themeName != null) {
            ArrayList<Item> filteredItems = new ArrayList<Item>();
            for (Item item : items) {
                if (hasTheme(item, themeName)) {
                    filteredItems.add(item);
                }
            }
            items = filteredItems;
        }

        // if favorite is present, filter items by favorite
        if (favorite != null) {
            ArrayList<Item> filteredItems = new ArrayList<Item>();
            for (Item item : items) {
                if (item.isFavorite() == favorite) {
                    filteredItems.add(item);
                }
            }
            items = filteredItems;
        }

        // if language is present, filter items by language
        if (language != null) {
            ArrayList<Item> filteredItems = new ArrayList<Item>();
            for (Item item : items) {
                if (item.getLanguage().equalsIgnoreCase(language)) {
                    filteredItems.add(item);
                }
            }
            items = filteredItems;
        }

        // sort items by oldest revisited time (first item in the list is the oldest)
        Collections.sort(items, new Comparator<Item>() {
            @Override
            public int compare(Item item1, Item item2) {
                Date date1 = item1.getDateLastRevised();
                Date date2 = item2.getDateLastRevised();
                return date1.compareTo(date2);

            }
        });

        return items;
    }

    /**
     * Method to be recommended an item based on what you haven't said in the
     * longest time
     * 
     * @param username
     * @param themeName
     * @param itemType
     * @param favorite
     * @param language
     * @return an {@link Item} object
     * @throws GlobalException 404 if no items match the filters
     * @author Shidan Javaheri
     */
    @Transactional
    public Item recommendItem(String username, String themeName, ItemType itemType, Boolean favorite, String language) {

        // find all items this user has
        ArrayList<Item> items = itemRepository.findItemByAccountUsername(username);
        ArrayList<Item> filteredItems = new ArrayList<Item>();

        // recommend by theme
        if (themeName != null) {
            for (Item item : items) {
                if (hasTheme(item, themeName)) {
                    filteredItems.add(item);
                }
            }
        } else { 
            filteredItems = items;
        }

        // reccomend by itemType
        if (itemType != null) {
            ArrayList<Item> temp = new ArrayList<Item>();
            for (Item item : filteredItems) {
                if (item.getItemType().equals(itemType)) {
                    temp.add(item);
                }
            }
            filteredItems = temp;
        }

        // recommend by favorite 
        if (favorite != null) {
            ArrayList<Item> temp = new ArrayList<Item>(); 
            for (Item item : filteredItems){
                if (favorite.equals(Boolean.valueOf(item.isFavorite()))){
                    temp.add(item);
                }
            }
            filteredItems = temp; 
        }

        // recommend by language
        if (language != null) {
            ArrayList<Item> temp = new ArrayList<Item>(); 
            for (Item item : filteredItems){
                if (language.equalsIgnoreCase(item.getLanguage())){
                    temp.add(item);
                }
            }
            filteredItems = temp; 
        }

        // sort items by oldest revisited time (last item in the list is the oldest)
        Collections.sort(filteredItems, new Comparator<Item>() {
            @Override
            public int compare(Item item1, Item item2) {
                Date date1 = item1.getDateLastRevised();
                Date date2 = item2.getDateLastRevised();
                return date2.compareTo(date1);

            }
        });

        ArrayList<Item> oldItems = new ArrayList<Item>();
        // based on list size, select a pool of oldest items
        int poolSize = 0;
        if (filteredItems.size() <= 2) { 
            poolSize = 1; 
        } else if (filteredItems.size() <= 5) { 
            poolSize = 2; 
        } else if (filteredItems.size() <= 10) { 
            poolSize = 3;
        } else if (filteredItems.size() <= 20) {
            poolSize = 5; 
        } else if (filteredItems.size() <= 50) {
            poolSize = 8; 
        } else if (filteredItems.size() <= 100) {
            poolSize = 10; 
        } else { 
            poolSize = 13;
        }

        // check to make sure Items matched criteria
        if (filteredItems.isEmpty()) {
            throw new GlobalException(HttpStatus.NOT_FOUND, "No items match the given criteria");
        }
        // add the items to the pool
        for (int i = 0; i < poolSize; i++) {
            oldItems.add(filteredItems.get(filteredItems.size() - 1 - i));
        }
        // randomize the items in the pool
        Collections.shuffle(oldItems, new SecureRandom());

        return oldItems.get(poolSize - 1);
    }

    /** Whether one of the item's themes has this name, ignoring case. */
    private static boolean hasTheme(Item item, String themeName) {
        if (item.getThemes() == null) {
            return false;
        }
        for (Theme theme : item.getThemes()) {
            if (theme.getName().equalsIgnoreCase(themeName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Record that a user practiced one of their items
     *
     * @param itemId the id of the item
     * @param username the logged in user
     * @return the updated {@link Item}
     * @throws GlobalException 404 if the item doesn't exist or belongs to another user
     * @author Shidan Javaheri
     */
    @Transactional
    public Item practiceItem(String itemId, String username) {
        // another user's item is reported as missing, so its id reveals nothing
        Item item = itemRepository.findById(itemId).orElse(null);
        if (item == null || !item.getAccount().getUsername().equals(username)) {
            throw new GlobalException(HttpStatus.NOT_FOUND, "The requested Item does not exist");
        }

        // update characteristics to show it has been practiced
        item.setSecretTimesPracticed(item.getSecretTimesPracticed() + 1);
        item.setDateLastRevised(Date.from(Instant.now()));
        itemRepository.save(item);
        return item;
    }

}
