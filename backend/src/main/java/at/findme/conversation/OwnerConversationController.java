package at.findme.conversation;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import at.findme.common.security.AppUserPrincipal;
import at.findme.conversation.ConversationDtos.ConversationSummary;
import at.findme.conversation.ConversationDtos.ConversationView;
import at.findme.conversation.ConversationDtos.MessageDto;
import at.findme.conversation.ConversationDtos.ShareDto;
import at.findme.storage.AttachmentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Konversationen aus Sicht des Eigentümers. Jeder Aufruf prüft serverseitig, dass die
 * Konversation dem angemeldeten Benutzer gehört (T18) – die Kenntnis der ID genügt nicht.
 */
@RestController
@RequestMapping("/api/conversations")
@Tag(name = "Konversationen (Eigentümer)")
public class OwnerConversationController {

    private final ConversationService service;
    private final AttachmentService attachments;

    public OwnerConversationController(ConversationService service, AttachmentService attachments) {
        this.service = service;
        this.attachments = attachments;
    }

    @GetMapping
    public List<ConversationSummary> list(@AuthenticationPrincipal AppUserPrincipal user,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(required = false) Long itemId) {
        return service.summaries(user.getId(), status, itemId);
    }

    @GetMapping("/{id}")
    public ConversationView get(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        return service.view(service.ownerConversation(id, user.getId()), Party.OWNER);
    }

    @GetMapping("/{id}/messages")
    public List<MessageDto> messages(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                                     @RequestParam(required = false) Long after) {
        return service.messagesAfter(service.ownerConversation(id, user.getId()), Party.OWNER, after);
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageDto send(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                           @Valid @RequestBody PublicRequests.MessageRequest req) {
        return service.post(service.ownerConversation(id, user.getId()), Party.OWNER, req.body(), req.latitude(),
                req.longitude(), req.accuracy());
    }

    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MessageDto upload(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                             @RequestParam("file") MultipartFile file,
                             @RequestParam(value = "caption", required = false) String caption) {
        return service.postImage(service.ownerConversation(id, user.getId()), Party.OWNER, file, caption);
    }

    @GetMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<byte[]> attachment(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                                             @PathVariable long attachmentId) {
        return attachments.serve(service.attachment(service.ownerConversation(id, user.getId()), attachmentId));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        service.markRead(service.ownerConversation(id, user.getId()), Party.OWNER);
    }

    @PostMapping("/{id}/share")
    @ResponseStatus(HttpStatus.CREATED)
    public ShareDto share(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                          @Valid @RequestBody PublicRequests.ShareRequest req) {
        return service.share(service.ownerConversation(id, user.getId()), Party.OWNER, req.name(), req.email(),
                req.phone(), req.confirmed());
    }

    @DeleteMapping("/{id}/share/{shareId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeShare(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                            @PathVariable long shareId) {
        service.revokeShare(service.ownerConversation(id, user.getId()), Party.OWNER, shareId);
    }

    @PostMapping("/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        service.close(service.ownerConversation(id, user.getId()), Party.OWNER);
    }

    @PostMapping("/{id}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void block(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        service.block(service.ownerConversation(id, user.getId()), Party.OWNER);
    }

    @PostMapping("/{id}/report")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> report(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                                      @Valid @RequestBody PublicRequests.ReportRequest req) {
        service.report(service.ownerConversation(id, user.getId()), Party.OWNER, user.getId(), req.messageId(),
                req.reason(), req.details());
        return Map.of("status", "REPORTED");
    }
}
