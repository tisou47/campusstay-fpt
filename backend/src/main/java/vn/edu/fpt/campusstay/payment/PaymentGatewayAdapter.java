package vn.edu.fpt.campusstay.payment;

import org.springframework.http.HttpHeaders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/** One payment intermediary's webhook (SePay today; Casso would be another implementation). */
public interface PaymentGatewayAdapter {

    /**
     * Incoming money in the core's terms. {@code txId} is the gateway's own id, unique per gateway. {@code raw}: the
     * payload as it is stored (JSONB), already cleaned of what PostgreSQL refuses.
     */
    record Incoming(String txId, BigDecimal amount, String content, Instant receivedAt, String raw) {}

    /** Stored in payment_transactions.gateway and used in the webhook path (lower-cased). */
    String gateway();

    /** True only for a request carrying this gateway's secret. Must compare in constant time. */
    boolean verify(HttpHeaders headers);

    /** Empty when the notice is not money in (ignored). IllegalArgumentException when the payload is malformed. */
    Optional<Incoming> parse(String body);
}
