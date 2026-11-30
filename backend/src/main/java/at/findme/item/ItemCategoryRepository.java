package at.findme.item;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemCategoryRepository extends JpaRepository<ItemCategory, Integer> {

    Optional<ItemCategory> findByCode(String code);

    List<ItemCategory> findByActiveTrueOrderBySortOrder();

    List<ItemCategory> findAllByOrderBySortOrder();
}
