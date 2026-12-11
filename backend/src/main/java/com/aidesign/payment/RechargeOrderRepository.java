package com.aidesign.payment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RechargeOrderRepository extends JpaRepository<RechargeOrder, Long> {

    Optional<RechargeOrder> findByOrderNo(String orderNo);

    List<RechargeOrder> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RechargeOrder o
            SET o.status = com.aidesign.payment.OrderStatus.PAID,
                o.tradeNo = :tradeNo,
                o.paidAt = :paidAt
            WHERE o.orderNo = :orderNo
              AND o.status = com.aidesign.payment.OrderStatus.PENDING
            """)
    int markPaidAtomically(
            @Param("orderNo") String orderNo,
            @Param("tradeNo") String tradeNo,
            @Param("paidAt") Instant paidAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RechargeOrder o
            SET o.status = com.aidesign.payment.OrderStatus.CANCELLED
            WHERE o.orderNo = :orderNo
              AND o.userId = :userId
              AND o.status = com.aidesign.payment.OrderStatus.PENDING
            """)
    int cancelPendingAtomically(@Param("orderNo") String orderNo, @Param("userId") Long userId);

    @Query("""
            SELECT o FROM RechargeOrder o
            JOIN com.aidesign.user.User u ON o.userId = u.id
            WHERE (:orderNo IS NULL OR o.orderNo LIKE CONCAT('%', :orderNo, '%'))
              AND (:username IS NULL OR LOWER(u.username) LIKE LOWER(CONCAT('%', :username, '%')))
              AND (:status IS NULL OR o.status = :status)
              AND (:startAt IS NULL OR o.createdAt >= :startAt)
              AND (:endAt IS NULL OR o.createdAt < :endAt)
            ORDER BY o.createdAt DESC, o.id DESC
            """)
    List<RechargeOrder> searchAdminOrders(
            @Param("orderNo") String orderNo,
            @Param("username") String username,
            @Param("status") OrderStatus status,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt);
}
