package com.example.jizhang.util

import com.example.jizhang.data.profile.UserProfile
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

data class SalaryBreakdown(
    val grossSalaryCents: Long,
    val baseCents: Long,
    val pensionCents: Long,
    val medicalCents: Long,
    val unemploymentCents: Long,
    val housingFundCents: Long,
    val totalSocialAndFundCents: Long,
    val taxableIncomeCents: Long,
    val personalTaxCents: Long,
    val otherDeductionCents: Long,
    val netSalaryCents: Long
)

data class StudentBudgetStatus(
    val allowanceCents: Long,
    val spentCents: Long,
    val remainingCents: Long,
    val remainingDays: Int,
    val dailyAvailableCents: Long
)

object SalaryCalculator {
    private const val TAX_THRESHOLD_CENTS = 5000_00L

    /**
     * 按中国现行月度个人所得税综合所得七级超额累进税率表计算实发工资与各项扣除（全过程以分为单位，BigDecimal 四舍五入）。
     */
    fun calculate(profile: UserProfile): SalaryBreakdown {
        val gross = profile.grossSalaryCents.coerceAtLeast(0L)
        if (gross == 0L) {
            return SalaryBreakdown(
                grossSalaryCents = 0L,
                baseCents = 0L,
                pensionCents = 0L,
                medicalCents = 0L,
                unemploymentCents = 0L,
                housingFundCents = 0L,
                totalSocialAndFundCents = 0L,
                taxableIncomeCents = 0L,
                personalTaxCents = 0L,
                otherDeductionCents = 0L,
                netSalaryCents = 0L
            )
        }
        val base = if (profile.socialSecurityBaseCents > 0L) profile.socialSecurityBaseCents else gross

        val pension = percentOf(base, profile.pensionRatePercent)
        val medical = addCapped(percentOf(base, profile.medicalRatePercent), profile.medicalExtraCents.coerceAtLeast(0L))
        val unemployment = percentOf(base, profile.unemploymentRatePercent)
        val housingFund = percentOf(base, profile.housingFundRatePercent)

        val totalSocialAndFund = addCapped(addCapped(pension, medical), addCapped(unemployment, housingFund)).coerceAtMost(gross)
        val specialDeduction = profile.specialAdditionalDeductionCents.coerceAtLeast(0L)
        val taxable = ((gross - totalSocialAndFund - TAX_THRESHOLD_CENTS).coerceAtLeast(0L) - specialDeduction).coerceAtLeast(0L)
        val personalTax = calculateMonthlyTaxCents(taxable)
        val otherDeduction = profile.otherDeductionCents.coerceAtLeast(0L)
        val net = (gross - totalSocialAndFund - personalTax - otherDeduction).coerceAtLeast(0L)

        return SalaryBreakdown(
            grossSalaryCents = gross,
            baseCents = base,
            pensionCents = pension,
            medicalCents = medical,
            unemploymentCents = unemployment,
            housingFundCents = housingFund,
            totalSocialAndFundCents = totalSocialAndFund,
            taxableIncomeCents = taxable,
            personalTaxCents = personalTax,
            otherDeductionCents = otherDeduction,
            netSalaryCents = net
        )
    }

    internal fun calculateMonthlyTaxCents(taxableIncomeCents: Long): Long {
        if (taxableIncomeCents <= 0L) return 0L
        val (rate, quickDeductionCents) = when {
            taxableIncomeCents <= 3000_00L -> 0.03 to 0L
            taxableIncomeCents <= 12000_00L -> 0.10 to 210_00L
            taxableIncomeCents <= 25000_00L -> 0.20 to 1410_00L
            taxableIncomeCents <= 35000_00L -> 0.25 to 2660_00L
            taxableIncomeCents <= 55000_00L -> 0.30 to 4410_00L
            taxableIncomeCents <= 80000_00L -> 0.35 to 7160_00L
            else -> 0.45 to 15160_00L
        }
        val tax = BigDecimal.valueOf(taxableIncomeCents)
            .multiply(BigDecimal.valueOf(rate))
            .setScale(0, RoundingMode.HALF_UP)
            .toLong() - quickDeductionCents
        return tax.coerceAtLeast(0L)
    }

    private fun percentOf(amountCents: Long, percent: Double): Long {
        if (amountCents <= 0L || !percent.isFinite() || percent <= 0.0) return 0L
        return BigDecimal.valueOf(amountCents)
            .multiply(BigDecimal.valueOf(percent))
            .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
            .min(BigDecimal.valueOf(Long.MAX_VALUE))
            .toLong()
    }

    private fun addCapped(a: Long, b: Long): Long = a + minOf(b, Long.MAX_VALUE - a)

    /**
     * 学生模式：结合本月固定生活费与当前已支出，计算剩余额度与日均可用。
     */
    fun calculateStudentStatus(
        allowanceCents: Long,
        spentCents: Long,
        targetYearMonth: YearMonth,
        today: LocalDate = LocalDate.now(DateRange.zoneId)
    ): StudentBudgetStatus {
        val safeAllowance = allowanceCents.coerceAtLeast(0L)
        val remaining = safeAllowance - spentCents
        val totalDaysInMonth = targetYearMonth.lengthOfMonth()
        val currentYm = YearMonth.from(today)
        val remainingDays = when {
            targetYearMonth == currentYm -> (totalDaysInMonth - today.dayOfMonth + 1).coerceAtLeast(1)
            targetYearMonth.isAfter(currentYm) -> totalDaysInMonth
            else -> 0
        }
        val daily = if (remaining > 0L && remainingDays > 0) remaining / remainingDays else 0L
        return StudentBudgetStatus(
            allowanceCents = safeAllowance,
            spentCents = spentCents,
            remainingCents = remaining,
            remainingDays = remainingDays,
            dailyAvailableCents = daily
        )
    }
}
