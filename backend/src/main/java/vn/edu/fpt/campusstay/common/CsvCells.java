package vn.edu.fpt.campusstay.common;

import java.util.List;
import java.util.stream.Collectors;

/** CSV for Excel (spec slice 9 §3.4, §10.6): formula guard, then RFC 4180 quoting. */
public final class CsvCells {

    private CsvCells() {}

    /** A cell starting with = + - @, tab or CR gets a leading ' so Excel never runs it as a formula. */
    public static String cell(String value) {
        if (value == null) {
            return "";
        }
        String v = !value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        return v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r") || v.contains("\t")
                ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
    }

    public static String row(List<String> cells) {
        return cells.stream().map(CsvCells::cell).collect(Collectors.joining(","));
    }
}
