package com.example.jizhang.ui.common

import com.example.jizhang.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CategoryVisualsTest {

    @Test
    fun primaryCategoriesResolveTo3dClayIcons() {
        val cases = listOf(
            Triple("餐饮", "🍜", "art:food"),
            Triple("日常", "📋", "art:daily"),
            Triple("购物", "🛍️", "art:shopping"),
            Triple("美妆", "💐", "art:beauty_primary"),
            Triple("通讯", "📱", "art:telecom"),
            Triple("会员租用", "👑", "art:membership_primary"),
            Triple("存小荷包", "🪙", "art:savings"),
            Triple("交通", "🚗", "art:transport"),
            Triple("居住", "🏠", "art:housing"),
            Triple("医疗", "🏥", "art:medical"),
            Triple("娱乐", "🎮", "art:entertainment"),
            Triple("人情", "🎁", "art:gift"),
            Triple("学习", "📚", "art:study"),
            Triple("旅游", "🗺️", "art:travel_primary")
        )

        for ((name, legacyEmoji, expectedKey) in cases) {
            val resolved = CuteIconCatalog.resolveCategoryIcon(
                iconField = legacyEmoji,
                categoryName = name,
                parentCategoryName = null
            )
            assertEquals("Mismatch for primary '$name'", expectedKey, resolved.key)
        }
    }

    @Test
    fun allSubCategoriesAndAliasesUpgradeFromLegacyEmojis() {
        val cases = listOf(
            // 餐饮
            listOf("早餐", "餐饮", "🥐", "art:breakfast"),
            listOf("午餐", "餐饮", "🍱", "art:lunch"),
            listOf("晚餐", "餐饮", "🍲", "art:dinner"),
            listOf("水果", "餐饮", "🍎", "art:fruit_snack"),
            listOf("甜品", "餐饮", "🍰", "art:bread_dessert"),
            listOf("零食", "餐饮", "🍪", "art:snack"),
            listOf("牛奶", "餐饮", "🥛", "art:milk"),
            listOf("饮料", "餐饮", "🧃", "art:drinks"),
            listOf("外卖", "餐饮", "🛵", "art:delivery"),
            listOf("食材", "餐饮", "🥦", "art:groceries"),
            // 日常
            listOf("洗澡", "日常", "🚿", "art:shower"),
            listOf("洗衣机", "日常", "🧺", "art:laundry"),
            listOf("电费", "日常", "⚡", "art:electric"),
            // 购物
            listOf("鞋服", "购物", "👕", "art:clothes"),
            listOf("美妆", "购物", "💄", "art:beauty"),
            listOf("日用品", "购物", "🧴", "art:daily_goods"),
            listOf("鲜花", "购物", "💐", "art:plant"),
            listOf("数码", "购物", "📱", "art:digital"),
            listOf("家电", "购物", "📺", "art:appliance"),
            listOf("家具", "购物", "🛋️", "art:furniture"),
            // 美妆
            listOf("洗护", "美妆", "🧼", "art:daily_goods"),
            listOf("化妆品", "美妆", "💄", "art:beauty"),
            // 通讯
            listOf("宽带", "通讯", "📶", "art:broadband"),
            listOf("话费", "通讯", "📞", "art:broadband"),
            // 交通
            listOf("地铁公交", "交通", "🚇", "art:subway"),
            listOf("大巴", "交通", "🚌", "art:bus"),
            listOf("打车", "交通", "🚕", "art:taxi"),
            listOf("机票", "交通", "✈️", "art:flight"),
            listOf("共享单车", "交通", "🚲", "art:bike"),
            listOf("火车", "交通", "🚄", "art:train"),
            // 居住
            listOf("酒店住宿", "居住", "🏨", "art:hotel"),
            // 医疗
            listOf("门诊", "医疗", "🩺", "art:clinic"),
            listOf("住院", "医疗", "🛏️", "art:hospital"),
            listOf("药品", "医疗", "💊", "art:medicine"),
            listOf("体检", "医疗", "📋", "art:checkup"),
            // 娱乐
            listOf("电影", "娱乐", "🎬", "art:movie"),
            listOf("约会", "娱乐", "💕", "art:dating"),
            listOf("游戏", "娱乐", "🎮", "art:game"),
            listOf("演出", "娱乐", "🎟️", "art:show"),
            listOf("旅游", "娱乐", "🏖️", "art:travel"),
            listOf("运动健身", "娱乐", "🏋️", "art:fitness"),
            // 人情
            listOf("红包", "人情", "🧧", "art:redpacket"),
            listOf("捐款", "人情", "❤️", "art:donation"),
            listOf("礼物", "人情", "🎁", "art:gift_box"),
            listOf("请客", "人情", "🍻", "art:treat"),
            // 学习
            listOf("书籍", "学习", "📖", "art:books"),
            listOf("课程", "学习", "🎓", "art:course"),
            listOf("考证", "学习", "📜", "art:cert"),
            listOf("软件工具", "学习", "💻", "art:software"),
            // 旅游
            listOf("酒店", "旅游", "🛏️", "art:hotel"),
            listOf("门票", "旅游", "🎫", "art:show"),
            listOf("纪念品", "旅游", "🏮", "art:souvenir")
        )

        for (c in cases) {
            val (name, parent, emoji, expectedKey) = c
            val resolved = CuteIconCatalog.resolveCategoryIcon(
                iconField = emoji,
                categoryName = name,
                parentCategoryName = parent
            )
            assertEquals("Mismatch for '$parent -> $name'", expectedKey, resolved.key)
        }
    }

    @Test
    fun newIconsHaveDistinctDrawableResourcesAndLegacyEmojisAlwaysUpgradeTo3dIcons() {
        assertEquals(R.drawable.ic_art_daily, CuteIconCatalog.findByKey("art:daily")?.resId)
        assertEquals(R.drawable.ic_art_beauty, CuteIconCatalog.findByKey("art:beauty_primary")?.resId)
        assertEquals(R.drawable.ic_art_membership, CuteIconCatalog.findByKey("art:membership_primary")?.resId)
        assertEquals(R.drawable.ic_art_savings, CuteIconCatalog.findByKey("art:savings")?.resId)
        assertEquals(R.drawable.ic_sub_milk, CuteIconCatalog.findByKey("art:milk")?.resId)
        assertEquals(R.drawable.ic_sub_snack, CuteIconCatalog.findByKey("art:snack")?.resId)
        assertEquals(R.drawable.ic_sub_shower, CuteIconCatalog.findByKey("art:shower")?.resId)
        assertEquals(R.drawable.ic_sub_laundry, CuteIconCatalog.findByKey("art:laundry")?.resId)
        assertEquals(R.drawable.ic_sub_bus, CuteIconCatalog.findByKey("art:bus")?.resId)
        assertEquals(R.drawable.ic_sub_hospital, CuteIconCatalog.findByKey("art:hospital")?.resId)
        assertEquals(R.drawable.ic_sub_donation, CuteIconCatalog.findByKey("art:donation")?.resId)
        assertEquals(R.drawable.ic_sub_souvenir, CuteIconCatalog.findByKey("art:souvenir")?.resId)
        assertEquals(R.drawable.ic_durable_phone, CuteIconCatalog.findByKey("art:telecom")?.resId)
        assertEquals(R.drawable.ic_art_ledger_travel, CuteIconCatalog.findByKey("art:travel_primary")?.resId)

        // Emoji tab is removed; any legacy emoji resolves to a 3D clay icon or default fallback
        assertFalse("Emoji" in CuteIconCatalog.groups)
        assertEquals("art:food", CuteIconCatalog.resolveCategoryIcon("🚀", "餐饮", null).key)
        assertEquals("art:other", CuteIconCatalog.resolveCategoryIcon("🚀", "未知一级", null).key)
        assertEquals("art:misc", CuteIconCatalog.resolveCategoryIcon("🚀", "未知二级", "餐饮").key)
        assertEquals("art:ledger_daily", CuteIconCatalog.resolveLedgerIcon("🚀", "自定义账本").key)
    }
}
