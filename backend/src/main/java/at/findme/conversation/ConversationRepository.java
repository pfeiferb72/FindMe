package at.findme.conversation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByPublicId(String publicId);

    Optional<Conversation> findByIdAndOwnerId(Long id, Long ownerId);

    List<Conversation> findByOwnerIdOrderByLastActivityAtDesc(Long ownerId);

    long countByQrCodeIdAndCreatedAtAfter(Long qrCodeId, Instant after);

    @Query("select c from Conversation c where lower(c.finderEmail) = lower(:email) and c.finderEmailVerifiedAt is not null")
    List<Conversation> findVerifiedByFinderEmail(@Param("email") String email);
}
