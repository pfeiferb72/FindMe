package at.findme.item;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import at.findme.common.error.ApiException;
import at.findme.notification.NotificationService;
import at.findme.notification.NotificationType;
import at.findme.plan.PlanService;
import at.findme.qr.QrCode;
import at.findme.qr.QrDto;
import at.findme.qr.QrService;
import at.findme.qr.QrStatus;
import at.findme.storage.Attachment;
import at.findme.storage.AttachmentRepository;
import at.findme.storage.AttachmentService;
import at.findme.storage.ImageSanitizer;
import at.findme.user.User;
import at.findme.user.UserRepository;

/** Gegenstandsverwaltung (Modul B). */
@Service
public class ItemService {

    private final ItemRepository items;
    private final ItemCategoryRepository categories;
    private final UserRepository users;
    private final PlanService plans;
    private final QrService qr;
    private final AttachmentService attachments;
    private final AttachmentRepository attachmentRepo;
    private final NotificationService notifications;
    private final JdbcTemplate jdbc;

    public ItemService(ItemRepository items, ItemCategoryRepository categories, UserRepository users,
                       PlanService plans, QrService qr, AttachmentService attachments,
                       AttachmentRepository attachmentRepo, NotificationService notifications, JdbcTemplate jdbc) {
        this.items = items;
        this.categories = categories;
        this.users = users;
        this.plans = plans;
        this.qr = qr;
        this.attachments = attachments;
        this.attachmentRepo = attachmentRepo;
        this.notifications = notifications;
        this.jdbc = jdbc;
    }

    public Item owned(long itemId, long ownerId) {
        return items.findByIdAndOwnerIdAndDeletedAtIsNull(itemId, ownerId).orElseThrow(ApiException::notFound);
    }

    @Transactional(readOnly = true)
    public List<ItemDto> list(long ownerId) {
        List<Item> list = items.findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(ownerId);
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, List<QrDto>> qrByItem = qrCodesByItem(list.stream().map(Item::getId).toList());
        Map<Long, long[]> conv = conversationStats(ownerId);
        return list.stream().map(i -> toDto(i, qrByItem.getOrDefault(i.getId(), List.of()),
                conv.getOrDefault(i.getId(), new long[2]))).toList();
    }

    @Transactional(readOnly = true)
    public ItemDto get(long itemId, long ownerId) {
        Item i = owned(itemId, ownerId);
        return toDto(i, qrCodesByItem(List.of(i.getId())).getOrDefault(i.getId(), List.of()),
                conversationStats(ownerId).getOrDefault(i.getId(), new long[2]));
    }

    @Transactional
    public ItemDto create(long ownerId, ItemRequest req) {
        User owner = users.findById(ownerId).orElseThrow(ApiException::notFound);
        long count = items.countByOwnerIdAndDeletedAtIsNull(ownerId);
        int max = plans.maxItems(owner);
        if (count >= max) {
            throw ApiException.conflict("ITEM_LIMIT_REACHED", "Du hast das Limit von " + max + " Gegenständen erreicht");
        }
        if (req.name() == null || req.name().isBlank()) {
            throw ApiException.badRequest("NAME_REQUIRED", "Die Bezeichnung ist erforderlich");
        }
        ItemType type = parseType(req.itemType());
        Item item = new Item();
        item.setOwnerId(ownerId);
        item.setItemType(type);
        item.setCategory(category(req.categoryCode() == null ? "OTHER" : req.categoryCode()));
        if (type == ItemType.CONTACTME) {
            item.setShowLostStatus(false);
        }
        apply(item, req);
        item = items.saveAndFlush(item);
        // C01: mindestens ein QR-Code pro Gegenstand
        qr.createForItem(ownerId, item.getId(), req.qrLabel());
        return get(item.getId(), ownerId);
    }

    @Transactional
    public ItemDto update(long itemId, long ownerId, ItemRequest req) {
        Item item = owned(itemId, ownerId);
        if (req.itemType() != null && parseType(req.itemType()) != item.getItemType()) {
            throw ApiException.badRequest("TYPE_IMMUTABLE", "Die Art (FindMe/ContactMe) kann nicht geändert werden");
        }
        if (req.categoryCode() != null) {
            item.setCategory(category(req.categoryCode()));
        }
        if (req.name() != null && req.name().isBlank()) {
            throw ApiException.badRequest("NAME_REQUIRED", "Die Bezeichnung ist erforderlich");
        }
        apply(item, req);
        if (req.active() != null) {
            item.setActive(req.active());
        }
        return get(itemId, ownerId);
    }

    private void apply(Item item, ItemRequest req) {
        if (req.name() != null) item.setName(req.name().trim());
        if (req.description() != null) item.setDescription(blankToNull(req.description()));
        if (req.serialNumber() != null) item.setSerialNumber(blankToNull(req.serialNumber()));
        if (req.greetingText() != null) item.setGreetingText(blankToNull(req.greetingText()));
        if (req.finderReward() != null) item.setFinderReward(blankToNull(req.finderReward()));
        ItemDto.Visibility v = req.visibility();
        if (v != null) {
            item.setShowName(v.name());
            item.setShowDescription(v.description());
            item.setShowPhoto(v.photo());
            item.setShowCategory(v.category());
            item.setShowReward(v.reward());
            item.setShowLostStatus(item.getItemType() == ItemType.FINDME && v.lostStatus());
        }
    }

