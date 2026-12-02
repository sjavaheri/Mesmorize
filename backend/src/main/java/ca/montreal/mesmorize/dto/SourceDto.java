package ca.montreal.mesmorize.dto;

import ca.montreal.mesmorize.model.Source;

/**
 * Data Transfer Object for a Source. In requests, the id is ignored: a source is matched by its title.
 *
 * @param id the source's id
 * @param title the source's unique title
 * @param description what the source is
 * @param author who wrote the source
 */
public record SourceDto(String id, String title, String description, String author) {

    /**
     * Converts a Source to a SourceDto
     *
     * @param source the source, or null
     * @return the dto, or null if the source is null
     */
    public static SourceDto from(Source source) {
        if (source == null) {
            return null;
        }
        return new SourceDto(source.getId(), source.getTitle(), source.getDescription(), source.getAuthor());
    }
}
