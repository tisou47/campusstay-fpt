package vn.edu.fpt.campusstay.student;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.fpt.campusstay.auth.UserAccount;
import vn.edu.fpt.campusstay.auth.UserAccountRepository;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.Gender;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Imports the student list from .xlsx/.csv: fixed columns, upsert by MSSV, bad rows skipped and reported.
 * dryRun runs every check and writes nothing; the real run is one transaction.
 */
@Service
public class StudentImportService {

    static final List<String> HEADER = List.of("MSSV", "Họ tên", "Email", "Giới tính", "Khóa", "Ngành", "Trạng thái");
    static final long MAX_BYTES = 5L * 1024 * 1024;
    static final int MAX_ROWS = 5000;
    private static final int CODE = 0, NAME = 1, EMAIL = 2, GENDER = 3, COHORT = 4, MAJOR = 5, STATUS = 6;

    private static final Map<String, Gender> GENDERS = Map.of(
            "nam", Gender.MALE, "male", Gender.MALE, "nữ", Gender.FEMALE, "female", Gender.FEMALE);
    private static final Map<String, AcademicStatus> STATUSES = Map.of(
            "active", AcademicStatus.ACTIVE, "đang học", AcademicStatus.ACTIVE,
            "reserved", AcademicStatus.RESERVED, "bảo lưu", AcademicStatus.RESERVED,
            "dropped", AcademicStatus.DROPPED, "thôi học", AcademicStatus.DROPPED);

    /** A data row: its number in the file and its 7 cells, trimmed and NFC-normalized. */
    private record Line(int row, List<String> cells) {
        String get(int column) { return cells.get(column); }
        boolean blank() { return cells.stream().allMatch(String::isEmpty); }
    }

    private record Valid(String code, Student.Fields fields) {}

    private final StudentService studentService;
    private final StudentRepository students;
    private final UserAccountRepository users;
    private final Clock clock;

    public StudentImportService(StudentService studentService, StudentRepository students,
                                UserAccountRepository users, Clock clock) {
        this.studentService = studentService;
        this.students = students;
        this.users = users;
        this.clock = clock;
    }

