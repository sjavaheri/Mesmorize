package ca.montreal.mesmorize.dto;

import java.util.Set;

import ca.montreal.mesmorize.model.Item.ItemType;

/**
 * Data Transfer Object for creating or updating an item
 */
public class ItemRequestDto {

    private String name;
    private String words;
    private ItemType itemType;
    // optional in requests: a missing value means false
    private Boolean favorite;
    private Boolean learnt;
    private Set<String> themeIds;
    private SourceDto source;
    private String language;
    private String chords;

    /**
     * Null constructor
     */

    public ItemRequestDto() {
    }

    /**
     * All attributes constructor
     * 
     * @param name
     * @param words
     * @param itemType
     * @param favorite
     * @param learnt
     * @param themeIds
     * @param source
     * @param language
     * @param chords
     */
    public ItemRequestDto(String name, String words, ItemType itemType, Boolean favorite, Boolean learnt,
            Set<String> themeIds, SourceDto source, String language, String chords) {
        this.name = name;
        this.words = words;
        this.itemType = itemType;
        this.favorite = favorite;
        this.learnt = learnt;
        this.themeIds = themeIds;
        this.source = source;
        this.language = language;
        this.chords = chords;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getWords() {
        return words;
    }

    public void setWords(String words) {
        this.words = words;
    }

    public ItemType getItemType() {
        return itemType;
    }

    public void setItemType(ItemType itemType) {
        this.itemType = itemType;
    }

    public boolean isFavorite() {
        return Boolean.TRUE.equals(favorite);
    }

    public void setFavorite(Boolean favorite) {
        this.favorite = favorite;
    }

    public boolean isLearnt() {
        return Boolean.TRUE.equals(learnt);
    }

    public void setLearnt(Boolean learnt) {
        this.learnt = learnt;
    }

    public Set<String> getThemeIds() {
        return themeIds;
    }

    public void setThemeIds(Set<String> themeIds) {
        this.themeIds = themeIds;
    }

    public SourceDto getSource() {
        return source;
    }

    public void setSource(SourceDto source) {
        this.source = source;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getChords() {
        return chords;
    }

    public void setChords(String chords) {
        this.chords = chords;
    }

}
