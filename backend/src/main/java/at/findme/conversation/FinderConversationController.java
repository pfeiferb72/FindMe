package at.findme.conversation;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

import at.findme.conversation.ConversationDtos.ConversationView;
import at.findme.conversation.ConversationDtos.MessageDto;
import at.findme.conversation.ConversationDtos.ShareDto;
import at.findme.storage.AttachmentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/**
 * Konversation aus Sicht des nicht registrierten Finders. Jeder Aufruf verlangt ein gültiges
 * Zugangstoken (Cookie oder Header {@code X-Finder-Token}).
 */
@RestController
@RequestMapping("/api/public/conversations/{publicId}")
@Tag(name = "Konversationen (Finder)")
public class FinderConversationController {

    private final ConversationService service;
    private final FinderAccessService access;
    private final AttachmentService attachments;

    public FinderConversationController(ConversationService service, FinderAccessService access,
                                        AttachmentService attachments) {
        this.service = service;
        this.access = access;
        this.attachments = attachments;
    }

    /** Tauscht ein Token aus dem persönlichen Link gegen ein Sitzungs-Cookie (Wiederaufruf). */
    @PostMapping("/session")
    public ConversationView session(@PathVariable String publicId, @Valid @RequestBody PublicRequests.TokenRequest req,
                                    HttpServletResponse response) {
        Conversation c = access.authenticateToken(publicId, req.token());
        access.setCookie(response, publicId, req.token());
        return service.view(c, Party.FINDER);
    }

    /** Entfernt den Zugang auf diesem Gerät und widerruft das verwendete Token. */
    @DeleteMapping("/session")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@PathVariable String publicId, HttpServletRequest request, HttpServletResponse response) {
        access.authenticate(publicId, request);
        access.revoke(publicId, request);
        access.clearCookie(response, publicId);
    }

    @GetMapping
    public ConversationView get(@PathVariable String publicId, HttpServletRequest request) {
        return service.view(access.authenticate(publicId, request), Party.FINDER);
    }

    @GetMapping("/messages")
    public List<MessageDto> messages(@PathVariable String publicId, @RequestParam(required = false) Long after,
                                     HttpServletRequest request) {
        return service.messagesAfter(access.authenticate(publicId, request), Party.FINDER, after);
    }

    @PostMapping("/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageDto send(@PathVariable String publicId, @Valid @RequestBody PublicRequests.MessageRequest req,
                           HttpServletRequest request) {
        return service.post(access.authenticate(publicId, request), Party.FINDER, req.body(), req.latitude(),
                req.longitude(), req.accuracy());
    }

    @PostMapping(value = "/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MessageDto upload(@PathVariable String publicId, @RequestParam("file") MultipartFile file,
                             @RequestParam(value = "caption", required = false) String caption,
                             HttpServletRequest request) {
        return service.postImage(access.authenticate(publicId, request), Party.FINDER, file, caption);
    }

    @GetMapping("/attachments/{attachmentId}")
    public ResponseEntity<byte[]> attachment(@PathVariable String publicId, @PathVariable long attachmentId,
                                             HttpServletRequest request) {
        return attachments.serve(service.attachment(access.authenticate(publicId, request), attachmentId));
    }

    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@PathVariable String publicId, HttpServletRequest request) {
        service.markRead(access.authenticate(publicId, request), Party.FINDER);
    }

    @PostMapping("/share")
    @ResponseStatus(HttpStatus.CREATED)
    public ShareDto share(@PathVariable String publicId, @Valid @RequestBody PublicRequests.ShareRequest req,
                          HttpServletRequest request) {
        return service.share(access.authenticate(publicId, request), Party.FINDER, req.name(), req.email(),
                req.phone(), req.confirmed());
    }

    @DeleteMapping("/share/{shareId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeShare(@PathVariable String publicId, @PathVariable long shareId, HttpServletRequest request) {
        service.revokeShare(access.authenticate(publicId, request), Party.FINDER, shareId);
    }

    @PostMapping("/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(@PathVariable String publicId, HttpServletRequest request) {
        service.close(access.authenticate(publicId, request), Party.FINDER);
    }

    @PostMapping("/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void block(@PathVariable String publicId, HttpServletRequest request) {
        service.block(access.authenticate(publicId, request), Party.FINDER);
    }

    @PostMapping("/email")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void email(@PathVariable String publicId, @Valid @RequestBody PublicRequests.EmailRequest req,
                      HttpServletRequest request) {
        service.setFinderEmail(access.authenticate(publicId, request), req.email());
    }

    @PostMapping("/report")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> report(@PathVariable String publicId, @Valid @RequestBody PublicRequests.ReportRequest req,
                                      HttpServletRequest request) {
        service.report(access.authenticate(publicId, request), Party.FINDER, null, req.messageId(), req.reason(),
                req.details());
        return Map.of("status", "REPORTED");
    }
}
