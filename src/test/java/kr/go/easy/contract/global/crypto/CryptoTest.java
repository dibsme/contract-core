package kr.go.easy.contract.global.crypto;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;
import java.util.HexFormat;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CryptoTest {
    AesEncryptor aes = new AesEncryptor(Base64.getEncoder().encodeToString(new byte[32]));

    @Test
    void roundTripsAddressAndHidesPlaintext() {
        String cipher = aes.encrypt("강원특별자치도 춘천시 중앙로 1");
        assertThat(cipher).doesNotContain("춘천");
        assertThat(aes.decrypt(cipher)).isEqualTo("강원특별자치도 춘천시 중앙로 1");
    }

    @Test
    void failsFastOnInvalidKeyLength() {
        assertThatThrownBy(() -> new AesEncryptor("")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void signsRawJsonBodyAsLowercaseHex() throws Exception {
        String body = "{\"eventId\":\"evt-1\"}";
        String sig = HmacSigner.sign("secret", body);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("secret".getBytes(UTF_8), "HmacSHA256"));
        String expected = HexFormat.of().formatHex(mac.doFinal(body.getBytes(UTF_8)));
        assertThat(sig).isEqualTo(expected);
    }
}
