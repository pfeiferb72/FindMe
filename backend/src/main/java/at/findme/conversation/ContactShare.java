package at.findme.conversation;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Ausdrücklich bestätigte Freigabe von Kontaktdaten – gilt nur für diese eine Konversation. */
@Entity
@Table(name = "contact_shares")
public class ContactShare {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    @Column(nullable = false)
    private String party;

    @Column(name = "shared_name")
    private String sharedName;

    @Column(name = "shared_email")
    private String sharedEmail;

    @Column(name = "shared_phone")
    private String sharedPhone;

    @Column(nullable = false)
    private boolean confirmed;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected ContactShare() {
    }

    public ContactShare(Long conversationId, Party party, String name, String email, String phone) {
        this.conversationId = conversationId;
        this.party = party.name();
        this.sharedName = name;
        this.sharedEmail = email;
        this.sharedPhone = phone;
        this.confirmed = true;
    }

    public Long getId() { return id; }
    public Long getConversationId() { return conversationId; }
    public String getParty() { return party; }
    public String getSharedName() { return sharedName; }
    public String getSharedEmail() { return sharedEmail; }
    public String getSharedPhone() { return sharedPhone; }
    public boolean isConfirmed() { return confirmed; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Instant revokedAt) { this.revokedAt = revokedAt; }
}
