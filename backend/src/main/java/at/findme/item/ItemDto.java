package at.findme.item;

import java.time.Instant;
import java.util.List;

import at.findme.qr.QrDto;

/** Gegenstand aus Sicht des Eigentümers. */
public record ItemDto(Long id, String itemType, String categoryCode, String name, String description,
                      String serialNumber, String greetingText, String finderReward, String lostStatus,
                      Instant lostSince, Instant returnedAt, boolean active, Visibility visibility, boolean hasPhoto,
                      Instant createdAt, Instant updatedAt, List<QrDto> qrCodes, long unreadMessages,
                      long openConversations) {

    /** Öffentliche Sichtbarkeit der einzelnen Angaben (Kap. 5.2). */
    public record Visibility(boolean name, boolean description, boolean photo, boolean category, boolean reward,
                             boolean lostStatus) {
    }
}
