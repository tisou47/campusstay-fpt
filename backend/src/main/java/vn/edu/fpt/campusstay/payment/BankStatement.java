package vn.edu.fpt.campusstay.payment;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.student.SimpleCsv;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The money in of a bank statement file (spec doi-soat-ngan-hang 4.1). Columns are found by name, wherever the bank puts
 * them. A line with money that cannot be read refuses the whole file: skipping it would make the comparison wrong.
 */
record BankStatement(List<Line> lines, int outgoing) {

    /** {@code row}: as Excel numbers it. {@code reference}: upper case without spaces, null when the bank gave none. */
    record Line(int row, LocalDate day, String reference, BigDecimal amount, String content) {}

    private enum Column {
        DAY("ngày giao dịch", h -> h.equals("ngay") || h.matches(".*(ngay (giao dich|gd|hach toan|hieu luc)|transaction date).*")),
        REFERENCE("mã giao dịch", h -> h.matches(".*(ma (giao dich|gd|tham chieu)|so (tham chieu|giao dich|gd|ct|chung tu|but toan)|reference|transaction (no|id)|ref no).*")),
        CREDIT("số tiền ghi có", h -> h.equals("co") || h.matches(".*(ghi co|phat sinh co|tien vao|credit).*") && !h.contains("tai khoan")),
        CONTENT("nội dung", h -> h.matches(".*(noi dung|dien giai|mo ta|description|remark).*"));

        final String label;
        final Predicate<String> named;

        Column(String label, Predicate<String> named) {
            this.label = label;
            this.named = named;
        }
    }

    private record Header(int index, Map<Column, Integer> at) {}

    /** The day the bank booked it, days later over a weekend: only used when the file has no transfer day. */
    private static final Predicate<String> POSTED = h -> h.matches(".*ngay (hach toan|hieu luc).*");
    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final int MAX_ROWS = 5000;
    private static final int HEADER_WITHIN = 50;
    private static final int MAX_REFERENCE = 100; // payment_transactions.gateway_tx_id
    private static final int MAX_DIGITS = 12; // payment_transactions.amount
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Pattern DAY_FIRST = Pattern.compile("(?<!\\d)(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})(?!\\d)");
    private static final Pattern YEAR_FIRST = Pattern.compile("(?<!\\d)(\\d{4})[/-](\\d{1,2})[/-](\\d{1,2})(?!\\d)");
    private static final Pattern AMOUNT = Pattern.compile("\\+?(\\d+|\\d{1,3}(?:\\.\\d{3})+|\\d{1,3}(?:,\\d{3})+)(?:[.,]0{1,2})?");
    private static final Pattern TOTALS = Pattern.compile("(tong|cong)( cong)?|(tong )?(phat sinh|so du|so tien).*|cong phat sinh.*|tong (ghi|tien|so).*|total.*");

    static BankStatement read(String fileName, byte[] bytes) {
        if (bytes.length > MAX_BYTES) {
            throw invalid("File vượt quá 5 MB");
        }
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (name.endsWith(".csv")) {
            String text = utf8(bytes);
            List<List<String>> comma = SimpleCsv.parse(text);
            List<List<String>> semicolon = SimpleCsv.parse(text, ';');
            List<List<String>> rows = header(semicolon).at().size() > header(comma).at().size() ? semicolon : comma;
            refuseShifted(rows);
            return parse(rows);
        }
        if (name.endsWith(".xlsx") || name.endsWith(".xls")) {
            return parse(excel(bytes));
        }
        throw invalid("Chỉ nhận file .xlsx, .xls hoặc .csv");
    }

