package app.quaydesk.ticket;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import app.quaydesk.auth.AuthUser;
import app.quaydesk.common.PageResponse;
import app.quaydesk.ticket.TicketDtos.AssignRequest;
import app.quaydesk.ticket.TicketDtos.CommentRequest;
import app.quaydesk.ticket.TicketDtos.CreateTicketRequest;
import app.quaydesk.ticket.TicketDtos.TicketDetail;
import app.quaydesk.ticket.TicketDtos.TicketSummary;
import app.quaydesk.ticket.TicketDtos.UpdateTicketRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets")
@Tag(name = "Tickets")
public class TicketController {

    private final TicketService tickets;

    public TicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    @GetMapping
    @Operation(summary = "Search tickets with filters, server-side paging and sorting",
            description = "Sortable by createdAt, updatedAt, dueAt, priority, id. Page size is capped at 100.")
    public PageResponse<TicketSummary> search(@ParameterObject TicketFilter filter,
            @ParameterObject @PageableDefault(size = 25, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return tickets.search(filter, pageable);
    }

    @GetMapping(value = "/export", produces = "text/csv")
    @Operation(summary = "Download the filtered list as CSV (first 5,000 rows)")
    public void export(@ParameterObject TicketFilter filter,
            @Parameter(description = "Same format as the list endpoint, e.g. dueAt,asc") @ParameterObject
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            HttpServletResponse response) throws IOException {
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"tickets-" + LocalDate.now() + ".csv\"");
        Writer writer = new OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8);
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader("reference", "subject", "customer", "status", "priority", "category", "channel",
                        "assignee", "created_at", "due_at", "resolved_at", "sla")
                .get();
        try (CSVPrinter csv = new CSVPrinter(writer, format)) {
            for (TicketSummary t : tickets.export(filter, pageable.getSort())) {
                csv.printRecord(t.reference(), t.subject(), t.customer().name(), t.status(), t.priority(),
                        t.category(), t.channel(), t.assignee() == null ? "" : t.assignee().name(),
                        t.createdAt(), t.dueAt(), t.resolvedAt() == null ? "" : t.resolvedAt(), t.slaState());
            }
        }
    }

    @GetMapping("/{id}")
    @Operation(summary = "One ticket with its activity timeline and what you may do with it")
    public TicketDetail get(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        return tickets.get(id, AuthUser.from(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Log a new ticket")
    public TicketDetail create(@Valid @RequestBody CreateTicketRequest request, @AuthenticationPrincipal Jwt jwt) {
        return tickets.create(request, AuthUser.from(jwt));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Change status and/or priority (assignee or lead only)")
    public TicketDetail update(@PathVariable long id, @RequestBody UpdateTicketRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return tickets.update(id, request, AuthUser.from(jwt));
    }

    @PutMapping("/{id}/assignee")
    @Operation(summary = "Assign, pick up (your own id) or release (null) a ticket")
    public TicketDetail assign(@PathVariable long id, @RequestBody AssignRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return tickets.changeAssignee(id, request.userId(), AuthUser.from(jwt));
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add an internal note to the timeline")
    public TicketDetail comment(@PathVariable long id, @Valid @RequestBody CommentRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return tickets.comment(id, request.message(), AuthUser.from(jwt));
    }
}