    @Transactional
    public ImportReport importFile(MultipartFile file, boolean dryRun) {
        List<Line> lines = dataLines(read(file));
        Pattern pattern = studentService.codePattern();
        List<ImportReport.Issue> errors = new ArrayList<>();
        List<ImportReport.Issue> warnings = new ArrayList<>();

        Map<String, List<Integer>> rowsByCode = groupRows(lines, l -> StudentCodes.normalize(l.get(CODE)));
        Map<String, List<Integer>> rowsByEmail = groupRows(lines, l -> UserAccount.normalizeEmail(l.get(EMAIL)));
        if (!dryRun) {
            studentService.lock("student_code = ANY (?)", rowsByCode.keySet().toArray(String[]::new));
        }
        Map<String, Student> existing = students.findByStudentCodeIn(rowsByCode.keySet()).stream()
                .collect(Collectors.toMap(Student::getStudentCode, s -> s));
        Map<String, UserAccount> accounts = users.findByEmailIn(rowsByEmail.keySet()).stream()
                .collect(Collectors.toMap(UserAccount::getEmail, u -> u));

        List<Valid> valid = new ArrayList<>();
        for (Line line : lines) {
            int errorsBefore = errors.size();
            Problems p = new Problems(line, errors);
            String code = StudentCodes.normalize(line.get(CODE));
            if (code.isEmpty()) {
                p.add(CODE, "Thiếu MSSV");
            } else if (!pattern.matcher(code).matches()) {
                p.add(CODE, "MSSV không đúng định dạng (xem màn Cấu hình)");
            } else if (rowsByCode.get(code).size() > 1) {
                p.add(CODE, "MSSV bị trùng trong file (dòng " + join(rowsByCode.get(code)) + ")");
            } else if (existing.containsKey(code) && existing.get(code).getErasedAt() != null) {
                p.add(CODE, "Sinh viên đã xóa dữ liệu theo yêu cầu");
            }

            String name = line.get(NAME);
            if (name.isEmpty()) {
                p.add(NAME, "Thiếu họ tên");
            } else if (name.length() > 100) {
                p.add(NAME, "Họ tên tối đa 100 ký tự");
            }

            String email = UserAccount.normalizeEmail(line.get(EMAIL));
            Student current = existing.get(code);
            UserAccount owner = accounts.get(email);
            if (email.isEmpty()) {
                p.add(EMAIL, "Thiếu email");
            } else if (email.length() > 255 || !StudentService.validEmail(email)) {
                p.add(EMAIL, "Email không hợp lệ");
            } else if (rowsByEmail.get(email).size() > 1) {
                p.add(EMAIL, "Email bị trùng trong file (dòng " + join(rowsByEmail.get(email)) + ")");
            } else if (owner != null && (current == null || !current.getId().equals(owner.getStudentId()))) {
                p.add(EMAIL, "Email đã thuộc về tài khoản khác");
            }

            Gender gender = GENDERS.get(line.get(GENDER).toLowerCase(Locale.ROOT));
            if (line.get(GENDER).isEmpty()) {
                p.add(GENDER, "Thiếu giới tính");
            } else if (gender == null) {
                p.add(GENDER, "Giới tính phải là Nam hoặc Nữ");
            }

            // Blank: a new student starts ACTIVE, an existing one keeps their status (a DROPPED one stays locked).
            AcademicStatus status = !line.get(STATUS).isEmpty() ? STATUSES.get(line.get(STATUS).toLowerCase(Locale.ROOT))
                    : current != null ? current.getAcademicStatus() : AcademicStatus.ACTIVE;
            if (status == null) {
                p.add(STATUS, "Trạng thái phải là Đang học, Bảo lưu hoặc Thôi học");
            }

            Optional<StudentCodes.Derived> derived = code.isEmpty() ? Optional.empty() : StudentCodes.derive(code);
            String cohort = cohortOrMajor(p, warnings, line, COHORT, derived.map(StudentCodes.Derived::cohort));
            String major = cohortOrMajor(p, warnings, line, MAJOR, derived.map(StudentCodes.Derived::major));

            if (errors.size() == errorsBefore) {
                valid.add(new Valid(code, new Student.Fields(name, email, gender, cohort, major, status)));
            }
        }

        List<Student> changed = new ArrayList<>();
        int created = 0, updated = 0, unchanged = 0;
        Instant now = clock.instant();
        for (Valid v : valid) {
            Student s = existing.get(v.code());
            if (s != null && s.sameAs(v.fields())) {
                unchanged++;
                continue;
            }
            if (s == null) {
                created++;
            } else {
                updated++;
            }
            if (!dryRun) { // a dry run must not touch managed entities: they would be flushed on commit
                if (s == null) {
                    s = new Student(v.code(), v.fields());
                } else {
                    s.apply(v.fields());
                }
                s.markImported(now);
                changed.add(s);
            }
        }
        studentService.saveAll(changed);
        return new ImportReport(lines.size(), created, updated, unchanged, errors, warnings);
    }

