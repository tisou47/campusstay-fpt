package vn.edu.fpt.campusstay.common;

import com.google.auth.oauth2.ServiceAccountCredentials;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * One push to one phone through Firebase Cloud Messaging's HTTP v1 API (slice 18). The key is the service account's
 * JSON file in base64. Without a usable key push is off and the app runs on: the in-app list still has everything.
 */
@Component
public class PushClient {

    /** UNREGISTERED: that app install is gone for good. FAILED: anything else, so the phone stays known. */
    public enum Result { SENT, UNREGISTERED, FAILED }

    private static final Logger log = LoggerFactory.getLogger(PushClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final ServiceAccountCredentials key; // null: push is off
    private final RestClient http;

    @Autowired
    public PushClient(@Value("${app.firebase.key:}") String base64Key) {
        this(base64Key, "https://fcm.googleapis.com");
    }

    PushClient(String base64Key, String url) {
        this.key = read(base64Key);
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
        requests.setReadTimeout(TIMEOUT);
        this.http = RestClient.builder().baseUrl(url).requestFactory(requests).build();
    }

    private static ServiceAccountCredentials read(String base64Key) {
        if (base64Key.isBlank()) {
            log.info("FIREBASE_KEY is empty: push notifications are off");
            return null;
        }
        try {
            return (ServiceAccountCredentials) ServiceAccountCredentials
                    .fromStream(new ByteArrayInputStream(Base64.getDecoder().decode(base64Key.trim())))
                    .createScoped(List.of("https://www.googleapis.com/auth/firebase.messaging"));
        } catch (IOException | RuntimeException e) {
            // Only the type: the message could quote the key.
            log.error("FIREBASE_KEY is not a service account file in base64 ({}): push notifications are off",
                    e.getClass().getSimpleName());
            return null;
        }
    }

    public boolean enabled() {
        return key != null;
    }

    public Result send(String token, String title, String body) {
        try {
            key.refreshIfExpired();
            http.post().uri("/v1/projects/{project}/messages:send", key.getProjectId())
                    .headers(h -> h.setBearerAuth(key.getAccessToken().getTokenValue()))
                    .body(Map.of("message", Map.of("token", token,
                            "notification", Map.of("title", title, "body", body),
                            "android", Map.of("priority", "HIGH"))))
                    .retrieve().toBodilessEntity();
            return Result.SENT;
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404 && e.getResponseBodyAsString().contains("\"UNREGISTERED\"")) {
                return Result.UNREGISTERED;
            }
            log.error("FCM refused \"{}\": {} {}", title, e.getStatusCode(), e.getResponseBodyAsString());
        } catch (IOException | RuntimeException e) {
            log.error("Could not push \"{}\"", title, e);
        }
        return Result.FAILED;
    }
}
