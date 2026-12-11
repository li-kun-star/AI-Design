package com.aidesign.payment;

import com.aidesign.payment.RechargeService.CallbackStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentCallbackController {

    private final RechargeService rechargeService;

    public PaymentCallbackController(RechargeService rechargeService) {
        this.rechargeService = rechargeService;
    }

    @PostMapping("/callback")
    public Map<String, String> handleCallback(@Valid @RequestBody PaymentCallbackRequest request) {
        rechargeService.handlePaymentCallback(
                request.orderNo(),
                request.tradeNo(),
                request.amountCents(),
                request.status(),
                request.signature()
        );
        return Map.of("result", "OK");
    }

    public record PaymentCallbackRequest(
            @NotBlank(message = "orderNo is required")
            String orderNo,

            @NotBlank(message = "tradeNo is required")
            String tradeNo,

            @NotNull(message = "amountCents is required")
            @Min(value = 1, message = "amountCents must be positive")
            Integer amountCents,

            @NotNull(message = "status is required")
            CallbackStatus status,

            @NotBlank(message = "signature is required")
            String signature
    ) {
    }
}
