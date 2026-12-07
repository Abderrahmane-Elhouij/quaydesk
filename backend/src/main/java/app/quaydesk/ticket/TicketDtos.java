package app.quaydesk.ticket;

import java.time.Instant;
import java.util.List;

import app.quaydesk.common.UserRef;
import app.quaydesk.customer.Customer;
import app.quaydesk.customer.Tier;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class TicketDtos {

    private TicketDtos() {
    }

    public record CustomerRef(Long id, String name, Tier tier) {
        static CustomerRef of(Customer c) {
            return new CustomerRef(c.getId(), c.getName(), c.getTier());
        }
    }

    public record TicketSummary(
            Long id, String reference, String subject, CustomerRef customer,
            TicketStatus status, Priority priority, Category category, Channel channel,
            UserRef assignee, Instant createdAt, Instant updatedAt, Instant dueAt, Instant resolvedAt,
            SlaState slaState) {

        static TicketSummary of(Ticket t, Instant now) {
            return new TicketSummary(t.getId(), t.getReference(), t.getSubject(), CustomerRef.of(t.getCustomer()),
                    t.getStatus(), t.getPriority(), t.getCategory(), t.getChannel(), UserRef.of(t.getAssignee()),
                    t.getCreatedAt(), t.getUpdatedAt(), t.getDueAt(), t.getResolvedAt(), SlaState.of(t, now));
        }
    }

    /** What the signed-in user may do with this ticket, so the UI does not have to re-implement the rules. */
    public record Permissions(boolean canEdit, boolean canComment, boolean canClaim, boolean canRelease,
            boolean canReassign) {
    }

    public record ActivityView(Long id, ActivityType type, String message, UserRef author, Instant createdAt) {
        static ActivityView of(TicketActivity a) {
            return new ActivityView(a.getId(), a.getType(), a.getMessage(), UserRef.of(a.getAuthor()), a.getCreatedAt());
        }
    }

    public record TicketDetail(
            Long id, String reference, String subject, String description, CustomerRef customer,
            String customerEmail, TicketStatus status, Priority priority, Category category, Channel channel,
            UserRef assignee, Instant createdAt, Instant updatedAt, Instant dueAt, Instant resolvedAt,
            Instant breachedAt, SlaState slaState, List<TicketStatus> nextStatuses, Permissions permissions,
            List<ActivityView> activity) {
    }

    public record CreateTicketRequest(
            @NotBlank @Size(max = 160) String subject,
            @Size(max = 5000) String description,
            @NotNull Long customerId,
            @NotNull Priority priority,
            @NotNull Category category,
            Channel channel,
            Long assigneeId) {
    }

    public record UpdateTicketRequest(TicketStatus status, Priority priority) {
    }

    public record AssignRequest(Long userId) {
    }

    public record CommentRequest(@NotBlank @Size(max = 2000) String message) {
    }
}
