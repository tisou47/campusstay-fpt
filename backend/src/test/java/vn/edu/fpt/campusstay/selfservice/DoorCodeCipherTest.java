package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Slice 13 spec 3.1: door codes are stored AES-GCM encrypted. */
class DoorCodeCipherTest {

    static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);

    // R5: TC-129
    @Test
    void roundTrip_randomIv_tamperDetected() {
        DoorCodeCipher cipher = new DoorCodeCipher(KEY);
        String a = cipher.encrypt("123456");
        assertThat(cipher.decrypt(a)).isEqualTo("123456");
        assertThat(cipher.encrypt("123456")).isNotEqualTo(a);
        byte[] raw = Base64.getDecoder().decode(a);
        raw[raw.length - 1] ^= 1;
        assertThatThrownBy(() -> cipher.decrypt(Base64.getEncoder().encodeToString(raw))).isInstanceOf(RuntimeException.class);
    }

    @Test
    void badKeys() {
        for (String key : new String[] {"", null, Base64.getEncoder().encodeToString(new byte[16]), "not base64!!"}) {
            assertThatThrownBy(() -> new DoorCodeCipher(key)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("DOOR_CODE_KEY");
        }
    }
}
