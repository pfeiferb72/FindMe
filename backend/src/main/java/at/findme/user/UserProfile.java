package at.findme.user;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Persönliche Informationen – standardmäßig für niemanden sichtbar. */
@Entity
@Table(name = "user_profiles")
public class UserProfile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "first_name")
    private String firstName;

    @Column(name = "last_name")
    private String lastName;

    private String phone;

    @Column(name = "contact_email")
    private String contactEmail;

    @Column(name = "preferred_language", nullable = false)
    private String preferredLanguage = "de";

    @Column(name = "notify_email_new_conversation", nullable = false)
    private boolean notifyEmailNewConversation = true;

    @Column(name = "notify_email_new_message", nullable = false)
    private boolean notifyEmailNewMessage = true;

    @Column(name = "notify_email_item_returned", nullable = false)
    private boolean notifyEmailItemReturned;

    @Column(name = "notify_email_contact_shared", nullable = false)
    private boolean notifyEmailContactShared;

    @Column(name = "notify_email_system", nullable = false)
    private boolean notifyEmailSystem = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected UserProfile() {
    }

    public UserProfile(Long userId, String preferredLanguage) {
        this.userId = userId;
        this.preferredLanguage = preferredLanguage;
    }

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public String displayName() {
        String n = ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
        return n.isEmpty() ? null : n;
    }

    public Long getUserId() {
        return userId;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public void setContactEmail(String contactEmail) {
        this.contactEmail = contactEmail;
    }

    public String getPreferredLanguage() {
        return preferredLanguage;
    }

    public void setPreferredLanguage(String preferredLanguage) {
        this.preferredLanguage = preferredLanguage;
    }

    public boolean isNotifyEmailNewConversation() {
        return notifyEmailNewConversation;
    }

    public void setNotifyEmailNewConversation(boolean v) {
        this.notifyEmailNewConversation = v;
    }

    public boolean isNotifyEmailNewMessage() {
        return notifyEmailNewMessage;
    }

    public void setNotifyEmailNewMessage(boolean v) {
        this.notifyEmailNewMessage = v;
    }

    public boolean isNotifyEmailItemReturned() {
        return notifyEmailItemReturned;
    }

    public void setNotifyEmailItemReturned(boolean v) {
        this.notifyEmailItemReturned = v;
    }

    public boolean isNotifyEmailContactShared() {
        return notifyEmailContactShared;
    }

    public void setNotifyEmailContactShared(boolean v) {
        this.notifyEmailContactShared = v;
    }

    public boolean isNotifyEmailSystem() {
        return notifyEmailSystem;
    }

    public void setNotifyEmailSystem(boolean v) {
        this.notifyEmailSystem = v;
    }
}
