package at.findme.conversation;

import java.time.Instant;
import java.util.List;

/** Datentransferobjekte des Nachrichtensystems. */
public final class ConversationDtos {

    private ConversationDtos() {
    }

    public record MessageDto(Long id, String sender, String body, Double latitude, Double longitude, Integer accuracy,
                             List<Long> attachmentIds, Instant createdAt, boolean own) {
    }

    public record ShareDto(Long id, String party, String name, String email, String phone, Instant createdAt,
                           boolean own) {
    }

    public record ConversationView(Long id, String publicId, String status, String closedBy, Long itemId,
                                   String itemName, String itemType, String foundLocation, Instant createdAt,
                                   Instant lastActivityAt, boolean blockedByMe, boolean blockedByOther,
                                   boolean canWrite, List<MessageDto> messages, List<ShareDto> shares,
                                   String finderEmail, boolean finderEmailVerified, long unread) {
    }

    public record ConversationSummary(Long id, String publicId, Long itemId, String itemName, String itemType,
                                      String status, Instant createdAt, Instant lastActivityAt, long unread,
                                      String lastMessagePreview, String lastSender) {
    }
}
