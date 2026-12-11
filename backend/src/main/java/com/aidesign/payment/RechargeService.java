package com.aidesign.payment;

import com.aidesign.common.exception.DomainException;
import com.aidesign.payment.dto.RechargeOrderDto;
import com.aidesign.payment.dto.RechargePackageDto;
import com.aidesign.user.User;
import com.aidesign.user.UserRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RechargeService {

    private static final DateTimeFormatter ORDER_TS_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
            .withZone(ZoneId.systemDefault());
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RechargePackageRepository packageRepository;
    private final RechargeOrderRepository orderRepository;
    private final UserRepository userRepository;
    private final PaymentGateway paymentGateway;
    private final MeterRegistry meterRegistry;

    public RechargeService(
            RechargePackageRepository packageRepository,
            RechargeOrderRepository orderRepository,
            UserRepository userRepository,
            PaymentGateway paymentGateway,
            MeterRegistry meterRegistry) {
        this.packageRepository = packageRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.paymentGateway = paymentGateway;
        this.meterRegistry = meterRegistry;
    }

    @Transactional(readOnly = true)
    public List<RechargePackageDto> listEnabledPackages() {
        return packageRepository.findByStatusOrderBySortOrderAscIdAsc(PackageStatus.ENABLED)
                .stream()
                .map(RechargePackageDto::from)
                .toList();
    }

    @Transactional
    public CreateOrderResult createOrder(Long userId, Long packageId) {
        RechargePackage pkg = packageRepository.findById(packageId)
                .orElseThrow(() -> DomainException.notFound("PACKAGE_NOT_FOUND", "Recharge package not found"));
        if (pkg.getStatus() != PackageStatus.ENABLED) {
            throw DomainException.badRequest("PACKAGE_DISABLED", "Recharge package is disabled");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> DomainException.notFound("USER_NOT_FOUND", "User not found"));

        RechargeOrder order = new RechargeOrder();
        order.setOrderNo(generateOrderNo());
        order.setUserId(userId);
        order.setPackageId(pkg.getId());
        order.setPackageName(pkg.getName());
        order.setAmountCents(pkg.getPriceCents());
        order.setCredits(pkg.getCredits());
        order.setStatus(OrderStatus.PENDING);

        RechargeOrder saved = orderRepository.save(order);
        meterRegistry.counter("ai_design_recharge_orders_total", "status", "CREATED").increment();

        String paymentUrl = paymentGateway.buildCheckoutUrl(saved);
        return new CreateOrderResult(RechargeOrderDto.from(saved, user.getUsername()), paymentUrl);
    }

    @Transactional(readOnly = true)
    public List<RechargeOrderDto> listUserOrders(Long userId) {
        String username = userRepository.findById(userId).map(User::getUsername).orElse("");
        return orderRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(o -> RechargeOrderDto.from(o, username))
                .toList();
    }

    @Transactional
    public RechargeOrderDto cancelOrder(Long userId, String orderNo) {
        RechargeOrder existing = orderRepository.findByOrderNo(orderNo)
                .orElseThrow(() -> DomainException.notFound("ORDER_NOT_FOUND", "Order not found"));
        if (!existing.getUserId().equals(userId)) {
            throw DomainException.forbidden("FORBIDDEN", "Cannot cancel another user's order");
        }
        int updated = orderRepository.cancelPendingAtomically(orderNo, userId);
        if (updated == 0) {
            throw DomainException.badRequest("INVALID_ORDER_STATE",
                    "Only PENDING orders can be cancelled (current status: " + existing.getStatus() + ")");
        }
        meterRegistry.counter("ai_design_recharge_orders_total", "status", "CANCELLED").increment();
        RechargeOrder refreshed = orderRepository.findByOrderNo(orderNo).orElseThrow();
        String username = userRepository.findById(userId).map(User::getUsername).orElse("");
        return RechargeOrderDto.from(refreshed, username);
    }

    @Transactional
    public RechargeOrderDto completeSandboxOrder(Long userId, String orderNo) {
        if (!paymentGateway.isSandboxMode()) {
            throw DomainException.forbidden("SANDBOX_DISABLED", "Sandbox payment completion is disabled in live mode");
        }
        RechargeOrder order = orderRepository.findByOrderNo(orderNo)
                .orElseThrow(() -> DomainException.notFound("ORDER_NOT_FOUND", "Order not found"));
        if (!order.getUserId().equals(userId)) {
            throw DomainException.forbidden("FORBIDDEN", "Cannot complete another user's order");
        }
        String tradeNo = "SBX-" + order.getOrderNo();
        String signature = paymentGateway.signCallback(
                order.getOrderNo(), tradeNo, order.getAmountCents(), "SUCCESS");
        handlePaymentCallback(order.getOrderNo(), tradeNo, order.getAmountCents(), CallbackStatus.SUCCESS, signature);

        RechargeOrder refreshed = orderRepository.findByOrderNo(orderNo).orElseThrow();
        String username = userRepository.findById(userId).map(User::getUsername).orElse("");
        return RechargeOrderDto.from(refreshed, username);
    }

    @Transactional
    public void handlePaymentCallback(
            String orderNo,
            String tradeNo,
            int amountCents,
            CallbackStatus status,
            String signature) {
        if (!paymentGateway.verifyCallbackSignature(orderNo, tradeNo, amountCents, status.name(), signature)) {
            throw DomainException.unauthorized("INVALID_SIGNATURE", "Payment callback signature verification failed");
        }
        RechargeOrder order = orderRepository.findByOrderNo(orderNo)
                .orElseThrow(() -> DomainException.notFound("ORDER_NOT_FOUND", "Order not found"));
        if (!order.getAmountCents().equals(amountCents)) {
            throw DomainException.badRequest("AMOUNT_MISMATCH", "Callback amount does not match order amount");
        }
        if (status == CallbackStatus.FAILED) {
            return;
        }
        int affected = orderRepository.markPaidAtomically(orderNo, tradeNo, Instant.now());
        if (affected == 1) {
            userRepository.addCreditsAtomically(order.getUserId(), order.getCredits());
            meterRegistry.counter("ai_design_recharge_orders_total", "status", "PAID").increment();
        }
    }

    public List<RechargeOrderDto> toAdminOrderDtos(List<RechargeOrder> orders) {
        Set<Long> userIds = orders.stream().map(RechargeOrder::getUserId).collect(Collectors.toSet());
        Map<Long, String> usernames = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getUsername));
        return orders.stream()
                .map(o -> RechargeOrderDto.from(o, usernames.getOrDefault(o.getUserId(), "")))
                .toList();
    }

    private String generateOrderNo() {
        return "ORD" + ORDER_TS_FMT.format(Instant.now()) + String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    public enum CallbackStatus {
        SUCCESS, FAILED
    }

    public record CreateOrderResult(RechargeOrderDto order, String paymentUrl) {
    }
}
