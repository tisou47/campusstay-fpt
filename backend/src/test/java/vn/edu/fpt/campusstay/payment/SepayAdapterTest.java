package vn.edu.fpt.campusstay.payment;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SepayAdapterTest {

    static HttpHeaders auth(String value) {
        HttpHeaders h = new HttpHeaders();
        if (value != null) {
            h.add(HttpHeaders.AUTHORIZATION, value);
        }
        return h;
    }

    @Test
    void verify_acceptsOnlyTheConfiguredApikey() {
        SepayAdapter sepay = new SepayAdapter("s3cret", new JsonMapper(), java.time.Clock.systemUTC());
        assertThat(sepay.verify(auth("Apikey s3cret"))).isTrue();
        assertThat(sepay.verify(auth("Apikey s3cre"))).isFalse();
        assertThat(sepay.verify(auth("Bearer s3cret"))).isFalse();
        assertThat(sepay.verify(auth(null))).isFalse();
    }

    @Test
    void verify_withNoKeyConfigured_refusesEverything() {
        SepayAdapter sepay = new SepayAdapter("", new JsonMapper(), java.time.Clock.systemUTC());
        assertThat(sepay.verify(auth("Apikey "))).isFalse();
        assertThat(sepay.verify(auth("Apikey"))).isFalse();
        assertThat(sepay.verify(auth(null))).isFalse();
    }

    // R5: TC-024
    @Test
    void parse_readsSepayFields_transactionDateIsVietnamTime() {
        SepayAdapter sepay = new SepayAdapter("k", new JsonMapper(), java.time.Clock.systemUTC());
        var in = sepay.parse("""
                {"id":92704,"gateway":"Vietcombank","transactionDate":"2024-07-02 11:08:33","accountNumber":"1017588888",
                 "subAccount":"","code":null,"content":"CS00000001 chuyen tien","transferType":"in","description":"",
                 "transferAmount":5000000,"accumulated":0,"referenceCode":"FT24012345678"}""").orElseThrow();
        assertThat(in.txId()).isEqualTo("92704");
        assertThat(in.amount()).isEqualByComparingTo("5000000");
        assertThat(in.content()).isEqualTo("CS00000001 chuyen tien");
        assertThat(in.receivedAt()).isEqualTo(Instant.parse("2024-07-02T04:08:33Z"));
    }

    @Test
    void parse_moneyOut_isIgnored_malformedIsRejected() {
        SepayAdapter sepay = new SepayAdapter("k", new JsonMapper(), java.time.Clock.systemUTC());
        assertThat(sepay.parse("""
                {"id":1,"transferType":"out","transferAmount":100,"content":"x","transactionDate":"2024-07-02 11:08:33"}""")).isEmpty();
        assertThatThrownBy(() -> sepay.parse("""
                {"transferType":"in","transferAmount":100,"content":"x"}""")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> sepay.parse("""
                {"id":2,"transferType":"in","transferAmount":0,"content":"x"}""")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> sepay.parse("not json")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void parse_transferTypeMustBeInOrOut() {
        SepayAdapter sepay = new SepayAdapter("k", new JsonMapper(), java.time.Clock.systemUTC());
        for (String type : new String[] {null, "", "IN ", "xyz"}) {
            String field = type == null ? "" : "\"transferType\":\"" + type + "\",";
            assertThatThrownBy(() -> sepay.parse("{" + field + "\"id\":1,\"transferAmount\":100,\"content\":\"x\"}"))
                    .as("transferType %s", type).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(sepay.parse("{\"transferType\":\"in\",\"id\":1,\"transferAmount\":100,\"content\":\"x\"}")).isPresent();
    }
}
