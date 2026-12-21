package com.ritam.compliance;

import com.ritam.compliance.service.ComplianceService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ComplianceCalculationsTest {

    @Test
    void calculatesSurvivalAndVerificationRates() {
        assertThat(ComplianceService.calculateSurvivalRate(80, 100)).isEqualTo(80.0);
        assertThat(ComplianceService.calculateSurvivalRate(10, 0)).isEqualTo(0.0);
        assertThat(ComplianceService.calculateVerificationRate(850, 1000)).isEqualTo(85.0);
        assertThat(ComplianceService.calculateVerificationRate(10, 0)).isEqualTo(0.0);
    }

    @Test
    void assessesMoefccThresholdsAccurately() {
        assertThat(ComplianceService.assessMoefccTreeStatus(0, 0, 0.0)).isEqualTo("BASELINE_ONLY");
        assertThat(ComplianceService.assessMoefccTreeStatus(1000, 700, 90.0)).isEqualTo("NEEDS_ATTENTION");
        assertThat(ComplianceService.assessMoefccTreeStatus(1000, 850, 65.0)).isEqualTo("AT_RISK");
        assertThat(ComplianceService.assessMoefccTreeStatus(1000, 850, 75.0)).isEqualTo("COMPLIANT");
    }
}
