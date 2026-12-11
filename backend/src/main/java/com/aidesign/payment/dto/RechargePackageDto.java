package com.aidesign.payment.dto;

import com.aidesign.payment.PackageStatus;
import com.aidesign.payment.RechargePackage;

public record RechargePackageDto(
        Long id,
        String name,
        Integer priceCents,
        Integer credits,
        PackageStatus status
) {
    public static RechargePackageDto from(RechargePackage pkg) {
        return new RechargePackageDto(
                pkg.getId(),
                pkg.getName(),
                pkg.getPriceCents(),
                pkg.getCredits(),
                pkg.getStatus()
        );
    }
}
