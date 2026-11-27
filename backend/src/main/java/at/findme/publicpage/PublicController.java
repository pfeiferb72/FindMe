package at.findme.publicpage;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import at.findme.abuse.AbuseService;
import at.findme.common.config.AppProperties;
import at.findme.common.error.ApiException;
import at.findme.common.settings.SettingsService;
import at.findme.conversation.ConversationService;
import at.findme.conversation.FinderAccessService;
import at.findme.conversation.PublicRequests;
import at.findme.item.Item;
import at.findme.item.ItemService;
import at.findme.notification.NotificationService;
import at.findme.notification.NotificationType;
import at.findme.qr.QrCode;
import at.findme.qr.QrService;
import at.findme.storage.AttachmentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/** Öffentliche Schnittstellen ohne Anmeldung (Finder-Frontend). */
@RestController
@RequestMapping("/api/public")
@Tag(name = "Öffentlich")
public class PublicController {

    public record ContactResponse(String conversationId, String accessToken, String resumeLink) {
    }

    private final QrService qr;
    private final PublicPageService pages;
    private final ConversationService conversations;
    private final FinderAccessService access;
    private final ItemService items;
    private final AttachmentService attachments;
    private final AbuseService abuse;
    private final NotificationService notifications;
    private final SettingsService settings;
    private final BotGuard bot;
    private final AppProperties props;

    public PublicController(QrService qr, PublicPageService pages, ConversationService conversations,
                            FinderAccessService access, ItemService items, AttachmentService attachments,
                            AbuseService abuse, NotificationService notifications, SettingsService settings,
                            BotGuard bot, AppProperties props) {
        this.qr = qr;
        this.pages = pages;
        this.conversations = conversations;
        this.access = access;
        this.items = items;
        this.attachments = attachments;
        this.abuse = abuse;
        this.notifications = notifications;
        this.settings = settings;
        this.bot = bot;
        this.props = props;
    }

    /** Öffentliche Konfiguration und Texte; setzt nebenbei das CSRF-Cookie. */
    @GetMapping("/config")
    public Map<String, Object> config(CsrfToken csrf) {
        if (csrf != null) {
            csrf.getToken();
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("languages", settings.getList("system.supportedLanguages"));
        m.put("maintenance", settings.maintenanceMode());
        m.put("maintenanceMessage", settings.getString("system.maintenanceMessage", ""));
        m.put("registrationOpen", settings.getBool("system.registrationOpen", true));
        m.put("powDifficulty", bot.difficulty());
        m.put("footer", Map.of("de", settings.localized("text.footer", "de"), "en", settings.localized("text.footer", "en")));
        m.put("privacyUrl", settings.getString("text.privacyUrl", "/privacy"));
        m.put("imprintUrl", settings.getString("text.imprintUrl", "/imprint"));
        m.put("baseUrl", props.baseUrl());
        return m;
    }

    /** Liefert einen öffentlichen Text ({@code text.<key>.<lang>}), z. B. Datenschutzerklärung. */
    @GetMapping("/texts/{key}")
    public Map<String, String> text(@PathVariable String key, @RequestParam(defaultValue = "de") String lang) {
        if (!key.matches("[a-zA-Z0-9_.]{1,60}")) {
            throw ApiException.notFound();
        }
        String value = settings.localized("text." + key, lang);
        if (value == null || value.isBlank()) {
            throw ApiException.notFound();
        }
        return Map.of("key", key, "text", value);
    }

    @GetMapping("/challenge")
    public Map<String, Object> challenge() {
        return Map.of("challenge", bot.issue(), "difficulty", bot.difficulty());
    }

    /** Aufruf eines QR-Codes (T05). Erfasst den Aufruf, gibt aber keinerlei Konversationsdaten preis (T10). */
    @GetMapping("/f/{token}")
    @Transactional
    public PublicPageService.PublicPage page(@PathVariable String token, @RequestParam(required = false) String lang,
                                             @RequestHeader(value = "User-Agent", required = false) String userAgent,
                                             @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
        QrCode code = qr.byToken(token).orElseThrow(ApiException::notFound);
        Instant previousScan = code.getLastScannedAt();
        qr.recordScan(code.getId(), userAgent);
        PublicPageService.Resolved resolved = pages.resolve(code);
        if (resolved.state() == PublicPageService.State.ACTIVE && settings.getBool("notifications.scanTriggersEmail", false)
                && (previousScan == null || previousScan.isBefore(Instant.now().minus(1, ChronoUnit.HOURS)))) {
            Item item = resolved.item();
            notifications.notifyUser(item.getOwnerId(), NotificationType.QR_SCANNED, "QR-Code gescannt", "QR code scanned",
                    item.getName(), "/app/items/" + item.getId(), "QR_SCANNED", Map.of("item", item.getName()));
        }
        return pages.page(resolved, lang != null ? lang : acceptLanguage, false);
    }

    @GetMapping("/f/{token}/photo")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> photo(@PathVariable String token) {
        QrCode code = qr.byToken(token).orElseThrow(ApiException::notFound);
        PublicPageService.Resolved resolved = pages.resolve(code);
        if (resolved.state() != PublicPageService.State.ACTIVE || !resolved.item().isShowPhoto()) {
            throw ApiException.notFound();
        }
        return attachments.serve(items.photo(resolved.item()));
    }

    /** Konversation beginnen (T06) – ohne Registrierung. */
    @PostMapping("/f/{token}/contact")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ContactResponse contact(@PathVariable String token, @Valid @RequestBody PublicRequests.ContactRequest req,
                                   HttpServletResponse response) {
        bot.check(req.powChallenge(), req.powNonce(), req.website());
        QrCode code = qr.byToken(token).orElseThrow(ApiException::notFound);
        PublicPageService.Resolved resolved = pages.resolve(code);
        if (resolved.state() != PublicPageService.State.ACTIVE) {
            throw ApiException.gone("QR_INACTIVE", "Über diesen Code ist derzeit keine Kontaktaufnahme möglich");
        }
        ConversationService.StartResult result = conversations.start(code, resolved.item(),
                new ConversationService.StartCommand(req.message(), req.foundLocation(), req.latitude(), req.longitude(),
                        req.accuracy(), req.email(), req.language()));
        access.setCookie(response, result.conversation().getPublicId(), result.accessToken());
        return new ContactResponse(result.conversation().getPublicId(), result.accessToken(), result.resumeLink());
    }

    /** Meldung missbräuchlicher Inhalte direkt von der Finder-Seite. */
    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, String> report(@Valid @RequestBody PublicRequests.PublicReportRequest req) {
        bot.check(req.powChallenge(), req.powNonce(), null);
        QrCode code = qr.byToken(req.qrToken()).orElseThrow(ApiException::notFound);
        abuse.create("ANONYMOUS", null, new AbuseService.Target(null, null, code.getId(), code.getItemId()),
                req.reason(), req.details());
        return Map.of("status", "REPORTED");
    }

    @PostMapping("/finder-recover")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> recover(@Valid @RequestBody PublicRequests.RecoverRequest req) {
        bot.check(req.powChallenge(), req.powNonce(), req.website());
        conversations.recover(req.email());
        return Map.of("status", "IF_KNOWN_EMAIL_SENT");
    }

    @PostMapping("/finder-email/verify")
    public Map<String, String> verifyFinderEmail(@Valid @RequestBody PublicRequests.TokenRequest req) {
        conversations.verifyFinderEmail(req.token());
        return Map.of("status", "VERIFIED");
    }
}
