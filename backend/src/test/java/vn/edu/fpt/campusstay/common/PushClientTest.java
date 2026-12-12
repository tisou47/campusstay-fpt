package vn.edu.fpt.campusstay.common;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Slice 18: the real HTTP call to FCM, against a local stand-in for Google's token and message servers. */
class PushClientTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private HttpServer google;
    private String url;
    private volatile int status = 200;
    private volatile String answer = "{\"name\":\"projects/demo-project/messages/1\"}";
    private volatile String path;
    private volatile String authorization;
    private volatile JsonNode sent;

    @BeforeEach
    void start() throws Exception {
        google = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        google.createContext("/token", x -> {
            byte[] body = "{\"access_token\":\"access-1\",\"token_type\":\"Bearer\",\"expires_in\":3600}".getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(200, body.length);
            x.getResponseBody().write(body);
            x.close();
        });
        google.createContext("/v1/", x -> {
            path = x.getRequestURI().getPath();
            authorization = x.getRequestHeaders().getFirst("Authorization");
            sent = JSON.readTree(x.getRequestBody().readAllBytes());
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(status, body.length);
            x.getResponseBody().write(body);
            x.close();
        });
        google.start();
        url = "http://127.0.0.1:" + google.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        google.stop(0);
    }

    private String key() throws Exception {
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        String pem = "-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder().encodeToString(rsa.generateKeyPair().getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        String json = JSON.writeValueAsString(Map.of("type", "service_account", "project_id", "demo-project",
                "private_key_id", "1", "private_key", pem, "client_email", "push@demo-project.iam.gserviceaccount.com",
                "client_id", "1", "token_uri", url + "/token"));
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void sendsTheMessage_toThePhone_withTheAccessToken() throws Exception {
        PushClient client = new PushClient(key(), url);
        assertThat(client.enabled()).isTrue();

        assertThat(client.send("phone-1", "Tiêu đề", "Nội dung")).isEqualTo(PushClient.Result.SENT);

        assertThat(path).isEqualTo("/v1/projects/demo-project/messages:send");
        assertThat(authorization).isEqualTo("Bearer access-1");
        assertThat(sent.at("/message/token").asString()).isEqualTo("phone-1");
        assertThat(sent.at("/message/notification/title").asString()).isEqualTo("Tiêu đề");
        assertThat(sent.at("/message/notification/body").asString()).isEqualTo("Nội dung");
        assertThat(sent.at("/message/android/priority").asString()).isEqualTo("HIGH");
    }

    @Test
    void onlyUnregistered_saysThePhoneIsGone() throws Exception {
        PushClient client = new PushClient(key(), url);
        status = 404;
        answer = """
                {"error":{"code":404,"status":"NOT_FOUND","details":[
                  {"@type":"type.googleapis.com/google.firebase.fcm.v1.FcmError","errorCode":"UNREGISTERED"}]}}""";
        assertThat(client.send("phone-1", "a", "b")).isEqualTo(PushClient.Result.UNREGISTERED);

        for (int other : new int[] {400, 403, 404, 429, 503}) { // 404 without that code: the project is wrong, not the phone
            status = other;
            answer = "{\"error\":{\"code\":%d,\"status\":\"X\"}}".formatted(other);
            assertThat(client.send("phone-1", "a", "b")).as("HTTP " + other).isEqualTo(PushClient.Result.FAILED);
        }
    }

    @Test
    void googleUnreachable_isOnlyAFailure() throws Exception {
        PushClient client = new PushClient(key(), url);
        google.stop(0);
        assertThat(client.send("phone-1", "a", "b")).isEqualTo(PushClient.Result.FAILED);
    }

    @Test
    void noKeyOrABrokenOne_turnsPushOff_withoutStoppingTheApp() {
        assertThat(new PushClient("", url).enabled()).isFalse();
        assertThat(new PushClient("not base64 !", url).enabled()).isFalse();
        assertThat(new PushClient(Base64.getEncoder().encodeToString("{}".getBytes(StandardCharsets.UTF_8)), url).enabled()).isFalse();
    }
}
