package de.waifjyux.satisfactorycalculator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Announced maintenance / update. The admin writes a file on the server (pioneerlab.maintenance.file, default
 * ./maintenance.txt):
 * <pre>
 * 2026-12-01 03:00
 * Update to 0.2
 * </pre>
 * Line 1 = time (server time zone, or with offset: 2026-12-01T03:00+01:00), line 2 (optional) = message. The file is
 * read every 30 seconds. From pioneerlab.maintenance.warn-hours (default 2) before, the top bar shows a yellow "!"
 * with a countdown; at the time the application stops (the update can then be installed). A time that is already over
 * when the application starts is ignored, so the new version does not stop again right away. Delete the file to cancel.
 */
@Component
public class Maintenance {

    private static final Logger LOG = LoggerFactory.getLogger(Maintenance.class);

    public record Announcement(Instant at, String message) {
    }

    private static volatile Announcement current;
    private static volatile long warnSeconds = 2 * 3600;

    private final ApplicationContext context;
    private final Path file;
    private final Instant started = Instant.now();

    public Maintenance(ApplicationContext context,
                       @Value("${pioneerlab.maintenance.file:maintenance.txt}") String file,
                       @Value("${pioneerlab.maintenance.warn-hours:2}") double warnHours) {
        this.context = context;
        this.file = Path.of(file);
        warnSeconds = (long) (warnHours * 3600);
    }

    // the announcement visitors should see now (within the warning time), null otherwise
    public static Announcement visible() {
        Announcement a = current;
        if (a == null) {
            return null;
        }
        long left = Duration.between(Instant.now(), a.at()).toSeconds();
        return left <= warnSeconds ? a : null;
    }

    @Scheduled(fixedDelay = 30_000, initialDelay = 1_000)
    void check() {
        current = read();
        Announcement a = current;
        if (a != null && !Instant.now().isBefore(a.at())) {
            LOG.warn("Maintenance time {} reached, stopping PioneerLab", a.at());
            int code = SpringApplication.exit(context, () -> 0);
            System.exit(code);
        }
    }

    private Announcement read() {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8).stream()
                    .map(String::trim).filter(l -> !l.isEmpty()).toList();
            if (lines.isEmpty()) {
                return null;
            }
            Instant at = parse(lines.getFirst());
            // already over when this application started: that was the last maintenance
            if (!at.isAfter(started)) {
                return null;
            }
            String message = lines.size() > 1 ? lines.get(1) : "Update";
            return new Announcement(at, message);
        } catch (IOException | DateTimeParseException ex) {
            LOG.warn("Can not read the maintenance file {}: {}", file.toAbsolutePath(), ex.getMessage());
            return null;
        }
    }

    // "2026-12-01 03:00", "2026-12-01T03:00" (server time zone) or "2026-12-01T03:00+01:00"
    static Instant parse(String text) {
        String t = text.replace(' ', 'T');
        try {
            return OffsetDateTime.parse(t).toInstant();
        } catch (DateTimeParseException ex) {
            return LocalDateTime.parse(t).atZone(ZoneId.systemDefault()).toInstant();
        }
    }

}
