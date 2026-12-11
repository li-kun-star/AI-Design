package com.aidesign.payment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RechargePackageRepository extends JpaRepository<RechargePackage, Long> {

    List<RechargePackage> findByStatusOrderBySortOrderAscIdAsc(PackageStatus status);
}
