package vn.edu.fpt.campusstay.student;

import jakarta.persistence.EntityManagerFactory;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.auth.UserAccount;
import vn.edu.fpt.campusstay.auth.UserAccountRepository;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudentImportIT extends StudentTestBase {

    static final String[] HEADER = {"MSSV", "Họ tên", "Email", "Giới tính", "Khóa", "Ngành", "Trạng thái"};

    @Autowired UserAccountRepository users;
    @Autowired StudentRepository students;
    @Autowired PasswordEncoder encoder;
    @Autowired EntityManagerFactory emf;

    @BeforeEach
    void staffAccount() {
        users.findByEmail("boss@fpt.edu.vn").ifPresent(users::delete);
        users.save(new UserAccount("boss@fpt.edu.vn", encoder.encode("x"), Set.of(Role.DORM_MANAGER)));
    }

    static byte[] xlsx(String[]... rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet();
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < rows[r].length; c++) {
                    row.createCell(c).setCellValue(rows[r][c]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    ResultActions upload(String filename, byte[] content, boolean dryRun) throws Exception {
        return mvc.perform(multipart(API + "/admin/students/import").file(new MockMultipartFile("file", filename,
                        "application/octet-stream", content))
                .param("dryRun", String.valueOf(dryRun)).header("Authorization", manager));
    }

    /** Row 2 valid; row 3 bad gender; rows 4–5 same MSSV; row 6 uses a staff email. */
    static byte[] mixedFile() throws Exception {
        return xlsx(HEADER,
                new String[]{"SE180123", "Nguyễn Văn An", "an@fpt.edu.vn", "Nam", "", "", ""},
                new String[]{"SE180124", "Trần Bình", "binh@fpt.edu.vn", "X", "", "", ""},
                new String[]{"SE180125", "Lê Cường", "cuong@fpt.edu.vn", "Nam", "", "", ""},
                new String[]{"se180125", "Lê Dũng", "dung@fpt.edu.vn", "Nữ", "", "", ""},
                new String[]{"SE180126", "Phạm Em", "Boss@FPT.edu.vn", "Nam", "", "", ""});
    }

    @Test
    void dryRun_reportsRowErrors_andWritesNothing() throws Exception {
        long accounts = users.count();
        upload("ds.xlsx", mixedFile(), true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.updated").value(0))
                .andExpect(jsonPath("$.unchanged").value(0))
                .andExpect(jsonPath("$.errors", hasSize(4)))
                .andExpect(jsonPath("$.errors[?(@.row==3)].column").value(containsInAnyOrder("Giới tính")))
                .andExpect(jsonPath("$.errors[?(@.row==3)].value").value(containsInAnyOrder("X")))
                .andExpect(jsonPath("$.errors[?(@.row==4)].column").value(containsInAnyOrder("MSSV")))
                .andExpect(jsonPath("$.errors[?(@.row==5)].column").value(containsInAnyOrder("MSSV")))
                .andExpect(jsonPath("$.errors[?(@.row==6)].column").value(containsInAnyOrder("Email")));
        assertThat(students.count()).isZero();
        assertThat(users.count()).isEqualTo(accounts);
    }

    @Test
    void derivesCohortMajor_andWarnsOnMismatch() throws Exception {
        byte[] file = xlsx(HEADER,
                new String[]{"SE180123", "Nguyễn Văn An", "an@fpt.edu.vn", "Nam", "", "", ""},
                new String[]{"SE180124", "Trần Bình", "binh@fpt.edu.vn", "Nữ", "", "AI", "Đang học"});
        upload("ds.xlsx", file, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(2))
                .andExpect(jsonPath("$.errors", hasSize(0)))
                .andExpect(jsonPath("$.warnings", hasSize(1)))
                .andExpect(jsonPath("$.warnings[0].row").value(3))
                .andExpect(jsonPath("$.warnings[0].column").value("Ngành"))
                .andExpect(jsonPath("$.warnings[0].value").value("AI"));
        Student an = students.findByStudentCode("SE180123").orElseThrow();
        assertThat(an.getMajor()).isEqualTo("SE");
        assertThat(an.getCohort()).isEqualTo("K18");
        Student binh = students.findByStudentCode("SE180124").orElseThrow();
        assertThat(binh.getMajor()).isEqualTo("AI");
        assertThat(binh.getCohort()).isEqualTo("K18");
    }

    @Test
    void commit_createsStudentsWithAccounts_thenReimportCountsUnchangedAndUpdated() throws Exception {
        upload("ds.xlsx", mixedFile(), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.errors", hasSize(4)));
        Student an = students.findByStudentCode("SE180123").orElseThrow();
        assertThat(an.getImportedAt()).isNotNull();
        assertThat(users.findByStudentId(an.getId())).hasValueSatisfying(u -> {
            assertThat(u.getRoles()).containsExactly(Role.STUDENT);
            assertThat(u.getEmail()).isEqualTo("an@fpt.edu.vn");
        });
        assertThat(students.count()).isEqualTo(1);

        upload("ds.xlsx", mixedFile(), false)
                .andExpect(jsonPath("$.created").value(0))
                .andExpect(jsonPath("$.unchanged").value(1))
                .andExpect(jsonPath("$.updated").value(0));

        upload("ds.xlsx", xlsx(HEADER,
                new String[]{"SE180123", "Nguyễn Văn An", "an.new@fpt.edu.vn", "Nam", "", "", "Thôi học"}), false)
                .andExpect(jsonPath("$.updated").value(1));
        assertThat(users.findByStudentId(an.getId())).hasValueSatisfying(u -> {
            assertThat(u.getEmail()).isEqualTo("an.new@fpt.edu.vn");
            assertThat(u.isEnabled()).isFalse();
        });
    }

    @Test
    void blankStatus_keepsExistingStudentsStatus_andNewOnesStartActive() throws Exception {
        upload("ds.xlsx", xlsx(HEADER,
                new String[]{"SE180123", "Nguyễn Văn An", "an@fpt.edu.vn", "Nam", "", "", "Thôi học"}), false)
                .andExpect(jsonPath("$.created").value(1));

        upload("ds.xlsx", xlsx(HEADER,
                new String[]{"SE180123", "Nguyễn Văn An", "an@fpt.edu.vn", "Nam", "", "", ""},
                new String[]{"SE180124", "Trần Bình", "binh@fpt.edu.vn", "Nữ", "", "", ""}), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.updated").value(0))
                .andExpect(jsonPath("$.unchanged").value(1));

        Student an = students.findByStudentCode("SE180123").orElseThrow();
        assertThat(an.getAcademicStatus()).isEqualTo(AcademicStatus.DROPPED);
        assertThat(users.findByStudentId(an.getId())).hasValueSatisfying(u -> assertThat(u.isEnabled()).isFalse());
        assertThat(students.findByStudentCode("SE180124").orElseThrow().getAcademicStatus())
                .isEqualTo(AcademicStatus.ACTIVE);
    }

    /** Lát 33, NFR-07: the time must not grow with the square of the rows, nor cost one query a row. */
    @Test
    void import200New_doesNotQueryPerRow() throws Exception {
        String[][] rows = new String[201][];
        rows[0] = HEADER;
        for (int i = 1; i <= 200; i++) {
            rows[i] = realRow(i);
        }
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        try {
            upload("ds.xlsx", xlsx(rows), true).andExpect(jsonPath("$.created").value(200));
            assertThat(stats.getPrepareStatementCount()).as("dry run").isLessThanOrEqualTo(10);

            stats.clear();
            upload("ds.xlsx", xlsx(rows), false).andExpect(jsonPath("$.created").value(200));
            assertThat(stats.getPrepareStatementCount()).as("real run").isLessThanOrEqualTo(2 * 200 + 10);
            assertThat(stats.getFlushCount()).as("flushes").isLessThanOrEqualTo(3);

            stats.clear();
            upload("ds.xlsx", xlsx(rows), false).andExpect(jsonPath("$.unchanged").value(200));
            assertThat(stats.getPrepareStatementCount()).as("nothing to change").isLessThanOrEqualTo(10);
        } finally {
            stats.setStatisticsEnabled(false);
        }
        assertThat(users.count()).isGreaterThanOrEqualTo(200);
    }

    @Test
    void emailFreedInSameFile_isStillReportedPerRow() throws Exception {
        upload("ds.xlsx", xlsx(HEADER, new String[]{"SE180123", "Nguyễn Văn An", "a@x.vn", "Nam", "", "", ""}), false)
                .andExpect(jsonPath("$.created").value(1));
        upload("ds.xlsx", xlsx(HEADER,
                new String[]{"SE180123", "Nguyễn Văn An", "a2@x.vn", "Nam", "", "", ""},
                new String[]{"SE180124", "Trần Bình", "a@x.vn", "Nam", "", "", ""}), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(1))
                .andExpect(jsonPath("$.created").value(0))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].row").value(3))
                .andExpect(jsonPath("$.errors[0].message").value("Email đã thuộc về tài khoản khác"));
        Student an = students.findByStudentCode("SE180123").orElseThrow();
        assertThat(users.findByStudentId(an.getId())).hasValueSatisfying(u -> assertThat(u.getEmail()).isEqualTo("a2@x.vn"));
    }

    @Test
    void missingRequiredCells_reportedPerColumn() throws Exception {
        upload("ds.xlsx", xlsx(HEADER, new String[]{"SE180123", "", "", "Nam", "", "", ""}), true)
                .andExpect(jsonPath("$.errors[*].column").value(containsInAnyOrder("Họ tên", "Email")));
    }

    // R5: TC-055
    @Test
    void wrongHeader_returns422_andImportsNothing() throws Exception {
        byte[] file = xlsx(new String[]{"MSSV", "Email", "Họ tên", "Giới tính", "Khóa", "Ngành", "Trạng thái"},
                new String[]{"SE180123", "an@fpt.edu.vn", "Nguyễn Văn An", "Nam", "", "", ""});
        upload("ds.xlsx", file, false)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"));
        assertThat(students.count()).isZero();
    }

    @Test
    void tooManyRows_returns422() throws Exception {
        StringBuilder csv = new StringBuilder(String.join(",", HEADER)).append('\n');
        for (int i = 0; i < 5001; i++) {
            csv.append("SE%06d,Sinh viên %d,sv%d@x.vn,Nam,,,\n".formatted(i, i, i));
        }
        upload("ds.csv", csv.toString().getBytes(StandardCharsets.UTF_8), false)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"));
        assertThat(students.count()).isZero();
    }

    @Test
    void tooLarge_wrongType_orCorrupt_returns422() throws Exception {
        upload("ds.csv", new byte[5 * 1024 * 1024 + 1], true)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"));
        upload("ds.txt", "MSSV".getBytes(StandardCharsets.UTF_8), true)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"));
        upload("ds.xlsx", "not a workbook".getBytes(StandardCharsets.UTF_8), true)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"));
    }

    @Test
    void overMultipartLimit_overRealHttp_returns422() throws Exception {
        // MockMvc skips Tomcat's multipart limits, so this goes over a real socket.
        String boundary = "b0undary";
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"ds.csv\"\r\n"
                + "Content-Type: text/csv\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(new byte[8 * 1024 * 1024]);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpResponse<String> res = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + API + "/admin/students/import?dryRun=true"))
                .header("Authorization", manager)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(res.statusCode()).isEqualTo(422);
        assertThat(res.body()).contains("INVALID_FILE");
    }

    @Test
    void xlsx_formulaCells_readAsTheirValues() throws Exception {
        byte[] file;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet();
            Row head = sheet.createRow(0);
            for (int c = 0; c < HEADER.length; c++) {
                head.createCell(c).setCellValue(HEADER[c]);
            }
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("SE180123");
            row.createCell(1).setCellValue("Nguyễn Văn An");
            row.createCell(2).setCellFormula("LOWER(A2)&\"@fpt.edu.vn\"");
            row.createCell(3).setCellValue("Nam");
            wb.getCreationHelper().createFormulaEvaluator().evaluateAll(); // Excel stores the result on save
            wb.write(out);
            file = out.toByteArray();
        }
        upload("ds.xlsx", file, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.errors", hasSize(0)));
        assertThat(students.findByStudentCode("SE180123").orElseThrow().getEmail()).isEqualTo("se180123@fpt.edu.vn");
    }

    // R5: TC-054
    @Test
    void csv_withBomAndVietnamese() throws Exception {
        // Header in decomposed Unicode (NFD), as some editors save it; data quoted with a comma inside.
        String header = Normalizer.normalize(String.join(",", HEADER), Normalizer.Form.NFD);
        String csv = "﻿" + header + "\r\n"
                + "SE180127,\"Nguyễn Thị Ánh\",anh@fpt.edu.vn,Nữ,,,Bảo lưu\r\n"
                + "SE180128,\"Võ, Minh\",minh@fpt.edu.vn,nam,K19,ai,\r\n";
        upload("ds.csv", csv.getBytes(StandardCharsets.UTF_8), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(2))
                .andExpect(jsonPath("$.errors", hasSize(0)));
        Student anh = students.findByStudentCode("SE180127").orElseThrow();
        assertThat(anh.getFullName()).isEqualTo("Nguyễn Thị Ánh");
        assertThat(anh.getGender()).hasToString("FEMALE");
        assertThat(anh.getAcademicStatus()).isEqualTo(AcademicStatus.RESERVED);
        Student minh = students.findByStudentCode("SE180128").orElseThrow();
        assertThat(minh.getFullName()).isEqualTo("Võ, Minh");
        assertThat(minh.getMajor()).isEqualTo("AI");
        assertThat(minh.getCohort()).isEqualTo("K19");
    }

    static String[] realRow(int i) {
        return new String[]{"SE%06d".formatted(i), "Sinh viên " + i, "sv" + i + "@x.vn", "Nam", "", "", ""};
    }

    @Test
    void xlsxWithManyFormattedBlankRows_isAccepted() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet();
            String[][] rows = {HEADER, realRow(1), realRow(2)};
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < rows[r].length; c++) {
                    row.createCell(c).setCellValue(rows[r][c]);
                }
            }
            var style = wb.createCellStyle();
            style.setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN);
            for (int r = 3; r < 6003; r++) {
                sheet.createRow(r).createCell(0).setCellStyle(style);
            }
            wb.write(out);
            upload("ds.xlsx", out.toByteArray(), false)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.created").value(2));
        }
    }

    // R5: TC-053
    @Test
    void xlsx5001RealRows_isRejected() throws Exception {
        String[][] rows = new String[5002][];
        rows[0] = HEADER;
        for (int i = 1; i <= 5001; i++) {
            rows[i] = realRow(i);
        }
        upload("ds.xlsx", xlsx(rows), true)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("5001")));
    }

    @Test
    void csvInWindows1258_namesEncoding() throws Exception {
        String csv = String.join(",", HEADER) + "\r\nSE180127,Lê Văn Hà,ha@fpt.edu.vn,Nam,,,\r\n";
        upload("ds.csv", csv.getBytes(java.nio.charset.Charset.forName("windows-1258")), true)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("UTF-8")));
    }

    @Test
    void csvWithSemicolons_namesSeparator() throws Exception {
        String csv = String.join(";", HEADER) + "\r\nSE180127;Lê Văn Hà;ha@fpt.edu.vn;Nam;;;\r\n";
        upload("ds.csv", csv.getBytes(StandardCharsets.UTF_8), true)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("dấu chấm phẩy")));
    }

    @Test
    void template_hasTheHeaderRow() throws Exception {
        byte[] body = mvc.perform(get(API + "/admin/students/import-template").header("Authorization", manager))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (var wb = WorkbookFactory.create(new ByteArrayInputStream(body))) {
            Row row = wb.getSheetAt(0).getRow(0);
            for (int c = 0; c < HEADER.length; c++) {
                assertThat(row.getCell(c).getStringCellValue()).isEqualTo(HEADER[c]);
            }
        }
    }
}
