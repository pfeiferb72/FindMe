package at.findme.qr;

import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.audit.AuditService;
import at.findme.common.config.AppProperties;
import at.findme.common.crypto.Tokens;
import at.findme.common.error.ApiException;
import at.findme.common.web.ClientInfo;
import at.findme.item.Item;
import at.findme.item.ItemRepository;
import at.findme.plan.PlanService;

/** QR-Code-Verwaltung (Modul C) inkl. Aktivierung vorgedruckter Codes (Kap. 7.2). */
@Service
public class QrService {

    public static final int MAX_ACTIVATION_ATTEMPTS = 10;

    private final QrCodeRepository codes;
    private final ItemRepository items;
    private final PlanService plans;
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final AppProperties props;

    public QrService(QrCodeRepository codes, ItemRepository items, PlanService plans, JdbcTemplate jdbc,
                     AuditService audit, AppProperties props) {
        this.codes = codes;
        this.items = items;
        this.plans = plans;
        this.jdbc = jdbc;
        this.audit = audit;
        this.props = props;
    }

    public String url(QrCode q) {
        return props.finderUrl(q.getToken());
    }

    public QrDto dto(QrCode q) {
        return QrDto.of(q, url(q));
    }

    /** Erzeugt eine neue, garantiert eindeutige Kennung. */
    public String newToken() {
        for (int i = 0; i < 5; i++) {
            String t = Tokens.qrToken();
            if (!codes.existsByToken(t)) {
                return t;
            }
        }
        throw new IllegalStateException("Keine eindeutige Kennung erzeugbar");
    }

    @Transactional
    public QrCode createForItem(long ownerId, long itemId, String label) {
        Item item = items.findByIdAndOwnerIdAndDeletedAtIsNull(itemId, ownerId).orElseThrow(ApiException::notFound);
        long active = codes.countByItemIdAndStatus(item.getId(), QrStatus.ACTIVE);
        if (active >= plans.maxQrPerItem(ownerId)) {
            throw ApiException.conflict("QR_LIMIT_REACHED", "Die maximale Anzahl aktiver QR-Codes für diesen Gegenstand ist erreicht");
        }
        return codes.save(QrCode.forItem(newToken(), item.getId(), cleanLabel(label)));
    }

    public List<QrCode> forItem(long itemId) {
        return codes.findByItemIdOrderByCreatedAt(itemId);
    }

    public List<QrDto> forItems(java.util.Collection<Long> itemIds) {
        return codes.findByItemIdInOrderByCreatedAt(itemIds).stream().map(this::dto).toList();
    }

    public List<QrCode> ownedMany(java.util.Collection<Long> ids, long ownerId) {
        return codes.findOwned(ids, ownerId);
    }

    public QrCode owned(long qrId, long ownerId) {
        return codes.findOwned(qrId, ownerId).orElseThrow(ApiException::notFound);
    }

    @Transactional
    public QrCode updateLabel(long qrId, long ownerId, String label) {
        QrCode q = owned(qrId, ownerId);
        q.setLabelText(cleanLabel(label));
        return q;
    }

    @Transactional
    public QrCode deactivate(long qrId, long ownerId) {
        QrCode q = owned(qrId, ownerId);
        if (q.getStatus() == QrStatus.ACTIVE) {
            q.deactivate("OWNER");
        }
        return q;
    }

    /** Eigene Deaktivierung kann zurückgenommen werden – administrative nicht. */
    @Transactional
    public QrCode reactivate(long qrId, long ownerId) {
        QrCode q = owned(qrId, ownerId);
        if (q.getStatus() == QrStatus.DEACTIVATED) {
            if (!"OWNER".equals(q.getDeactivatedReason())) {
                throw ApiException.forbidden("QR_LOCKED", "Dieser Code wurde von FindMe gesperrt");
            }
            long active = codes.countByItemIdAndStatus(q.getItemId(), QrStatus.ACTIVE);
            if (active >= plans.maxQrPerItem(ownerId)) {
                throw ApiException.conflict("QR_LIMIT_REACHED", "Die maximale Anzahl aktiver QR-Codes ist erreicht");
            }
            q.setStatus(QrStatus.ACTIVE);
            q.setDeactivatedAt(null);
            q.setDeactivatedReason(null);
        }
        return q;
    }

    /** Ersatzcode (C09): alter Code wird abgelöst, neuer Code übernimmt die Beschriftung. */
    @Transactional
    public QrCode replace(long qrId, long ownerId) {
        QrCode old = owned(qrId, ownerId);
        if (old.getStatus() == QrStatus.REPLACED) {
            throw ApiException.conflict("QR_ALREADY_REPLACED", "Dieser Code wurde bereits ersetzt");
        }
        if (old.getStatus() == QrStatus.DEACTIVATED && !"OWNER".equals(old.getDeactivatedReason())) {
            throw ApiException.forbidden("QR_LOCKED", "Dieser Code wurde von FindMe gesperrt");
        }
        QrCode fresh = codes.save(QrCode.forItem(newToken(), old.getItemId(), old.getLabelText()));
        old.setStatus(QrStatus.REPLACED);
        old.setDeactivatedAt(Instant.now());
        old.setDeactivatedReason("REPLACED");
        old.setReplacedById(fresh.getId());
        return fresh;
    }

