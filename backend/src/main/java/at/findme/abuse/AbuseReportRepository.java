package at.findme.abuse;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AbuseReportRepository extends JpaRepository<AbuseReport, Long> {

    List<AbuseReport> findByStatusOrderByCreatedAtAsc(String status, Pageable pageable);

    List<AbuseReport> findAllByOrderByCreatedAtDesc(Pageable pageable);

    long countByStatusIn(List<String> statuses);
}
