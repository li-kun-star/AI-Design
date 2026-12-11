package com.aidesign.payment;

import com.aidesign.common.security.AuthenticatedPrincipal;
import com.aidesign.common.security.SecurityUtils;
import com.aidesign.payment.RechargeService.CreateOrderResult;
import com.aidesign.payment.dto.RechargeOrderDto;
import com.aidesign.payment.dto.RechargePackageDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/recharge")
public class RechargeController {

    private final RechargeService rechargeService;

    public RechargeController(RechargeService rechargeService) {
        this.rechargeService = rechargeService;
    }

    @GetMapping("/packages")
    public List<RechargePackageDto> listPackages() {
        SecurityUtils.requireUser();
        return rechargeService.listEnabledPackages();
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public CreateOrderResult createOrder(@Valid @RequestBody CreateOrderRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return rechargeService.createOrder(user.id(), request.packageId());
    }

    @GetMapping("/orders")
    public List<RechargeOrderDto> listMyOrders() {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return rechargeService.listUserOrders(user.id());
    }

    @PostMapping("/orders/{orderNo}/cancel")
    public RechargeOrderDto cancelOrder(@PathVariable String orderNo) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return rechargeService.cancelOrder(user.id(), orderNo);
    }

    @PostMapping("/orders/{orderNo}/sandbox-pay")
    public RechargeOrderDto sandboxPay(@PathVariable String orderNo) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return rechargeService.completeSandboxOrder(user.id(), orderNo);
    }

    public record CreateOrderRequest(
            @NotNull(message = "packageId is required")
            Long packageId
    ) {
    }
}
