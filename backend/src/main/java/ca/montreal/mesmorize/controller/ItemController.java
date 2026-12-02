package ca.montreal.mesmorize.controller;

import java.util.ArrayList;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ca.montreal.mesmorize.dto.FilterDto;
import ca.montreal.mesmorize.dto.ItemDto;
import ca.montreal.mesmorize.dto.ItemRequestDto;
import ca.montreal.mesmorize.exception.GlobalException;
import ca.montreal.mesmorize.model.Item;
import ca.montreal.mesmorize.service.ItemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * API endpoints for all Item related methods
 */

@RestController
@RequestMapping({ "api/item" })
@Tag(name = "Item API", description = "API endpoints for all Item related methods")
public class ItemController {

    @Autowired
    ItemService itemService;

    /**
     * Endpoint to create an item for the logged in user
     *
     * @param itemRequestDto the item's fields. Themes are given by id and must be the user's own or default themes. An
     *     existing source is matched by its title, otherwise a new one is created
     * @return a response entity with HTTP status created and the item dto
     * @throws GlobalException 400 if a field is missing or invalid, 404 if a theme doesn't exist or belongs to another
     *     user, 409 if the user already has an item with this name
     * @author Shidan Javaheri
     */
    @PostMapping
    @PreAuthorize("hasAuthority('User')")
    @Operation(summary = "Create an Item to Memorize", description = "Endpoint to create an Item to Memorize")
    @ApiResponse(responseCode = "201", description = "Returns the Item Dto")
    @ApiResponse(responseCode = "400", description = "A field is missing or invalid")
    @ApiResponse(responseCode = "404", description = "A theme doesn't exist or belongs to another user")
    @ApiResponse(responseCode = "409", description = "The user already has an item with this name")
    public ResponseEntity<ItemDto> createItem(@RequestBody ItemRequestDto itemRequestDto) {
        if (itemRequestDto == null) {
            throw new GlobalException(HttpStatus.BAD_REQUEST, "The item dto is null");
        }

        // get the username of the logged in user
        String username = SecurityContextHolder.getContext().getAuthentication().getName();

        Item item = itemService.createItem(
                itemRequestDto.getName(),
                itemRequestDto.getWords(),
                itemRequestDto.getItemType(),
                itemRequestDto.isFavorite(),
                itemRequestDto.isLearnt(),
                itemRequestDto.getThemeIds(),
                itemRequestDto.getLanguage(),
                itemRequestDto.getChords(),
                itemRequestDto.getSource(),
                username);

        return new ResponseEntity<ItemDto>(new ItemDto(item), HttpStatus.CREATED);
    }

    /**
     * Endpoint to search the logged in user's items. Every filter field is optional.
     *
     * @param filterDto the filters to apply
     * @return the matching items, least recently revised first. An empty list if none match
     * @author Shidan Javaheri
     */
    @PostMapping("/search")
    @PreAuthorize("hasAuthority('User')")
    @Operation(
            summary = "The Search Endpoint for Items",
            description = "Endpoint to search and filter all of the items linked to an account")
    @ApiResponse(
            responseCode = "200",
            description = "A list of Item Dtos matching the criteria of the filter, which is empty if none match")
    public ResponseEntity<ArrayList<ItemDto>> filterItems(@RequestBody FilterDto filterDto) {
        if (filterDto == null) {
            throw new GlobalException(HttpStatus.BAD_REQUEST, "The filter dto is null");
        }

        String username = SecurityContextHolder.getContext().getAuthentication().getName();

        ArrayList<Item> items = itemService.filterItems(
                filterDto.getName(),
                filterDto.getItemType(),
                filterDto.getThemeName(),
                filterDto.getWords(),
                filterDto.getFavorite(),
                filterDto.getLanguage(),
                username);

        ArrayList<ItemDto> itemDtos = new ArrayList<ItemDto>();
        for (Item item : items) {
            itemDtos.add(new ItemDto(item));
        }
        return new ResponseEntity<ArrayList<ItemDto>>(itemDtos, HttpStatus.OK);
    }

    /**
     * Endpoint to be recommended one of the logged in user's items to practice
     *
     * @param filterDto optional filters on theme, item type, favorite and language. The name and words are ignored
     * @return one of the least recently revised items matching the filters
     * @throws GlobalException 404 if no items match the filters
     * @author Shidan Javaheri
     */
    @PostMapping({"/recommend"})
    @PreAuthorize("hasAuthority('User')")
    @Operation(summary = "Recommend an Item to Practice", description = "Endpoint to be recommended an item to practice")
    @ApiResponse(responseCode = "200", description = "Returns the single recommended Item")
    @ApiResponse(responseCode = "404", description = "No items match the filters")
    public ResponseEntity<ItemDto> recommendItem(@RequestBody FilterDto filterDto) {
        if (filterDto == null) {
            throw new GlobalException(HttpStatus.BAD_REQUEST, "The filter dto is null");
        }

        String username = SecurityContextHolder.getContext().getAuthentication().getName();

        Item item = itemService.recommendItem(
                username,
                filterDto.getThemeName(),
                filterDto.getItemType(),
                filterDto.getFavorite(),
                filterDto.getLanguage());

        return new ResponseEntity<ItemDto>(new ItemDto(item), HttpStatus.OK);
    }

    /**
     * Endpoint to record that the logged in user practiced one of their items
     *
     * @param itemId the id of the item
     * @return the updated item
     * @throws GlobalException 404 if the item doesn't exist or belongs to another user
     * @author Shidan Javaheri
     */
    @PutMapping("/recommend")
    @PreAuthorize("hasAuthority('User')")
    @Operation(
            summary = "Confirm the Practice of an Item",
            description = "Endpoint to indicate that an item has been revisited or practiced after being recommended")
    @ApiResponse(responseCode = "200", description = "Returns the updated Item")
    @ApiResponse(responseCode = "404", description = "The item doesn't exist or belongs to another user")
    public ResponseEntity<ItemDto> practiceItem(@RequestParam String itemId) {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();

        Item item = itemService.practiceItem(itemId, username);

        return new ResponseEntity<ItemDto>(new ItemDto(item), HttpStatus.OK);
    }
}
