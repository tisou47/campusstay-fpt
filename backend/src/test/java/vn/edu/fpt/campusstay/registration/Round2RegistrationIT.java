package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spec đợt 2 §4.2. FALL_2026 (07/09–31/12, 115 days) is running and has a second round 05/12–12/12, move-in 15/12: 16 days
 * left, so 2,300,000 costs 320,000. SPRING_2027 is open for its first round. Now is 09/12.
 */
class Round2RegistrationIT extends PaymentTestBase {

    static final LocalDate MOVE_IN = LocalDate.parse("2026-12-15");

    long type;
    long room;
    long student;
    String token;

    @BeforeEach
    void setUp() {
        type = roomType("R4", 4);
        room = room(buildingA, type, "101", Gender.MALE);
        price(fall, type, 2_300_000);
        price(spring, type, 3_000_000);
        round2(fall, NOW.minus(DAY.multipliedBy(4)), NOW.plus(DAY.multipliedBy(3)), MOVE_IN);
        student = student("SE180001", Gender.MALE);
        token = token(student);
    }

    void round2(long term, Instant open, Instant close, LocalDate moveIn) {
        jdbc.sql("UPDATE academic_terms SET round2_open_at = ?, round2_close_at = ?, round2_move_in_on = ? WHERE id = ?")
                .params(ts(open), ts(close), moveIn, term).update();
    }

    ResultActions registration(String token) throws Exception {
        return call(token, "GET", "/me/registration", null).andExpect(status().isOk());
    }

    LocalDate moveInOf(long app) {
        return jdbc.sql("SELECT move_in_on FROM room_applications WHERE id = ?").param(app)
                .query((rs, i) -> rs.getObject(1, LocalDate.class)).list().getFirst();
    }

    @Test
    void registersInAnActiveTerm() throws Exception {
        registration(token).andExpect(jsonPath("$.term.id").value(fall))
                .andExpect(jsonPath("$.phase").value("REGISTRATION"))
                .andExpect(jsonPath("$.phaseClosesAt").value(NOW.plus(DAY.multipliedBy(3)).toString()))
                .andExpect(jsonPath("$.moveInOn").value("2026-12-15"))
                .andExpect(jsonPath("$.roomTypes[0].price").value(320_000));

        long app = id(applyNew(token, type).andExpect(status().isCreated())
                .andExpect(jsonPath("$.termId").value(fall)).andExpect(jsonPath("$.price").value(320_000))
                .andExpect(jsonPath("$.moveInOn").value("2026-12-15")));

        assertThat(moveInOf(app)).isEqualTo(MOVE_IN);
        assertThat(money(invoiceOf(app).get("amount"))).isEqualByComparingTo("320000");
        var line = jdbc.sql("SELECT description, amount FROM invoice_lines WHERE invoice_id = ?").param(invoiceId(app)).query().singleRow();
        assertThat(line.get("description")).isEqualTo("Tiền phòng Phòng 4 người kỳ FALL2026 từ 15/12/2026");
        assertThat(money(line.get("amount"))).isEqualByComparingTo("320000");
        pay(code(app), 320_000);
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
    }

    @Test
    void outsideTheWindow_theRoundIsClosed() throws Exception {
        String fallNew = """
                {"type":"NEW","roomTypeId":%d,"termId":%d}""".formatted(type, fall);
        clock.set(NOW.minus(DAY.multipliedBy(4)).minusSeconds(1));
        call(token, "POST", "/me/applications", fallNew).andExpect(status().isUnprocessableContent());
        clock.set(NOW.plus(DAY.multipliedBy(3)));
        call(token, "POST", "/me/applications", fallNew).andExpect(status().isUnprocessableContent());
        registration(token).andExpect(jsonPath("$.term.id").value(spring)).andExpect(jsonPath("$.moveInOn").isEmpty());
        clock.set(NOW);
        call(token, "POST", "/me/applications", """
                {"type":"RENEWAL","termId":%d}""".formatted(fall)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("OUTSIDE_WINDOW"));
    }

    @Test
    void openTerm_secondRoundBeforeItStarts() throws Exception {
        round2(fall, NOW.minus(DAY.multipliedBy(9)), NOW.minus(DAY), MOVE_IN);
        round2(spring, NOW.plus(DAY.multipliedBy(6)), NOW.plus(DAY.multipliedBy(10)), LocalDate.parse("2027-01-04"));
        clock.set(NOW.plus(DAY.multipliedBy(5)));
        registration(token).andExpect(jsonPath("$.phase").value("CLOSED"))
                .andExpect(jsonPath("$.nextOpensAt").value(NOW.plus(DAY.multipliedBy(6)).toString()));
        clock.set(NOW.plus(DAY.multipliedBy(6)));
        registration(token).andExpect(jsonPath("$.phase").value("REGISTRATION"));
        long app = id(applyNew(token, type).andExpect(status().isCreated()).andExpect(jsonPath("$.price").value(3_000_000)));
        assertThat(moveInOf(app)).isEqualTo(LocalDate.parse("2027-01-04"));
    }

