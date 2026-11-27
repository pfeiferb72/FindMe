package at.findme.abuse;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "abuse_reports")
public class AbuseReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reporter_kind", nullable = false)
    private String reporterKind;

    @Column(name = "reporter_user_id")
    private Long reporterUserId;

    @Column(name = "conversation_id")
    private Long conversationId;

    @Column(name = "message_id")
    private Long messageId;

    @Column(name = "qr_code_id")
    private Long qrCodeId;

    @Column(name = "item_id")
    private Long itemId;

    @Column(nullable = false)
    private String reason;

    private String details;

    @Column(nullable = false)
    private String status = "OPEN";

    @Column(name = "assigned_to")
    private Long assignedTo;

    @Column(name = "resolution_note")
    private String resolutionNote;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getReporterKind() { return reporterKind; }
    public void setReporterKind(String v) { this.reporterKind = v; }
    public Long getReporterUserId() { return reporterUserId; }
    public void setReporterUserId(Long v) { this.reporterUserId = v; }
    public Long getConversationId() { return conversationId; }
    public void setConversationId(Long v) { this.conversationId = v; }
    public Long getMessageId() { return messageId; }
    public void setMessageId(Long v) { this.messageId = v; }
    public Long getQrCodeId() { return qrCodeId; }
    public void setQrCodeId(Long v) { this.qrCodeId = v; }
    public Long getItemId() { return itemId; }
    public void setItemId(Long v) { this.itemId = v; }
    public String getReason() { return reason; }
    public void setReason(String v) { this.reason = v; }
    public String getDetails() { return details; }
    public void setDetails(String v) { this.details = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { this.status = v; }
    public Long getAssignedTo() { return assignedTo; }
    public void setAssignedTo(Long v) { this.assignedTo = v; }
    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String v) { this.resolutionNote = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant v) { this.resolvedAt = v; }
}
