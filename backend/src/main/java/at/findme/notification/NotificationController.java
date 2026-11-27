package at.findme.notification;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import at.findme.common.error.ApiException;
import at.findme.common.security.AppUserPrincipal;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    public record NotificationDto(Long id, String type, String title, String body, String link, Instant readAt,
                                  Instant createdAt) {
        static NotificationDto of(Notification n) {
            return new NotificationDto(n.getId(), n.getType(), n.getTitle(), n.getBody(), n.getLink(), n.getReadAt(),
                    n.getCreatedAt());
        }
    }

    private final NotificationRepository repo;

    public NotificationController(NotificationRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    public List<NotificationDto> list(@AuthenticationPrincipal AppUserPrincipal user,
                                      @RequestParam(defaultValue = "50") int limit) {
        return repo.findByUserIdOrderByCreatedAtDesc(user.getId(), PageRequest.of(0, Math.min(Math.max(limit, 1), 200)))
                .stream().map(NotificationDto::of).toList();
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unread(@AuthenticationPrincipal AppUserPrincipal user) {
        return Map.of("count", repo.countByUserIdAndReadAtIsNull(user.getId()));
    }

    @PostMapping("/{id}/read")
    @Transactional
    public void read(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id) {
        Notification n = repo.findByIdAndUserId(id, user.getId()).orElseThrow(ApiException::notFound);
        if (n.getReadAt() == null) {
            n.setReadAt(Instant.now());
        }
    }

    @PostMapping("/read-all")
    @Transactional
    public Map<String, Integer> readAll(@AuthenticationPrincipal AppUserPrincipal user) {
        return Map.of("updated", repo.markAllRead(user.getId(), Instant.now()));
    }
}
