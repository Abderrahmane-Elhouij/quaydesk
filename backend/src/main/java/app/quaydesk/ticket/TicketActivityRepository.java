package app.quaydesk.ticket;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TicketActivityRepository extends JpaRepository<TicketActivity, Long> {

    @Query("""
            select a from TicketActivity a left join fetch a.author
            where a.ticket.id = :ticketId
            order by a.createdAt desc, a.id desc
            """)
    List<TicketActivity> findTimeline(long ticketId);
}