    /** An .xlsx holding only the header row. */
    public byte[] template() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sinh viên");
            Row row = sheet.createRow(0);
            for (int c = 0; c < HEADER.size(); c++) {
                row.createCell(c).setCellValue(HEADER.get(c));
                sheet.setColumnWidth(c, 20 * 256);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Blank → derived from the MSSV (error if it can't be); given and different from the MSSV → kept with a warning. */
    private static String cohortOrMajor(Problems p, List<ImportReport.Issue> warnings, Line line, int column,
                                        Optional<String> derived) {
        String given = StudentService.upperOrNull(line.get(column));
        if (given == null) {
            if (derived.isEmpty()) {
                p.add(column, "Thiếu " + HEADER.get(column).toLowerCase(Locale.ROOT) + " (MSSV không theo quy ước nên không tự suy ra được)");
            }
            return derived.orElse(null);
        }
        if (given.length() > 10) {
            p.add(column, HEADER.get(column) + " tối đa 10 ký tự");
        } else if (derived.isPresent() && !derived.get().equals(given)) {
            warnings.add(new ImportReport.Issue(line.row(), HEADER.get(column), line.get(column),
                    HEADER.get(column) + " khác với MSSV (" + derived.get() + "); giữ giá trị trong file"));
        }
        return given;
    }

    private record Problems(Line line, List<ImportReport.Issue> errors) {
        void add(int column, String message) {
            errors.add(new ImportReport.Issue(line.row(), HEADER.get(column), line.get(column), message));
        }
    }

    private static Map<String, List<Integer>> groupRows(List<Line> lines, Function<Line, String> key) {
        Map<String, List<Integer>> rows = new LinkedHashMap<>();
        for (Line line : lines) {
            String k = key.apply(line);
            if (!k.isEmpty()) {
                rows.computeIfAbsent(k, x -> new ArrayList<>()).add(line.row());
            }
        }
        return rows;
    }

    private static String join(List<Integer> rows) {
        return rows.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }

    /** Checks the header and drops it and blank rows. */
    private static List<Line> dataLines(List<Line> all) {
        if (all.isEmpty() || !headerMatches(all.getFirst())) {
            throw invalid("Dòng 1 phải là tiêu đề đúng thứ tự: " + String.join(", ", HEADER) + ". Hãy dùng file mẫu.");
        }
        List<Line> data = all.subList(1, all.size()).stream().filter(l -> !l.blank()).toList();
        if (data.size() > MAX_ROWS) {
            throw invalid("File có " + data.size() + " dòng dữ liệu, vượt giới hạn " + MAX_ROWS + " dòng");
        }
        return data;
    }

    private static boolean headerMatches(Line header) {
        for (int c = 0; c < HEADER.size(); c++) {
            if (!header.get(c).equalsIgnoreCase(HEADER.get(c))) {
                return false;
            }
        }
        return true;
    }

    private static List<Line> read(MultipartFile file) {
        if (file.isEmpty()) {
            throw invalid("File rỗng");
        }
        if (file.getSize() > MAX_BYTES) {
            throw invalid("File vượt quá 5 MB");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        try (InputStream in = file.getInputStream()) {
            if (name.endsWith(".xlsx")) {
                return readXlsx(in);
            }
            if (name.endsWith(".csv")) {
                String text;
                try {
                    text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(in.readAllBytes())).toString();
                } catch (CharacterCodingException e) {
                    throw invalid("File CSV không phải mã UTF-8. Trong Excel chọn Lưu thành → CSV UTF-8 (phân cách bằng dấu phẩy)");
                }
                List<List<String>> rows = SimpleCsv.parse(text.startsWith("﻿") ? text.substring(1) : text);
                if (!rows.isEmpty() && rows.get(0).size() == 1 && rows.get(0).get(0).contains(";")) {
                    throw invalid("File CSV dùng dấu chấm phẩy (;) để ngăn cột. Hãy lưu lại bằng CSV UTF-8 (phân cách bằng dấu phẩy)");
                }
                List<Line> lines = new ArrayList<>();
                for (int r = 0; r < rows.size(); r++) {
                    lines.add(line(r + 1, rows.get(r)));
                }
                return lines;
            }
        } catch (IOException e) {
            throw invalid("Không đọc được file");
        }
        throw invalid("Chỉ nhận file .xlsx hoặc .csv");
    }

    private static List<Line> readXlsx(InputStream in) {
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0); // row limit is checked on non-blank rows: formatted blank rows count as physical
            DataFormatter formatter = new DataFormatter();
            formatter.setUseCachedValuesForFormulaCells(true); // the value Excel saved, not the formula text
            List<Line> lines = new ArrayList<>();
            for (int r = 0; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                List<String> cells = new ArrayList<>();
                for (int c = 0; c < HEADER.size(); c++) {
                    cells.add(row == null ? "" : formatter.formatCellValue(row.getCell(c)));
                }
                lines.add(line(r + 1, cells));
            }
            return lines;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) { // POI throws assorted runtime exceptions for non-Excel content
            throw invalid("Không đọc được file Excel (.xlsx)");
        }
    }

    private static Line line(int row, List<String> raw) {
        List<String> cells = new ArrayList<>();
        for (int c = 0; c < HEADER.size(); c++) {
            String v = c < raw.size() && raw.get(c) != null ? raw.get(c) : "";
            cells.add(Normalizer.normalize(v, Normalizer.Form.NFC).strip());
        }
        return new Line(row, cells);
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_FILE", message);
    }
}
