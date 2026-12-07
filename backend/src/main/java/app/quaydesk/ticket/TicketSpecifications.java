package app.quaydesk.ticket;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import app.quaydesk.customer.Customer;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

final class TicketSpecifications {

    private static final char LIKE_ESCAPE = '!';

    private TicketSpecifications() {
    }

    static Specification<Ticket> matching(TicketFilter f, Instant now) {
        return (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();

            if (f.q() != null && !f.q().isBlank()) {
                String text = f.q().trim();
                Join<Ticket, Customer> customer = root.join("customer", JoinType.INNER);
                String like = "%" + escapeLike(text.toLowerCase()) + "%";
                Predicate textMatch = cb.or(
                        cb.like(cb.lower(root.get("subject")), like, LIKE_ESCAPE),
                        cb.like(cb.lower(customer.get("name")), like, LIKE_ESCAPE));
                Optional<Long> id = Ticket.idFromReference(text);
                where.add(id.isPresent() ? cb.or(cb.equal(root.get("id"), id.get()), textMatch) : textMatch);
            }
            if (notEmpty(f.status())) {
                where.add(root.get("status").in(f.status()));
            }
            if (notEmpty(f.priority())) {
                where.add(root.get("priority").in(f.priority()));
            }
            if (notEmpty(f.category())) {
                where.add(root.get("category").in(f.category()));
            }
            if (Boolean.TRUE.equals(f.unassigned())) {
                where.add(cb.isNull(root.get("assignee")));
            } else if (f.assigneeId() != null) {
                where.add(cb.equal(root.get("assignee").get("id"), f.assigneeId()));
            }
            if (f.customerId() != null) {
                where.add(cb.equal(root.get("customer").get("id"), f.customerId()));
            }
            if (f.breached() != null) {
                where.add(cb.equal(root.get("slaBreached"), f.breached()));
            }
            if (f.due() == TicketFilter.Due.OVERDUE) {
                where.add(root.get("status").in(TicketStatus.ACTIVE));
                where.add(cb.or(cb.isTrue(root.get("slaBreached")), cb.lessThanOrEqualTo(root.get("dueAt"), now)));
            } else if (f.due() == TicketFilter.Due.AT_RISK) {
                where.add(root.get("status").in(TicketStatus.ACTIVE));
                where.add(cb.isFalse(root.get("slaBreached")));
                where.add(cb.greaterThan(root.get("dueAt"), now));
                // same rule as SlaState: the warning window depends on the priority
                where.add(cb.or(Arrays.stream(Priority.values())
                        .map(p -> cb.and(cb.equal(root.get("priority"), p),
                                cb.lessThanOrEqualTo(root.get("dueAt"), now.plus(SlaState.warningWindow(p)))))
                        .toArray(Predicate[]::new)));
            }
            if (f.createdFrom() != null) {
                where.add(cb.greaterThanOrEqualTo(root.get("createdAt"), startOf(f.createdFrom())));
            }
            if (f.createdTo() != null) {
                where.add(cb.lessThan(root.get("createdAt"), startOf(f.createdTo().plusDays(1))));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
    }

    private static Instant startOf(LocalDate day) {
        return day.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private static boolean notEmpty(Collection<?> values) {
        return values != null && !values.isEmpty();
    }

    private static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
