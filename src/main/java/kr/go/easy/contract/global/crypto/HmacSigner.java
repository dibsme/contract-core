package kr.go.easy.contract.global.crypto;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.HexFormat;

import static java.nio.charset.StandardCharsets.UTF_8;

public final class HmacSigner {

    private HmacSigner() {
    }

    public static String sign(String secret, String rawBody) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("webhook secret is blank");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(rawBody.getBytes(UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("HMAC signing failed", exception);
        }
    }
}
