package vn.edu.fpt.campusstay.common;

import java.util.Locale;

/** A case-insensitive "contains" pattern for SQL LIKE; %, _ and \ in the query match themselves (lát 26 dòng 14). */
public final class LikePattern {

    private LikePattern() {}

    // PostgreSQL's LIKE escapes with \ by default, so the SQL needs no ESCAPE clause.
    public static String contains(String q) {
        String text = q.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + text + "%";
    }
}
