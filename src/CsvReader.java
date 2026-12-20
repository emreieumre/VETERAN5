import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;


final class CsvReader {
    record Row(int line, List<String> values) {}
    private CsvReader() {}
    static List<Row> read(Path path) throws IOException {
        return parse(loadText(path));
    }
    private static String loadText(Path path) throws IOException {
        String text = Files.readString(path, StandardCharsets.UTF_8);
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }
    private static List<Row> parse(String text) throws IOException {
        List<Row> result = new ArrayList<>(); List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false, closed = false; int line = 1, rowLine = 1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') { field.append('"'); i++; }
                    else { quoted = false; closed = true; }
                } else { field.append(c); if (c == '\n') line++; }
            } else if (c == ',') {
                row.add(field.toString().trim()); field.setLength(0); closed = false;
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(field.toString().trim()); addRow(result, rowLine, row);
                row = new ArrayList<>(); field.setLength(0); closed = false; line++; rowLine = line;
            } else if (closed) {
                if (!Character.isWhitespace(c)) throw new IOException("Line " + line + ": unexpected character after closing quote.");
            } else if (c == '"') {
                if (field.length() != 0) throw new IOException("Line " + line + ": unexpected quote.");
                quoted = true;
            } else field.append(c);
        }
        if (quoted) throw new IOException("Line " + rowLine + ": unclosed quoted field.");
        if (!row.isEmpty() || field.length() > 0 || closed) { row.add(field.toString().trim()); addRow(result, rowLine, row); }
        return result;
    }
    /**
     * Converts the instructor's format to the same rows as the ordinary CSV
     * format. The rest of the application can keep its existing data models.
     */
    static List<Row> readDataset(Path path, String[] fields, Set<String> knownCourses) throws IOException {
        String text = loadText(path);
        List<Row> lines = new ArrayList<>();
        String[] physical = text.split("\\R", -1);
        for (int i = 0; i < physical.length; i++) {
            String line = physical[i].trim();
            if (!line.isEmpty()) lines.add(new Row(i + 1, List.of(line)));
        }
        if (lines.isEmpty()) return List.of();
        String first = lines.get(0).values().get(0);
        String header = first.toUpperCase(Locale.ROOT);
        boolean rooms = fields[0].equals("roomId")
                && header.equals("ALL OF THE CLASSROOMS; AND THEIR CAPACITIES IN THE SYSTEM");
        boolean courses = fields[0].equals("courseId")
                && header.equals("ALL OF THE COURSES IN THE SYSTEM");
        boolean students = fields[0].equals("studentId") && fields[1].equals("name")
                && header.equals("ALL OF THE STUDENTS IN THE SYSTEM");
        boolean attendance = fields[0].equals("studentId") && fields[1].equals("courseId")
                && !first.contains(",") && !first.contains(";");
        if (!rooms && !courses && !students && !attendance) return parse(text);

        List<Row> normalized = new ArrayList<>();
        normalized.add(new Row(lines.get(0).line(), List.of(fields)));
        if (attendance) {
            Set<String> seenCourses = new HashSet<>();
            for (int i = 0; i < lines.size(); i += 2) {
                Row courseRow = lines.get(i);
                String course = courseRow.values().get(0);
                if (!knownCourses.contains(course))
                    throw new IOException("Line " + courseRow.line() + ": unknown course " + course);
                if (!seenCourses.add(course))
                    throw new IOException("Line " + courseRow.line() + ": duplicate attendance group " + course);
                if (i + 1 >= lines.size())
                    throw new IOException("Line " + courseRow.line() + ": missing student list for " + course);
                Row listRow = lines.get(i + 1);
                for (String student : parseStudentList(listRow))
                    normalized.add(new Row(listRow.line(), List.of(student, course)));
            }
        } else {
            for (int i = 1; i < lines.size(); i++) {
                Row row = lines.get(i);
                String value = row.values().get(0);
                if (rooms) {
                    String[] pair = value.split(";", -1);
                    if (pair.length != 2)
                        throw new IOException("Line " + row.line() + ": expected classroom;capacity");
                    normalized.add(new Row(row.line(), List.of(pair[0].trim(), pair[1].trim())));
                } else {
                    if (value.contains(",") || value.contains(";"))
                        throw new IOException("Line " + row.line() + ": expected one identifier");
                    // Names/titles are not present; use the provided identifier.
                    normalized.add(new Row(row.line(), List.of(value, value)));
                }
            }
        }
        return normalized;
    }

    private static final Pattern QUOTED_ID = Pattern.compile("(['\\\"])([^'\\\"\\[\\],]+)\\1");
    private static List<String> parseStudentList(Row row) throws IOException {
        String text = row.values().get(0);
        if (!text.startsWith("[") || !text.endsWith("]"))
            throw new IOException("Line " + row.line() + ": expected a bracketed student list");
        String body = text.substring(1, text.length() - 1).trim();
        if (body.isEmpty()) return List.of();
        List<String> ids = new ArrayList<>();
        for (String token : body.split(",", -1)) {
            Matcher match = QUOTED_ID.matcher(token.trim());
            if (!match.matches() || match.group(2).trim().isEmpty())
                throw new IOException("Line " + row.line() + ": invalid quoted student ID: " + token);
            ids.add(match.group(2).trim());
        }
        return ids;
    }

    private static void addRow(List<Row> rows, int line, List<String> values) {
        if (values.size() != 1 || !values.get(0).isBlank()) rows.add(new Row(line, List.copyOf(values)));
    }
}