    @Test
    void firstRoundUnchanged() throws Exception {
        long app = id(call(token, "POST", "/me/applications", """
                {"type":"NEW","roomTypeId":%d,"termId":%d}""".formatted(type, spring)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.price").value(3_000_000)).andExpect(jsonPath("$.moveInOn").isEmpty()));
        assertThat(moveInOf(app)).isNull();
        assertThat(money(invoiceOf(app).get("amount"))).isEqualByComparingTo("3000000");
        assertThat(jdbc.sql("SELECT description FROM invoice_lines WHERE invoice_id = ?").param(invoiceId(app)).query(String.class).single())
                .isEqualTo("Tiền phòng Phòng 4 người kỳ SPRING2027");
    }

    @ParameterizedTest
    @ValueSource(strings = {"NO_SHOW", "CANCELLED", "CHECKED_OUT"})
    void reapplyAfterLosingTheBed(String bookingStatus) throws Exception {
        long old = application(student, fall, type, null, "ALLOCATED");
        long invoice = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, application_id, kind, amount, paid_amount, status, due_at, created_at)
                        VALUES (?, ?, ?, 'REGISTRATION', 2300000, 2300000, 'PAID', now(), now()) RETURNING id""")
                .params(student, fall, old).query(Long.class).single();
        long b = booking(student, bed(room, "B1"), fall, bookingStatus);
        jdbc.sql("UPDATE bookings SET application_id = ? WHERE id = ?").params(old, b).update();

        registration(token).andExpect(jsonPath("$.term.id").value(fall)).andExpect(jsonPath("$.current").isEmpty());
        applyNew(token, type).andExpect(status().isCreated());

        assertThat(appStatus(old)).isEqualTo("CANCELLED");
        assertThat(jdbc.sql("SELECT cancel_reason FROM room_applications WHERE id = ?").param(old).query(String.class).single())
                .isEqualTo("Đăng ký lại ở đợt 2");
        assertThat(jdbc.sql("SELECT status FROM invoices WHERE id = ?").param(invoice).query(String.class).single()).isEqualTo("PAID");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ASSIGNED", "CHECKED_IN", "OVERSTAY", "CHECKOUT_REVIEW"})
    void holderCannotReapply(String bookingStatus) throws Exception {
        long old = application(student, fall, type, null, "ALLOCATED");
        long b = booking(student, bed(room, "B1"), fall, bookingStatus);
        jdbc.sql("UPDATE bookings SET application_id = ? WHERE id = ?").params(old, b).update();
        call(token, "POST", "/me/applications", """
                {"type":"NEW","roomTypeId":%d,"termId":%d}""".formatted(type, fall))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_APPLIED"));
        assertThat(appStatus(old)).isEqualTo("ALLOCATED");
    }

    @Test
    void picksTheTermPerStudent() throws Exception {
        // SPRING_2027 renews while the second round of FALL_2026 is open.
        jdbc.sql("UPDATE academic_terms SET renewal_open_at = ?, renewal_close_at = ?, registration_open_at = ?, registration_close_at = ? WHERE id = ?")
                .params(ts(NOW.minus(DAY)), ts(NOW.plus(DAY.multipliedBy(6))), ts(NOW.plus(DAY.multipliedBy(6))),
                        ts(NOW.plus(DAY.multipliedBy(9))), spring).update();
        long living = student("SE180002", Gender.MALE);
        booking(living, bed(room, "B1"), fall, "CHECKED_IN");

        registration(token(living)).andExpect(jsonPath("$.term.id").value(spring)).andExpect(jsonPath("$.phase").value("RENEWAL"));
        registration(token).andExpect(jsonPath("$.term.id").value(fall));
        long app = id(applyNew(token, type).andExpect(status().isCreated()));
        pay(code(app), 320_000);
        clock.set(NOW.plus(DAY.multipliedBy(4))); // the round closed, the application still waits for a bed
        registration(token).andExpect(jsonPath("$.term.id").value(fall)).andExpect(jsonPath("$.phase").value("CLOSED"))
                .andExpect(jsonPath("$.current.id").value(app));
    }

    @Test
    void lastSlot_twoStudents_oneWins() throws Exception {
        for (int i = 1; i <= 3; i++) {
            booking(student("SE18001" + i, Gender.MALE), bed(room, "B" + i), fall, "CHECKED_IN");
        }
        String other = token(student("SE180002", Gender.MALE));
        List<MvcResult> results = ConcurrencyIT.race(List.of(() -> applyNew(token, type).andReturn(), () -> applyNew(other, type).andReturn()));
        assertThat(ConcurrencyIT.countStatus(results, 201)).isEqualTo(1);
        assertThat(ConcurrencyIT.codes(results, 409)).containsExactly("QUOTA_EXHAUSTED");
    }

    @Test
    void latePayment_restoresRound2() throws Exception {
        long app = id(applyNew(token, type).andExpect(status().isCreated()));
        clock.set(NOW.plus(DAY.multipliedBy(5)));
        pay(code(app), 320_000);
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(moveInOf(app)).isEqualTo(MOVE_IN);
        assertThat(money(invoiceOf(app).get("amount"))).isEqualByComparingTo("320000");
    }

    @Test
    void moveInCannotChangeUnderAnApplication() throws Exception {
        for (int i = 0; i < 6; i++) {
            jdbc.sql("DELETE FROM invoice_lines").update();
            jdbc.sql("DELETE FROM invoices").update();
            jdbc.sql("DELETE FROM room_applications").update();
            round2(fall, NOW.minus(DAY.multipliedBy(4)), NOW.plus(DAY.multipliedBy(3)), MOVE_IN);
            List<MvcResult> results = ConcurrencyIT.race(List.of(() -> applyNew(token, type).andReturn(),
                    () -> call(manager, "PUT", "/admin/terms/" + fall + "/round2", """
                            {"openAt":"%s","closeAt":"%s","moveInOn":"2026-12-20"}""".formatted(NOW.minus(DAY.multipliedBy(4)),
                            NOW.plus(DAY.multipliedBy(3)))).andReturn()));
            assertThat(results.getFirst().getResponse().getStatus()).isEqualTo(201);
            assertThat(jdbc.sql("""
                            SELECT count(*) FROM room_applications a JOIN academic_terms t ON t.id = a.term_id
                            WHERE a.move_in_on IS DISTINCT FROM t.round2_move_in_on""").query(Long.class).single()).isZero();
        }
    }
}
