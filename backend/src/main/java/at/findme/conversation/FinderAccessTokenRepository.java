package at.findme.conversation;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FinderAccessTokenRepository extends JpaRepository<FinderAccessToken, Long> {

    Optional<FinderAccessToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("update FinderAccessToken t set t.revokedAt = :now where t.conversationId = :conversationId and t.revokedAt is null")
    int revokeAll(@Param("conversationId") Long conversationId, @Param("now") Instant now);
}
