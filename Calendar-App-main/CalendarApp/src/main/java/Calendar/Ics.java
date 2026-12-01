package Calendar;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

// Reads and writes iCalendar (.ics) files (RFC 5545), the format Google Calendar, Apple Calendar and Outlook use
public final class Ics {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
    private static final DateTimeFormatter DATE_TIME_NO_SECONDS = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    // One event read from a file
    public static final class Event {
        public final String uid;
        public final String title;
        public final String description;
        public final LocalDateTime start;
        public final String note; // e.g. "All-day event", or null

        Event(String uid, String title, String description, LocalDateTime start, String note) {
            this.uid = uid;
            this.title = title;
            this.description = description;
            this.start = start;
            this.note = note;
        }
    }

    private Ics() {}

    // ---- Writing ----

    // Gives each task a lasting UID (so re-imports into other apps don't duplicate) and writes them all
    public static String write(List<Task> tasks) {
        StringBuilder out = new StringBuilder();
        String version = Updater.currentVersion();
        line(out, "BEGIN:VCALENDAR");
        line(out, "VERSION:2.0");
        line(out, "PRODID:-//MyCalendar//MyCalendar " + (version != null ? version : "dev") + "//EN");
        line(out, "CALSCALE:GREGORIAN");
        line(out, "X-WR-CALNAME:MyCalendar");
        String stamp = LocalDateTime.now(ZoneOffset.UTC).format(DATE_TIME) + "Z";
        for (Task task : tasks) {
            if (task.getUid() == null) task.setUid(UUID.randomUUID() + "@mycalendar");
            line(out, "BEGIN:VEVENT");
            line(out, "UID:" + escape(task.getUid()));
            line(out, "DTSTAMP:" + stamp);
            // Tasks have no time zone, so they're written as "floating" local times
            line(out, "DTSTART:" + task.getDateTime().format(DATE_TIME));
            line(out, "SUMMARY:" + escape(task.getTitle()));
            if (task.getDescription() != null && !task.getDescription().isEmpty()) {
                line(out, "DESCRIPTION:" + escape(task.getDescription()));
            }
            line(out, "END:VEVENT");
        }
        line(out, "END:VCALENDAR");
        return out.toString();
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                   .replace("\r\n", "\\n").replace("\n", "\\n").replace("\r", "\\n");
    }

