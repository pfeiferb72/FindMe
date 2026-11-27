package at.findme.storage;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Metadaten eines gespeicherten Bildes; die Binärdaten liegen im Object Storage. */
@Entity
@Table(name = "attachments")
public class Attachment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_kind", nullable = false)
    private String ownerKind;

    @Column(name = "item_id")
    private Long itemId;

    @Column(name = "message_id")
    private Long messageId;

    @Column(name = "conversation_id")
    private Long conversationId;

    @Column(name = "storage_key", nullable = false, unique = true)
    private String storageKey;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    private Integer width;

    private Integer height;

    @Column(nullable = false)
    private String sha256;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Attachment() {
    }

    public static Attachment forItem(long itemId, String key, ImageSanitizer.SanitizedImage img) {
        Attachment a = base(key, img);
        a.ownerKind = "ITEM";
        a.itemId = itemId;
        return a;
    }

    public static Attachment forMessage(long conversationId, long messageId, String key, ImageSanitizer.SanitizedImage img) {
        Attachment a = base(key, img);
        a.ownerKind = "MESSAGE";
        a.conversationId = conversationId;
        a.messageId = messageId;
        return a;
    }

    private static Attachment base(String key, ImageSanitizer.SanitizedImage img) {
        Attachment a = new Attachment();
        a.storageKey = key;
        a.contentType = img.contentType();
        a.sizeBytes = img.data().length;
        a.width = img.width();
        a.height = img.height();
        a.sha256 = img.sha256();
        return a;
    }

    public Long getId() { return id; }
    public String getOwnerKind() { return ownerKind; }
    public Long getItemId() { return itemId; }
    public Long getMessageId() { return messageId; }
    public Long getConversationId() { return conversationId; }
    public String getStorageKey() { return storageKey; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public Integer getWidth() { return width; }
    public Integer getHeight() { return height; }
    public String getSha256() { return sha256; }
    public Instant getCreatedAt() { return createdAt; }
}
