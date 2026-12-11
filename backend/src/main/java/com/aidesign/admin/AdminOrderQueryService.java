package com.aidesign.admin;

import com.aidesign.common.exception.DomainException;
import com.aidesign.payment.OrderStatus;
import com.aidesign.payment.RechargeOrderRepository;
import com.aidesign.payment.RechargeService;
import com.aidesign.payment.dto.RechargeOrderDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class AdminOrderQueryService {

    private static final ZoneId ZONE = ZoneId.systemDefault();

    private final RechargeOrderRepository rechargeOrderRepository;
    private final RechargeService rechargeService;

    public AdminOrderQueryService(
            RechargeOrderRepository rechargeOrderRepository,
            RechargeService rechargeService) {
        this.rechargeOrderRepository = rechargeOrderRepository;
        this.rechargeService = rechargeService;
    }

    @Transactional(readOnly = true)
    public List<RechargeOrderDto> search(
            String orderNo,
            String username,
            OrderStatus status,
            LocalDate startDate,
            LocalDate endDate) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw DomainException.badRequest("INVALID_DATE_RANGE", "startDate must not be after endDate");
        }
        Instant startAt = startDate == null ? null : startDate.atStartOfDay(ZONE).toInstant();
        Instant endAt = endDate == null ? null : endDate.plusDays(1).atStartOfDay(ZONE).toInstant();

        return rechargeService.toAdminOrderDtos(rechargeOrderRepository.searchAdminOrders(
                trimToNull(orderNo),
                trimToNull(username),
                status,
                startAt,
                endAt));
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
