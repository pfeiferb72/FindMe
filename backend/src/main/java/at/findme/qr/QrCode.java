package at.findme.qr;

import java.time.Instant;

import at.findme.item.ItemType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Ein QR-Code. Er enthält ausschließlich die URL mit der zufälligen Kennung {@link #token}. */
@Entity
@Table(name = "qr_codes")
public class QrCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private String token;

    @Column(name = "item_id")
    private Long itemId;

    @Column(name = "stock_batch_id")
    private Long stockBatchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "stock_item_type")
    private ItemType stockItemType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QrStatus status = QrStatus.ACTIVE;

    @Column(name = "label_text")
    private String labelText;

    @Column(name = "replaced_by_id")
    private Long replacedById;

    @Column(name = "scan_count", nullable = false)
    private long scanCount;

    @Column(name = "last_scanned_at")
    private Instant lastScannedAt;

    @Column(name = "assigned_at")
    private Instant assignedAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @Column(name = "deactivated_reason")
    private String deactivatedReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected QrCode() {
    }

    public static QrCode forItem(String token, long itemId, String label) {
        QrCode q = new QrCode();
        q.token = token;
        q.itemId = itemId;
        q.labelText = label;
        q.status = QrStatus.ACTIVE;
        q.assignedAt = Instant.now();
        return q;
    }

    public static QrCode stock(String token, long batchId, ItemType type) {
        QrCode q = new QrCode();
        q.token = token;
        q.stockBatchId = batchId;
        q.stockItemType = type;
        q.status = QrStatus.UNASSIGNED;
        return q;
    }

    public void deactivate(String reason) {
        status = QrStatus.DEACTIVATED;
        deactivatedAt = Instant.now();
        deactivatedReason = reason;
    }

    public Long getId() { return id; }
    public String getToken() { return token; }
    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public Long getStockBatchId() { return stockBatchId; }
    public ItemType getStockItemType() { return stockItemType; }
    public QrStatus getStatus() { return status; }
    public void setStatus(QrStatus status) { this.status = status; }
    public String getLabelText() { return labelText; }
    public void setLabelText(String labelText) { this.labelText = labelText; }
    public Long getReplacedById() { return replacedById; }
    public void setReplacedById(Long replacedById) { this.replacedById = replacedById; }
    public long getScanCount() { return scanCount; }
    public Instant getLastScannedAt() { return lastScannedAt; }
    public Instant getAssignedAt() { return assignedAt; }
    public void setAssignedAt(Instant assignedAt) { this.assignedAt = assignedAt; }
    public Instant getDeactivatedAt() { return deactivatedAt; }
    public void setDeactivatedAt(Instant deactivatedAt) { this.deactivatedAt = deactivatedAt; }
    public String getDeactivatedReason() { return deactivatedReason; }
    public void setDeactivatedReason(String deactivatedReason) { this.deactivatedReason = deactivatedReason; }
    public Instant getCreatedAt() { return createdAt; }
}
