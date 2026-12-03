package com.hms.entitlement;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;

import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every controller must say which module it belongs to (ControllerModules), or be listed as not
 * tenant-scoped. FacilityAccessAspect lets an unlisted controller through for every facility type,
 * so an omission silently opens hospital-only endpoints to clinics and standalone pharmacies.
 */
class EntitlementRegistryArchTest {

    @Test
    void everyControllerIsAssignedAModule() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        // @RestController is meta-annotated with @Controller, so this finds both kinds.
        scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));

        Set<String> unassigned = new TreeSet<>();
        int found = 0;
        for (BeanDefinition bd : scanner.findCandidateComponents("com.hms.controller")) {
            found++;
            String simple = bd.getBeanClassName().substring(bd.getBeanClassName().lastIndexOf('.') + 1);
            if (ControllerModules.moduleOf(simple) == null && !ControllerModules.NOT_TENANT_SCOPED.contains(simple)) {
                unassigned.add(simple);
            }
        }

        assertThat(found).as("the scan must actually find the controllers").isGreaterThan(50);
        assertThat(unassigned)
                .as("Add these to ControllerModules (or NOT_TENANT_SCOPED for platform/public endpoints)")
                .isEmpty();
    }

    @Test
    void ipdFamilyControllersAreNotSellableToClinicsOrPharmacies() {
        for (String c : new String[]{"IpdCareController", "IpdBillingController", "IpdInsuranceController",
                "BedReservationController"}) {
            String module = ControllerModules.moduleOf(c);
            assertThat(module).as(c).isEqualTo(EntitlementRegistry.IPD);
            assertThat(EntitlementRegistry.isSellable(com.hms.entity.HospitalType.CLINIC, module)).as(c).isFalse();
            assertThat(EntitlementRegistry.isSellable(com.hms.entity.HospitalType.PHARMACY, module)).as(c).isFalse();
        }
    }
}