    /** An .xlsx with only the header row, for a bank whose own file cannot be read. */
    static byte[] template() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sao kê");
            Row row = sheet.createRow(0);
            List<String> names = List.of("Ngày giao dịch", "Mã giao dịch", "Số tiền ghi có", "Nội dung");
            for (int c = 0; c < names.size(); c++) {
                row.createCell(c).setCellValue(names.get(c));
                sheet.setColumnWidth(c, (c == 3 ? 60 : 20) * 256);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A CSV amount like 1,500,000 without quotes splits into more cells and would be read as 1. */
    private static void refuseShifted(List<List<String>> rows) {
        Header header = header(rows);
        if (header.at().isEmpty()) {
            return;
        }
        int width = named(rows.get(header.index()));
        for (int i = header.index() + 1; i < rows.size(); i++) {
            if (named(rows.get(i)) > width) {
                throw invalid("Dòng " + (i + 1) + ": nhiều ô hơn dòng tiêu đề. Số tiền hay nội dung có dấu phẩy phải nằm trong ngoặc kép, "
                        + "hoặc hãy dùng tệp Excel");
            }
        }
    }

    /** Cells up to the last one with text. */
    private static int named(List<String> row) {
        int n = row.size();
        while (n > 0 && row.get(n - 1).isBlank()) {
            n--;
        }
        return n;
    }

    private static BankStatement parse(List<List<String>> rows) {
        Header header = header(rows);
        String missing = Arrays.stream(Column.values()).filter(c -> !header.at().containsKey(c)).map(c -> c.label)
                .collect(Collectors.joining(", "));
        if (!missing.isEmpty()) {
            throw invalid("Không thấy cột: " + missing + ". Hãy đổi tên cột hoặc chép sao kê vào tệp mẫu");
        }
        List<Line> lines = new ArrayList<>();
        int outgoing = 0;
        int count = 0;
        for (int i = header.index() + 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (row.stream().allMatch(String::isBlank)) {
                continue;
            }
            if (++count > MAX_ROWS) {
                throw invalid("File vượt quá 5.000 dòng. Hãy tải sao kê theo khoảng ngày ngắn hơn");
            }
            String reference = cell(row, header, Column.REFERENCE).replaceAll("[\\s\\u00a0]", "").toUpperCase(Locale.ROOT);
            LocalDate day = day(cell(row, header, Column.DAY));
            boolean total = day == null && row.stream().anyMatch(BankStatement::totals)
                    && (reference.isEmpty() || totals(cell(row, header, Column.REFERENCE)));
            if (total || columns(row).equals(header.at())) { // the header again: a new page
                continue;
            }
            String credit = cell(row, header, Column.CREDIT).replaceAll("(?i)[\\s\\u00a0]|vnd|đ|₫", "");
            boolean money = !credit.matches("|-|[+]?0+([.,]0+)?");
            if (!money) {
                outgoing += day == null ? 0 : 1; // no day either: wrapped text, a signature
                continue;
            }
            if (day == null) {
                throw invalid("Dòng " + (i + 1) + ": không đọc được ngày giao dịch");
            }
            Matcher m = AMOUNT.matcher(credit);
            String digits = m.matches() ? m.group(1).replaceAll("[.,]", "") : "";
            if (digits.isEmpty() || digits.length() > MAX_DIGITS) {
                throw invalid("Dòng " + (i + 1) + ": không đọc được số tiền ghi có");
            }
            if (reference.length() > MAX_REFERENCE) {
                throw invalid("Dòng " + (i + 1) + ": mã giao dịch dài quá " + MAX_REFERENCE + " ký tự");
            }
            lines.add(new Line(i + 1, day, reference.isEmpty() ? null : reference, new BigDecimal(digits),
                    cell(row, header, Column.CONTENT)));
        }
        return new BankStatement(List.copyOf(lines), outgoing);
    }

    /** The first row naming every column, else the one naming the most. */
    private static Header header(List<List<String>> rows) {
        Header best = new Header(0, Map.of());
        for (int i = 0; i < Math.min(rows.size(), HEADER_WITHIN); i++) {
            Map<Column, Integer> at = columns(rows.get(i));
            if (at.size() > best.at().size()) {
                best = new Header(i, at);
            }
        }
        return best;
    }

    private static Map<Column, Integer> columns(List<String> row) {
        Map<Column, Integer> at = new EnumMap<>(Column.class);
        for (int c = 0; c < row.size(); c++) {
            String name = plain(row.get(c));
            for (Column column : Column.values()) {
                if (column.named.test(name)) {
                    Integer first = at.putIfAbsent(column, c);
                    if (column == Column.DAY && first != null && POSTED.test(plain(row.get(first))) && !POSTED.test(name)) {
                        at.put(column, c);
                    }
                    break;
                }
            }
        }
        return at;
    }

    private static String cell(List<String> row, Header header, Column column) {
        int c = header.at().get(column);
        return c < row.size() ? Normalizer.normalize(row.get(c), Normalizer.Form.NFC).replace("\0", "").strip() : "";
    }

    /** Lower case, no accents, single spaces: how names are compared. */
    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replace('đ', 'd').replaceAll("[^a-z0-9]+", " ").strip();
    }

    private static boolean totals(String text) {
        return TOTALS.matcher(plain(text)).matches();
    }

    private static LocalDate day(String text) {
        try {
            Matcher d = DAY_FIRST.matcher(text);
            if (d.find()) {
                return LocalDate.of(Integer.parseInt(d.group(3)), Integer.parseInt(d.group(2)), Integer.parseInt(d.group(1)));
            }
            Matcher y = YEAR_FIRST.matcher(text);
            return y.find() ? LocalDate.of(Integer.parseInt(y.group(1)), Integer.parseInt(y.group(2)), Integer.parseInt(y.group(3))) : null;
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static String utf8(byte[] bytes) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            return text.startsWith("\ufeff") ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            throw invalid("File CSV không phải mã UTF-8. Trong Excel chọn Lưu thành → CSV UTF-8");
        }
    }

    private static List<List<String>> excel(byte[] bytes) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            List<List<String>> rows = new ArrayList<>();
            for (int r = 0; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                List<String> cells = new ArrayList<>();
                for (int c = 0; row != null && c < row.getLastCellNum(); c++) {
                    cells.add(text(row.getCell(c)));
                }
                rows.add(cells);
            }
            return rows;
        } catch (Exception e) { // POI throws assorted runtime exceptions for non-Excel content
            throw invalid("Không đọc được file Excel. Hãy mở bằng Excel rồi lưu lại thành .xlsx");
        }
    }

    /** The stored value, not the displayed one: Excel shows a date as month/day or day/month by the reader's settings. */
    private static String text(Cell cell) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        return switch (type) {
            case NUMERIC -> DateUtil.isCellDateFormatted(cell) ? cell.getLocalDateTimeCellValue().format(DAY)
                    : BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
            case STRING -> cell.getStringCellValue();
            default -> "";
        };
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_FILE", message);
    }
}
