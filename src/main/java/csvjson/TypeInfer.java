package csvjson;

import java.math.BigDecimal;

/**
 * Infers a JSON value from a CSV cell.
 *
 * Rules (in order): empty cell or the configured null marker becomes null;
 * "true"/"false" (any case) become booleans; integers and decimals become
 * numbers, preserving the original text so "1.10" stays 1.10 and big
 * integers never lose precision; everything else stays a string.
 * Values with leading zeros ("007", "0123") are treated as strings, since
 * they are usually codes or phone numbers rather than quantities.
 */
public final class TypeInfer {
    private TypeInfer() {
    }

    /** A cell converted to a JSON-ready value. */
    public sealed interface Value {
        record Null() implements Value {
        }

        record Bool(boolean value) implements Value {
        }

        /** Raw number text, already validated. */
        record Num(String raw) implements Value {
        }

        record Str(String value) implements Value {
        }
    }

    public static Value infer(String cell, boolean inferTypes, String nullValue) {
        return infer(cell, inferTypes, nullValue, false);
    }

    public static Value infer(String cell, boolean inferTypes, String nullValue,
                              boolean emptyAsString) {
        if (cell.isEmpty()) {
            return emptyAsString ? new Value.Str("") : new Value.Null();
        }
        if (nullValue != null && cell.equals(nullValue)) {
            return new Value.Null();
        }
        if (!inferTypes) {
            return new Value.Str(cell);
        }
        if (cell.equalsIgnoreCase("true")) {
            return new Value.Bool(true);
        }
        if (cell.equalsIgnoreCase("false")) {
            return new Value.Bool(false);
        }
        if (isNumber(cell)) {
            return new Value.Num(normalize(cell));
        }
        return new Value.Str(cell);
    }

    static boolean isNumber(String s) {
        int start = (s.startsWith("-") || s.startsWith("+")) ? 1 : 0;
        if (start == s.length()) {
            return false;
        }
        String body = s.substring(start);
        // Leading zero followed by another digit: a code, not a number.
        if (body.length() > 1 && body.charAt(0) == '0' && Character.isDigit(body.charAt(1))) {
            return false;
        }
        try {
            new BigDecimal(s);
            // BigDecimal accepts "1e5" and ".5"; JSON wants a digit before
            // the point, so reject a bare leading dot.
            return Character.isDigit(body.charAt(0));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Drop a leading '+' which JSON does not allow. */
    private static String normalize(String s) {
        return s.startsWith("+") ? s.substring(1) : s;
    }
}
