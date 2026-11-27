package at.findme.conversation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<Message, Long> {

    List<Message> findByConversationIdOrderByCreatedAtAscIdAsc(Long conversationId);

    List<Message> findByConversationIdAndIdGreaterThanOrderByCreatedAtAscIdAsc(Long conversationId, Long afterId);

    Optional<Message> findByIdAndConversationId(Long id, Long conversationId);

    long countByConversationIdAndSenderAndCreatedAtAfter(Long conversationId, String sender, Instant after);

    Optional<Message> findFirstByConversationIdOrderByCreatedAtDescIdDesc(Long conversationId);
}
