package vn.edu.fpt.campusstay.roomchange;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The notifications of a swap name the other student; the file of one's own data must not (spec quyen-rieng-tu 5.2). */
class SwapExportIT extends RoomChangeTestBase {

    @Test
    void neitherSidesFileNamesTheOther() throws Exception {
        long a = living("SE170001", room101);
        long b = living("SE170002", room102);
        long declined = invite(a, "SE170002");
        call(token(b), "POST", path(declined, "decline"), null).andExpect(status().is2xxSuccessful());
        long accepted = invite(a, "SE170002");
        call(token(b), "POST", path(accepted, "accept"), null).andExpect(status().is2xxSuccessful());

        assertThat(file(a)).contains("Bạn được mời không đồng ý hoán đổi", "Bạn được mời đã đồng ý hoán đổi").doesNotContain("SE170002");
        assertThat(file(b)).contains("Một bạn muốn hoán đổi giường với bạn").doesNotContain("SE170001");
    }

    private String file(long student) throws Exception {
        return call(token(student), "GET", "/me/privacy/export", null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
