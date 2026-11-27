package at.findme.item;

import jakarta.validation.constraints.Size;

/** Anlegen und Bearbeiten eines Gegenstands. Beim Bearbeiten werden nur gesetzte Felder übernommen. */
public record ItemRequest(
        String itemType,
        @Size(max = 40) String categoryCode,
        @Size(max = 120) String name,
        @Size(max = 2000) String description,
        @Size(max = 120) String serialNumber,
        @Size(max = 1000) String greetingText,
        @Size(max = 200) String finderReward,
        Boolean active,
        ItemDto.Visibility visibility,
        @Size(max = 60) String qrLabel) {
}
