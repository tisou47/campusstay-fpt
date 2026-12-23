package vn.edu.fpt.campusstay.forecast;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.forecast.ForecastComment.Comment;
import vn.edu.fpt.campusstay.forecast.ForecastView.Confidence;
import vn.edu.fpt.campusstay.forecast.ForecastView.Phase;
import vn.edu.fpt.campusstay.forecast.ForecastView.Rule;
import vn.edu.fpt.campusstay.forecast.ForecastView.RuleKind;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What Claude writes about the forecast is shown only when every number in it was in the data sent. */
class ForecastCommentTest {

    private static final String DATA = """
            {"ky":"Spring2027","soKyDaDung":3,"soNguoiO":"65","tiLeLapDay":"45,2%","tienPhong":"1.250.000 đồng"}""";

    private static boolean usable(String summary, List<String> notable, List<String> prepare) {
        return ForecastComment.usable(new Comment(summary, notable, prepare), DATA);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Dự kiến 65 người ở, lấp đầy 45,2%.", "Tiền phòng khoảng 1.250.000 đồng.", "Spring2027 dựa trên 3 kỳ.",
            "Kỳ tới đông hơn kỳ này."})
    void numbersFromTheData_areFine(String text) {
        assertThat(usable(text, List.of(), List.of())).isTrue();
        assertThat(usable("Ổn.", List.of(text), List.of(text))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Dự kiến 66 người.", "Lấp đầy 45%.", "Lấp đầy 45.2%.", "Khoảng 1.250 triệu.", "Còn 5 giường.", "Khoảng 250.000 đồng."})
    void anyOtherNumber_dropsTheWholeComment(String text) {
        assertThat(usable(text, List.of(), List.of())).isFalse();
        assertThat(usable("Ổn.", List.of("Ổn.", text), List.of())).isFalse();
        assertThat(usable("Ổn.", List.of(), List.of(text))).isFalse();
    }

    @Test
    void lengthsAndCounts() {
        assertThat(usable("", List.of(), List.of())).isFalse();
        assertThat(usable("a".repeat(400), List.of(), List.of())).isTrue();
        assertThat(usable("a".repeat(401), List.of(), List.of())).isFalse();
        assertThat(usable("Ổn.", List.of("a", "b", "c"), List.of("a".repeat(200)))).isTrue();
        assertThat(usable("Ổn.", List.of("a", "b", "c", "d"), List.of())).isFalse();
        assertThat(usable("Ổn.", List.of(), List.of("a".repeat(201)))).isFalse();
        assertThat(usable("Ổn.", List.of(""), List.of())).isFalse();
    }

    private static ForecastView view(Double late) {
        Rule spring = new Rule(RuleKind.SAME_SEASON, List.of("Spring2026"));
        return new ForecastView(new ForecastView.Term(987654, "Spring2027", LocalDate.of(2027, 1, 4)), 3, Confidence.LOW,
                65, 200, 32.5, null, null, 70.8333, 21, 44, late, new BigDecimal("130000000.00"), List.of("Phòng 8 người"),
                Phase.OPEN, Phase.BEFORE, spring, spring,
                List.of(new ForecastView.Room(876543, "Phòng 4 người", Gender.MALE, 24, 20, 0, 10, new BigDecimal("2500000.00"))),
                List.of(new ForecastView.History("Spring2026", true, "Sổ của Nguyễn Văn A", true, 200, 26, null, 13.0, null, null),
                        new ForecastView.History("Fall2026", false, null, true, 200, 30, 12, 15.0, 46.15, 1000.0 / 13)),
                List.of(new ForecastView.Check("Fall2026", 12, 15, -3)), null);
    }

    @Test
    void data_isWrittenTheVietnameseWay_withoutIdsOrSource() {
        String data = ForecastComment.data(view(7.65));

        assertThat(data).contains("Spring2027", "\"65\"", "32,5%", "70,8%", "130.000.000 đồng", "2.500.000 đồng", "Phòng 4 người, nam",
                "Phòng 8 người", "Thấp", "76,9%", "7,7%", "\"4\"", "không rõ", "nhiều hơn 35 người", "chưa mở", "đang mở");
        assertThat(data).doesNotContain("987654", "876543", "Nguyễn Văn A", "null", "MALE", "E8");
    }

    @Test
    void sameFigures_giveTheSameData_otherFiguresDoNot() {
        assertThat(ForecastComment.data(view(7.65))).isEqualTo(ForecastComment.data(view(7.65)));
        assertThat(ForecastComment.data(view(7.65))).isNotEqualTo(ForecastComment.data(view(null)));
    }
}
