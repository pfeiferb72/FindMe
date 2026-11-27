package at.findme.conversation;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "messages")
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    @Column(nullable = false)
    private String sender;

    private String body;

    @Column(precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "location_accuracy")
    private Integer locationAccuracy;

    @Column(nullable = false)
    private boolean reported;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Message() {
    }

    public Message(Long conversationId, String sender, String body) {
        this.conversationId = conversationId;
        this.sender = sender;
        this.body = body;
    }

    public void setLocation(BigDecimal lat, BigDecimal lng, Integer accuracy) {
        this.latitude = lat;
        this.longitude = lng;
        this.locationAccuracy = accuracy;
    }

    public Long getId() { return id; }
    public Long getConversationId() { return conversationId; }
    public String getSender() { return sender; }
    public String getBody() { return body; }
    public BigDecimal getLatitude() { return latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public Integer getLocationAccuracy() { return locationAccuracy; }
    public boolean isReported() { return reported; }
    public void setReported(boolean reported) { this.reported = reported; }
    public Instant getCreatedAt() { return createdAt; }
}
