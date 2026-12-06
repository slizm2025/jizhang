package com.example.jizhang.data.preset

import com.example.jizhang.data.db.entity.AccountEntity

object PresetAccounts {
    fun getDefaultAccounts(now: Long = System.currentTimeMillis()): List<AccountEntity> = listOf(
        AccountEntity(
            name = "微信",
            icon = "acct:wechat",
            colorArgb = 0xFF34875B.toInt(),
            initialBalanceCents = 0L,
            includeInTotal = true,
            archived = false,
            sortOrder = 0,
            createdAt = now
        ),
        AccountEntity(
            name = "支付宝",
            icon = "acct:alipay",
            colorArgb = 0xFF4A86B8.toInt(),
            initialBalanceCents = 0L,
            includeInTotal = true,
            archived = false,
            sortOrder = 1,
            createdAt = now
        ),
        AccountEntity(
            name = "银行卡",
            icon = "acct:bank_card",
            colorArgb = 0xFF266A46.toInt(),
            initialBalanceCents = 0L,
            includeInTotal = true,
            archived = false,
            sortOrder = 2,
            createdAt = now
        ),
        AccountEntity(
            name = "现金",
            icon = "acct:cash",
            colorArgb = 0xFFC98A32.toInt(),
            initialBalanceCents = 0L,
            includeInTotal = true,
            archived = false,
            sortOrder = 3,
            createdAt = now
        )
    )
}
