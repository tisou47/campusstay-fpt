package vn.edu.fpt.campusstay.selfservice;

import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Self-service tests (slice 13) on the operations fixtures, with the student's photo and record helpers. */
public abstract class SelfServiceTestBase extends OperationsTestBase {

    protected String captureToken(long studentId, long bookingId, String kind) throws Exception {
        return read(call(token(studentId), "POST", "/me/capture-tokens",
                "{\"bookingId\":%d,\"recordKind\":\"%s\"}".formatted(bookingId, kind)).andExpect(status().isCreated()), "$.token");
    }

    protected ResultActions upload(long studentId, byte[] bytes, String token, String sha) throws Exception {
        return mvc.perform(multipart(API + "/me/photos").file(new MockMultipartFile("file", "p.jpg", "image/jpeg", bytes))
                .param("token", token).param("sha256", sha).header("Authorization", token(studentId)));
    }

    /** A photo the student takes in the app for the booking's record of {@code kind}; returns its id. */
    protected String photo(long studentId, long bookingId, String kind) throws Exception {
        String t = captureToken(studentId, bookingId, kind);
        return read(upload(studentId, jpeg(1), t, sha(jpeg(1))).andExpect(status().isCreated()), "$.id");
    }

    protected List<String> photos(long studentId, long bookingId, String kind, int n) throws Exception {
        List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(photo(studentId, bookingId, kind));
        }
        return out;
    }

    /**
     * A student record body: every active item, {@code conditions} overriding OK; a non-OK item gets a note and the
     * photos in {@code itemPhotos}.
     */
    String studentRecord(Map<String, String> conditions, Map<String, String> itemPhotos, List<String> overview) {
        List<String> codes = jdbc.sql("SELECT code FROM inspection_items WHERE active ORDER BY sort_order")
                .query(String.class).list();
        String items = codes.stream().map(c -> {
            String condition = conditions.getOrDefault(c, "OK");
            String note = condition.equals("OK") ? "" : ",\"note\":\"Hỏng/mất khi kiểm tra\"";
            String photo = itemPhotos.containsKey(c) ? ",\"photoIds\":[\"" + itemPhotos.get(c) + "\"]" : "";
            return "{\"code\":\"%s\",\"condition\":\"%s\"%s%s}".formatted(c, condition, note, photo);
        }).collect(Collectors.joining(",", "[", "]"));
        String ov = overview.stream().map(p -> "\"" + p + "\"").collect(Collectors.joining(",", "[", "]"));
        return "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"overviewPhotoIds\":%s}".formatted(items, ov);
    }

    static String withKind(String body, String kind) {
        return "{\"kind\":\"" + kind + "\"," + body.substring(1);
    }

    /** A minimal JPEG header followed by a distinguishing byte. */
    protected static byte[] jpeg(int n) {
        return new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, (byte) n};
    }

    protected static String sha(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
