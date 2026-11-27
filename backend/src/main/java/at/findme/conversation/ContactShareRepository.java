package at.findme.conversation;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ContactShareRepository extends JpaRepository<ContactShare, Long> {

    List<ContactShare> findByConversationIdAndRevokedAtIsNullOrderByCreatedAt(Long conversationId);

    Optional<ContactShare> findByIdAndConversationIdAndParty(Long id, Long conversationId, String party);
}
