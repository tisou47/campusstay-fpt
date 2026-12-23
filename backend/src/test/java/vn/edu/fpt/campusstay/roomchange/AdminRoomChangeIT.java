package vn.edu.fpt.campusstay.roomchange;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.registration.RegistrationService;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminRoomChangeIT extends RoomChangeTestBase {

    @Autowired RegistrationService registrations;

    static String admin(long id) {
        return ADMIN + "/" + id;
    }

    ResultActions approve(long id, Long bedId) throws Exception {
        return approve(id, bedId, Map.of());
    }

    /** With a record of the old room: {@code conditions}, everything else OK. */
    ResultActions approve(long id, Long bedId, Map<String, String> conditions) throws Exception {
        return call(manager, "POST", admin(id) + "/approve",
                "{\"bedSpaceId\":" + bedId + ",\"oldRoom\":{\"items\":" + items(conditions) + "}}");
    }

    String condition(long assetId) {
        return jdbc.sql("SELECT condition FROM room_assets WHERE id = ?").param(assetId).query(String.class).single();
    }

    List<String> damageInvoices() {
        return jdbc.sql("SELECT student_id || ':' || booking_id || ':' || amount FROM invoices WHERE kind = 'DAMAGE' ORDER BY student_id")
                .query(String.class).list();
    }

    ResultActions reject(long id, String note) throws Exception {
        return call(manager, "POST", admin(id) + "/reject", "{\"note\":\"" + note + "\"}");
    }

    Map<String, Object> request(long id) {
        return jdbc.sql("SELECT * FROM room_change_requests WHERE id = ?").param(id).query().singleRow();
    }

    Timestamp reportDue(long bookingId) {
        return jdbc.sql("SELECT checkin_report_due_at FROM bookings WHERE id = ?").param(bookingId)
                .query((rs, i) -> rs.getTimestamp(1)).list().getFirst();
    }

    @Test
    void onlyManager() throws Exception {
        long a = living("SE200001", room101);
        long id = sendMove(a, null);
        for (String t : List.of(staff, token(a))) {
            call(t, "GET", ADMIN, null).andExpect(status().isForbidden());
            call(t, "GET", admin(id), null).andExpect(status().isForbidden());
            call(t, "POST", admin(id) + "/approve", "{\"bedSpaceId\":1}").andExpect(status().isForbidden());
            call(t, "POST", admin(id) + "/reject", "{\"note\":\"x\"}").andExpect(status().isForbidden());
        }
        assertThat(statusOf(id)).isEqualTo("PENDING");
    }

    @Test
    void listsPendingFirstAndFilters() throws Exception {
        long first = sendMove(living("SE200001", room101), null);
        long closed = sendMove(living("SE200002", room101), null);
        reject(closed, "Hết chỗ").andExpect(status().isOk());
        living("SE200004", room102);
        long invited = invite(living("SE200003", room101), "SE200004");
        long newest = sendMove(living("SE200005", room102), null);

        call(manager, "GET", ADMIN, null).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items[0].id").value(newest)).andExpect(jsonPath("$.items[1].id").value(first))
                .andExpect(jsonPath("$.items[2].id").value(invited)).andExpect(jsonPath("$.items[3].id").value(closed));
        call(manager, "GET", ADMIN + "?status=REJECTED", null).andExpect(jsonPath("$.items", hasSize(1)));
        call(manager, "GET", ADMIN + "?kind=SWAP", null).andExpect(jsonPath("$.items", hasSize(1)));
        call(manager, "GET", ADMIN + "?buildingId=" + buildingA, null).andExpect(jsonPath("$.total").value(4));
        call(manager, "GET", ADMIN + "?buildingId=999999", null).andExpect(jsonPath("$.total").value(0));
        call(manager, "GET", ADMIN + "?size=1&page=1", null).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(first));
        call(manager, "GET", admin(999_999), null).andExpect(status().isNotFound());
    }

    @Test
    void approvesMove() throws Exception {
        long a = living("SE200001", room101);
        long old = bookingOf(a);
        long id = sendMove(a, r2);
        long bed = bed(room201, "B1");
        List<Number> shown = read(call(manager, "GET", admin(id), null).andExpect(jsonPath("$.bookingId").value(old)),
                "$.targets[?(@.bedSpaceId == " + bed + ")].diff");

        approve(id, bed).andExpect(status().isOk()).andExpect(jsonPath("$.request.status").value("APPROVED"))
                .andExpect(jsonPath("$.targets", hasSize(0)));
        long now = bookingOf(a);
        assertThat(bookingStatus(old)).isEqualTo("TRANSFERRED");
        assertThat(bedOf(a)).isEqualTo(bed);
        assertThat(request(id)).containsEntry("new_booking_id", now);
        assertThat(request(id).get("decided_by")).isNotNull();
        BigDecimal billed = jdbc.sql("SELECT amount FROM invoices WHERE kind = 'ROOM_DIFF' AND student_id = ?").param(a)
                .query(BigDecimal.class).single();
        assertThat(billed).isPositive().isEqualByComparingTo(shown.getFirst().toString());
        assertThat(jdbc.sql("SELECT note FROM bookings WHERE id = ?").param(now).query(String.class).single())
                .isEqualTo("Đơn DP-000001: Phòng ồn");
        assertThat(reportDue(now)).isEqualTo(now(Duration.ofHours(24)));
        assertThat(lastNotification(a)).contains("DOM_A-201 / B1", "%,d đ".formatted(billed.longValue()).replace(',', '.'),
                "biên bản");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'ROOM_CHANGE_APPROVED'")).isEqualTo(1);
    }

    @Test
    void approvesMoveWithInspection() throws Exception {
        long a = living("SE200001", room101);
        long id = send(a, move(null).replace("Phòng ồn", "x".repeat(500)));
        call(manager, "POST", admin(id) + "/approve",
                "{\"bedSpaceId\":%d,\"inspection\":{\"items\":%s,\"photoIds\":[]},\"oldRoom\":{\"items\":%s}}"
                        .formatted(bed(room102, "B1"), allOk(), allOk()))
                .andExpect(status().isOk());
        assertThat(reportDue(bookingOf(a))).isNull();
        assertThat(count("SELECT count(*) FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_IN'", bookingOf(a))).isEqualTo(1);
        assertThat(lastNotification(a)).doesNotContain("biên bản");
    }

    @Test
    void moveIsCappedByWantedType() throws Exception {
        long a = living("SE200001", room101);
        long id = sendMove(a, null);
        List<Object> pricey = read(call(manager, "GET", admin(id), null).andExpect(status().isOk()), "$.targets[?(@.diff > 0)]");
        assertThat(pricey).isEmpty();
        approve(id, bed(room201, "B1")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BED_TOO_EXPENSIVE"));
        approve(id, null).andExpect(status().isBadRequest());
        assertThat(statusOf(id)).isEqualTo("PENDING");

        long wantsCheaper = sendMove(living("SE200002", room201), r4);
        approve(wantsCheaper, bed(room201, "B2")).andExpect(status().isUnprocessableContent());
        approve(wantsCheaper, freeBed(room102)).andExpect(status().isOk());
    }

    @Test
    void modeNoneAllowsAnyBed() throws Exception {
        setting(SettingKey.ROOM_DIFF_MODE, "NONE");
        long id = sendMove(living("SE200001", room101), null);
        approve(id, bed(room201, "B1")).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM invoices")).isZero();
    }

    @Test
    void moveNeedsTheOldRoomRecord() throws Exception {
        long a = living("SE200001", room101);
        long id = sendMove(a, null);
        long bed = freeBed(room102);
        call(manager, "POST", admin(id) + "/approve", "{\"bedSpaceId\":" + bed + "}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("OLD_ROOM_RECORD_REQUIRED"));
        call(manager, "POST", admin(id) + "/approve", "{\"bedSpaceId\":" + bed + ",\"oldRoom\":{\"items\":[]}}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("MISSING_ITEMS"));
        assertThat(statusOf(id)).isEqualTo("PENDING");
        assertThat(count("SELECT count(*) FROM inspection_records")).isZero();
    }

    @Test
    void nothingBrokenInTheOldRoomCostsNothing() throws Exception {
        long a = living("SE200001", room101);
        long old = bookingOf(a);
        checkInRecord(old);
        approve(sendMove(a, null), freeBed(room102)).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_OUT'", old)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM invoices")).isZero();
        assertThat(count("SELECT count(*) FROM damage_charges")).isZero();
        assertThat(lastNotification(a)).doesNotContain("bồi thường");
    }

    @Test
    void brokenOwnThingIsBilledAndRegistered_butNotOneBrokenBefore() throws Exception {
        long a = living("SE200001", room101);
        long old = bookingOf(a);
        checkInRecord(old, "DESK");
        approve(sendMove(a, null), freeBed(room102), Map.of("WARDROBE", "DAMAGED", "DESK", "DAMAGED")).andExpect(status().isOk());
        assertThat(damageInvoices()).containsExactly(a + ":" + old + ":1200000");
        assertThat(condition(asset(room101, "B1", "WARDROBE"))).isEqualTo("DAMAGED");
        assertThat(lastNotification(a)).contains("bồi thường", "1.200.000");
    }

    /** A self check-in whose record is not in yet: the register before the move is the baseline. */
    @Test
    void aCheckInRecordStillDueIsClosedFirst() throws Exception {
        long a = living("SE200001", room101);
        long old = bookingOf(a);
        jdbc.sql("UPDATE bookings SET checkin_report_due_at = ? WHERE id = ?").params(now(Duration.ofHours(5)), old).update();
        approve(sendMove(a, null), freeBed(room102), Map.of("WARDROBE", "DAMAGED")).andExpect(status().isOk());
        assertThat(damageInvoices()).containsExactly(a + ":" + old + ":1200000");
        assertThat(jdbc.sql("SELECT kind FROM inspection_records WHERE booking_id = ? ORDER BY id").param(old).query(String.class).list())
                .containsExactly("CHECK_IN", "CHECK_OUT");
        assertThat(reportDue(bookingOf(a))).isEqualTo(now(Duration.ofHours(24)));
    }

    /** Everyone in the room pays their part at once, and nobody pays again when the next one leaves it still broken. */
    @Test
    void brokenSharedThingIsSplitOnce() throws Exception {
        long a = living("SE200001", room101);
        long b = living("SE200002", room101);
        long oldA = bookingOf(a);
        long oldB = bookingOf(b);
        checkInRecord(oldA);
        checkInRecord(oldB);
        jdbc.sql("UPDATE inspection_records SET created_at = ?").param(now(Duration.ofDays(-30))).update();
        approve(sendMove(a, null), bed(room102, "B1"), Map.of("AIR_CON", "DAMAGED")).andExpect(status().isOk());
        assertThat(damageInvoices()).containsExactly(a + ":" + oldA + ":4000000", b + ":" + oldB + ":4000000");
        assertThat(count("SELECT count(*) FROM damage_charge_shares WHERE invoice_id IS NOT NULL")).isEqualTo(2);
        assertThat(jdbc.sql("SELECT status FROM damage_charges").query(String.class).list()).containsExactly("ISSUED");
        assertThat(condition(asset(room101, null, "AIR_CON"))).isEqualTo("DAMAGED");
        assertThat(lastNotification(b)).contains("4.000.000");

        approve(sendMove(b, null), bed(room102, "B2"), Map.of("AIR_CON", "DAMAGED")).andExpect(status().isOk());
        assertThat(damageInvoices()).hasSize(2);
    }

    @Test
    void failedTransferKeepsPending() throws Exception {
        long a = living("SE200001", room101);
        checkInRecord(bookingOf(a));
        long id = sendMove(a, null);
        long bed = freeBed(room102);
        living("SE200002", room102);
        approve(id, bed, Map.of("WARDROBE", "DAMAGED", "AIR_CON", "DAMAGED")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BED_TAKEN"));
        assertThat(statusOf(id)).isEqualTo("PENDING");
        assertThat(notifications(a)).isZero();
        nothingWritten(a);
    }

    /** The old room's record is written after the move: refusing it takes back the move and the charges too. */
    @Test
    void aBadPhotoOfTheOldRoomUndoesTheMove() throws Exception {
        long a = living("SE200001", room101);
        checkInRecord(bookingOf(a));
        long id = sendMove(a, null);
        call(manager, "POST", admin(id) + "/approve", "{\"bedSpaceId\":%d,\"oldRoom\":{\"items\":%s,\"photoIds\":[\"%s\"]}}"
                .formatted(freeBed(room102), items(Map.of("WARDROBE", "DAMAGED", "AIR_CON", "DAMAGED")), UUID.randomUUID()))
                .andExpect(status().is4xxClientError());
        assertThat(statusOf(id)).isEqualTo("PENDING");
        nothingWritten(a);
    }

    private void nothingWritten(long student) {
        assertThat(count("SELECT count(*) FROM bookings WHERE student_id = ? AND status <> 'CHECKED_IN'", student)).isZero();
        assertThat(count("SELECT count(*) FROM inspection_records WHERE kind = 'CHECK_OUT'")).isZero();
        assertThat(count("SELECT count(*) FROM damage_charges")).isZero();
        assertThat(count("SELECT count(*) FROM invoices")).isZero();
        assertThat(condition(asset(room101, "B1", "WARDROBE"))).isEqualTo("OK");
    }

    @Test
    void approvesSwap() throws Exception {
        long a = living("SE200001", room101);
        long b = living("SE200002", room102);
        long bedA = bedOf(a);
        long bedB = bedOf(b);
        long id = acceptedSwap(a, b);
        long before = notifications(b);
        call(manager, "GET", admin(id), null).andExpect(jsonPath("$.targets", hasSize(0)))
                .andExpect(jsonPath("$.request.partnerName").value("Sinh viên SE200002"));
        approve(id, null).andExpect(status().isOk());
        assertThat(bedOf(a)).isEqualTo(bedB);
        assertThat(bedOf(b)).isEqualTo(bedA);
        assertThat(request(id)).containsEntry("new_booking_id", bookingOf(a)).containsEntry("partner_new_booking_id", bookingOf(b));
        assertThat(lastNotification(a)).contains("DOM_A-102 / B1");
        assertThat(lastNotification(b)).contains("DOM_A-101 / B1");
        assertThat(notifications(b)).isEqualTo(before + 1);
    }

    @Test
    void unansweredInviteCannotBeApproved() throws Exception {
        long a = living("SE200001", room101);
        living("SE200002", room102);
        approve(invite(a, "SE200002"), null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REQUEST_CLOSED"));
    }

    @Test
    void staleSwap() throws Exception {
        long a = living("SE200001", room101);
        long b = living("SE200002", room102);
        long id = acceptedSwap(a, b);

        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE id = ?").param(bookingOf(b)).update();
        stale(id);
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_IN' WHERE student_id = ?").param(b).update();

        long bedB = bedOf(b);
        jdbc.sql("UPDATE bookings SET bed_space_id = ? WHERE student_id = ?").params(bed(room102, "B4"), b).update();
        stale(id);
        jdbc.sql("UPDATE bookings SET bed_space_id = ? WHERE student_id = ?").params(bedB, b).update();

        renewal(a, "ALLOCATED");
        stale(id);
        jdbc.sql("DELETE FROM room_applications").update();
        renewal(b, "ALLOCATED");
        stale(id);
    }

    @Test
    void staleSwapWhenThePricesPartWays() throws Exception {
        long r2b = roomType("R2B", 2);
        price(fall, r2b, 3_000_000);
        long a = living("SE200001", room101);
        long b = living("SE200002", room(r2b, "202", Gender.MALE));
        long id = acceptedSwap(a, b);
        jdbc.sql("UPDATE term_room_prices SET price = 3100000 WHERE term_id = ? AND room_type_id = ?").params(fall, r2b).update();
        stale(id);
    }

    @Test
    void renewedMoveCannotBeApproved() throws Exception {
        long a = living("SE200001", room101);
        long id = sendMove(a, null);
        renewal(a, "PENDING_PAYMENT");
        approve(id, freeBed(room102)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RENEWED"));
        assertThat(statusOf(id)).isEqualTo("PENDING");
    }

    @Test
    void rejectNeedsNote() throws Exception {
        long a = living("SE200001", room101);
        long b = living("SE200002", room102);
        long id = acceptedSwap(a, b);
        reject(id, " ").andExpect(status().isBadRequest());
        reject(id, "Hai phòng sắp sửa").andExpect(status().isOk()).andExpect(jsonPath("$.request.status").value("REJECTED"))
                .andExpect(jsonPath("$.request.decisionNote").value("Hai phòng sắp sửa"));
        assertThat(lastNotification(a)).contains("Hai phòng sắp sửa");
        assertThat(lastNotification(b)).contains("Hai phòng sắp sửa");
        approve(id, null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REQUEST_CLOSED"));
        reject(id, "x").andExpect(status().isConflict());
    }

    /** Review Focus 1: the approval holds the student row until it commits, so the renewal sees the new bed. */
    @Test
    void renewalAndApprovalCannotBothWin() throws Exception {
        long a = living("SE200001", room101);
        long id = sendMove(a, null);
        long target = freeBed(room102);
        jdbc.sql("""
                        UPDATE academic_terms SET renewal_open_at = ?, renewal_close_at = ?, registration_open_at = ?,
                            registration_close_at = ? WHERE id = ?""")
                .params(now(Duration.ofDays(-1)), now(Duration.ofDays(1)), now(Duration.ofDays(1)), now(Duration.ofDays(5)), spring).update();
        String student = token(a);
        CompletableFuture<Integer> renew = tx.execute(s -> {
            try {
                approve(id, target).andExpect(status().isOk());
                CompletableFuture<Integer> f = CompletableFuture.supplyAsync(() -> {
                    try {
                        return call(student, "POST", "/me/applications", "{\"type\":\"RENEWAL\"}").andReturn().getResponse().getStatus();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
                Thread.sleep(700);
                assertThat(f).isNotDone();
                return f;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        assertThat(renew.get(20, TimeUnit.SECONDS)).isEqualTo(201);
        assertThat(jdbc.sql("SELECT renewal_from_booking_id FROM room_applications WHERE type = 'RENEWAL'").query(Long.class).list())
                .containsExactly(bookingOf(a));
    }

    /** The lapsed renewal is for the bed the student left: money arriving after the move must not bring it back. */
    @Test
    void latePaymentDoesNotRestoreRenewalOfLeftBed() throws Exception {
        long a = living("SE200001", room101);
        renewal(a, "EXPIRED");
        approve(sendMove(a, null), freeBed(room102)).andExpect(status().isOk());

        long app = count("SELECT id FROM room_applications WHERE student_id = ?", a);
        assertThat(registrations.settleLate(app)).isEqualTo(RegistrationService.LateOutcome.HOLD);
        assertThat(count("SELECT count(*) FROM bookings WHERE student_id = ? AND term_id = ?", a, spring)).isZero();
    }

    /** The bank transfer for a lapsed renewal and the approval overlap: whichever commits first, the other sees it. */
    @Test
    void latePaymentWaitsForARunningApproval() throws Exception {
        long a = living("SE200001", room101);
        renewal(a, "EXPIRED");
        long app = count("SELECT id FROM room_applications WHERE student_id = ?", a);
        long id = sendMove(a, null);
        CompletableFuture<RegistrationService.LateOutcome> late = overlap(() -> approve(id, freeBed(room102)).andExpect(status().isOk()),
                () -> registrations.settleLate(app));
        assertThat(late.get(20, TimeUnit.SECONDS)).isEqualTo(RegistrationService.LateOutcome.HOLD);
    }

    @Test
    void approvalWaitsForARunningLatePayment() throws Exception {
        long a = living("SE200001", room101);
        long b = living("SE200002", room102);
        renewal(a, "EXPIRED");
        renewal(b, "EXPIRED");
        long appA = count("SELECT id FROM room_applications WHERE student_id = ?", a);
        long appB = count("SELECT id FROM room_applications WHERE student_id = ?", b);
        long swap = acceptedSwap(a, b);
        assertThat(overlap(() -> registrations.settleLate(appB), () -> codeOf(call(manager, "POST", admin(swap) + "/approve", "{}")))
                .get(20, TimeUnit.SECONDS)).isEqualTo("REQUEST_STALE");
        reject(swap, "Đã gia hạn").andExpect(status().isOk());

        long move = sendMove(a, null);
        long target = freeBed(room102);
        assertThat(overlap(() -> registrations.settleLate(appA), () -> codeOf(approve(move, target))).get(20, TimeUnit.SECONDS))
                .isEqualTo("RENEWED");
        assertThat(bedOf(a)).isEqualTo(jdbc.sql("SELECT renewal_bed_space_id FROM room_applications WHERE id = ?").param(appA)
                .query(Long.class).single());
    }

    private String codeOf(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getStatus() < 300 ? "OK" : read(r, "$.code");
    }

    /** Runs {@code second} while the transaction of {@code first} is still open. */
    private <T> CompletableFuture<T> overlap(Callable<?> first, Callable<T> second) {
        return tx.execute(s -> {
            try {
                first.call();
                CompletableFuture<T> f = CompletableFuture.supplyAsync(() -> {
                    try {
                        return second.call();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
                Thread.sleep(700);
                return f;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private void stale(long id) throws Exception {
        approve(id, null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REQUEST_STALE"));
        assertThat(statusOf(id)).isEqualTo("PENDING");
    }
}
