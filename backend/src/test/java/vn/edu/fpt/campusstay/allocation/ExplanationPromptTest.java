package vn.edu.fpt.campusstay.allocation;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import vn.edu.fpt.campusstay.allocation.ExplanationPrompt.Built;
import vn.edu.fpt.campusstay.allocation.ExplanationPrompt.PairScore;
import vn.edu.fpt.campusstay.allocation.ExplanationPrompt.Person;
import vn.edu.fpt.campusstay.allocation.ExplanationPrompt.Question;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Slice 32: what is sent to Claude depends on the content alone, so the same room after a demo reset reuses its answer. */
class ExplanationPromptTest {

    private static final List<Question> QUESTIONS = List.of(
            new Question("SLEEP", "Ngủ lúc nào?", "Trước 22h", "Sau 1h", 1),
            new Question("NOISE", "Chịu ồn?", "Cần yên", "Không để ý", 2));

    private static Built build(List<Person> people, PairScore... pairs) {
        return ExplanationPrompt.build(QUESTIONS, 60, 25, 15, people, List.of(pairs));
    }

    private static JsonNode json(Built b) {
        return FakeClaude.JSON.readTree(b.data());
    }

    @Test
    void sameContent_otherIds_sameData() {
        Map<String, Integer> early = Map.of("SLEEP", 1, "NOISE", 2);
        Map<String, Integer> late = Map.of("SLEEP", 5, "NOISE", 4);
        Built first = build(List.of(new Person(1, true, late), new Person(2, false, early), new Person(3, false, late)),
                new PairScore(2, 1, 12.34, 32.44, true, false), new PairScore(3, 1, 100, 100, true, true),
                new PairScore(3, 2, 12.34, 7.4, false, false));
        Built second = build(List.of(new Person(20, false, late), new Person(10, false, early), new Person(30, true, late)),
                new PairScore(10, 20, 12.34, 7.4, false, false), new PairScore(20, 30, 100, 100, true, true),
                new PairScore(10, 30, 12.34, 32.44, true, false));

        assertThat(second.data()).isEqualTo(first.data());
        assertThat(first.order()).containsExactly(1L, 2L, 3L);
        assertThat(second.order()).containsExactly(30L, 10L, 20L);
        assertThat(first.data()).startsWith("{\"trongSo\":{\"loiSong\":60,\"cungKhoa\":25,\"cungNganh\":15},\"cauHoi\":[{\"ma\":\"C1\","
                + "\"cauHoi\":\"Ngủ lúc nào?\",\"muc1\":\"Trước 22h\",\"muc5\":\"Sau 1h\",\"trongSo\":1},");
        assertThat(first.data()).contains("\"nguoi\":[{\"nhan\":\"Bạn 1\",\"trangThai\":\"đang ở sẵn\",\"traLoi\":{\"C1\":\"5 (Sau 1h)\",\"C2\":\"4 (gần Không để ý)\"}},"
                + "{\"nhan\":\"Bạn 2\",\"trangThai\":\"mới\",\"traLoi\":{\"C1\":\"1 (Trước 22h)\",\"C2\":\"2 (gần Cần yên)\"}}");
        assertThat(first.data()).contains("\"cap\":[{\"hai\":[\"Bạn 1\",\"Bạn 2\"],\"diemLoiSong\":12.3,\"tongDiem\":32.4,"
                + "\"cungKhoa\":true,\"cungNganh\":false}");
    }

    @Test
    void identicalAnswers_differentPairs_stillStable() {
        Map<String, Integer> same = Map.of("SLEEP", 3, "NOISE", 3);
        Map<String, Integer> other = Map.of("SLEEP", 4, "NOISE", 3);
        Built first = build(List.of(new Person(1, false, same), new Person(2, false, same), new Person(3, false, other)),
                new PairScore(1, 2, 100, 60, false, false), new PairScore(1, 3, 80, 73, true, false),
                new PairScore(2, 3, 80, 48, false, false));
        Built swapped = build(List.of(new Person(1, false, same), new Person(2, false, same), new Person(3, false, other)),
                new PairScore(1, 2, 100, 60, false, false), new PairScore(2, 3, 80, 73, true, false),
                new PairScore(1, 3, 80, 48, false, false));

        assertThat(swapped.data()).isEqualTo(first.data());
        assertThat(first.order().get(0)).isNotEqualTo(swapped.order().get(0));
    }

    @Test
    void noSurvey_saysSo_andRetiredQuestionsStayHome() {
        Built b = build(List.of(new Person(1, false, Map.of("SLEEP", 2, "OLD", 5)), new Person(2, true, Map.of("OLD", 5))));

        assertThat(json(b).at("/nguoi/0/traLoi").asString()).isEqualTo("chưa làm khảo sát");
        assertThat(json(b).at("/nguoi/1/traLoi")).isEqualTo(FakeClaude.JSON.readTree("{\"C1\":\"2 (gần Trước 22h)\"}"));
        assertThat(b.data()).doesNotContain("OLD");
    }

    /** AI-01, 19/12/2026: a bare "1" was read as the wrong end of the scale, so each answer carries its meaning. */
    @Test
    void answerCarriesItsLabel() {
        Built b = build(List.of(new Person(1, false, Map.of("SLEEP", 3, "NOISE", 1))));

        assertThat(json(b).at("/nguoi/0/traLoi/C1").asString()).isEqualTo("3 (ở giữa)");
        assertThat(json(b).at("/nguoi/0/traLoi/C2").asString()).isEqualTo("1 (Cần yên)");
    }

    /** The preview lists a newcomers' pair under both of them. */
    @Test
    void pairOncePerCouple() {
        Built b = build(List.of(new Person(1, false, Map.of("SLEEP", 2)), new Person(2, false, Map.of("SLEEP", 3))),
                new PairScore(1, 2, 75, 45, false, false), new PairScore(2, 1, 75, 45, false, false));

        assertThat(json(b).at("/cap")).hasSize(1);
        assertThat(json(b).at("/cap/0/hai")).isEqualTo(FakeClaude.JSON.readTree("[\"Bạn 1\",\"Bạn 2\"]"));
    }
}
