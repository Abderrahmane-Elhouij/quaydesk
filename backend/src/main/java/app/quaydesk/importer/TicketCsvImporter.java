package app.quaydesk.importer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import app.quaydesk.auth.AuthUser;
import app.quaydesk.common.BadInputException;
import app.quaydesk.customer.Customer;
import app.quaydesk.customer.CustomerRepository;
import app.quaydesk.importer.ImportReport.PreviewRow;
import app.quaydesk.importer.ImportReport.RowError;
import app.quaydesk.ticket.ActivityType;
import app.quaydesk.ticket.Category;
import app.quaydesk.ticket.Channel;
import app.quaydesk.ticket.Priority;
import app.quaydesk.ticket.Ticket;
import app.quaydesk.ticket.TicketActivity;
import app.quaydesk.ticket.TicketActivityRepository;
import app.quaydesk.ticket.TicketRepository;
import app.quaydesk.user.AppUser;
import app.quaydesk.user.UserRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Two-step CSV import: {@link #check} reports every problem without writing anything,
 * {@link #importValidRows} writes the rows that passed and skips the rest.
 * Both run the same validation, so what the preview promised is what gets imported.
 */
@Service
public class TicketCsvImporter {

    static final List<String> REQUIRED_COLUMNS = List.of("subject", "customer", "priority", "category");
    static final List<String> OPTIONAL_COLUMNS = List.of("description", "channel", "created_at", "assignee_email");
    static final int MAX_ROWS = 2000;
    static final int MAX_REPORTED_ERRORS = 200;
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final CustomerRepository customers;
    private final UserRepository users;
    private final TicketRepository tickets;
    private final TicketActivityRepository activity;
    private final Clock clock;

    public TicketCsvImporter(CustomerRepository customers, UserRepository users, TicketRepository tickets,
            TicketActivityRepository activity, Clock clock) {
        this.customers = customers;
        this.users = users;
        this.tickets = tickets;
        this.activity = activity;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ImportReport check(MultipartFile file) {
        return validate(file).report(null);
    }

    @Transactional
    public ImportReport importValidRows(MultipartFile file, AuthUser actor) {
        Validation result = validate(file);
        AppUser importer = users.getReferenceById(actor.id());
        Instant now = clock.instant();
        for (ValidRow row : result.valid()) {
            Ticket ticket = tickets.save(new Ticket(row.subject(), row.description(), row.customer(), row.priority(),
                    row.category(), row.channel(), row.createdAt()));
            activity.save(new TicketActivity(ticket, importer, ActivityType.IMPORTED,
                    "Imported by " + actor.name() + " from " + result.fileName() + " (row " + row.row() + ")", now));
            if (row.assignee() != null) {
                ticket.assign(row.assignee(), now);
                activity.save(new TicketActivity(ticket, importer, ActivityType.ASSIGNMENT,
                        "Assigned to " + row.assignee().getFullName(), now));
            }
        }
        return result.report(result.valid().size());
    }

    /** Produces a ready-to-fill template with two example rows. */
    public String template() {
        return String.join(",", columns()) + "\n"
                + "Cannot export timesheet to PDF,Harbor & Pine Architects,high,bug,email,2026-12-01 09:30,"
                + ",\"Export button spins forever, no file downloads.\"\n"
                + "How do I add a second admin?,Kestrel Dental Group,low,question,portal,,,\n";
    }

    static List<String> columns() {
        return List.of("subject", "customer", "priority", "category", "channel", "created_at", "assignee_email",
                "description");
    }

    // ------------------------------------------------------------------ validation

    private Validation validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadInputException("The file is empty");
        }
        String name = file.getOriginalFilename() == null ? "upload.csv" : file.getOriginalFilename();
        if (!name.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new BadInputException("Please upload a .csv file");
        }

        Map<String, Customer> customersByName = customers.findAll().stream()
                .collect(Collectors.toMap(c -> key(c.getName()), Function.identity()));
        Map<String, AppUser> usersByEmail = users.findAll().stream()
                .collect(Collectors.toMap(u -> key(u.getEmail()), Function.identity()));
        Instant now = clock.instant();

        var valid = new ArrayList<ValidRow>();
        var errors = new ArrayList<RowError>();
        var seen = new HashMap<String, Integer>();
        int total = 0;
        int invalidRows = 0;

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .get();
        try (Reader reader = withoutBom(file.getInputStream());
             CSVParser parser = CSVParser.builder().setReader(reader).setFormat(format).get()) {

            Set<String> headers = parser.getHeaderNames().stream().map(TicketCsvImporter::key)
                    .collect(Collectors.toSet());
            List<String> missing = REQUIRED_COLUMNS.stream().filter(c -> !headers.contains(c)).toList();
            if (!missing.isEmpty()) {
                throw new BadInputException("Missing required column" + (missing.size() > 1 ? "s" : "") + ": "
                        + String.join(", ", missing) + ". Expected columns: " + String.join(", ", columns()));
            }

            for (CSVRecord record : parser) {
                total++;
                if (total > MAX_ROWS) {
                    throw new BadInputException("Files are limited to " + MAX_ROWS + " rows; split it and try again");
                }
                int row = (int) record.getRecordNumber() + 1;
                var rowErrors = new ArrayList<RowError>();
                ValidRow parsed = parseRow(row, record, customersByName, usersByEmail, now, rowErrors);

                if (parsed != null) {
                    String duplicateKey = key(parsed.subject()) + "|" + parsed.customer().getId();
                    Integer firstSeen = seen.putIfAbsent(duplicateKey, row);
                    if (firstSeen != null) {
                        rowErrors.add(new RowError(row, "subject", parsed.subject(),
                                "Same subject and customer as row " + firstSeen));
                    }
                }
                if (rowErrors.isEmpty()) {
                    valid.add(parsed);
                } else {
                    invalidRows++;
                    errors.addAll(rowErrors);
                }
            }
        } catch (IOException | IllegalStateException | IllegalArgumentException e) {
            throw new BadInputException("Could not read the file as CSV: " + e.getMessage());
        }
        if (total == 0) {
            throw new BadInputException("The file has a header but no rows");
        }
        return new Validation(name, total, valid, invalidRows, errors);
    }

    private ValidRow parseRow(int row, CSVRecord r, Map<String, Customer> customersByName,
            Map<String, AppUser> usersByEmail, Instant now, List<RowError> errors) {
        String subject = value(r, "subject");
        if (subject.isEmpty()) {
            errors.add(new RowError(row, "subject", "", "Subject is required"));
        } else if (subject.length() > 160) {
            errors.add(new RowError(row, "subject", subject.substring(0, 40) + "...",
                    "Subject is longer than 160 characters"));
        }

        String customerName = value(r, "customer");
        Customer customer = customersByName.get(key(customerName));
        if (customerName.isEmpty()) {
            errors.add(new RowError(row, "customer", "", "Customer is required"));
        } else if (customer == null) {
            errors.add(new RowError(row, "customer", customerName, "No customer with this name"));
        }

        Priority priority = parseEnum(Priority.class, value(r, "priority"), "priority", row, errors, true);
        Category category = parseEnum(Category.class, value(r, "category"), "category", row, errors, true);
        Channel channel = parseEnum(Channel.class, value(r, "channel"), "channel", row, errors, false);

        Instant createdAt = now;
        String created = value(r, "created_at");
        if (!created.isEmpty()) {
            createdAt = parseTimestamp(created);
            if (createdAt == null) {
                errors.add(new RowError(row, "created_at", created, "Use YYYY-MM-DD or YYYY-MM-DD HH:MM"));
            } else if (createdAt.isAfter(now)) {
                errors.add(new RowError(row, "created_at", created, "Date is in the future"));
            }
        }

        AppUser assignee = null;
        String email = value(r, "assignee_email");
        if (!email.isEmpty()) {
            assignee = usersByEmail.get(key(email));
            if (assignee == null) {
                errors.add(new RowError(row, "assignee_email", email, "No team member with this email"));
            } else if (!assignee.isActive()) {
                errors.add(new RowError(row, "assignee_email", email, assignee.getFullName() + " is deactivated"));
            }
        }

        String description = value(r, "description");
        if (description.length() > 5000) {
            errors.add(new RowError(row, "description", "", "Description is longer than 5,000 characters"));
        }

        if (!errors.isEmpty()) {
            return null;
        }
        return new ValidRow(row, subject, description.isEmpty() ? null : description, customer, priority, category,
                channel == null ? Channel.EMAIL : channel, createdAt, assignee);
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String raw, String column, int row,
            List<RowError> errors, boolean required) {
        if (raw.isEmpty()) {
            if (required) {
                errors.add(new RowError(row, column, "", capitalize(column) + " is required"));
            }
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        try {
            return Enum.valueOf(type, normalized);
        } catch (IllegalArgumentException e) {
            String allowed = Arrays.stream(type.getEnumConstants())
                    .map(c -> c.name().toLowerCase(Locale.ROOT))
                    .collect(Collectors.joining(", "));
            errors.add(new RowError(row, column, raw, "Use one of: " + allowed));
            return null;
        }
    }

    private static Instant parseTimestamp(String raw) {
        try {
            if (raw.length() == 10) {
                return LocalDate.parse(raw).atTime(9, 0).toInstant(ZoneOffset.UTC);
            }
            return LocalDateTime.parse(raw.replace('T', ' '), DATE_TIME).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String value(CSVRecord record, String column) {
        if (!record.isMapped(column) || !record.isSet(column)) {
            return "";
        }
        String value = record.get(column);
        return value == null ? "" : value.trim();
    }

    private static Reader withoutBom(InputStream in) throws IOException {
        var reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        reader.mark(1);
        if (reader.read() != '﻿') {
            reader.reset();
        }
        return reader;
    }

    private static String key(String text) {
        return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
    }

    private static String capitalize(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private record ValidRow(int row, String subject, String description, Customer customer, Priority priority,
            Category category, Channel channel, Instant createdAt, AppUser assignee) {
    }

    private record Validation(String fileName, int total, List<ValidRow> valid, int invalidRows,
            List<RowError> errors) {

        ImportReport report(Integer imported) {
            boolean truncated = errors.size() > MAX_REPORTED_ERRORS;
            List<PreviewRow> preview = valid.stream().limit(5)
                    .map(v -> new PreviewRow(v.row(), v.subject(), v.customer().getName(), v.priority().name(),
                            v.category().name(), v.assignee() == null ? null : v.assignee().getFullName()))
                    .toList();
            return new ImportReport(fileName, total, valid.size(), invalidRows,
                    truncated ? errors.subList(0, MAX_REPORTED_ERRORS) : errors, truncated, preview, imported);
        }
    }
}
