package at.findme.plan;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.error.ApiException;
import at.findme.common.settings.SettingsService;
import at.findme.user.User;

/** Ermittelt Tarif und Limits eines Benutzers. */
@Service
public class PlanService {

    public static final String DEFAULT_PLAN = "FREE";

    private final PlanRepository plans;
    private final SubscriptionRepository subscriptions;
    private final SettingsService settings;

    public PlanService(PlanRepository plans, SubscriptionRepository subscriptions, SettingsService settings) {
        this.plans = plans;
        this.subscriptions = subscriptions;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public Optional<Plan> currentPlan(long userId) {
        return subscriptions.findFirstByUserIdAndStatus(userId, "ACTIVE")
                .flatMap(s -> plans.findById(s.getPlanId()));
    }

    /** Individuelles Limit (Administration) vor Tariflimit vor globalem Standard. */
    @Transactional(readOnly = true)
    public int maxItems(User user) {
        if (user.getItemLimitOverride() != null) {
            return user.getItemLimitOverride();
        }
        return currentPlan(user.getId()).map(Plan::getMaxItems)
                .orElseGet(() -> settings.getInt("limits.defaultMaxItems", 5));
    }

    @Transactional(readOnly = true)
    public int maxQrPerItem(long userId) {
        return currentPlan(userId).map(Plan::getMaxQrPerItem).orElse(2);
    }

    @Transactional
    public void assign(long userId, String planCode, String note) {
        Plan plan = plans.findByCode(planCode)
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_PLAN", "Unbekannter Tarif"));
        subscriptions.findFirstByUserIdAndStatus(userId, "ACTIVE").ifPresent(s -> {
            if (s.getPlanId().equals(plan.getId())) {
                return;
            }
            s.setStatus("CANCELLED");
            s.setEndsAt(Instant.now());
            subscriptions.saveAndFlush(s);
        });
        if (subscriptions.findFirstByUserIdAndStatus(userId, "ACTIVE").isEmpty()) {
            subscriptions.save(new Subscription(userId, plan.getId(), note));
        }
    }

    @Transactional
    public void assignDefault(long userId) {
        assign(userId, DEFAULT_PLAN, "Registrierung");
    }

    public List<Plan> publicPlans() {
        return plans.findByActiveTrueAndPublicVisibleTrueOrderBySortOrder();
    }
}
