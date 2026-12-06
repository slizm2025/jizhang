package com.example.jizhang.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.jizhang.R
import com.example.jizhang.ui.theme.adaptIconTint

data class AccountIconEntry(
    val key: String,
    val label: String,
    @DrawableRes val resId: Int,
    val bgTint: Color,
    val defaultColorArgb: Int
)

object AccountIconCatalog {
    private val bgMint = Color(0xFFECF6F0)
    private val bgSky = Color(0xFFEDF5FB)
    private val bgWarm = Color(0xFFFAF3E8)
    private val bgCoral = Color(0xFFFDF0EE)
    private val bgCream = Color(0xFFF7F4EE)
    private val bgLavender = Color(0xFFF3F0FA)

    val allEntries: List<AccountIconEntry> = listOf(
        AccountIconEntry("acct:wechat", "微信", R.drawable.ic_acct_wechat, bgMint, 0xFF34875B.toInt()),
        AccountIconEntry("acct:alipay", "支付宝", R.drawable.ic_acct_alipay, bgSky, 0xFF4A86B8.toInt()),
        AccountIconEntry("acct:cash", "现金", R.drawable.ic_acct_cash, bgWarm, 0xFFC98A32.toInt()),
        AccountIconEntry("acct:bank_card", "茶绿卡", R.drawable.ic_acct_bank_card, bgMint, 0xFF266A46.toInt()),
        AccountIconEntry("acct:bank_card_coral", "绯红卡", R.drawable.ic_acct_bank_card_coral, bgCoral, 0xFFC85549.toInt()),
        AccountIconEntry("acct:bank_card_teal", "黛青卡", R.drawable.ic_acct_bank_card_teal, bgSky, 0xFF3B6B6B.toInt()),
        AccountIconEntry("acct:bank_card_amber", "琥珀卡", R.drawable.ic_acct_bank_card_amber, bgWarm, 0xFFC98A32.toInt()),
        AccountIconEntry("acct:bank_card_violet", "丁香卡", R.drawable.ic_acct_bank_card_violet, bgLavender, 0xFF7A6B9E.toInt()),
        AccountIconEntry("acct:vault", "定期金库", R.drawable.ic_acct_vault, bgMint, 0xFF3C7A72.toInt()),
        AccountIconEntry("acct:invest", "理财基金", R.drawable.ic_acct_invest, bgWarm, 0xFF4F9A66.toInt()),
        AccountIconEntry("acct:campus_card", "校园交通", R.drawable.ic_acct_campus_card, bgCream, 0xFF549CA8.toInt()),
        AccountIconEntry("acct:e_wallet", "电子钱包", R.drawable.ic_acct_e_wallet, bgMint, 0xFF34875B.toInt()),
        AccountIconEntry("acct:gift_card", "购物卡", R.drawable.ic_acct_gift_card, bgCoral, 0xFFC85549.toInt()),
        AccountIconEntry("acct:savings", "存钱罐", R.drawable.ic_art_savings, bgWarm, 0xFFC98A32.toInt()),
        AccountIconEntry("acct:income", "钱袋", R.drawable.ic_art_income, bgMint, 0xFF266A46.toInt()),
        AccountIconEntry("acct:wallet", "钱包", R.drawable.ic_nav_accounts, bgMint, 0xFF266A46.toInt())
    )

    private val byKey: Map<String, AccountIconEntry> = allEntries.associateBy { it.key }

    val defaultEntry: AccountIconEntry = allEntries.first { it.key == "acct:e_wallet" }

    fun resolve(iconKey: String?, accountName: String? = null): AccountIconEntry {
        val trimmed = iconKey?.trim().orEmpty()
        byKey[trimmed]?.let { return it }
        val name = accountName?.trim().orEmpty()
        return when {
            name.contains("微信") -> byKey.getValue("acct:wechat")
            name.contains("支付") || name.contains("余额宝") -> byKey.getValue("acct:alipay")
            name.contains("银行") || name.contains("储蓄") || name.contains("工资") || name.contains("卡") ->
                if (name.contains("校园") || name.contains("饭") || name.contains("公交") || name.contains("交通")) {
                    byKey.getValue("acct:campus_card")
                } else if (name.contains("购物") || name.contains("礼品")) {
                    byKey.getValue("acct:gift_card")
                } else {
                    byKey.getValue("acct:bank_card")
                }
            name.contains("现金") -> byKey.getValue("acct:cash")
            name.contains("理财") || name.contains("基金") || name.contains("股") -> byKey.getValue("acct:invest")
            name.contains("定期") || name.contains("金库") || name.contains("存") -> byKey.getValue("acct:vault")
            else -> defaultEntry
        }
    }

    /**
     * 找出账户列表中被多个账户共用的图标 key（例如多张银行卡），用于未选中态叠加首字角标区分。
     */
    fun duplicateIconKeys(accounts: List<Pair<String?, String?>>): Set<String> {
        return accounts
            .groupingBy { (icon, name) -> resolve(icon, name).key }
            .eachCount()
            .filterValues { it > 1 }
            .keys
    }

    /**
     * 提取重复图标角标展示的单个首字符（忽略前后空白）。
     */
    fun badgeInitial(accountName: String?): String? {
        return accountName?.trim()?.firstOrNull()?.toString()
    }
}

@Composable
fun AccountAvatar(
    icon: String?,
    name: String? = null,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    val entry = AccountIconCatalog.resolve(icon, name)
    val radius = (size.value * 0.30f).dp
    val resolvedBg = adaptIconTint(entry.bgTint)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(radius))
            .background(resolvedBg),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = entry.resId),
            contentDescription = name ?: entry.label,
            modifier = Modifier
                .fillMaxSize()
                .padding((size.value * 0.12f).dp),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
fun AccountInlineIcon(
    icon: String?,
    name: String? = null,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    val entry = AccountIconCatalog.resolve(icon, name)
    Image(
        painter = painterResource(id = entry.resId),
        contentDescription = name ?: entry.label,
        modifier = modifier.size(size),
        contentScale = ContentScale.Fit
    )
}
