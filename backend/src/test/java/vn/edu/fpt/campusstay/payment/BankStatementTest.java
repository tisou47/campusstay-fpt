package vn.edu.fpt.campusstay.payment;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.payment.BankStatement.Line;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BankStatementTest {

    static final String HEADER = "Ngày giao dịch;Mã giao dịch;Ghi nợ;Ghi có;Nội dung\n";
    static final LocalDate DAY = LocalDate.of(2026, 11, 3);

    static BankStatement csv(String text) {
        return BankStatement.read("sao-ke.csv", text.getBytes(StandardCharsets.UTF_8));
    }

    static Line only(String row) {
        return csv(HEADER + row).lines().getFirst();
    }

    static void refused(String text, String... words) {
        assertThatThrownBy(() -> csv(text)).isInstanceOf(BusinessException.class).hasMessageContainingAll(words);
    }

    @Test
    void readsBothSeparators_andCountsMoneyOut() {
        BankStatement a = csv(HEADER + "03/11/2026 23:59:01;ft 26 01;;2.500.000;CS00000001 tien phong\n04/11/2026;FT2602;100.000;0;phi\n");
        assertThat(a.lines()).containsExactly(new Line(2, DAY, "FT2601", new BigDecimal("2500000"), "CS00000001 tien phong"));
        assertThat(a.outgoing()).isEqualTo(1);
        assertThat(csv("﻿Transaction date,Reference,Credit,Description\n2026-11-03,A1,\"1,250,000\",x\n").lines())
                .containsExactly(new Line(2, DAY, "A1", new BigDecimal("1250000"), "x"));
    }

    @Test
    void headerMayBeBelowTheBankTitle_andTotalsAtTheEndAreSkipped() {
        BankStatement s = csv("NGÂN HÀNG X;;;;\nTài khoản: 123;;;;\n\n" + HEADER
                + "03/11/2026;A1;;5.000;x\n;;;;dòng nội dung kéo dài\nTổng cộng;;0;5.000;\n;Tổng cộng;0;5.000;\nSố dư cuối kỳ;;;9.000;\nNgười lập;;;;\n");
        assertThat(s.lines()).extracting(Line::row).containsExactly(5);
    }

    @Test
    void datedMoneyIsNeverTakenForATotal() {
        assertThat(only("03/11/2026;;;5.000;Số tiền phòng kỳ 1").amount()).isEqualByComparingTo("5000");
        refused(HEADER + ";FT1;;5.000;Số tiền phòng kỳ 1\n", "Dòng 2");
    }

    /** 1,500,000 without quotes would be read as 1. */
    @Test
    void moreCellsThanTheHeader_refuseACsv() {
        String header = "Ngày giao dịch,Mã giao dịch,Ghi có,Nội dung\n";
        refused(header + "12/11/2026,FT1,1,500,000,CS00000123\n", "Dòng 2", "ngoặc kép");
        refused("Ngày giao dịch,Mã giao dịch,Ghi có,Nội dung,,\n12/11/2026,FT1,1,500,000,CS00000123\n", "Dòng 2");
        assertThat(csv(header + "12/11/2026,FT1,\"1,500,000\",\"CS00000123, phong\"\n").lines().getFirst().amount()).isEqualByComparingTo("1500000");
        assertThat(csv(",Ngày giao dịch,Mã giao dịch,Ghi có,Nội dung\n1,12/11/2026,FT1,5000,x\n").lines()).hasSize(1);
    }

    @Test
    void theTransferDay_winsOverThePostingDay() {
        assertThat(csv("Ngày hạch toán;Ngày giao dịch;Mã giao dịch;Ghi có;Nội dung\n16/11/2026;14/11/2026;FT1;5.000;x\n").lines().getFirst().day())
                .isEqualTo(java.time.LocalDate.of(2026, 11, 14));
        assertThat(csv("Ngày giao dịch;Ngày hiệu lực;Mã giao dịch;Ghi có;Nội dung\n14/11/2026;16/11/2026;FT1;5.000;x\n").lines().getFirst().day())
                .isEqualTo(java.time.LocalDate.of(2026, 11, 14));
    }

    @Test
    void bilingualHeaders_andTheCreditAccountIsNotTheAmount() {
        assertThat(csv("STT;Ngày GD/ Date;Mô tả/ Description;Tài khoản ghi có;Nợ/ Debit;Có/ Credit;Số tham chiếu/ Reference\n"
                + "1;03/11/2026;x;0123456;;7.000;R1\n").lines())
                .containsExactly(new Line(2, DAY, "R1", new BigDecimal("7000"), "x"));
        assertThat(csv("Ngày;Có;Số bút toán;Diễn giải\n3/11/2026;7000;;\n").lines())
                .containsExactly(new Line(2, DAY, null, new BigDecimal("7000"), ""));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"1250000|1250000", "1.250.000|1250000", "1,250,000|1250000", "1,250,000.00|1250000",
            "1.250.000,00|1250000", "+1.250.000 VND|1250000", "1.250|1250", "1 250 000 ₫|1250000", "1250000.0|1250000", "5.000đ|5000"})
    void amounts(String text, String amount) {
        assertThat(only("03/11/2026;A1;;" + text + ";x").amount()).isEqualByComparingTo(amount);
    }

    @ParameterizedTest
    @ValueSource(strings = {"12a", "1.250.000,50", "1.25.000", "-5.000", "1234567890123"})
    void unreadableAmount_refusesTheWholeFile_withTheRow(String text) {
        refused(HEADER + "03/11/2026;A1;;5.000;x\n03/11/2026;A2;;" + text + ";x\n", "Dòng 3", "số tiền");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "31/02/2026", "hôm qua", "2026"})
    void moneyWithoutAReadableDay_refusesTheWholeFile(String day) {
        refused(HEADER + day + ";A1;;5.000;x\n", "Dòng 2", "ngày");
    }

    @Test
    void missingColumns_areNamed() {
        refused("Ngày giao dịch;Ghi có\n03/11/2026;5.000\n", "mã giao dịch", "nội dung");
        refused("", "ngày giao dịch");
    }

    @Test
    void wrongFiles_areRefused() {
        assertThatThrownBy(() -> BankStatement.read("a.pdf", new byte[]{1})).hasMessageContaining(".xlsx");
        assertThatThrownBy(() -> BankStatement.read("a.xls", "<html></html>".getBytes())).hasMessageContaining("Excel");
        assertThatThrownBy(() -> BankStatement.read(null, new byte[0])).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> BankStatement.read("a.csv", new byte[]{(byte) 0xff, (byte) 0xfe, 0})).hasMessageContaining("UTF-8");
        refused(HEADER + "03/11/2026;A1;;5;x\n".repeat(5001), "5.000 dòng");
        refused(HEADER + "03/11/2026;" + "A".repeat(101) + ";;5;x\n", "Dòng 2", "mã giao dịch");
    }

    @Test
    void excelDatesAndNumbers_oldAndNewFormat() throws Exception {
        for (Workbook wb : new Workbook[]{new XSSFWorkbook(), new HSSFWorkbook()}) {
            Sheet sheet = wb.createSheet();
            Row header = sheet.createRow(2);
            String[] names = {"Ngày giao dịch", "Mã giao dịch", "Số tiền ghi có", "Nội dung"};
            for (int c = 0; c < names.length; c++) {
                header.createCell(c).setCellValue(names[c]);
            }
            CellStyle date = wb.createCellStyle();
            date.setDataFormat(wb.createDataFormat().getFormat("m/d/yy h:mm"));
            Row row = sheet.createRow(3);
            row.createCell(0).setCellValue(LocalDateTime.of(2026, 11, 3, 23, 59));
            row.getCell(0).setCellStyle(date);
            row.createCell(1).setCellValue(123456789012d);
            row.createCell(2).setCellValue(2500000d);
            row.createCell(3).setCellValue("CS00000001");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            assertThat(BankStatement.read(wb instanceof XSSFWorkbook ? "S.XLSX" : "s.xls", out.toByteArray()).lines())
                    .containsExactly(new Line(4, DAY, "123456789012", new BigDecimal("2500000"), "CS00000001"));
        }
    }

    @Test
    void theTemplate_canBeRead() {
        assertThat(BankStatement.read("mau.xlsx", BankStatement.template()).lines()).isEmpty();
    }
}
