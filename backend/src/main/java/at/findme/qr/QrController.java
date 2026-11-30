package at.findme.qr;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import at.findme.common.error.ApiException;
import at.findme.common.security.AppUserPrincipal;
import at.findme.item.Item;
import at.findme.item.ItemRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/qr")
@Tag(name = "QR-Codes")
public class QrController {

    public record LabelRequest(@Size(max = 60) String label) {
    }

    public record SheetRequest(@NotEmpty @Size(max = 500) List<Long> qrIds, String size, Integer copies) {
    }

    public record ActivateRequest(@NotBlank @Size(max = 32) String token, @NotBlank @Size(max = 32) String activationKey,
                                  @NotNull Long itemId) {
    }

    private final QrService qr;
    private final QrImageService images;
    private final LabelPdfService pdf;
    private final ItemRepository items;

    public QrController(QrService qr, QrImageService images, LabelPdfService pdf, ItemRepository items) {
        this.qr = qr;
        this.images = images;
        this.pdf = pdf;
        this.items = items;
    }

    @GetMapping("/{id}")
    public QrDto get(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        return qr.dto(qr.owned(id, user.getId()));
    }

    @PatchMapping("/{id}")
    public QrDto label(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                       @Valid @RequestBody LabelRequest req) {
        return qr.dto(qr.updateLabel(id, user.getId(), req.label()));
    }

    @PostMapping("/{id}/deactivate")
    public QrDto deactivate(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        return qr.dto(qr.deactivate(id, user.getId()));
    }

    @PostMapping("/{id}/reactivate")
    public QrDto reactivate(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        return qr.dto(qr.reactivate(id, user.getId()));
    }

    @PostMapping("/{id}/replace")
    public QrDto replace(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        return qr.dto(qr.replace(id, user.getId()));
    }

    @GetMapping("/{id}/stats")
    public Map<String, Object> stats(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                                     @RequestParam(defaultValue = "30") int days) {
        QrCode q = qr.owned(id, user.getId());
        return Map.of("qrId", q.getId(), "scanCount", q.getScanCount(), "daily", qr.dailyScans(q.getId(), days));
    }

    @GetMapping("/{id}/png")
    public ResponseEntity<byte[]> png(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                                      @RequestParam(defaultValue = "800") int size) {
        QrCode q = qr.owned(id, user.getId());
        return file(images.png(qr.url(q), size), MediaType.IMAGE_PNG, "findme-" + q.getId() + ".png");
    }

    @GetMapping("/{id}/svg")
    public ResponseEntity<byte[]> svg(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        QrCode q = qr.owned(id, user.getId());
        return file(images.svg(qr.url(q)).getBytes(StandardCharsets.UTF_8), MediaType.valueOf("image/svg+xml"),
                "findme-" + q.getId() + ".svg");
    }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                                      @RequestParam(required = false) String size,
                                      @RequestParam(required = false) String label) {
        QrCode q = qr.owned(id, user.getId());
        Item item = items.findById(q.getItemId()).orElseThrow(ApiException::notFound);
        String text = label != null ? QrService.cleanLabel(label) : q.getLabelText();
        byte[] doc = pdf.single(new LabelPdfService.LabelSpec(qr.url(q), item.getItemType(), text, user.getLanguage(), null),
                LabelSize.parse(size));
        return file(doc, MediaType.APPLICATION_PDF, "findme-etikett-" + q.getId() + ".pdf");
    }

    /** Mehrere Etiketten auf A4 (C06); optional mehrere Exemplare je Code. */
    @PostMapping("/sheet")
    public ResponseEntity<byte[]> sheet(@AuthenticationPrincipal AppUserPrincipal user, @Valid @RequestBody SheetRequest req) {
        List<QrCode> owned = qr.ownedMany(req.qrIds(), user.getId());
        if (owned.isEmpty()) {
            throw ApiException.notFound();
        }
        int copies = req.copies() == null ? 1 : Math.max(1, Math.min(req.copies(), 50));
        List<LabelPdfService.LabelSpec> specs = new ArrayList<>();
        for (QrCode q : owned) {
            Item item = items.findById(q.getItemId()).orElseThrow(ApiException::notFound);
            for (int i = 0; i < copies; i++) {
                specs.add(new LabelPdfService.LabelSpec(qr.url(q), item.getItemType(), q.getLabelText(),
                        user.getLanguage(), null));
            }
        }
        if (specs.size() > 1000) {
            throw ApiException.badRequest("TOO_MANY_LABELS", "Maximal 1000 Etiketten pro Bogen-Datei");
        }
        return file(pdf.sheet(specs, LabelSize.parse(req.size())), MediaType.APPLICATION_PDF, "findme-etiketten-a4.pdf");
    }

    @PostMapping("/activate")
    public QrDto activate(@AuthenticationPrincipal AppUserPrincipal user, @Valid @RequestBody ActivateRequest req) {
        return qr.dto(qr.activateStockCode(user.getId(), req.token(), req.activationKey(), req.itemId()));
    }

    static ResponseEntity<byte[]> file(byte[] data, MediaType type, String filename) {
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(data);
    }
}
