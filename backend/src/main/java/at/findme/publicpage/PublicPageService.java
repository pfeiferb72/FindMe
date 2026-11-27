package at.findme.publicpage;

import org.springframework.stereotype.Service;

import at.findme.common.settings.SettingsService;
import at.findme.item.Item;
import at.findme.item.ItemRepository;
import at.findme.item.ItemType;
import at.findme.item.LostStatus;
import at.findme.qr.QrCode;
import at.findme.qr.QrStatus;
import at.findme.user.User;
import at.findme.user.UserRepository;
import at.findme.user.UserStatus;

/** Baut die öffentliche Finder-Seite (Modul D) – nur freigegebene Angaben, keine personenbezogenen Daten. */
@Service
public class PublicPageService {

    /** Zustand eines aufgerufenen Codes. */
    public enum State { ACTIVE, INACTIVE, UNASSIGNED }

    public record PublicPage(String state, String itemType, String greeting, String defaultGreeting, String itemName,
                             String category, String description, boolean hasPhoto, String lostStatus,
                             String finderReward, int powDifficulty, boolean preview) {
    }

    /** Aufgelöster Code inklusive Gegenstand, falls erreichbar. */
    public record Resolved(QrCode qr, Item item, State state) {
    }

    private final ItemRepository items;
    private final UserRepository users;
    private final SettingsService settings;
    private final BotGuard bot;

    public PublicPageService(ItemRepository items, UserRepository users, SettingsService settings, BotGuard bot) {
        this.items = items;
        this.users = users;
        this.settings = settings;
        this.bot = bot;
    }

    public Resolved resolve(QrCode qr) {
        if (qr.getStatus() == QrStatus.UNASSIGNED) {
            return new Resolved(qr, null, State.UNASSIGNED);
        }
        if (qr.getStatus() != QrStatus.ACTIVE || qr.getItemId() == null) {
            return new Resolved(qr, null, State.INACTIVE);
        }
        Item item = items.findById(qr.getItemId()).orElse(null);
        if (item == null || !item.isPubliclyReachable()) {
            return new Resolved(qr, null, State.INACTIVE);
        }
        User owner = users.findById(item.getOwnerId()).orElse(null);
        if (owner == null || owner.getStatus() != UserStatus.ACTIVE) {
            return new Resolved(qr, null, State.INACTIVE);
        }
        return new Resolved(qr, item, State.ACTIVE);
    }

    public PublicPage page(Resolved r, String lang, boolean preview) {
        String l = settings.normalizeLanguage(lang);
        if (r.state() != State.ACTIVE) {
            String type = r.qr().getStockItemType() == null ? null : r.qr().getStockItemType().name();
            return new PublicPage(r.state().name(), type, null, null, null, null, null, false, null, null,
                    bot.difficulty(), preview);
        }
        return page(r.item(), l, preview);
    }

    public PublicPage page(Item item, String lang, boolean preview) {
        String l = settings.normalizeLanguage(lang);
        boolean findMe = item.getItemType() == ItemType.FINDME;
        String defaultGreeting = settings.localized(findMe ? "text.finder.findme" : "text.finder.contactme", l);
        return new PublicPage(State.ACTIVE.name(), item.getItemType().name(), item.getGreetingText(), defaultGreeting,
                item.isShowName() ? item.getName() : null,
                item.isShowCategory() ? item.getCategory().name(l) : null,
                item.isShowDescription() ? item.getDescription() : null,
                item.isShowPhoto() && item.getPhotoAttachmentId() != null,
                findMe && item.isShowLostStatus() && item.getLostStatus() != LostStatus.NORMAL ? item.getLostStatus().name() : null,
                findMe && item.isShowReward() ? item.getFinderReward() : null,
                bot.difficulty(), preview);
    }
}
