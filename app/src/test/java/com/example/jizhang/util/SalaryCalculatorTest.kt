package com.example.jizhang.util

import com.example.jizhang.data.profile.UserIdentityMode
import com.example.jizhang.data.profile.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SalaryCalculatorTest {
    @Test fun extremeDeductionsCannotWrapBackToPositiveTax() {
        val salary = SalaryCalculator.calculate(UserProfile(grossSalaryCents = 1000,
            medicalExtraCents = Long.MAX_VALUE, pensionRatePercent = Double.NaN, specialAdditionalDeductionCents = Long.MAX_VALUE))
        assertEquals(0L, salary.taxableIncomeCents)
        assertEquals(0L, salary.netSalaryCents)
        assertEquals(1000L, salary.totalSocialAndFundCents)
    }

    @Test
    fun careerStandardSalaryBreakdownCalculatesSocialSecurityTaxAndNet() {
        val profile = UserProfile(
            mode = UserIdentityMode.CAREER,
            grossSalaryCents = 15000_00L,
            socialSecurityBaseCents = 0L, // defaults to gross
            pensionRatePercent = 8.0,      // 1200
            medicalRatePercent = 2.0,      // 300
            medicalExtraCents = 3_00L,     // +3 => 303
            unemploymentRatePercent = 0.5, // 75
            housingFundRatePercent = 7.0,  // 1050
            specialAdditionalDeductionCents = 1500_00L, // e.g. rent
            otherDeductionCents = 100_00L
        )

        val result = SalaryCalculator.calculate(profile)

        assertEquals(1200_00L, result.pensionCents)
        assertEquals(303_00L, result.medicalCents)
        assertEquals(75_00L, result.unemploymentCents)
        assertEquals(1050_00L, result.housingFundCents)
        assertEquals(2628_00L, result.totalSocialAndFundCents)

        // taxable = 15000 - 2628 - 5000 - 1500 = 5872 -> 10% * 5872 - 210 = 377.20
        assertEquals(5872_00L, result.taxableIncomeCents)
        assertEquals(377_20L, result.personalTaxCents)

        // net = 15000 - 2628 - 377.20 - 100 = 11894.80
        assertEquals(11894_80L, result.netSalaryCents)
    }

    @Test
    fun salaryBelowTaxThresholdPaysZeroTax() {
        val profile = UserProfile(
            mode = UserIdentityMode.CAREER,
            grossSalaryCents = 5500_00L,
            pensionRatePercent = 8.0,
            medicalRatePercent = 2.0,
            medicalExtraCents = 0L,
            unemploymentRatePercent = 0.5,
            housingFundRatePercent = 5.0
        )

        val result = SalaryCalculator.calculate(profile)
        assertEquals(0L, result.taxableIncomeCents)
        assertEquals(0L, result.personalTaxCents)
        assertEquals(5500_00L - result.totalSocialAndFundCents, result.netSalaryCents)
    }

    @Test
    fun studentDailyAvailableCalculatesRemainingDaysCorrectly() {
        val status = SalaryCalculator.calculateStudentStatus(
            allowanceCents = 2000_00L,
            spentCents = 800_00L,
            targetYearMonth = YearMonth.of(2026, 12),
            today = LocalDate.of(2026, 12, 22) // 10 days left inclusive (22..31)
        )

        assertEquals(1200_00L, status.remainingCents)
        assertEquals(10, status.remainingDays)
        assertEquals(120_00L, status.dailyAvailableCents)
    }

    @Test
    fun zeroGrossSalaryReturnsZeroedBreakdownWithoutStrayMedicalExtra() {
        val profile = UserProfile(
            mode = UserIdentityMode.CAREER,
            grossSalaryCents = 0L,
            medicalExtraCents = 3_00L,
            otherDeductionCents = 50_00L
        )
        val result = SalaryCalculator.calculate(profile)
        assertEquals(0L, result.medicalCents)
        assertEquals(0L, result.totalSocialAndFundCents)
        assertEquals(0L, result.otherDeductionCents)
        assertEquals(0L, result.netSalaryCents)
    }

    @Test
    fun studentPastMonthReturnsZeroRemainingDaysAndZeroDailyAvailable() {
        val past = SalaryCalculator.calculateStudentStatus(
            allowanceCents = 2000_00L,
            spentCents = 800_00L,
            targetYearMonth = YearMonth.of(2026, 11),
            today = LocalDate.of(2026, 12, 5)
        )
        assertEquals(1200_00L, past.remainingCents)
        assertEquals(0, past.remainingDays)
        assertEquals(0L, past.dailyAvailableCents)
    }
}
