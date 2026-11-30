package at.findme.item;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemRepository extends JpaRepository<Item, Long> {

    Optional<Item> findByIdAndOwnerIdAndDeletedAtIsNull(Long id, Long ownerId);

    List<Item> findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long ownerId);

    long countByOwnerIdAndDeletedAtIsNull(Long ownerId);
}
