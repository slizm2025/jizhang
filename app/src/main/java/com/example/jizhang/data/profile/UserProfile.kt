package com.example.jizhang.data.profile

import kotlinx.serialization.Serializable

@Serializable
enum class UserIdentityMode {
    UNSET,
    STUDENT,
    CAREER
}

/**
 * 用户身份与收入规划配置（持久化在 DataStore，不影响数据库 schema 与历史备份兼容）
 */
@Serializable
data class UserProfile(
    val mode: UserIdentityMode = UserIdentityMode.UNSET,
    // 学生模式：每月固定生活费
    val monthlyAllowanceCents: Long = 2000_00L,
    val allowanceDayOfMonth: Int = 1,
    // 职场模式：税前工资与五险一金/个税/其他扣除
    val grossSalaryCents: Long = 10000_00L,
    val socialSecurityBaseCents: Long = 0L, // 0 表示按税前月薪作为缴费基数
    val pensionRatePercent: Double = 8.0,
    val medicalRatePercent: Double = 2.0,
    val medicalExtraCents: Long = 3_00L,
    val unemploymentRatePercent: Double = 0.5,
    val housingFundRatePercent: Double = 7.0,
    val specialAdditionalDeductionCents: Long = 0L,
    val otherDeductionCents: Long = 0L,
    val salaryDayOfMonth: Int = 10,
    val lastAutoRecordedYm: Int = 0,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val defaultIncomeAccountId: Long? = null
)