    // Lines longer than 75 bytes are folded onto continuation lines that start with a space
    private static void line(StringBuilder out, String text) {
        int bytes = 0;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            int size = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8).length;
            if (bytes + size > 75) {
                out.append("\r\n ");
                bytes = 1;
            }
            out.appendCodePoint(codePoint);
            bytes += size;
            i += Character.charCount(codePoint);
        }
        out.append("\r\n");
    }

    // ---- Reading ----

    public static List<Event> read(String text) throws IllegalArgumentException {
        // Undo line folding: a line starting with a space or tab continues the previous one
        String[] raw = text.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        List<String> lines = new ArrayList<>();
        for (String line : raw) {
            if (!line.isEmpty() && (line.charAt(0) == ' ' || line.charAt(0) == '\t') && !lines.isEmpty()) {
                lines.set(lines.size() - 1, lines.get(lines.size() - 1) + line.substring(1));
            } else if (!line.trim().isEmpty()) {
                lines.add(line);
            }
        }
        if (lines.isEmpty() || !lines.get(0).trim().equalsIgnoreCase("BEGIN:VCALENDAR")) {
            throw new IllegalArgumentException("This doesn't look like a calendar (.ics) file.");
        }

        List<Event> events = new ArrayList<>();
        Map<String, Property> current = null;
        int nested = 0; // depth of sub-components inside an event, such as reminders (VALARM)
        for (String line : lines) {
            Property property = Property.parse(line);
            if (property == null) continue;
            if (property.name.equals("BEGIN")) {
                if (current != null) nested++;
                else if (property.value.equalsIgnoreCase("VEVENT")) current = new HashMap<>();
            } else if (property.name.equals("END")) {
                if (current != null && nested > 0) {
                    nested--;
                } else if (current != null && property.value.equalsIgnoreCase("VEVENT")) {
                    Event event = toEvent(current);
                    if (event != null) events.add(event);
                    current = null;
                }
            } else if (current != null && nested == 0) {
                current.putIfAbsent(property.name, property);
            }
        }
        return events;
    }

    private static Event toEvent(Map<String, Property> properties) {
        Property start = properties.get("DTSTART");
        Property status = properties.get("STATUS");
        if (start == null || (status != null && status.value.equalsIgnoreCase("CANCELLED"))) return null;

        String note = null;
        LocalDateTime dateTime;
        try {
            String value = start.value.trim();
            if ("DATE".equalsIgnoreCase(start.params.get("VALUE")) || value.length() == 8) {
                dateTime = LocalDate.parse(value, DATE).atStartOfDay();
                note = "All-day event";
            } else if (value.endsWith("Z") || value.endsWith("z")) {
                dateTime = parseDateTime(value.substring(0, value.length() - 1))
                        .atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
            } else {
                dateTime = parseDateTime(value);
                ZoneId zone = zone(start.params.get("TZID"));
                if (zone != null) {
                    dateTime = ZonedDateTime.of(dateTime, zone).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
                }
            }
        } catch (DateTimeParseException e) {
            return null;
        }
        if (properties.containsKey("RRULE")) {
            note = note == null ? "Repeats: only this first date is imported" : note + ", repeats: only the first date is imported";
        }

        String title = properties.containsKey("SUMMARY") ? unescape(properties.get("SUMMARY").value).trim() : "";
        title = title.replaceAll("\\s*\\R\\s*", " ");
        String description = properties.containsKey("DESCRIPTION") ? unescape(properties.get("DESCRIPTION").value).trim() : "";
        String uid = properties.containsKey("UID") ? unescape(properties.get("UID").value).trim() : null;
        return new Event(uid == null || uid.isEmpty() ? null : uid, title.isEmpty() ? "(No title)" : title,
                description, dateTime.truncatedTo(ChronoUnit.MINUTES), note);
    }

    private static LocalDateTime parseDateTime(String value) {
        return value.length() == 13 ? LocalDateTime.parse(value, DATE_TIME_NO_SECONDS) : LocalDateTime.parse(value, DATE_TIME);
    }

    // Unknown zone names (e.g. Windows-style "W. Europe Standard Time") are treated as local time
    private static ZoneId zone(String tzid) {
        if (tzid == null) return null;
        String id = tzid.replace("\"", "").trim();
        try {
            return ZoneId.of(id);
        } catch (RuntimeException e) {
            int slash = id.lastIndexOf('/', id.lastIndexOf('/') - 1); // "/mozilla.org/.../Europe/Berlin"
            try {
                return slash >= 0 ? ZoneId.of(id.substring(slash + 1)) : null;
            } catch (RuntimeException ignored) {
                return null;
            }
        }
    }

    private static String unescape(String text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                char next = text.charAt(++i);
                out.append(next == 'n' || next == 'N' ? '\n' : next);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    // NAME;PARAM=value;PARAM="quoted:value":VALUE
    private static final class Property {
        final String name;
        final Map<String, String> params;
        final String value;

        Property(String name, Map<String, String> params, String value) {
            this.name = name;
            this.params = params;
            this.value = value;
        }

        static Property parse(String line) {
            boolean quoted = false;
            int colon = -1;
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == '"') quoted = !quoted;
                else if (c == ':' && !quoted) {
                    colon = i;
                    break;
                }
            }
            if (colon < 0) return null;
            String[] head = line.substring(0, colon).split(";(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)");
            Map<String, String> params = new HashMap<>();
            for (int i = 1; i < head.length; i++) {
                int equals = head[i].indexOf('=');
                if (equals > 0) {
                    params.put(head[i].substring(0, equals).trim().toUpperCase(Locale.ROOT), head[i].substring(equals + 1).trim());
                }
            }
            return new Property(head[0].trim().toUpperCase(Locale.ROOT), params, line.substring(colon + 1));
        }
    }
}
