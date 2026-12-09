package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.LocalDate;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec §9 / test 11: records that slices 1–2 could not see yet now block deletes and edits. */
class InUseIT extends RegistrationTestBase {

    static String roomJson(long roomTypeId, Gender gender) {
        return """
                {"roomTypeId":%d,"floor":1,"roomNumber":"101","gender":"%s","status":"ACTIVE"}""".formatted(roomTypeId, gender);
    }

    @Test
    void deleteRoom_withAnyBooking_isInUse() throws Exception {
        long type = roomType("R4", 4);
        long room = room(buildingA, type, "101", Gender.MALE);
        booking(student("SE180001", Gender.MALE), bed(room, "B1"), fall, "CHECKED_OUT");

        call(manager, "DELETE", "/admin/rooms/" + room, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));
    }

    @Test
    void changeGenderOrType_ofRoomOccupiedInOpenTerm_isInUse() throws Exception {
        long type = roomType("R4", 4);
        long other = roomType("R4B", 4);
        long room = room(buildingA, type, "101", Gender.MALE);
        booking(student("SE180001", Gender.MALE), bed(room, "B1"), spring, "ASSIGNED");

        call(manager, "PUT", "/admin/rooms/" + room, roomJson(type, Gender.FEMALE))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));
        call(manager, "PUT", "/admin/rooms/" + room, roomJson(other, Gender.MALE))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));
    }

    @Test
    void changeGender_ofRoomOccupiedOnlyInClosedTerm_isAllowed() throws Exception {
        long type = roomType("R4", 4);
        long room = room(buildingA, type, "101", Gender.MALE);
        jdbc.sql("UPDATE academic_terms SET status = 'CLOSED' WHERE id = ?").param(fall).update();
        booking(student("SE180001", Gender.MALE), bed(room, "B1"), fall, "CHECKED_OUT");

        call(manager, "PUT", "/admin/rooms/" + room, roomJson(type, Gender.FEMALE)).andExpect(status().isOk());
    }

    @Test
    void shrinkRoom_whenRemovedBedHasRenewalApplication_isInUse() throws Exception {
        long r4 = roomType("R4", 4);
        long r2 = roomType("R2", 2);
        long room = room(buildingA, r4, "101", Gender.MALE);
        application(student("SE180001", Gender.MALE), spring, r4, bed(room, "B4"), "PENDING_PAYMENT");

        call(manager, "PUT", "/admin/rooms/" + room, roomJson(r2, Gender.MALE))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));
    }

    @Test
    void deleteStudent_withApplication_isInUse() throws Exception {
        long type = roomType("R4", 4);
        long s = student("SE180001", Gender.MALE);
        application(s, spring, type, null, "CANCELLED");

        call(manager, "DELETE", "/admin/students/" + s, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));
    }

    @Test
    void deleteStudent_withBookingOnly_isInUse() throws Exception {
        long room = room(buildingA, roomType("R4", 4), "101", Gender.MALE);
        long s = student("SE180001", Gender.MALE);
        booking(s, bed(room, "B1"), fall, "CHECKED_OUT");

        call(manager, "DELETE", "/admin/students/" + s, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));
    }

    @Test
    void deleteDraftTerm_withApplication_isInUse() throws Exception {
        long type = roomType("R4", 4);
        long draft = term("SUMMER", 2027, "DRAFT", LocalDate.parse("2027-05-10"), LocalDate.parse("2027-08-10"),
                null, null, null, null);
        application(student("SE180001", Gender.MALE), draft, type, null, "CANCELLED");

        call(manager, "DELETE", "/admin/terms/" + draft, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));
    }
}
