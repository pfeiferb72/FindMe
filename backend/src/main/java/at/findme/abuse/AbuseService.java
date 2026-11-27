package at.findme.abuse;

import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.error.ApiException;

/** Entgegennahme von Missbrauchsmeldungen (T14). Die Bearbeitung erfolgt im Administrationsbereich. */
@Service
public class AbuseService {

    public static final Set<String> REASONS = Set.of("SPAM", "HARASSMENT", "FRAUD", "ILLEGAL", "PRIVACY", "OTHER");

    /** Bezugsobjekte einer Meldung. */
    public record Target(Long conversationId, Long messageId, Long qrCodeId, Long itemId) {
    }

    private final AbuseReportRepository reports;

    public AbuseService(AbuseReportRepository reports) {
        this.reports = reports;
    }

    @Transactional
    public AbuseReport create(String reporterKind, Long reporterUserId, Target target, String reason, String details) {
        String r = reason == null ? "" : reason.trim().toUpperCase();
        if (!REASONS.contains(r)) {
            throw ApiException.badRequest("INVALID_REASON", "Unbekannter Meldegrund");
        }
        AbuseReport report = new AbuseReport();
        report.setReporterKind(reporterKind);
        report.setReporterUserId(reporterUserId);
        report.setConversationId(target.conversationId());
        report.setMessageId(target.messageId());
        report.setQrCodeId(target.qrCodeId());
        report.setItemId(target.itemId());
        report.setReason(r);
        report.setDetails(details == null ? null : details.trim().substring(0, Math.min(details.trim().length(), 2000)));
        return reports.save(report);
    }
}
