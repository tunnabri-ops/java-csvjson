package csvjson;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;

/**
 * Dependency-free test runner: {@code java -cp out csvjson.CsvJsonTest}.
 * Exits non-zero and prints every failure if anything is wrong.
 */
public final class CsvJsonTest {
    private static int passed;
    private static int failed;

    public static void main(String[] args) throws Exception {
        parserTests();
        delimiterTests();
        inferenceTests();
        conversionTests();
        optionsTests();
        System.out.printf("%d passed, %d failed%n", passed, failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void check(String name, Object actual, Object expected) {
        if (expected.equals(actual)) {
            passed++;
        } else {
            failed++;
            System.out.printf("FAIL %s:%n  expected: %s%n  actual:   %s%n", name, expected, actual);
        }
    }

    private static List<String> row(String csv, char delimiter) throws Exception {
        try (CsvParser parser = new CsvParser(new StringReader(csv), delimiter)) {
            return parser.nextRow();
        }
    }

    private static void parserTests() throws Exception {
        check("simple row", row("a,b,c\n", ','), List.of("a", "b", "c"));
        check("quoted delimiter", row("\"a,b\",c\n", ','), List.of("a,b", "c"));
        check("escaped quotes", row("\"say \"\"hi\"\"\",x\n", ','), List.of("say \"hi\"", "x"));
        check("trim unquoted", row("  a  , b \n", ','), List.of("a", "b"));
        check("keep quoted spaces", row("\"  a  \",b\n", ','), List.of("  a  ", "b"));
        check("empty fields", row("a,,c,\n", ','), List.of("a", "", "c", ""));
        check("crlf", row("a,b\r\n", ','), List.of("a", "b"));
        check("no trailing newline", row("a,b", ','), List.of("a", "b"));

        try (CsvParser parser = new CsvParser(new StringReader("\"line1\nline2\",b\nc,d\n"), ',')) {
            check("newline in quotes", parser.nextRow(), List.of("line1\nline2", "b"));
            check("row after quoted newline", parser.nextRow(), List.of("c", "d"));
        }
        try (CsvParser parser = new CsvParser(new StringReader("a\n\n\nb\n"), ',')) {
            check("blank lines skipped 1", parser.nextRow(), List.of("a"));
            check("blank lines skipped 2", parser.nextRow(), List.of("b"));
            check("eof", parser.nextRow() == null, true);
        }
    }

    private static void delimiterTests() {
        check("detect comma", CsvParser.detectDelimiter("a,b,c"), ',');
        check("detect semicolon", CsvParser.detectDelimiter("a;b;c"), ';');
        check("detect tab", CsvParser.detectDelimiter("a\tb\tc"), '\t');
        check("detect pipe", CsvParser.detectDelimiter("a|b|c"), '|');
        check("quoted commas ignored", CsvParser.detectDelimiter("\"a,b,c\";d"), ';');
        check("default comma", CsvParser.detectDelimiter("abc"), ',');
    }

    private static String infer(String cell) {
        return switch (TypeInfer.infer(cell, true, "N/A")) {
            case TypeInfer.Value.Null ignored -> "null";
            case TypeInfer.Value.Bool b -> "bool:" + b.value();
            case TypeInfer.Value.Num n -> "num:" + n.raw();
            case TypeInfer.Value.Str s -> "str:" + s.value();
        };
    }

    private static void inferenceTests() {
        check("empty is null", infer(""), "null");
        check("null marker", infer("N/A"), "null");
        check("empty as string",
                TypeInfer.infer("", true, null, true), new TypeInfer.Value.Str(""));
        check("boolean", infer("True"), "bool:true");
        check("integer", infer("42"), "num:42");
        check("negative decimal", infer("-1.50"), "num:-1.50");
        check("exponent", infer("1e6"), "num:1e6");
        check("plus dropped", infer("+7"), "num:7");
        check("leading zero code", infer("007"), "str:007");
        check("phone stays string", infer("0123456789"), "str:0123456789");
        check("date stays string", infer("2026-12-30"), "str:2026-12-30");
        check("text", infer("hello"), "str:hello");
        check("no-infer keeps string",
                TypeInfer.infer("42", false, null) instanceof TypeInfer.Value.Str, true);
    }

    /** Run a full conversion in memory by way of the public pieces. */
    private static String convert(String csv, Options o) throws Exception {
        char delimiter = o.delimiter != null ? o.delimiter
                : CsvParser.detectDelimiter(csv.lines().findFirst().orElse(""));
        StringWriter out = new StringWriter();
        try (CsvParser parser = new CsvParser(new StringReader(csv), delimiter)) {
            List<String> header = parser.nextRow();
            List<String> keys = o.noHeader
                    ? java.util.stream.IntStream.rangeClosed(1, header.size())
                            .mapToObj(i -> "col" + i).toList()
                    : Main.dedupe(header);
            JsonWriter writer = new JsonWriter(out, o.pretty, o.ndjson, o.indent);
            writer.begin();
            List<String> row = o.noHeader ? header : parser.nextRow();
            while (row != null) {
                List<TypeInfer.Value> values = row.stream()
                        .map(cell -> TypeInfer.infer(cell, o.inferTypes, o.nullValue))
                        .toList();
                writer.writeRow(keys, values);
                row = parser.nextRow();
            }
            writer.end();
        }
        return out.toString();
    }

    private static void conversionTests() throws Exception {
        check("basic conversion",
                convert("name,age\nRahman,30\nAyesha,25\n", new Options()),
                "[{\"name\":\"Rahman\",\"age\":30},{\"name\":\"Ayesha\",\"age\":25}]\n");

        Options pretty = new Options();
        pretty.pretty = true;
        check("pretty conversion",
                convert("a,b\n1,x\n", pretty),
                "[\n  {\n    \"a\": 1,\n    \"b\": \"x\"\n  }\n]\n");

        Options indent4 = new Options();
        indent4.pretty = true;
        indent4.indent = 4;
        check("pretty indent 4",
                convert("a\n1\n", indent4),
                "[\n    {\n        \"a\": 1\n    }\n]\n");

        Options ndjson = new Options();
        ndjson.ndjson = true;
        check("ndjson conversion",
                convert("a\n1\n2\n", ndjson),
                "{\"a\":1}\n{\"a\":2}\n");

        Options noHeader = new Options();
        noHeader.noHeader = true;
        check("no header",
                convert("1,x\n2,y\n", noHeader),
                "[{\"col1\":1,\"col2\":\"x\"},{\"col1\":2,\"col2\":\"y\"}]\n");

        check("semicolon auto-detect",
                convert("a;b\n1;2\n", new Options()),
                "[{\"a\":1,\"b\":2}]\n");

        check("duplicate headers",
                Main.dedupe(List.of("a", "a", "", "a")),
                List.of("a", "a_2", "col3", "a_3"));

        check("json escaping",
                convert("msg\n\"a \"\"quote\"\" and \\ slash\"\n", new Options()),
                "[{\"msg\":\"a \\\"quote\\\" and \\\\ slash\"}]\n");
    }

    private static void optionsTests() {
        Options o = Options.parse(new String[]{"--pretty", "--columns=name,age", "people.csv"});
        check("options pretty", o.pretty, true);
        check("options columns", o.columns, List.of("name", "age"));
        check("options file", o.inputFile, "people.csv");

        Options d = Options.parse(new String[]{"-d", "\\t", "--limit", "5"});
        check("options tab delimiter", d.delimiter, '\t');
        check("options limit", d.limitRows, 5L);

        check("unknown flag rejected", throwsError(() -> Options.parse(new String[]{"--nope"})), true);
        check("pretty+ndjson rejected",
                throwsError(() -> Options.parse(new String[]{"--pretty", "--ndjson"})), true);
        check("keys flag parsed", Options.parse(new String[]{"--keys"}).keysOnly, true);
        check("rename parsed", Options.parse(new String[]{"--rename", "name=full_name", "--rename=age=years"}).renames,
                java.util.Map.of("name", "full_name", "age", "years"));
        check("bad rename rejected",
                throwsError(() -> Options.parse(new String[]{"--rename", "name"})), true);
        check("indent parsed", Options.parse(new String[]{"--indent", "4"}).indent, 4);
        check("bad indent rejected",
                throwsError(() -> Options.parse(new String[]{"--indent", "9"})), true);
        check("bad limit rejected",
                throwsError(() -> Options.parse(new String[]{"--limit", "many"})), true);
    }

    private static boolean throwsError(Runnable r) {
        try {
            r.run();
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }
}
