package csvjson;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Streaming RFC 4180 style CSV parser.
 *
 * Handles quoted fields, escaped quotes (""), delimiters and newlines
 * inside quotes, and CRLF or LF line endings. Rows are produced one at a
 * time so large files never need to fit in memory.
 */
public final class CsvParser implements AutoCloseable {
    private final Reader in;
    private final char delimiter;
    private int pending = -2; // one-char pushback; -2 = empty
    private long lineNumber = 1;

    public CsvParser(Reader in, char delimiter) {
        this.in = in instanceof BufferedReader ? in : new BufferedReader(in);
        this.delimiter = delimiter;
    }

    public long lineNumber() {
        return lineNumber;
    }

    /**
     * Read the next row, or return null at end of input.
     * Completely empty lines are skipped.
     */
    public List<String> nextRow() throws IOException {
        List<String> row;
        do {
            row = readRow();
        } while (row != null && row.size() == 1 && row.get(0).isEmpty());
        return row;
    }

    private List<String> readRow() throws IOException {
        int c = read();
        if (c == -1) {
            return null;
        }
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        boolean fieldWasQuoted = false;

        while (true) {
            if (c == -1) {
                fields.add(finish(field, fieldWasQuoted));
                return fields;
            }
            if (inQuotes) {
                if (c == '"') {
                    int next = read();
                    if (next == '"') {
                        field.append('"');
                        c = read();
                    } else {
                        inQuotes = false;
                        c = next;
                    }
                    continue;
                }
                if (c == '\n') {
                    lineNumber++;
                }
                field.append((char) c);
                c = read();
                continue;
            }
            if (c == '"' && field.length() == 0 && !fieldWasQuoted) {
                inQuotes = true;
                fieldWasQuoted = true;
                c = read();
            } else if (c == delimiter) {
                fields.add(finish(field, fieldWasQuoted));
                field.setLength(0);
                fieldWasQuoted = false;
                c = read();
            } else if (c == '\r' || c == '\n') {
                if (c == '\r') {
                    int next = read();
                    if (next != '\n' && next != -1) {
                        unread(next);
                    }
                }
                lineNumber++;
                fields.add(finish(field, fieldWasQuoted));
                return fields;
            } else {
                field.append((char) c);
                c = read();
            }
        }
    }

    /** Unquoted fields are trimmed; quoted fields keep their exact text. */
    private static String finish(StringBuilder field, boolean wasQuoted) {
        String value = field.toString();
        return wasQuoted ? value : value.trim();
    }

    private int read() throws IOException {
        if (pending != -2) {
            int c = pending;
            pending = -2;
            return c;
        }
        return in.read();
    }

    private void unread(int c) {
        pending = c;
    }

    @Override
    public void close() throws IOException {
        in.close();
    }

    /**
     * Guess the delimiter from the first line: the candidate (comma,
     * semicolon, tab, pipe) occurring most often outside quotes wins.
     * Defaults to comma.
     */
    public static char detectDelimiter(String firstLine) {
        char[] candidates = {',', ';', '\t', '|'};
        char best = ',';
        int bestCount = 0;
        for (char candidate : candidates) {
            int count = 0;
            boolean inQuotes = false;
            for (int i = 0; i < firstLine.length(); i++) {
                char c = firstLine.charAt(i);
                if (c == '"') {
                    inQuotes = !inQuotes;
                } else if (c == candidate && !inQuotes) {
                    count++;
                }
            }
            if (count > bestCount) {
                bestCount = count;
                best = candidate;
            }
        }
        return best;
    }
}
