package app.quaydesk.importer;

import app.quaydesk.auth.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/imports/tickets")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "CSV import")
public class ImportController {

    private final TicketCsvImporter importer;

    public ImportController(TicketCsvImporter importer) {
        this.importer = importer;
    }

    @PostMapping(value = "/check", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Validate a CSV file and report problems row by row; nothing is saved")
    public ImportReport check(@RequestParam("file") MultipartFile file) {
        return importer.check(file);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Import the valid rows of a CSV file and skip the others")
    public ImportReport importFile(@RequestParam("file") MultipartFile file, @AuthenticationPrincipal Jwt jwt) {
        return importer.importValidRows(file, AuthUser.from(jwt));
    }

    @GetMapping(value = "/template", produces = "text/csv")
    @Operation(summary = "Download an empty template with two example rows")
    public ResponseEntity<String> template() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"quaydesk-import-template.csv\"")
                .contentType(new MediaType("text", "csv"))
                .body(importer.template());
    }
}