    public Optional<QrCode> byToken(String token) {
        if (!Tokens.isWellFormed(token, 8, 32)) {
            return Optional.empty();
        }
        return codes.findByToken(token);
    }

    /** Erfasst einen Aufruf (C12) – ohne IP-Adresse, nur mit grober Geräteklasse. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordScan(long qrId, String userAgent) {
        String device = ClientInfo.deviceClass(userAgent);
        jdbc.update("insert into scan_events (qr_code_id, device_class) values (?, ?)", qrId, device);
        if (!"BOT".equals(device)) {
            jdbc.update("update qr_codes set scan_count = scan_count + 1, last_scanned_at = now() where id = ?", qrId);
        }
    }

    /** Tägliche Aufrufe der letzten {@code days} Tage (lückenlos). */
    public List<Map<String, Object>> dailyScans(long qrId, int days) {
        int d = Math.max(1, Math.min(days, 365));
        Map<LocalDate, Long> counts = new LinkedHashMap<>();
        LocalDate today = LocalDate.now(java.time.ZoneOffset.UTC);
        for (int i = d - 1; i >= 0; i--) {
            counts.put(today.minusDays(i), 0L);
        }
        jdbc.query("select (scanned_at at time zone 'UTC')::date as d, count(*) from scan_events "
                        + "where qr_code_id = ? and device_class <> 'BOT' and scanned_at >= ? group by 1",
                rs -> {
                    LocalDate day = rs.getDate(1).toLocalDate();
                    long n = rs.getLong(2);
                    counts.computeIfPresent(day, (k, v) -> v + n);
                },
                qrId, Date.valueOf(today.minusDays(d - 1)));
        List<Map<String, Object>> out = new ArrayList<>();
        counts.forEach((k, v) -> out.add(Map.of("date", k.toString(), "scans", v)));
        return out;
    }

    /**
     * Ordnet einen vorgedruckten, noch nicht zugeordneten Code einem eigenen Gegenstand zu.
     * Ohne gültigen Aktivierungsschlüssel ist keine Übernahme möglich (T19).
     */
    @Transactional(noRollbackFor = ApiException.class)
    public QrCode activateStockCode(long ownerId, String token, String activationKey, long itemId) {
        QrCode q = byToken(token).filter(c -> c.getStatus() == QrStatus.UNASSIGNED)
                .orElseThrow(() -> ApiException.badRequest("ACTIVATION_FAILED", "Code oder Aktivierungsschlüssel ist ungültig"));
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select id, code_hash, failed_attempts from activation_codes where qr_code_id = ? and used_at is null for update",
                q.getId());
        if (rows.isEmpty()) {
            throw ApiException.badRequest("ACTIVATION_FAILED", "Code oder Aktivierungsschlüssel ist ungültig");
        }
        Map<String, Object> row = rows.get(0);
        int attempts = ((Number) row.get("failed_attempts")).intValue();
        if (attempts >= MAX_ACTIVATION_ATTEMPTS) {
            throw ApiException.forbidden("ACTIVATION_LOCKED", "Zu viele Fehlversuche – bitte wende dich an den Support");
        }
        String expected = (String) row.get("code_hash");
        if (!Tokens.constantTimeEquals(expected, Tokens.sha256Hex(Tokens.normalizeActivationKey(activationKey)))) {
            jdbc.update("update activation_codes set failed_attempts = failed_attempts + 1 where id = ?", row.get("id"));
            audit.security(ownerId, "ACTIVATION_FAILED", null, "QR " + q.getId());
            throw ApiException.badRequest("ACTIVATION_FAILED", "Code oder Aktivierungsschlüssel ist ungültig");
        }
        Item item = items.findByIdAndOwnerIdAndDeletedAtIsNull(itemId, ownerId).orElseThrow(ApiException::notFound);
        if (q.getStockItemType() != null && q.getStockItemType() != item.getItemType()) {
            throw ApiException.badRequest("TYPE_MISMATCH", "Dieser Code ist für " + q.getStockItemType() + "-Gegenstände vorgesehen");
        }
        if (codes.countByItemIdAndStatus(item.getId(), QrStatus.ACTIVE) >= plans.maxQrPerItem(ownerId)) {
            throw ApiException.conflict("QR_LIMIT_REACHED", "Die maximale Anzahl aktiver QR-Codes ist erreicht");
        }
        q.setItemId(item.getId());
        q.setStatus(QrStatus.ACTIVE);
        q.setAssignedAt(Instant.now());
        jdbc.update("update activation_codes set used_at = now(), used_by = ? where id = ?", ownerId, row.get("id"));
        audit.security(ownerId, "STOCK_CODE_ACTIVATED", null, "QR " + q.getId());
        return q;
    }

    static String cleanLabel(String label) {
        if (label == null) {
            return null;
        }
        String l = label.replaceAll("[\\p{Cntrl}]", " ").trim();
        if (l.isEmpty()) {
            return null;
        }
        return l.length() > 60 ? l.substring(0, 60) : l;
    }
}
