package at.findme.abuse;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import at.findme.common.error.ApiException;
import at.findme.common.security.AppUserPrincipal;
import at.findme.conversation.ConversationService;
import at.findme.conversation.Party;
import at.findme.qr.QrCode;
import at.findme.qr.QrService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Missbrauch melden durch angemeldete Benutzer (POST /api/reports). */
@RestController
@Tag(name = "Missbrauch")
public class ReportController {

    public record ReportRequest(@NotBlank @Size(max = 32) String reason, @Size(max = 2000) String details,
                                Long conversationId, Long messageId, @Size(max = 32) String qrToken) {
    }

    private final AbuseService abuse;
    private final ConversationService conversations;
    private final QrService qr;

    public ReportController(AbuseService abuse, ConversationService conversations, QrService qr) {
        this.abuse = abuse;
        this.conversations = conversations;
        this.qr = qr;
    }

    @PostMapping("/api/reports")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> report(@AuthenticationPrincipal AppUserPrincipal user, @Valid @RequestBody ReportRequest req) {
        if (req.conversationId() != null) {
            conversations.report(conversations.ownerConversation(req.conversationId(), user.getId()), Party.OWNER,
                    user.getId(), req.messageId(), req.reason(), req.details());
            return Map.of("status", "REPORTED");
        }
        if (req.qrToken() != null) {
            QrCode code = qr.byToken(req.qrToken()).orElseThrow(ApiException::notFound);
            AbuseReport r = abuse.create("USER", user.getId(),
                    new AbuseService.Target(null, null, code.getId(), code.getItemId()), req.reason(), req.details());
            return Map.of("status", "REPORTED", "id", r.getId());
        }
        throw ApiException.badRequest("TARGET_REQUIRED", "Bitte gib an, was gemeldet werden soll");
    }
}
