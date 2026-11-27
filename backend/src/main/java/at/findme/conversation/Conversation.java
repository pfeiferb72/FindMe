package at.findme.conversation;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Eine anonyme Konversation zwischen Finder und Eigentümer zu genau einem Gegenstand. */
@Entity
@Table(name = "conversations")
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", nullable = false, unique = true, updatable = false)
    private String publicId;

    @Column(name = "item_id", nullable = false)
    private Long itemId;

    @Column(name = "qr_code_id")
    private Long qrCodeId;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(nullable = false)
    private String status = "OPEN";

    @Column(name = "closed_by")
    private String closedBy;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "blocked_by_owner", nullable = false)
    private boolean blockedByOwner;

    @Column(name = "blocked_by_finder", nullable = false)
    private boolean blockedByFinder;

    @Column(name = "found_location_text")
    private String foundLocationText;

    @Column(name = "finder_email")
    private String finderEmail;

    @Column(name = "finder_email_verified_at")
    private Instant finderEmailVerifiedAt;

    @Column(name = "finder_language", nullable = false)
    private String finderLanguage = "de";

    @Column(name = "owner_last_read_at")
    private Instant ownerLastReadAt;

    @Column(name = "finder_last_read_at")
    private Instant finderLastReadAt;

    @Column(name = "owner_notified_at")
    private Instant ownerNotifiedAt;

    @Column(name = "finder_notified_at")
    private Instant finderNotifiedAt;

    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt = Instant.now();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Conversation() {
    }

    public Conversation(String publicId, Long itemId, Long qrCodeId, Long ownerId, String finderLanguage) {
        this.publicId = publicId;
        this.itemId = itemId;
        this.qrCodeId = qrCodeId;
        this.ownerId = ownerId;
        this.finderLanguage = finderLanguage;
    }

    public boolean isOpen() {
        return "OPEN".equals(status);
    }

    public void close(String by) {
        status = "CLOSED";
        closedBy = by;
        closedAt = Instant.now();
    }

    public boolean isBlockedFor(Party writer) {
        return writer == Party.FINDER ? blockedByOwner : blockedByFinder;
    }

    public Long getId() { return id; }
    public String getPublicId() { return publicId; }
    public Long getItemId() { return itemId; }
    public Long getQrCodeId() { return qrCodeId; }
    public Long getOwnerId() { return ownerId; }
    public String getStatus() { return status; }
    public String getClosedBy() { return closedBy; }
    public Instant getClosedAt() { return closedAt; }
    public boolean isBlockedByOwner() { return blockedByOwner; }
    public void setBlockedByOwner(boolean v) { this.blockedByOwner = v; }
    public boolean isBlockedByFinder() { return blockedByFinder; }
    public void setBlockedByFinder(boolean v) { this.blockedByFinder = v; }
    public String getFoundLocationText() { return foundLocationText; }
    public void setFoundLocationText(String v) { this.foundLocationText = v; }
    public String getFinderEmail() { return finderEmail; }
    public void setFinderEmail(String v) { this.finderEmail = v; }
    public Instant getFinderEmailVerifiedAt() { return finderEmailVerifiedAt; }
    public void setFinderEmailVerifiedAt(Instant v) { this.finderEmailVerifiedAt = v; }
    public String getFinderLanguage() { return finderLanguage; }
    public Instant getOwnerLastReadAt() { return ownerLastReadAt; }
    public void setOwnerLastReadAt(Instant v) { this.ownerLastReadAt = v; }
    public Instant getFinderLastReadAt() { return finderLastReadAt; }
    public void setFinderLastReadAt(Instant v) { this.finderLastReadAt = v; }
    public Instant getOwnerNotifiedAt() { return ownerNotifiedAt; }
    public void setOwnerNotifiedAt(Instant v) { this.ownerNotifiedAt = v; }
    public Instant getFinderNotifiedAt() { return finderNotifiedAt; }
    public void setFinderNotifiedAt(Instant v) { this.finderNotifiedAt = v; }
    public Instant getLastActivityAt() { return lastActivityAt; }
    public void setLastActivityAt(Instant v) { this.lastActivityAt = v; }
    public Instant getCreatedAt() { return createdAt; }
}
