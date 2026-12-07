package app.quaydesk.ticket;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import app.quaydesk.user.AppUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    /** The list view always shows customer and assignee, so fetch them in the same query. */
    @Override
    @EntityGraph(attributePaths = {"customer", "assignee"})
    Page<Ticket> findAll(Specification<Ticket> spec, Pageable pageable);

    @Query("select t from Ticket t join fetch t.customer left join fetch t.assignee where t.id = :id")
    Optional<Ticket> findDetailed(long id);

    @Query("""
            select t from Ticket t
            where t.slaBreached = false and t.resolvedAt is null and t.dueAt < :now
            order by t.dueAt
            """)
    List<Ticket> findOverdueNotFlagged(Instant now, Pageable page);

    @Query("select t from Ticket t where t.status = :status and t.resolvedAt < :cutoff order by t.resolvedAt")
    List<Ticket> findInStatusResolvedBefore(TicketStatus status, Instant cutoff, Pageable page);

    @Query("select t from Ticket t where t.assignee = :user and t.status in :statuses")
    List<Ticket> findAssigned(AppUser user, Collection<TicketStatus> statuses);
}
