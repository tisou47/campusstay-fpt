package vn.edu.fpt.campusstay.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import vn.edu.fpt.campusstay.common.ClockConfig;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/**
 * SePay webhook (docs.sepay.vn, "Tích hợp Webhooks"): API-key authentication {@code Authorization: Apikey <key>};
 * fields id, transferType ("in"/"out"), transferAmount, content, transactionDate ("yyyy-MM-dd HH:mm:ss", Vietnam time),
 * referenceCode. The key comes from SEPAY_WEBHOOK_KEY; without it every call is refused.
 */
@Component
public class SepayAdapter implements PaymentGatewayAdapter {

    private static final Logger log = LoggerFactory.getLogger(SepayAdapter.class);
    private static final String SCHEME = "Apikey ";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    // payment_transactions.amount is NUMERIC(12, 0).
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999");

    private final byte[] expected;
    private final JsonMapper json;
    private final Clock clock;

    public SepayAdapter(@Value("${app.payment.sepay.webhook-key:}") String key, JsonMapper json, Clock clock) {
        this.json = json;
        this.clock = clock;
        if (key == null || key.isBlank()) {
            this.expected = null;
            log.warn("SEPAY_WEBHOOK_KEY is not set; every SePay webhook call will be refused (401)");
        } else {
            this.expected = (SCHEME + key.trim()).getBytes(StandardCharsets.UTF_8);
        }
    }

    @Override
    public String gateway() {
        return "SEPAY";
    }

    @Override
    public boolean verify(HttpHeaders headers) {
        String given = headers.getFirst(HttpHeaders.AUTHORIZATION);
        return expected != null && given != null
                && MessageDigest.isEqual(expected, given.trim().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Optional<Incoming> parse(String body) {
        JsonNode n;
        try {
            n = json.readTree(body);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Không đọc được dữ liệu webhook", e);
        }
        if (n == null || !n.isObject()) {
            throw new IllegalArgumentException("Không đọc được dữ liệu webhook");
        }
        String type = n.path("transferType").asString("");
        if ("out".equals(type)) {
            return Optional.empty();
        }
        if (!"in".equals(type)) {
            throw new IllegalArgumentException("Loại giao dịch (transferType) phải là \"in\" hoặc \"out\"");
        }
        JsonNode id = n.path("id");
        JsonNode amount = n.path("transferAmount");
        if (!id.isNumber() && !(id.isString() && !id.asString().isBlank())) {
            throw new IllegalArgumentException("Thiếu mã giao dịch (id)");
        }
        if (id.asString().length() > 100 || id.asString().indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Mã giao dịch (id) không hợp lệ");
        }
        if (!amount.isNumber() || amount.decimalValue().signum() <= 0 || amount.decimalValue().stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("Số tiền (transferAmount) phải là số nguyên dương");
        }
        if (amount.decimalValue().compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException("Số tiền (transferAmount) vượt giới hạn");
        }
        // The bank builds the transfer text: a stray NUL must not cost a real payment, so it is dropped, not refused.
        String content = n.path("content").asString("").replace("\0", "");
        if (n.has("content")) {
            ((ObjectNode) n).put("content", content);
        }
        if (hasNul(n)) {
            throw new IllegalArgumentException("Dữ liệu webhook chứa ký tự không hợp lệ");
        }
        return Optional.of(new Incoming(id.asString(), amount.decimalValue(), content,
                date(n.path("transactionDate").asString("")), n.toString()));
    }

    // PostgreSQL text and JSONB refuse U+0000 anywhere, keys included.
    private static boolean hasNul(JsonNode node) {
        if (node.isString()) {
            return node.asString().indexOf('\0') >= 0;
        }
        if (node.isObject()) {
            return node.properties().stream().anyMatch(e -> e.getKey().indexOf('\0') >= 0 || hasNul(e.getValue()));
        }
        return node.isArray() && node.values().stream().anyMatch(SepayAdapter::hasNul);
    }

    // SePay sends Vietnam local time; an unreadable date falls back to business now rather than losing the money.
    private Instant date(String text) {
        try {
            return LocalDateTime.parse(text, DATE).atZone(ClockConfig.ZONE).toInstant();
        } catch (DateTimeParseException e) {
            return clock.instant();
        }
    }
}
