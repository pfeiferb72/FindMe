package at.findme.storage;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {

    List<Attachment> findByMessageIdIn(Collection<Long> messageIds);

    Optional<Attachment> findByIdAndConversationId(Long id, Long conversationId);

    long countByConversationId(Long conversationId);
}
