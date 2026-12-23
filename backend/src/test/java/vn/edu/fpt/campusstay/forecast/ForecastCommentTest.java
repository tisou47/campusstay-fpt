package vn.edu.fpt.campusstay.forecast;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.edu.fpt.campusstay.forecast.ForecastComment.Comment;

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
}
