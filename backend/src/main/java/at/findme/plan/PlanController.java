package at.findme.plan;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PlanController {

    /** Öffentliche Tarifdarstellung. */
    public record PlanDto(String code, String name, int priceCents, String currency, String billingPeriod,
                          int maxItems, int maxQrPerItem, List<String> features) {
        static PlanDto of(Plan p) {
            List<String> f = p.getFeatures() == null || p.getFeatures().isBlank() ? List.of()
                    : List.of(p.getFeatures().split(";"));
            return new PlanDto(p.getCode(), p.getName(), p.getPriceCents(), p.getCurrency(), p.getBillingPeriod(),
                    p.getMaxItems(), p.getMaxQrPerItem(), f);
        }
    }

    private final PlanService planService;

    public PlanController(PlanService planService) {
        this.planService = planService;
    }

    @GetMapping("/api/plans")
    public List<PlanDto> plans() {
        return planService.publicPlans().stream().map(PlanDto::of).toList();
    }
}
