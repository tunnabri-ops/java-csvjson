package csvjson;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Command-line options for csvjson. */
public final class Options {
    public String inputFile;          // null or "-" means stdin
    public String outputFile;         // null means stdout
    public Character delimiter;       // null means auto-detect
    public boolean noHeader;
    public boolean pretty;
    public int indent = 2;
    public boolean ndjson;
    public boolean inferTypes = true;
    public boolean stats;
    public boolean emptyAsString;
    public boolean keysOnly;
    public long skipRows;
    public long limitRows = -1;       // -1 means no limit
    public List<String> columns;      // null means all columns
    public String nullValue;          // cell text treated as JSON null
    public Map<String, String> renames = new LinkedHashMap<>(); // header -> output key

    public static final String VERSION = "1.0.0";

    public static String usage() {
        return """
                csvjson %s - convert CSV to JSON

                Usage: csvjson [flags] [file.csv]
                Reads stdin when no file is given (or for the file "-").

                Flags:
                  -o, --output FILE   write to FILE instead of stdout
                  -d, --delimiter C   field delimiter (default: auto-detect , ; tab |)
                      --no-header     first row is data; keys become col1, col2, ...
                      --pretty        pretty-print (indent set by --indent)
                      --indent N      spaces per indent level with --pretty (0-8, default 2)
                      --ndjson        one JSON object per line
                      --no-infer      keep every value as a string
                      --columns A,B   only output these columns (by header name)
                      --rename A=B    rename output key A to B (repeatable)
                      --skip N        skip N data rows
                      --limit N       output at most N data rows
                      --null-value S  treat cells equal to S as JSON null
                      --stats         print row/column counts to stderr
                      --empty-string  keep empty cells as "" instead of null
                      --keys          print column names as a JSON array and exit
                  -h, --help          show this help
                  -V, --version       show version

                Examples:
                  csvjson people.csv
                  csvjson --pretty --columns name,age people.csv
                  cat data.tsv | csvjson --ndjson
                """.formatted(VERSION);
    }

    /** Parse args; throws IllegalArgumentException with a readable message. */
    public static Options parse(String[] args) {
        Options o = new Options();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            String inline = null;
            int eq = arg.indexOf('=');
            if (arg.startsWith("--") && eq > 0) {
                inline = arg.substring(eq + 1);
                arg = arg.substring(0, eq);
            }
            switch (arg) {
                case "-h", "--help" -> throw new HelpRequested();
                case "-V", "--version" -> throw new VersionRequested();
                case "--no-header" -> o.noHeader = true;
                case "--pretty" -> o.pretty = true;
                case "--indent" -> o.indent = parseIndent(value(args, ++i, inline, arg));
                case "--ndjson" -> o.ndjson = true;
                case "--no-infer" -> o.inferTypes = false;
                case "--stats" -> o.stats = true;
                case "--empty-string" -> o.emptyAsString = true;
                case "--keys" -> o.keysOnly = true;
                case "-o", "--output" -> o.outputFile = value(args, ++i, inline, arg);
                case "-d", "--delimiter" -> o.delimiter = parseDelimiter(value(args, ++i, inline, arg));
                case "--columns" -> o.columns = parseColumns(value(args, ++i, inline, arg));
                case "--rename" -> parseRename(o, value(args, ++i, inline, arg));
                case "--skip" -> o.skipRows = parseCount(value(args, ++i, inline, arg), arg);
                case "--limit" -> o.limitRows = parseCount(value(args, ++i, inline, arg), arg);
                case "--null-value" -> o.nullValue = value(args, ++i, inline, arg);
                default -> {
                    if (arg.startsWith("-") && !arg.equals("-")) {
                        throw new IllegalArgumentException("unknown flag '" + arg + "' (try --help)");
                    }
                    if (o.inputFile != null) {
                        throw new IllegalArgumentException("only one input file is supported");
                    }
                    o.inputFile = arg;
                }
            }
            if (inline != null) {
                i--; // value came from --flag=value, no extra arg consumed
            }
        }
        if (o.pretty && o.ndjson) {
            throw new IllegalArgumentException("--pretty and --ndjson cannot be combined");
        }
        if (o.noHeader && o.columns != null) {
            throw new IllegalArgumentException("--columns needs a header row; drop --no-header");
        }
        return o;
    }

    private static void parseRename(Options o, String s) {
        int eq = s.indexOf('=');
        if (eq <= 0 || eq == s.length() - 1) {
            throw new IllegalArgumentException("--rename expects OLD=NEW, got '" + s + "'");
        }
        o.renames.put(s.substring(0, eq).trim(), s.substring(eq + 1).trim());
    }

    private static String value(String[] args, int index, String inline, String flag) {
        if (inline != null) {
            return inline;
        }
        if (index >= args.length) {
            throw new IllegalArgumentException(flag + " needs a value");
        }
        return args[index];
    }

    private static Character parseDelimiter(String s) {
        return switch (s) {
            case "\\t", "tab" -> '\t';
            case "," -> ',';
            case ";" -> ';';
            case "|" -> '|';
            default -> {
                if (s.length() == 1) {
                    yield s.charAt(0);
                }
                throw new IllegalArgumentException(
                        "--delimiter must be a single character (or \\t), got '" + s + "'");
            }
        };
    }

    private static List<String> parseColumns(String s) {
        List<String> cols = new ArrayList<>();
        for (String part : s.split(",")) {
            String name = part.trim();
            if (!name.isEmpty()) {
                cols.add(name);
            }
        }
        if (cols.isEmpty()) {
            throw new IllegalArgumentException("--columns needs at least one column name");
        }
        return cols;
    }

    private static int parseIndent(String s) {
        try {
            int n = Integer.parseInt(s);
            if (n < 0 || n > 8) {
                throw new NumberFormatException();
            }
            return n;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("--indent must be between 0 and 8, got '" + s + "'");
        }
    }

    private static long parseCount(String s, String flag) {
        try {
            long n = Long.parseLong(s);
            if (n < 0) {
                throw new NumberFormatException();
            }
            return n;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(flag + ": '" + s + "' is not a non-negative number");
        }
    }

    /** Thrown for --help so main can print usage and exit 0. */
    public static final class HelpRequested extends RuntimeException {
    }

    /** Thrown for --version so main can print the version and exit 0. */
    public static final class VersionRequested extends RuntimeException {
    }
}
