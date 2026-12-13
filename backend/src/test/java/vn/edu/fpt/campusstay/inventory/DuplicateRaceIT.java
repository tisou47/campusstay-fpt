package vn.edu.fpt.campusstay.inventory;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static vn.edu.fpt.campusstay.registration.ConcurrencyIT.race;

/**
 * Bug 1: two requests creating the same code (or room number) at the same moment both pass the service check; the
 * database's unique constraint stops the loser, who must get the same 409 code as the sequential check.
 */
class DuplicateRaceIT extends InventoryTestBase {

    static void oneWins(List<MvcResult> results, String code) throws Exception {
        assertThat(results.stream().map(r -> r.getResponse().getStatus())).containsExactlyInAnyOrder(201, 409);
        for (MvcResult r : results) {
            if (r.getResponse().getStatus() == 409) {
                assertThat((String) JsonPath.read(r.getResponse().getContentAsString(), "$.code")).isEqualTo(code);
            }
        }
    }

    @RepeatedTest(3)
    void sameBuildingCodeAtOnce() throws Exception {
        Callable<MvcResult> call = () -> postJson("/buildings", """
                {"code":"DOM_A","name":"A"}""").andReturn();
        oneWins(race(List.of(call, call)), "DUPLICATE_CODE");
    }

    @RepeatedTest(3)
    void sameRoomTypeCodeAtOnce() throws Exception {
        Callable<MvcResult> call = () -> postJson("/room-types", """
                {"code":"R4","name":"Phòng 4","capacity":4,"hasAirConditioner":true,
                 "elecQuotaKwhPerRoomTerm":200,"waterQuotaM3PerRoomTerm":12,"active":true}""").andReturn();
        oneWins(race(List.of(call, call)), "DUPLICATE_CODE");
    }

    @RepeatedTest(3)
    void sameRoomNumberAtOnce() throws Exception {
        long building = createBuilding("DOM_A");
        long type = createRoomType("R4", 4);
        Callable<MvcResult> call = () -> postJson("/rooms", """
                {"buildingId":%d,"roomTypeId":%d,"floor":1,"roomNumber":"101","gender":"MALE"}"""
                .formatted(building, type)).andReturn();
        oneWins(race(List.of(call, call)), "DUPLICATE_ROOM_NUMBER");
    }
}
