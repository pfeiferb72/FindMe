package at.findme.item;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "items")
public class Item {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false)
    private ItemType itemType;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "category_id")
    private ItemCategory category;

    @Column(nullable = false)
    private String name;

    private String description;

    @Column(name = "serial_number")
    private String serialNumber;

    @Column(name = "greeting_text")
    private String greetingText;

    @Column(name = "finder_reward")
    private String finderReward;

    @Enumerated(EnumType.STRING)
    @Column(name = "lost_status", nullable = false)
    private LostStatus lostStatus = LostStatus.NORMAL;

    @Column(name = "lost_since")
    private Instant lostSince;

    @Column(name = "returned_at")
    private Instant returnedAt;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "show_name", nullable = false)
    private boolean showName = true;

    @Column(name = "show_description", nullable = false)
    private boolean showDescription;

    @Column(name = "show_photo", nullable = false)
    private boolean showPhoto;

    @Column(name = "show_category", nullable = false)
    private boolean showCategory = true;

    @Column(name = "show_reward", nullable = false)
    private boolean showReward = true;

    @Column(name = "show_lost_status", nullable = false)
    private boolean showLostStatus = true;

    @Column(name = "photo_attachment_id")
    private Long photoAttachmentId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Version
    private long version;

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public boolean isPubliclyReachable() {
        return active && deletedAt == null;
    }

    public Long getId() { return id; }
    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }
    public ItemType getItemType() { return itemType; }
    public void setItemType(ItemType itemType) { this.itemType = itemType; }
    public ItemCategory getCategory() { return category; }
    public void setCategory(ItemCategory category) { this.category = category; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getSerialNumber() { return serialNumber; }
    public void setSerialNumber(String serialNumber) { this.serialNumber = serialNumber; }
    public String getGreetingText() { return greetingText; }
    public void setGreetingText(String greetingText) { this.greetingText = greetingText; }
    public String getFinderReward() { return finderReward; }
    public void setFinderReward(String finderReward) { this.finderReward = finderReward; }
    public LostStatus getLostStatus() { return lostStatus; }
    public void setLostStatus(LostStatus lostStatus) { this.lostStatus = lostStatus; }
    public Instant getLostSince() { return lostSince; }
    public void setLostSince(Instant lostSince) { this.lostSince = lostSince; }
    public Instant getReturnedAt() { return returnedAt; }
    public void setReturnedAt(Instant returnedAt) { this.returnedAt = returnedAt; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public boolean isShowName() { return showName; }
    public void setShowName(boolean showName) { this.showName = showName; }
    public boolean isShowDescription() { return showDescription; }
    public void setShowDescription(boolean showDescription) { this.showDescription = showDescription; }
    public boolean isShowPhoto() { return showPhoto; }
    public void setShowPhoto(boolean showPhoto) { this.showPhoto = showPhoto; }
    public boolean isShowCategory() { return showCategory; }
    public void setShowCategory(boolean showCategory) { this.showCategory = showCategory; }
    public boolean isShowReward() { return showReward; }
    public void setShowReward(boolean showReward) { this.showReward = showReward; }
    public boolean isShowLostStatus() { return showLostStatus; }
    public void setShowLostStatus(boolean showLostStatus) { this.showLostStatus = showLostStatus; }
    public Long getPhotoAttachmentId() { return photoAttachmentId; }
    public void setPhotoAttachmentId(Long photoAttachmentId) { this.photoAttachmentId = photoAttachmentId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
}
