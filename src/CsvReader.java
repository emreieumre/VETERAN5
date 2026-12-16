import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;


final class CsvReader {
    record Row(int line, List<String> values) {}
    private CsvReader() {}
    static List<Row> read(Path path) throws IOException {
        String text = Files.readString(path, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) text = text.substring(1);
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
    private static void addRow(List<Row> rows, int line, List<String> values) {
        if (values.size() != 1 || !values.get(0).isBlank()) rows.add(new Row(line, List.copyOf(values)));
    }
}
