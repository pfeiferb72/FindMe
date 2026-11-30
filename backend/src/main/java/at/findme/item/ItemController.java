package at.findme.item;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import at.findme.common.security.AppUserPrincipal;
import at.findme.qr.QrDto;
import at.findme.qr.QrService;
import at.findme.storage.AttachmentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/items")
@Tag(name = "Gegenstände")
public class ItemController {

    public record StatusRequest(@NotBlank String status) {
    }

    public record QrCreateRequest(@Size(max = 60) String label) {
    }

    private final ItemService items;
    private final QrService qr;
    private final AttachmentService attachments;

    public ItemController(ItemService items, QrService qr, AttachmentService attachments) {
        this.items = items;
        this.qr = qr;
        this.attachments = attachments;
    }

    @GetMapping
    public List<ItemDto> list(@AuthenticationPrincipal AppUserPrincipal user) {
        return items.list(user.getId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ItemDto create(@AuthenticationPrincipal AppUserPrincipal user, @Valid @RequestBody ItemRequest req) {
        return items.create(user.getId(), req);
    }

    @GetMapping("/{id}")
    public ItemDto get(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        return items.get(id, user.getId());
    }

    @PatchMapping("/{id}")
    public ItemDto update(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                          @Valid @RequestBody ItemRequest req) {
        return items.update(id, user.getId(), req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        items.delete(id, user.getId());
    }

    @PostMapping("/{id}/status")
    public ItemDto status(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                          @Valid @RequestBody StatusRequest req) {
        return items.setStatus(id, user.getId(), req.status());
    }

    @PostMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ItemDto uploadPhoto(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                               @RequestParam("file") MultipartFile file) {
        return items.setPhoto(id, user.getId(), file);
    }

    @DeleteMapping("/{id}/photo")
    public ItemDto deletePhoto(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        return items.deletePhoto(id, user.getId());
    }

    @GetMapping("/{id}/photo")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> photo(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        return attachments.serve(items.photo(items.owned(id, user.getId())));
    }

    @GetMapping("/{id}/qr")
    public List<QrDto> qrCodes(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        items.owned(id, user.getId());
        return qr.forItem(id).stream().map(qr::dto).toList();
    }

    @PostMapping("/{id}/qr")
    @ResponseStatus(HttpStatus.CREATED)
    public QrDto createQr(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                          @Valid @RequestBody(required = false) QrCreateRequest req) {
        return qr.dto(qr.createForItem(user.getId(), id, req == null ? null : req.label()));
    }
}
