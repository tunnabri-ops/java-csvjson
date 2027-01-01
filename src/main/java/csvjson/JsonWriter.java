package csvjson;

import java.io.IOException;
import java.io.Writer;
import java.util.List;

/**
 * Writes converted rows as a JSON array, a pretty-printed array, or
 * newline-delimited JSON (one object per line).
 */
public final class JsonWriter {
    private final Writer out;
    private final boolean pretty;
    private final boolean ndjson;
    private final int indent;
    private boolean firstRow = true;

    public JsonWriter(Writer out, boolean pretty, boolean ndjson) {
        this(out, pretty, ndjson, 2);
    }

    public JsonWriter(Writer out, boolean pretty, boolean ndjson, int indent) {
        this.out = out;
        this.pretty = pretty;
        this.ndjson = ndjson;
        this.indent = indent;
    }

    /** Print the selected column names as one JSON array line. */
    public void writeKeys(List<String> keys) throws IOException {
        out.write("[");
        for (int i = 0; i < keys.size(); i++) {
            if (i > 0) {
                out.write(",");
            }
            writeString(keys.get(i));
        }
        out.write("]\n");
        out.flush();
    }

    public void begin() throws IOException {
        if (!ndjson) {
            out.write(pretty ? "[\n" : "[");
        }
    }

    public void writeRow(List<String> keys, List<TypeInfer.Value> values) throws IOException {
        if (!firstRow && !ndjson) {
            out.write(",");
            out.write(pretty ? "\n" : "");
        }
        firstRow = false;
        if (pretty) {
            out.write(" ".repeat(indent) + "{\n");
            for (int i = 0; i < keys.size(); i++) {
                out.write(" ".repeat(indent * 2));
                writeString(keys.get(i));
                out.write(": ");
                writeValue(values.get(i));
                if (i < keys.size() - 1) {
                    out.write(",");
                }
                out.write("\n");
            }
            out.write(" ".repeat(indent) + "}");
        } else {
            out.write("{");
            for (int i = 0; i < keys.size(); i++) {
                if (i > 0) {
                    out.write(",");
                }
                writeString(keys.get(i));
                out.write(":");
                writeValue(values.get(i));
            }
            out.write("}");
            if (ndjson) {
                out.write("\n");
            }
        }
    }

    public void end() throws IOException {
        if (!ndjson) {
            out.write(pretty ? "\n]\n" : "]\n");
        }
        out.flush();
    }

    private void writeValue(TypeInfer.Value value) throws IOException {
        switch (value) {
            case TypeInfer.Value.Null ignored -> out.write("null");
            case TypeInfer.Value.Bool b -> out.write(Boolean.toString(b.value()));
            case TypeInfer.Value.Num n -> out.write(n.raw());
            case TypeInfer.Value.Str s -> writeString(s.value());
        }
    }

    /** JSON string escaping, including control characters. */
    private void writeString(String s) throws IOException {
        out.write('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.write("\\\"");
                case '\\' -> out.write("\\\\");
                case '\n' -> out.write("\\n");
                case '\r' -> out.write("\\r");
                case '\t' -> out.write("\\t");
                case '\b' -> out.write("\\b");
                case '\f' -> out.write("\\f");
                default -> {
                    if (c < 0x20) {
                        out.write(String.format("\\u%04x", (int) c));
                    } else {
                        out.write(c);
                    }
                }
            }
        }
        out.write('"');
    }
}
