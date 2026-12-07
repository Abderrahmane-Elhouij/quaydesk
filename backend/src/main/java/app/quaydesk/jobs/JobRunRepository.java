package app.quaydesk.jobs;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobRunRepository extends JpaRepository<JobRun, Long> {

    Page<JobRun> findAllByOrderByStartedAtDesc(Pageable pageable);

    Page<JobRun> findByJobNameOrderByStartedAtDesc(String jobName, Pageable pageable);

    Optional<JobRun> findFirstByJobNameOrderByStartedAtDesc(String jobName);
}
