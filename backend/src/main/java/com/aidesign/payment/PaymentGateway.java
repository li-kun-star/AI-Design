package com.aidesign.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@Component
public class PaymentGateway {

    private final String mode;
    private final String callbackSecret;
    private final String gatewayUrl;

    public PaymentGateway(
            @Value("${app.payment.mode:sandbox}") String mode,
            @Value("${app.payment.callback-secret:sandbox-payment-hmac-secret}") String callbackSecret,
            @Value("${app.payment.gateway-url:http://localhost:5173/recharge}") String gatewayUrl) {
        this.mode = mode;
        this.callbackSecret = callbackSecret;
        this.gatewayUrl = gatewayUrl;
    }

    public boolean isSandboxMode() {
        return "sandbox".equalsIgnoreCase(mode);
    }

    public String buildCheckoutUrl(RechargeOrder order) {
        if (isSandboxMode()) {
            return "/recharge?sandboxOrder=" + order.getOrderNo() + "&amountCents=" + order.getAmountCents();
        }
        String sep = gatewayUrl.contains("?") ? "&" : "?";
        return gatewayUrl + sep + "orderNo=" + order.getOrderNo() + "&amountCents=" + order.getAmountCents();
    }

    public String signCallback(String orderNo, String tradeNo, int amountCents, String status) {
        String payload = orderNo + "|" + tradeNo + "|" + amountCents + "|" + status;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(callbackSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign payment callback", ex);
        }
    }

    public boolean verifyCallbackSignature(
            String orderNo,
            String tradeNo,
            int amountCents,
            String status,
            String providedSignature) {
        if (providedSignature == null || providedSignature.isBlank()) {
            return false;
        }
        String expected = signCallback(orderNo, tradeNo, amountCents, status);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                providedSignature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }
}
