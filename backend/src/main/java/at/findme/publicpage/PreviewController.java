package at.findme.publicpage;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import at.findme.common.security.AppUserPrincipal;
import at.findme.item.ItemService;

/** Vorschau der öffentlichen Kontaktseite für den Eigentümer (C10) – ohne Aufrufzählung. */
@RestController
public class PreviewController {

    private final ItemService items;
    private final PublicPageService pages;

    public PreviewController(ItemService items, PublicPageService pages) {
        this.items = items;
        this.pages = pages;
    }

    @GetMapping("/api/items/{id}/preview")
    @Transactional(readOnly = true)
    public PublicPageService.PublicPage preview(@AuthenticationPrincipal AppUserPrincipal user, @PathVariable long id,
                                                @RequestParam(required = false) String lang) {
        return pages.page(items.owned(id, user.getId()), lang == null ? user.getLanguage() : lang, true);
    }
}
