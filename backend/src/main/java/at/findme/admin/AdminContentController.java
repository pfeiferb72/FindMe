package at.findme.admin;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import at.findme.common.audit.AuditService;
import at.findme.common.error.ApiException;
import at.findme.common.security.AppUserPrincipal;
import at.findme.item.ItemCategory;
import at.findme.item.ItemCategoryRepository;
import at.findme.item.ItemType;
import at.findme.plan.Plan;
import at.findme.plan.PlanRepository;
import at.findme.qr.LabelSize;
import at.findme.qr.QrCode;
import at.findme.qr.QrCodeRepository;
import at.findme.qr.QrStatus;
import at.findme.qr.QrStockService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Gegenstands-, QR-Code-, Kategorie- und Tarifverwaltung (Kap. 7.2, 7.5). */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Administration – Inhalte")
public class AdminContentController {

    public record ReasonRequest(@Size(max = 1000) String reason) {
    }

    public record StockRequest(@Min(1) @Max(1000) int quantity, @NotBlank String itemType, @Size(max = 500) String note,
                               String labelSize, @Size(max = 5) String language) {
    }

    public record CategoryRequest(@Pattern(regexp = "[A-Z0-9_]{2,40}") String code, @Size(max = 80) String nameDe,
                                  @Size(max = 80) String nameEn, Integer sortOrder, Boolean active) {
    }

    public record PlanRequest(@Pattern(regexp = "[A-Z0-9_]{2,30}") String code, @Size(max = 80) String name,
                              @Min(0) Integer priceCents, @Pattern(regexp = "[A-Z]{3}") String currency,
                              @Pattern(regexp = "MONTH|YEAR|CUSTOM") String billingPeriod, @Min(0) Integer maxItems,
                              @Min(1) Integer maxQrPerItem, @Size(max = 2000) String features, Boolean active,
                              Boolean publicVisible, Integer sortOrder) {
    }

    private final JdbcTemplate jdbc;
    private final QrCodeRepository codes;
    private final QrStockService stock;
    private final ItemCategoryRepository categories;
    private final PlanRepository plans;
    private final AuditService audit;

