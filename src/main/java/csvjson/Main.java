package csvjson;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PushbackReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * csvjson - convert CSV to JSON.
 *
 * Streaming conversion: rows are parsed and written one at a time, so
 * memory use stays flat regardless of input size. Exit codes: 0 success,
 * 1 conversion error, 2 usage error.
 */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        Options options;
        try {
            options = Options.parse(args);
        } catch (Options.HelpRequested e) {
            System.out.print(Options.usage());
            return;
        } catch (Options.VersionRequested e) {
            System.out.println("csvjson " + Options.VERSION);
            return;
        } catch (IllegalArgumentException e) {
            System.err.println("csvjson: " + e.getMessage());
            System.exit(2);
            return;
        }
        try {
            convert(options);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("csvjson: " + e.getMessage());
            System.exit(1);
        }
    }

    static void convert(Options o) throws IOException {
        try (Reader raw = openInput(o);
             Writer out = openOutput(o)) {
            PushbackReader pushback = new PushbackReader(new BufferedReader(raw), 8192);
            char delimiter = o.delimiter != null ? o.delimiter : sniffDelimiter(pushback);
            try (CsvParser parser = new CsvParser(pushback, delimiter)) {
                run(parser, new JsonWriter(out, o.pretty, o.ndjson, o.indent), o);
            }
        }
    }

    private static Reader openInput(Options o) throws IOException {
        if (o.inputFile == null || o.inputFile.equals("-")) {
            return new InputStreamReader(System.in, StandardCharsets.UTF_8);
        }
        return Files.newBufferedReader(Path.of(o.inputFile), StandardCharsets.UTF_8);
    }

    private static Writer openOutput(Options o) throws IOException {
        if (o.outputFile == null) {
            return new BufferedWriter(new OutputStreamWriter(System.out, StandardCharsets.UTF_8));
        }
        return Files.newBufferedWriter(Path.of(o.outputFile), StandardCharsets.UTF_8);
    }

    /** Read the first line, detect the delimiter, then push it all back. */
    private static char sniffDelimiter(PushbackReader in) throws IOException {
        StringBuilder firstLine = new StringBuilder();
        int c;
        while ((c = in.read()) != -1 && c != '\n' && firstLine.length() < 8192) {
            firstLine.append((char) c);
        }
        String line = firstLine.toString();
        // Push back in reverse order, including the newline we consumed.
        if (c == '\n') {
            in.unread('\n');
        }
        for (int i = line.length() - 1; i >= 0; i--) {
            in.unread(line.charAt(i));
        }
        return CsvParser.detectDelimiter(line);
    }

    private static void run(CsvParser parser, JsonWriter writer, Options o) throws IOException {
        List<String> first = parser.nextRow();
        if (first == null) {
            writer.begin();
            writer.end();
            if (o.stats) {
                System.err.println("rows: 0, columns: 0");
            }
            return;
        }

        List<String> keys;
        List<String> pendingRow = null;
        if (o.noHeader) {
            keys = new ArrayList<>();
            for (int i = 0; i < first.size(); i++) {
                keys.add("col" + (i + 1));
            }
            pendingRow = first;
        } else {
            keys = dedupe(first);
        }

        // Resolve --columns to indexes into each row.
        List<Integer> selected = new ArrayList<>();
        List<String> selectedKeys = new ArrayList<>();
        if (o.columns == null) {
            for (int i = 0; i < keys.size(); i++) {
                selected.add(i);
                selectedKeys.add(keys.get(i));
            }
        } else {
            for (String column : o.columns) {
                int index = keys.indexOf(column);
                if (index < 0) {
                    throw new IllegalArgumentException(
                            "column '" + column + "' not found; available: " + String.join(", ", keys));
                }
                selected.add(index);
                selectedKeys.add(column);
            }
        }

        // Apply --rename to the output keys (input names stay for --columns).
        for (int i = 0; i < selectedKeys.size(); i++) {
            String renamed = o.renames.get(selectedKeys.get(i));
            if (renamed != null) {
                selectedKeys.set(i, renamed);
            }
        }
        for (String old : o.renames.keySet()) {
            if (!keys.contains(old)) {
                throw new IllegalArgumentException(
                        "cannot rename '" + old + "': no such column; available: "
                                + String.join(", ", keys));
            }
        }

        if (o.keysOnly) {
            writer.writeKeys(selectedKeys);
            return;
        }

        writer.begin();
        long read = 0;
        long written = 0;
        List<String> row = pendingRow;
        while (true) {
            if (row == null) {
                row = parser.nextRow();
            }
            if (row == null) {
                break;
            }
            read++;
            if (read > o.skipRows && (o.limitRows < 0 || written < o.limitRows)) {
                List<TypeInfer.Value> values = new ArrayList<>(selected.size());
                for (int index : selected) {
                    String cell = index < row.size() ? row.get(index) : "";
                    values.add(TypeInfer.infer(cell, o.inferTypes, o.nullValue, o.emptyAsString));
                }
                writer.writeRow(selectedKeys, values);
                written++;
            }
            row = null;
            if (o.limitRows >= 0 && written >= o.limitRows) {
                break;
            }
        }
        writer.end();
        if (o.stats) {
            System.err.printf("rows: %d read, %d written; columns: %d%n",
                    read, written, selectedKeys.size());
        }
    }

    /** Duplicate or blank headers get a numeric suffix so no data is lost. */
    static List<String> dedupe(List<String> headers) {
        List<String> keys = new ArrayList<>(headers.size());
        for (int i = 0; i < headers.size(); i++) {
            String key = headers.get(i).isEmpty() ? "col" + (i + 1) : headers.get(i);
            String candidate = key;
            int suffix = 2;
            while (keys.contains(candidate)) {
                candidate = key + "_" + suffix++;
            }
            keys.add(candidate);
        }
        return keys;
    }
}
