package at.findme.conversation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import at.findme.abuse.AbuseService;
import at.findme.common.config.AppProperties;
import at.findme.common.crypto.Tokens;
import at.findme.common.error.ApiException;
import at.findme.common.settings.SettingsService;
import at.findme.conversation.ConversationDtos.ConversationSummary;
import at.findme.conversation.ConversationDtos.ConversationView;
import at.findme.conversation.ConversationDtos.MessageDto;
import at.findme.conversation.ConversationDtos.ShareDto;
import at.findme.item.Item;
import at.findme.item.ItemRepository;
import at.findme.notification.MailService;
import at.findme.notification.NotificationService;
import at.findme.notification.NotificationType;
import at.findme.qr.QrCode;
import at.findme.storage.Attachment;
import at.findme.storage.AttachmentRepository;
import at.findme.storage.AttachmentService;
import at.findme.storage.ImageSanitizer;
import at.findme.user.PasswordPolicy;

/** Anonymes, asynchrones Nachrichtensystem (Modul E) und Kontaktdatenfreigabe (Modul F). */
@Service
public class ConversationService {

    private static final Duration NOTIFY_THROTTLE = Duration.ofMinutes(15);

    /** Daten der ersten Kontaktaufnahme. */
    public record StartCommand(String message, String foundLocation, Double latitude, Double longitude,
                               Integer accuracy, String email, String language) {
    }

    /** Ergebnis der ersten Kontaktaufnahme inkl. einmalig sichtbarem Zugangstoken. */
    public record StartResult(Conversation conversation, String accessToken, String resumeLink) {
    }

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ContactShareRepository shares;
    private final ItemRepository items;
    private final AttachmentService attachments;
    private final AttachmentRepository attachmentRepo;
    private final FinderAccessService access;
    private final NotificationService notifications;
    private final MailService mail;
    private final AbuseService abuse;
    private final SettingsService settings;
    private final JdbcTemplate jdbc;
    private final AppProperties props;

    public ConversationService(ConversationRepository conversations, MessageRepository messages,
                               ContactShareRepository shares, ItemRepository items, AttachmentService attachments,
                               AttachmentRepository attachmentRepo, FinderAccessService access,
                               NotificationService notifications, MailService mail, AbuseService abuse,
                               SettingsService settings, JdbcTemplate jdbc, AppProperties props) {
        this.conversations = conversations;
        this.messages = messages;
        this.shares = shares;
        this.items = items;
        this.attachments = attachments;
        this.attachmentRepo = attachmentRepo;
        this.access = access;
        this.notifications = notifications;
        this.mail = mail;
        this.abuse = abuse;
        this.settings = settings;
        this.jdbc = jdbc;
        this.props = props;
    }

    // ------------------------------------------------------------------
    // Kontaktaufnahme
    // ------------------------------------------------------------------

    @Transactional
    public StartResult start(QrCode qr, Item item, StartCommand cmd) {
        String body = cleanBody(cmd.message());
        if (body == null) {
            throw ApiException.badRequest("MESSAGE_REQUIRED", "Bitte schreibe eine Nachricht");
        }
        int perDay = settings.getInt("limits.newConversationsPerQrPerDay", 10);
        if (conversations.countByQrCodeIdAndCreatedAtAfter(qr.getId(), Instant.now().minus(Duration.ofDays(1))) >= perDay) {
            throw ApiException.tooMany("CONVERSATION_LIMIT", "Für diesen Code wurden heute bereits sehr viele Nachrichten gesendet. Bitte versuche es später.");
        }
        String lang = settings.normalizeLanguage(cmd.language());
        Conversation c = new Conversation(newPublicId(), item.getId(), qr.getId(), item.getOwnerId(), lang);
        c.setFoundLocationText(trimTo(cmd.foundLocation(), 500));
        c = conversations.saveAndFlush(c);

        Message first = new Message(c.getId(), Party.FINDER.name(), body);
        applyLocation(first, cmd.latitude(), cmd.longitude(), cmd.accuracy());
        messages.save(first);

        String token = access.issue(c);
        c.setOwnerNotifiedAt(Instant.now());
        notifications.notifyUser(item.getOwnerId(), NotificationType.NEW_CONVERSATION,
                "Neue Nachricht zu „" + item.getName() + "“", "New message about “" + item.getName() + "”",
                item.getItemType().name().equals("FINDME") ? "Jemand hat deinen Gegenstand gefunden." : "Jemand möchte dich erreichen.",
                "/app/conversations/" + c.getId(), "NEW_CONVERSATION",
                Map.of("item", item.getName(), "link", props.baseUrl() + "/app/conversations/" + c.getId()));
        if (cmd.email() != null && !cmd.email().isBlank()) {
            sendFinderAccessMail(c, cmd.email());
        }
        return new StartResult(c, token, access.resumeLink(c, token));
    }

