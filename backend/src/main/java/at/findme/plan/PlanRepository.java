package at.findme.plan;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanRepository extends JpaRepository<Plan, Integer> {

    Optional<Plan> findByCode(String code);

    List<Plan> findByActiveTrueAndPublicVisibleTrueOrderBySortOrder();

    List<Plan> findAllByOrderBySortOrder();
}