    /** Verluststatus setzen (T12). „Zurückerhalten“ informiert intern und beendet nichts automatisch. */
    @Transactional
    public ItemDto setStatus(long itemId, long ownerId, String status) {
        Item item = owned(itemId, ownerId);
        LostStatus target;
        try {
            target = LostStatus.valueOf(status);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw ApiException.badRequest("INVALID_STATUS", "Unbekannter Status");
        }
        if (item.getItemType() == ItemType.CONTACTME && target != LostStatus.NORMAL) {
            throw ApiException.badRequest("NO_LOST_STATUS", "ContactMe-Gegenstände haben keinen Verluststatus");
        }
        if (target == item.getLostStatus()) {
            return get(itemId, ownerId);
        }
        item.setLostStatus(target);
        switch (target) {
            case LOST -> {
                item.setLostSince(Instant.now());
                item.setReturnedAt(null);
            }
            case RETURNED -> {
                item.setReturnedAt(Instant.now());
                jdbc.update("insert into messages (conversation_id, sender, body) select id, 'SYSTEM', ? "
                        + "from conversations where item_id = ? and status = 'OPEN'",
                        "Der Eigentümer hat den Gegenstand als zurückerhalten markiert. Vielen Dank für deine Hilfe!", itemId);
                notifications.notifyUser(ownerId, NotificationType.ITEM_RETURNED,
                        "„" + item.getName() + "“ als zurückerhalten markiert",
                        "“" + item.getName() + "” marked as returned", null, "/app/items/" + itemId,
                        "ITEM_RETURNED", Map.of("item", item.getName()));
            }
            case NORMAL -> {
                item.setLostSince(null);
            }
        }
        return get(itemId, ownerId);
    }

    /** Löschen: Gegenstand wird unsichtbar, Codes deaktiviert, offene Konversationen beendet. */
    @Transactional
    public void delete(long itemId, long ownerId) {
        Item item = owned(itemId, ownerId);
        item.setDeletedAt(Instant.now());
        item.setActive(false);
        for (QrCode q : qr.forItem(itemId)) {
            if (q.getStatus() == QrStatus.ACTIVE) {
                q.deactivate("ITEM_DELETED");
            }
        }
        jdbc.update("insert into messages (conversation_id, sender, body) select id, 'SYSTEM', ? "
                + "from conversations where item_id = ? and status = 'OPEN'",
                "Der Gegenstand wurde vom Eigentümer entfernt. Die Konversation wurde beendet.", itemId);
        jdbc.update("update conversations set status = 'CLOSED', closed_by = 'OWNER', closed_at = now() "
                + "where item_id = ? and status = 'OPEN'", itemId);
        if (item.getPhotoAttachmentId() != null) {
            Long photoId = item.getPhotoAttachmentId();
            item.setPhotoAttachmentId(null);
            attachmentRepo.findById(photoId).ifPresent(attachments::delete);
        }
    }

    @Transactional
    public ItemDto setPhoto(long itemId, long ownerId, MultipartFile file) {
        Item item = owned(itemId, ownerId);
        ImageSanitizer.SanitizedImage img = attachments.sanitize(file);
        Long previous = item.getPhotoAttachmentId();
        Attachment a = attachments.storeForItem(itemId, img);
        item.setPhotoAttachmentId(a.getId());
        if (previous != null) {
            attachmentRepo.findById(previous).ifPresent(attachments::delete);
        }
        return get(itemId, ownerId);
    }

    @Transactional
    public ItemDto deletePhoto(long itemId, long ownerId) {
        Item item = owned(itemId, ownerId);
        Long previous = item.getPhotoAttachmentId();
        item.setPhotoAttachmentId(null);
        if (previous != null) {
            attachmentRepo.findById(previous).ifPresent(attachments::delete);
        }
        return get(itemId, ownerId);
    }

    public Attachment photo(Item item) {
        if (item.getPhotoAttachmentId() == null) {
            throw ApiException.notFound();
        }
        return attachmentRepo.findById(item.getPhotoAttachmentId()).orElseThrow(ApiException::notFound);
    }

    private Map<Long, List<QrDto>> qrCodesByItem(List<Long> itemIds) {
        return qr.forItems(itemIds).stream().collect(Collectors.groupingBy(QrDto::itemId));
    }

    /** [ungelesene Nachrichten, offene Konversationen] je Gegenstand. */
    private Map<Long, long[]> conversationStats(long ownerId) {
        Map<Long, long[]> out = new HashMap<>();
        jdbc.query("select c.item_id, "
                        + "count(m.id) filter (where m.sender <> 'OWNER' and m.created_at > coalesce(c.owner_last_read_at, 'epoch'::timestamptz)), "
                        + "count(distinct c.id) filter (where c.status = 'OPEN') "
                        + "from conversations c left join messages m on m.conversation_id = c.id "
                        + "where c.owner_id = ? group by c.item_id",
                rs -> {
                    out.put(rs.getLong(1), new long[] {rs.getLong(2), rs.getLong(3)});
                }, ownerId);
        return out;
    }

    private ItemDto toDto(Item i, List<QrDto> codes, long[] conv) {
        return new ItemDto(i.getId(), i.getItemType().name(), i.getCategory().getCode(), i.getName(), i.getDescription(),
                i.getSerialNumber(), i.getGreetingText(), i.getFinderReward(), i.getLostStatus().name(), i.getLostSince(),
                i.getReturnedAt(), i.isActive(),
                new ItemDto.Visibility(i.isShowName(), i.isShowDescription(), i.isShowPhoto(), i.isShowCategory(),
                        i.isShowReward(), i.isShowLostStatus()),
                i.getPhotoAttachmentId() != null, i.getCreatedAt(), i.getUpdatedAt(), codes, conv[0], conv[1]);
    }

    private ItemCategory category(String code) {
        return categories.findByCode(code).filter(ItemCategory::isActive)
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_CATEGORY", "Unbekannte Kategorie"));
    }

    static ItemType parseType(String value) {
        try {
            return ItemType.valueOf(value == null ? "FINDME" : value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("INVALID_TYPE", "Art muss FINDME oder CONTACTME sein");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