    private String newPublicId() {
        for (int i = 0; i < 5; i++) {
            String id = Tokens.randomBase62(16);
            if (conversations.findByPublicId(id).isEmpty()) {
                return id;
            }
        }
        throw new IllegalStateException("Keine eindeutige Konversations-ID erzeugbar");
    }

    // ------------------------------------------------------------------
    // Lesen
    // ------------------------------------------------------------------

    public Conversation ownerConversation(long id, long ownerId) {
        return conversations.findByIdAndOwnerId(id, ownerId).orElseThrow(ApiException::notFound);
    }

    @Transactional(readOnly = true)
    public List<ConversationSummary> summaries(long ownerId, String status, Long itemId) {
        List<Conversation> list = conversations.findByOwnerIdOrderByLastActivityAtDesc(ownerId);
        Map<Long, String> itemNames = new HashMap<>();
        Map<Long, String> itemTypes = new HashMap<>();
        List<ConversationSummary> out = new ArrayList<>();
        for (Conversation c : list) {
            if (status != null && !"ALL".equalsIgnoreCase(status) && !c.getStatus().equalsIgnoreCase(status)) {
                continue;
            }
            if (itemId != null && !itemId.equals(c.getItemId())) {
                continue;
            }
            if (!itemNames.containsKey(c.getItemId())) {
                items.findById(c.getItemId()).ifPresent(i -> {
                    itemNames.put(i.getId(), i.getName());
                    itemTypes.put(i.getId(), i.getItemType().name());
                });
            }
            Message last = messages.findFirstByConversationIdOrderByCreatedAtDescIdDesc(c.getId()).orElse(null);
            out.add(new ConversationSummary(c.getId(), c.getPublicId(), c.getItemId(), itemNames.get(c.getItemId()),
                    itemTypes.get(c.getItemId()), c.getStatus(), c.getCreatedAt(), c.getLastActivityAt(),
                    unread(c, Party.OWNER), last == null ? null : preview(last.getBody()),
                    last == null ? null : last.getSender()));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public ConversationView view(Conversation c, Party viewer) {
        Item item = items.findById(c.getItemId()).orElseThrow(ApiException::notFound);
        String itemName = viewer == Party.OWNER || item.isShowName() ? item.getName() : null;
        List<MessageDto> msgs = messageDtos(c, viewer, messages.findByConversationIdOrderByCreatedAtAscIdAsc(c.getId()));
        boolean blockedByMe = viewer == Party.OWNER ? c.isBlockedByOwner() : c.isBlockedByFinder();
        boolean blockedByOther = viewer == Party.OWNER ? c.isBlockedByFinder() : c.isBlockedByOwner();
        return new ConversationView(viewer == Party.OWNER ? c.getId() : null, c.getPublicId(), c.getStatus(),
                c.getClosedBy(), viewer == Party.OWNER ? c.getItemId() : null, itemName, item.getItemType().name(),
                c.getFoundLocationText(), c.getCreatedAt(), c.getLastActivityAt(), blockedByMe, blockedByOther,
                c.isOpen() && !c.isBlockedFor(viewer), msgs, shareDtos(c, viewer),
                viewer == Party.FINDER ? c.getFinderEmail() : null, c.getFinderEmailVerifiedAt() != null,
                unread(c, viewer));
    }

    @Transactional(readOnly = true)
    public List<MessageDto> messagesAfter(Conversation c, Party viewer, Long afterId) {
        List<Message> list = afterId == null ? messages.findByConversationIdOrderByCreatedAtAscIdAsc(c.getId())
                : messages.findByConversationIdAndIdGreaterThanOrderByCreatedAtAscIdAsc(c.getId(), afterId);
        return messageDtos(c, viewer, list);
    }

    private List<MessageDto> messageDtos(Conversation c, Party viewer, List<Message> list) {
        Map<Long, List<Long>> att = new HashMap<>();
        if (!list.isEmpty()) {
            for (Attachment a : attachmentRepo.findByMessageIdIn(list.stream().map(Message::getId).toList())) {
                att.computeIfAbsent(a.getMessageId(), k -> new ArrayList<>()).add(a.getId());
            }
        }
        List<MessageDto> out = new ArrayList<>(list.size());
        for (Message m : list) {
            out.add(new MessageDto(m.getId(), m.getSender(), m.getBody(),
                    m.getLatitude() == null ? null : m.getLatitude().doubleValue(),
                    m.getLongitude() == null ? null : m.getLongitude().doubleValue(),
                    m.getLocationAccuracy(), att.getOrDefault(m.getId(), List.of()), m.getCreatedAt(),
                    m.getSender().equals(viewer.name())));
        }
        return out;
    }

    private List<ShareDto> shareDtos(Conversation c, Party viewer) {
        return shares.findByConversationIdAndRevokedAtIsNullOrderByCreatedAt(c.getId()).stream()
                .map(s -> new ShareDto(s.getId(), s.getParty(), s.getSharedName(), s.getSharedEmail(),
                        s.getSharedPhone(), s.getCreatedAt(), s.getParty().equals(viewer.name())))
                .toList();
    }

    long unread(Conversation c, Party viewer) {
        Instant since = viewer == Party.OWNER ? c.getOwnerLastReadAt() : c.getFinderLastReadAt();
        Long n = jdbc.queryForObject("select count(*) from messages where conversation_id = ? and sender <> ? and created_at > ?",
                Long.class, c.getId(), viewer.name(), Timestamp.from(since == null ? Instant.EPOCH : since));
        return n == null ? 0 : n;
    }

    @Transactional
    public void markRead(Conversation c, Party viewer) {
        if (viewer == Party.OWNER) {
            c.setOwnerLastReadAt(Instant.now());
        } else {
            c.setFinderLastReadAt(Instant.now());
        }
        conversations.save(c);
    }

    // ------------------------------------------------------------------
    // Schreiben
    // ------------------------------------------------------------------

    @Transactional
    public MessageDto post(Conversation c, Party sender, String rawBody, Double lat, Double lng, Integer accuracy) {
        ensureWritable(c, sender);
        String body = cleanBody(rawBody);
        if (body == null && (lat == null || lng == null)) {
            throw ApiException.badRequest("MESSAGE_REQUIRED", "Die Nachricht ist leer");
        }
        checkDailyLimit(c, sender);
        Message m = new Message(c.getId(), sender.name(), body);
        applyLocation(m, lat, lng, accuracy);
        m = messages.save(m);
        touch(c, sender);
        return messageDtos(c, sender, List.of(m)).get(0);
    }

    @Transactional
    public MessageDto postImage(Conversation c, Party sender, MultipartFile file, String caption) {
        ensureWritable(c, sender);
        checkDailyLimit(c, sender);
        int maxAttachments = settings.getInt("limits.maxAttachmentsPerConversation", 20);
        if (attachmentRepo.countByConversationId(c.getId()) >= maxAttachments) {
            throw ApiException.conflict("ATTACHMENT_LIMIT", "Die maximale Anzahl an Bildern ist erreicht");
        }
        ImageSanitizer.SanitizedImage img = attachments.sanitize(file);
        Message m = messages.save(new Message(c.getId(), sender.name(), cleanBody(caption)));
        attachments.storeForMessage(c.getId(), m.getId(), img);
        touch(c, sender);
        return messageDtos(c, sender, List.of(m)).get(0);
    }

    private void ensureWritable(Conversation c, Party sender) {
        if (!c.isOpen()) {
            throw ApiException.conflict("CONVERSATION_CLOSED", "Diese Konversation wurde beendet");
        }
        if (c.isBlockedFor(sender)) {
            throw ApiException.forbidden("CONVERSATION_BLOCKED", "In dieser Konversation können keine Nachrichten mehr gesendet werden");
        }
    }

    private void checkDailyLimit(Conversation c, Party sender) {
        int limit = settings.getInt("limits.messagesPerConversationPerDay", 50);
        long sent = messages.countByConversationIdAndSenderAndCreatedAtAfter(c.getId(), sender.name(),
                Instant.now().minus(Duration.ofDays(1)));
        if (sent >= limit) {
            throw ApiException.tooMany("MESSAGE_LIMIT", "Tageslimit für Nachrichten erreicht");
        }
    }

    /** Aktualisiert die Aktivität und benachrichtigt die Gegenseite (gedrosselt, ohne Nachrichteninhalt). */
    private void touch(Conversation c, Party sender) {
        Instant now = Instant.now();
        c.setLastActivityAt(now);
        if (sender == Party.OWNER) {
            c.setOwnerLastReadAt(now);
        } else {
            c.setFinderLastReadAt(now);
        }
        Item item = items.findById(c.getItemId()).orElse(null);
        String itemName = item == null ? "" : item.getName();
        if (sender == Party.FINDER) {
            if (c.getOwnerNotifiedAt() == null || c.getOwnerNotifiedAt().isBefore(now.minus(NOTIFY_THROTTLE))) {
                c.setOwnerNotifiedAt(now);
                notifications.notifyUser(c.getOwnerId(), NotificationType.NEW_MESSAGE,
                        "Neue Nachricht zu „" + itemName + "“", "New message about “" + itemName + "”", null,
                        "/app/conversations/" + c.getId(), "NEW_MESSAGE",
                        Map.of("item", itemName, "link", props.baseUrl() + "/app/conversations/" + c.getId()));
            }
        } else if (c.getFinderEmail() != null && c.getFinderEmailVerifiedAt() != null
                && (c.getFinderNotifiedAt() == null || c.getFinderNotifiedAt().isBefore(now.minus(NOTIFY_THROTTLE)))) {
            c.setFinderNotifiedAt(now);
            String finderItemName = item != null && item.isShowName() ? itemName
                    : item != null && item.getItemType() == at.findme.item.ItemType.CONTACTME ? "ContactMe" : "FindMe";
            mail.sendTemplate(c.getFinderEmail(), "NEW_MESSAGE", c.getFinderLanguage(),
                    Map.of("item", finderItemName, "link", props.baseUrl() + "/c/" + c.getPublicId()));
        }
        conversations.save(c);
    }

    @Transactional
    public ShareDto share(Conversation c, Party party, String name, String email, String phone, boolean confirmed) {
        if (!confirmed) {
            throw ApiException.badRequest("CONFIRMATION_REQUIRED", "Die Freigabe muss ausdrücklich bestätigt werden");
        }
        ensureWritable(c, party);
        String n = trimTo(name, 200);
        String e = trimTo(email, 320);
        String p = trimTo(phone, 40);
        if (e != null && !e.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw ApiException.badRequest("INVALID_EMAIL", "Ungültige E-Mail-Adresse");
        }
        if (p != null && !p.matches("^[+0-9 ()/\\-]{3,40}$")) {
            throw ApiException.badRequest("INVALID_PHONE", "Ungültige Telefonnummer");
        }
        if (n == null && e == null && p == null) {
            throw ApiException.badRequest("NOTHING_SHARED", "Bitte wähle mindestens eine Angabe aus");
        }
        ContactShare s = shares.save(new ContactShare(c.getId(), party, n, e, p));
        messages.save(new Message(c.getId(), "SYSTEM", party == Party.OWNER
                ? "Der Eigentümer hat Kontaktdaten freigegeben." : "Der Finder hat Kontaktdaten freigegeben."));
        c.setLastActivityAt(Instant.now());
        if (party == Party.FINDER) {
            Item item = items.findById(c.getItemId()).orElse(null);
            String itemName = item == null ? "" : item.getName();
            notifications.notifyUser(c.getOwnerId(), NotificationType.CONTACT_SHARED,
                    "Kontaktdaten freigegeben", "Contact details shared", itemName,
                    "/app/conversations/" + c.getId(), "CONTACT_SHARED",
                    Map.of("item", itemName, "link", props.baseUrl() + "/app/conversations/" + c.getId()));
        } else if (c.getFinderEmail() != null && c.getFinderEmailVerifiedAt() != null) {
            mail.sendTemplate(c.getFinderEmail(), "CONTACT_SHARED", c.getFinderLanguage(),
                    Map.of("item", "FindMe & ContactMe", "link", props.baseUrl() + "/c/" + c.getPublicId()));
        }
        return new ShareDto(s.getId(), s.getParty(), s.getSharedName(), s.getSharedEmail(), s.getSharedPhone(),
                s.getCreatedAt(), true);
    }

    @Transactional
    public void revokeShare(Conversation c, Party party, long shareId) {
        ContactShare s = shares.findByIdAndConversationIdAndParty(shareId, c.getId(), party.name())
                .orElseThrow(ApiException::notFound);
        if (s.getRevokedAt() == null) {
            s.setRevokedAt(Instant.now());
            messages.save(new Message(c.getId(), "SYSTEM", party == Party.OWNER
                    ? "Der Eigentümer hat die Freigabe seiner Kontaktdaten zurückgezogen."
                    : "Der Finder hat die Freigabe seiner Kontaktdaten zurückgezogen."));
        }
    }

    @Transactional
    public void close(Conversation c, Party party) {
        if (!c.isOpen()) {
            return;
        }
        c.close(party.name());
        c.setLastActivityAt(Instant.now());
        messages.save(new Message(c.getId(), "SYSTEM", party == Party.OWNER
                ? "Der Eigentümer hat die Konversation beendet." : "Der Finder hat die Konversation beendet."));
        conversations.save(c);
    }

    /** Blockieren (E11): Die Gegenseite kann nicht mehr schreiben, die Konversation wird beendet. */
    @Transactional
    public void block(Conversation c, Party party) {
        if (party == Party.OWNER) {
            c.setBlockedByOwner(true);
        } else {
            c.setBlockedByFinder(true);
        }
        if (c.isOpen()) {
            c.close(party.name());
            messages.save(new Message(c.getId(), "SYSTEM", "Die Konversation wurde beendet."));
        }
        conversations.save(c);
    }

    @Transactional
    public void report(Conversation c, Party party, Long reporterUserId, Long messageId, String reason, String details) {
        Long msgId = null;
        if (messageId != null) {
            Message m = messages.findByIdAndConversationId(messageId, c.getId()).orElseThrow(ApiException::notFound);
            m.setReported(true);
            msgId = m.getId();
        }
        abuse.create(party == Party.OWNER ? "USER" : "FINDER", reporterUserId,
                new AbuseService.Target(c.getId(), msgId, c.getQrCodeId(), c.getItemId()), reason, details);
    }

    @Transactional(readOnly = true)
    public Attachment attachment(Conversation c, long attachmentId) {
        return attachmentRepo.findByIdAndConversationId(attachmentId, c.getId()).orElseThrow(ApiException::notFound);
    }

    // ------------------------------------------------------------------
    // Finder-E-Mail und Wiederherstellung
    // ------------------------------------------------------------------

    /** Hinterlegt die Finder-E-Mail und sendet den persönlichen Link sowie einen Bestätigungslink. */
    @Transactional
    public void setFinderEmail(Conversation c, String rawEmail) {
        Integer sent = jdbc.queryForObject("select count(*) from finder_email_tokens where conversation_id = ? and purpose = 'VERIFY'",
                Integer.class, c.getId());
        if (sent != null && sent >= 3) {
            throw ApiException.tooMany("EMAIL_LIMIT", "Für diese Konversation wurden bereits mehrere E-Mails versendet");
        }
        sendFinderAccessMail(c, rawEmail);
    }

    private void sendFinderAccessMail(Conversation c, String rawEmail) {
        String email = PasswordPolicy.normalizeEmail(rawEmail);
        if (email == null || email.length() > 320 || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw ApiException.badRequest("INVALID_EMAIL", "Ungültige E-Mail-Adresse");
        }
        if (!email.equals(c.getFinderEmail())) {
            c.setFinderEmail(email);
            c.setFinderEmailVerifiedAt(null);
        }
        conversations.save(c);
        String verifyToken = Tokens.secretToken();
        jdbc.update("insert into finder_email_tokens (conversation_id, email, purpose, token_hash, expires_at) values (?, ?, 'VERIFY', ?, ?)",
                c.getId(), email, Tokens.sha256Hex(verifyToken), Timestamp.from(Instant.now().plus(Duration.ofDays(7))));
        String accessToken = access.issue(c);
        mail.sendTemplate(email, "FINDER_ACCESS", c.getFinderLanguage(), Map.of(
                "link", access.resumeLink(c, accessToken),
                "verifyLink", props.baseUrl() + "/finder/verify?token=" + verifyToken));
    }

    @Transactional
    public void verifyFinderEmail(String token) {
        if (!Tokens.isWellFormed(token, 30, 64)) {
            throw ApiException.badRequest("INVALID_TOKEN", "Der Link ist ungültig oder abgelaufen");
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "update finder_email_tokens set used_at = now() where token_hash = ? and purpose = 'VERIFY' "
                        + "and used_at is null and expires_at > now() returning conversation_id, email",
                Tokens.sha256Hex(token));
        if (rows.isEmpty()) {
            throw ApiException.badRequest("INVALID_TOKEN", "Der Link ist ungültig oder abgelaufen");
        }
        Long convId = ((Number) rows.get(0).get("conversation_id")).longValue();
        String email = (String) rows.get(0).get("email");
        conversations.findById(convId).ifPresent(c -> {
            if (Objects.equals(email, c.getFinderEmail())) {
                c.setFinderEmailVerifiedAt(Instant.now());
            }
        });
    }

    /**
     * Wiederherstellung des Zugangs über eine bestätigte E-Mail-Adresse. Alle bisherigen
     * Zugangstoken der betroffenen Konversationen werden widerrufen. Die Antwort verrät nicht,
     * ob zu der Adresse Konversationen existieren.
     */
    @Transactional
    public void recover(String rawEmail) {
        String email = PasswordPolicy.normalizeEmail(rawEmail);
        if (email == null || email.isBlank()) {
            return;
        }
        Integer recent = jdbc.queryForObject("select count(*) from finder_email_tokens where lower(email) = ? and purpose = 'RECOVER' "
                + "and created_at > now() - interval '10 minutes'", Integer.class, email);
        if (recent != null && recent > 0) {
            return;
        }
        List<Conversation> list = conversations.findVerifiedByFinderEmail(email);
        if (list.isEmpty()) {
            return;
        }
        Map<String, String> links = new LinkedHashMap<>();
        String lang = list.get(0).getFinderLanguage();
        for (Conversation c : list) {
            String raw = access.rotate(c);
            Item item = items.findById(c.getItemId()).orElse(null);
            String label = item != null && item.isShowName() ? item.getName() : "Konversation " + c.getPublicId().substring(0, 6);
            links.put(label + " (" + c.getCreatedAt().toString().substring(0, 10) + ")", access.resumeLink(c, raw));
            jdbc.update("insert into finder_email_tokens (conversation_id, email, purpose, token_hash, expires_at, used_at) "
                            + "values (?, ?, 'RECOVER', ?, now(), now())",
                    c.getId(), email, Tokens.sha256Hex(Tokens.secretToken()));
        }
        StringBuilder sb = new StringBuilder();
        links.forEach((k, v) -> sb.append("• ").append(k).append(":\n  ").append(v).append("\n\n"));
        mail.sendTemplate(email, "FINDER_RECOVER", lang, Map.of("links", sb.toString().trim()));
    }

    // ------------------------------------------------------------------
    // Hilfsfunktionen
    // ------------------------------------------------------------------

    private String cleanBody(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.replace("\u0000", "").strip();
        if (s.isEmpty()) {
            return null;
        }
        int max = settings.getInt("limits.maxMessageLength", 2000);
        if (s.length() > max) {
            throw ApiException.badRequest("MESSAGE_TOO_LONG", "Die Nachricht ist zu lang (max. " + max + " Zeichen)");
        }
        return s;
    }

    private static void applyLocation(Message m, Double lat, Double lng, Integer accuracy) {
        if (lat == null || lng == null) {
            return;
        }
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180 || lat.isNaN() || lng.isNaN()) {
            throw ApiException.badRequest("INVALID_LOCATION", "Ungültiger Standort");
        }
        m.setLocation(BigDecimal.valueOf(lat).setScale(6, RoundingMode.HALF_UP),
                BigDecimal.valueOf(lng).setScale(6, RoundingMode.HALF_UP),
                accuracy == null ? null : Math.max(0, Math.min(accuracy, 100_000)));
    }

    private static String trimTo(String s, int max) {
        if (s == null) {
            return null;
        }
        String t = s.strip();
        if (t.isEmpty()) {
            return null;
        }
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static String preview(String body) {
        if (body == null) {
            return null;
        }
        return body.length() > 80 ? body.substring(0, 80) + "…" : body;
    }
}
