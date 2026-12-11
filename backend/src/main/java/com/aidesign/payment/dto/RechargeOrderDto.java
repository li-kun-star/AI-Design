package com.aidesign.payment.dto;

import com.aidesign.payment.OrderStatus;
import com.aidesign.payment.RechargeOrder;

import java.time.Instant;

public record RechargeOrderDto(
        Long id,
        String orderNo,
        Long userId,
        String username,
        String packageName,
        Integer amountCents,
        Integer credits,
        OrderStatus status,
        String tradeNo,
        Instant createdAt,
        Instant paidAt
) {
    public static RechargeOrderDto from(RechargeOrder order, String username) {
        return new RechargeOrderDto(
                order.getId(),
                order.getOrderNo(),
                order.getUserId(),
                username,
                order.getPackageName(),
                order.getAmountCents(),
                order.getCredits(),
                order.getStatus(),
                order.getTradeNo(),
                order.getCreatedAt(),
                order.getPaidAt()
        );
    }
}
