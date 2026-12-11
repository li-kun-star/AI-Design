package com.aidesign.payment;

import com.aidesign.common.exception.DomainException;
import com.aidesign.payment.RechargeService.CallbackStatus;
import com.aidesign.payment.RechargeService.CreateOrderResult;
import com.aidesign.payment.dto.RechargeOrderDto;
import com.aidesign.support.IntegrationTestSupport;
import com.aidesign.user.User;
import com.aidesign.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentIdempotencyIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private RechargeService rechargeService;

    @Autowired
    private RechargePackageRepository rechargePackageRepository;

    @Autowired
    private RechargeOrderRepository rechargeOrderRepository;

    @Autowired
    private PaymentGateway paymentGateway;

    @Autowired
    private UserRepository users;

    @Test
    void duplicatePaymentCallbacksSettleTheCreditsExactlyOnce() {
        User user = createUser("payer_once", 20);
        RechargePackage pkg = enabledPackage();
        CreateOrderResult created = rechargeService.createOrder(user.getId(), pkg.getId());
        String orderNo = created.order().orderNo();
        String tradeNo = "TRADE-" + orderNo;
        String signature = paymentGateway.signCallback(orderNo, tradeNo, pkg.getPriceCents(), "SUCCESS");

        rechargeService.handlePaymentCallback(
                orderNo, tradeNo, pkg.getPriceCents(), CallbackStatus.SUCCESS, signature);
        rechargeService.handlePaymentCallback(
                orderNo, tradeNo, pkg.getPriceCents(), CallbackStatus.SUCCESS, signature);

        assertThat(users.findById(user.getId()).orElseThrow().getCredits())
                .isEqualTo(20 + pkg.getCredits());

        RechargeOrder order = rechargeOrderRepository.findByOrderNo(orderNo).orElseThrow();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(order.getTradeNo()).isEqualTo(tradeNo);
        assertThat(order.getPaidAt()).isNotNull();
    }

    @Test
    void cancellingAnUnpaidOrderLeavesCreditsUntouched() {
        User user = createUser("payer_cancel", 20);
        RechargePackage pkg = enabledPackage();
        String orderNo = rechargeService.createOrder(user.getId(), pkg.getId()).order().orderNo();

        RechargeOrderDto cancelled = rechargeService.cancelOrder(user.getId(), orderNo);

        assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(users.findById(user.getId()).orElseThrow().getCredits()).isEqualTo(20);
        assertThatThrownBy(() -> rechargeService.cancelOrder(user.getId(), orderNo))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Only PENDING orders");
    }

    @Test
    void callbackWithMismatchedAmountIsRejected() {
        User user = createUser("payer_amount", 20);
        RechargePackage pkg = enabledPackage();
        String orderNo = rechargeService.createOrder(user.getId(), pkg.getId()).order().orderNo();
        String tradeNo = "TRADE-" + orderNo;
        int wrongAmount = pkg.getPriceCents() + 1;
        String signature = paymentGateway.signCallback(orderNo, tradeNo, wrongAmount, "SUCCESS");

        assertThatThrownBy(() -> rechargeService.handlePaymentCallback(
                orderNo, tradeNo, wrongAmount, CallbackStatus.SUCCESS, signature))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("does not match order amount");

        assertThat(rechargeOrderRepository.findByOrderNo(orderNo).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.PENDING);
        assertThat(users.findById(user.getId()).orElseThrow().getCredits()).isEqualTo(20);
    }

    @Test
    void callbackWithInvalidSignatureIsRejected() {
        User user = createUser("payer_signature", 20);
        RechargePackage pkg = enabledPackage();
        String orderNo = rechargeService.createOrder(user.getId(), pkg.getId()).order().orderNo();

        assertThatThrownBy(() -> rechargeService.handlePaymentCallback(
                orderNo, "TRADE-X", pkg.getPriceCents(), CallbackStatus.SUCCESS, "forged-signature"))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("signature verification failed");
    }

    private RechargePackage enabledPackage() {
        return rechargePackageRepository.findByStatusOrderBySortOrderAscIdAsc(PackageStatus.ENABLED)
                .stream()
                .findFirst()
                .orElseThrow();
    }
}
