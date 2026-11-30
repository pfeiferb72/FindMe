package at.findme.qr;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QrCodeRepository extends JpaRepository<QrCode, Long> {

    Optional<QrCode> findByToken(String token);

    boolean existsByToken(String token);

    List<QrCode> findByItemIdOrderByCreatedAt(Long itemId);

    List<QrCode> findByItemIdInOrderByCreatedAt(Collection<Long> itemIds);

    long countByItemIdAndStatus(Long itemId, QrStatus status);

    List<QrCode> findByStockBatchIdOrderById(Long batchId);

    @Query("select q from QrCode q, Item i where q.itemId = i.id and q.id = :id and i.ownerId = :ownerId and i.deletedAt is null")
    Optional<QrCode> findOwned(@Param("id") Long id, @Param("ownerId") Long ownerId);

    @Query("select q from QrCode q, Item i where q.itemId = i.id and q.id in :ids and i.ownerId = :ownerId and i.deletedAt is null")
    List<QrCode> findOwned(@Param("ids") Collection<Long> ids, @Param("ownerId") Long ownerId);
}