    public AdminContentController(JdbcTemplate jdbc, QrCodeRepository codes, QrStockService stock,
                                  ItemCategoryRepository categories, PlanRepository plans, AuditService audit) {
        this.jdbc = jdbc;
        this.codes = codes;
        this.stock = stock;
        this.categories = categories;
        this.plans = plans;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- Gegenstände (ADM07)

    @GetMapping("/items")
    public Map<String, Object> items(@RequestParam(required = false) String q, @RequestParam(required = false) Long ownerId,
                                     @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        AdminQueries w = new AdminQueries();
        if (q != null && !q.isBlank()) {
            String like = AdminQueries.like(q.trim());
            w.and("lower(i.name) like ? or lower(u.email) like ?", like, like);
        }
        if (ownerId != null) {
            w.and("i.owner_id = ?", ownerId);
        }
        int s = AdminQueries.size(size);
        Long total = jdbc.queryForObject("select count(*) from items i join users u on u.id = i.owner_id" + w.where(), Long.class, w.args());
        List<Map<String, Object>> rows = jdbc.queryForList("select i.id, i.name, i.item_type, i.lost_status, i.active, "
                + "i.created_at, i.deleted_at, i.owner_id, u.email as owner_email, c.code as category, "
                + "(select count(*) from qr_codes q where q.item_id = i.id) as qr_codes, "
                + "(select count(*) from conversations cv where cv.item_id = i.id) as conversations "
                + "from items i join users u on u.id = i.owner_id join item_categories c on c.id = i.category_id"
                + w.where() + " order by i.created_at desc limit ? offset ?", w.args(s, AdminQueries.offset(page, s)));
        return Map.of("items", rows, "total", total == null ? 0 : total);
    }

    // ---------------------------------------------------------------- QR-Codes

    @GetMapping("/qr")
    public List<Map<String, Object>> findQr(@RequestParam String q) {
        String term = q.trim();
        AdminQueries w = new AdminQueries();
        if (term.matches("\\d{1,18}")) {
            w.and("q.id = ? or q.token = ?", Long.parseLong(term), term);
        } else {
            String token = term.contains("/f/") ? term.substring(term.lastIndexOf("/f/") + 3) : term;
            w.and("q.token = ?", token);
        }
        return jdbc.queryForList("select q.id, q.token, q.status, q.label_text, q.scan_count, q.last_scanned_at, q.created_at, "
                + "q.deactivated_at, q.deactivated_reason, q.stock_batch_id, q.stock_item_type, q.item_id, i.name as item_name, "
                + "i.owner_id, u.email as owner_email, "
                + "(select count(*) from conversations c where c.qr_code_id = q.id) as conversations, "
                + "(select count(*) from abuse_reports a where a.qr_code_id = q.id) as reports, "
                + "(select a.failed_attempts from activation_codes a where a.qr_code_id = q.id) as activation_failed_attempts "
                + "from qr_codes q left join items i on i.id = q.item_id left join users u on u.id = i.owner_id"
                + w.where() + " limit 20", w.args());
    }

    @PostMapping("/qr/{id}/deactivate")
    @Transactional
    public Map<String, String> deactivateQr(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id,
                                            @Valid @RequestBody ReasonRequest req) {
        QrCode q = codes.findById(id).orElseThrow(ApiException::notFound);
        q.deactivate("ADMIN");
        audit.admin(admin, "QR_DEACTIVATED", "QR_CODE", id, req.reason(), null);
        return Map.of("status", q.getStatus().name());
    }

    @PostMapping("/qr/{id}/reactivate")
    @Transactional
    public Map<String, String> reactivateQr(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id,
                                            @Valid @RequestBody ReasonRequest req) {
        QrCode q = codes.findById(id).orElseThrow(ApiException::notFound);
        if (q.getStatus() != QrStatus.DEACTIVATED) {
            throw ApiException.conflict("NOT_DEACTIVATED", "Der Code ist nicht deaktiviert");
        }
        q.setStatus(q.getItemId() == null ? QrStatus.UNASSIGNED : QrStatus.ACTIVE);
        q.setDeactivatedAt(null);
        q.setDeactivatedReason(null);
        audit.admin(admin, "QR_REACTIVATED", "QR_CODE", id, req.reason(), null);
        return Map.of("status", q.getStatus().name());
    }

    /** Unaktivierte Vorratscodes einer Charge können gesammelt gesperrt werden (z. B. bei Verlust einer Lieferung). */
    @PostMapping("/qr-stock/{batchId}/deactivate")
    @Transactional
    public Map<String, Integer> deactivateBatch(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long batchId,
                                                @Valid @RequestBody ReasonRequest req) {
        int n = jdbc.update("update qr_codes set status = 'DEACTIVATED', deactivated_at = now(), deactivated_reason = 'ADMIN' "
                + "where stock_batch_id = ? and status = 'UNASSIGNED'", batchId);
        audit.admin(admin, "QR_BATCH_DEACTIVATED", "QR_BATCH", batchId, req.reason(), "codes=" + n);
        return Map.of("deactivated", n);
    }

    @GetMapping("/qr-stock")
    public List<Map<String, Object>> batches() {
        return jdbc.queryForList("select b.id, b.quantity, b.item_type, b.note, b.created_at, u.email as created_by, "
                + "(select count(*) from qr_codes q where q.stock_batch_id = b.id and q.status = 'UNASSIGNED') as unassigned, "
                + "(select count(*) from qr_codes q where q.stock_batch_id = b.id and q.item_id is not null) as assigned "
                + "from qr_stock_batches b left join users u on u.id = b.created_by order by b.created_at desc limit 200");
    }

    /** Erzeugt Vorratscodes und liefert einmalig ZIP mit Aufkleber-PDF und Aktivierungsschlüsseln. */
    @PostMapping("/qr-stock")
    @Transactional
    public ResponseEntity<byte[]> generateStock(@AuthenticationPrincipal AppUserPrincipal admin,
                                                @Valid @RequestBody StockRequest req) {
        ItemType type;
        try {
            type = ItemType.valueOf(req.itemType().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("INVALID_TYPE", "Art muss FINDME oder CONTACTME sein");
        }
        QrStockService.Batch batch = stock.generate(admin.getId(), req.quantity(), type, req.note(),
                LabelSize.parse(req.labelSize()), req.language() == null ? "de" : req.language());
        audit.admin(admin, "QR_STOCK_GENERATED", "QR_BATCH", batch.batchId(), req.note(),
                "quantity=" + req.quantity() + "; type=" + type);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"findme-charge-" + batch.batchId() + ".zip\"")
                .header("X-Batch-Id", String.valueOf(batch.batchId()))
                .body(batch.zip());
    }

    // ---------------------------------------------------------------- Kategorien

    @GetMapping("/categories")
    public List<ItemCategory> listCategories() {
        return categories.findAllByOrderBySortOrder();
    }

    @PostMapping("/categories")
    @Transactional
    public ItemCategory createCategory(@AuthenticationPrincipal AppUserPrincipal admin, @Valid @RequestBody CategoryRequest req) {
        if (req.code() == null || req.nameDe() == null || req.nameEn() == null) {
            throw ApiException.badRequest("INCOMPLETE", "Code, deutscher und englischer Name sind erforderlich");
        }
        if (categories.findByCode(req.code()).isPresent()) {
            throw ApiException.conflict("DUPLICATE", "Kategorie existiert bereits");
        }
        ItemCategory c = new ItemCategory();
        c.setCode(req.code());
        applyCategory(c, req);
        c = categories.save(c);
        audit.admin(admin, "CATEGORY_CREATED", "CATEGORY", c.getId(), null, req.code());
        return c;
    }

    @PatchMapping("/categories/{id}")
    @Transactional
    public ItemCategory updateCategory(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable int id,
                                       @Valid @RequestBody CategoryRequest req) {
        ItemCategory c = categories.findById(id).orElseThrow(ApiException::notFound);
        applyCategory(c, req);
        audit.admin(admin, "CATEGORY_UPDATED", "CATEGORY", id, null, c.getCode());
        return c;
    }

    private static void applyCategory(ItemCategory c, CategoryRequest req) {
        if (req.nameDe() != null) c.setNameDe(req.nameDe().trim());
        if (req.nameEn() != null) c.setNameEn(req.nameEn().trim());
        if (req.sortOrder() != null) c.setSortOrder(req.sortOrder());
        if (req.active() != null) c.setActive(req.active());
    }

    // ---------------------------------------------------------------- Tarife

    @GetMapping("/plans")
    public List<Plan> listPlans() {
        return plans.findAllByOrderBySortOrder();
    }

    @PostMapping("/plans")
    @Transactional
    public Plan createPlan(@AuthenticationPrincipal AppUserPrincipal admin, @Valid @RequestBody PlanRequest req) {
        if (req.code() == null || req.name() == null || req.maxItems() == null) {
            throw ApiException.badRequest("INCOMPLETE", "Code, Name und Gegenstandslimit sind erforderlich");
        }
        if (plans.findByCode(req.code()).isPresent()) {
            throw ApiException.conflict("DUPLICATE", "Tarif existiert bereits");
        }
        Plan p = new Plan();
        p.setCode(req.code());
        applyPlan(p, req);
        p = plans.save(p);
        audit.admin(admin, "PLAN_CREATED", "PLAN", p.getId(), null, req.code());
        return p;
    }

    @PatchMapping("/plans/{id}")
    @Transactional
    public Plan updatePlan(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable int id,
                           @Valid @RequestBody PlanRequest req) {
        Plan p = plans.findById(id).orElseThrow(ApiException::notFound);
        applyPlan(p, req);
        audit.admin(admin, "PLAN_UPDATED", "PLAN", id, null, p.getCode());
        return p;
    }

    private static void applyPlan(Plan p, PlanRequest req) {
        if (req.name() != null) p.setName(req.name().trim());
        if (req.priceCents() != null) p.setPriceCents(req.priceCents());
        if (req.currency() != null) p.setCurrency(req.currency());
        if (req.billingPeriod() != null) p.setBillingPeriod(req.billingPeriod());
        if (req.maxItems() != null) p.setMaxItems(req.maxItems());
        if (req.maxQrPerItem() != null) p.setMaxQrPerItem(req.maxQrPerItem());
        if (req.features() != null) p.setFeatures(req.features());
        if (req.active() != null) p.setActive(req.active());
        if (req.publicVisible() != null) p.setPublicVisible(req.publicVisible());
        if (req.sortOrder() != null) p.setSortOrder(req.sortOrder());
    }
}
