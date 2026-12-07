package app.quaydesk.importer;

import java.util.List;

/**
 * Result of checking (and optionally importing) a CSV file.
 * Row numbers match what you see in a spreadsheet: the header is row 1.
 */
public record ImportReport(
        String fileName,
        int totalRows,
        int validRows,
        int invalidRows,
        List<RowError> errors,
        boolean errorsTruncated,
        List<PreviewRow> preview,
        Integer imported) {

    public record RowError(int row, String column, String value, String message) {
    }

    public record PreviewRow(int row, String subject, String customer, String priority, String category,
            String assignee) {
    }
}
