package vn.edu.fpt.campusstay.payment;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Public (no JWT) but each gateway's secret is required. Every recorded transaction answers 200 {"success": true},
 * matched or not, so the gateway stops resending; only a system error answers 5xx so it retries later.
 */
@RestController
public class WebhookController {

    private final Map<String, PaymentGatewayAdapter> adapters;
    private final PaymentService payments;

    public WebhookController(List<PaymentGatewayAdapter> adapters, PaymentService payments) {
        this.adapters = adapters.stream()
                .collect(Collectors.toMap(a -> a.gateway().toLowerCase(Locale.ROOT), Function.identity()));
        this.payments = payments;
    }

    @PostMapping("/api/v1/payments/webhook/{gateway}")
    Map<String, Boolean> receive(@PathVariable String gateway, @RequestHeader HttpHeaders headers,
                                 @RequestBody(required = false) String body) {
        PaymentGatewayAdapter adapter = adapters.get(gateway.toLowerCase(Locale.ROOT));
        if (adapter == null) {
            throw BusinessException.notFound();
        }
        if (!adapter.verify(headers)) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Khóa webhook không hợp lệ");
        }
        try {
            adapter.parse(body == null ? "" : body).ifPresent(in -> payments.receive(adapter.gateway(), in.txId(),
                    in.amount(), in.content(), in.receivedAt(), in.raw()));
        } catch (IllegalArgumentException e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", e.getMessage());
        }
        return Map.of("success", true);
    }
}
