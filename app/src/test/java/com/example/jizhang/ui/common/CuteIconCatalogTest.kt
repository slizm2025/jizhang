package com.example.jizhang.ui.common

import com.example.jizhang.data.preset.PresetCategories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CuteIconCatalogTest {

    @Test
    fun allEntries_haveUniqueKeysAndValidGroups() {
        val keys = CuteIconCatalog.allEntries.map { it.key }
        assertEquals("CuteIconCatalog keys must be unique", keys.size, keys.toSet().size)
        assertTrue("Expected at least 100 cute icons", CuteIconCatalog.allEntries.size >= 100)

        val validGroups = CuteIconCatalog.groups.toSet()
        for (entry in CuteIconCatalog.allEntries) {
            assertTrue("Key ${entry.key} must start with art:", entry.key.startsWith(CuteIconCatalog.KEY_PREFIX))
            assertTrue("Group ${entry.group} must exist in groups", entry.group in validGroups)
            assertTrue("Label for ${entry.key} must not be blank", entry.label.isNotBlank())
        }
    }

    @Test
    fun presetCategoriesAndLedgers_allResolveToExactCatalogEntries() {
        for (ledger in PresetCategories.getDefaultLedgers()) {
            val entry = CuteIconCatalog.findByKey(ledger.icon)
            assertNotNull("Ledger ${ledger.name} icon ${ledger.icon} missing in catalog", entry)
            assertEquals(ledger.icon, CuteIconCatalog.resolveLedgerIcon(ledger.icon, ledger.name).key)
        }

        val allPresets = PresetCategories.presetExpenseCategories + PresetCategories.presetIncomeCategories
        for (primary in allPresets) {
            val primaryEntry = CuteIconCatalog.findByKey(primary.icon)
            assertNotNull("Primary ${primary.name} icon ${primary.icon} missing in catalog", primaryEntry)
            assertEquals(
                primary.icon,
                CuteIconCatalog.resolveCategoryIcon(primary.icon, primary.name).key
            )

            for (sub in primary.subCategories) {
                val subEntry = CuteIconCatalog.findByKey(sub.icon)
                assertNotNull("Sub ${primary.name}/${sub.name} icon ${sub.icon} missing in catalog", subEntry)
                assertEquals(
                    sub.icon,
                    CuteIconCatalog.resolveCategoryIcon(sub.icon, sub.name, primary.name).key
                )
            }
        }
    }

    @Test
    fun explicitArtKey_takesPriorityOverCategoryName_forPickerConsistency() {
        // 用户在图标选择器里给「早餐」显式选了「咖啡奶茶」图标时，必须严格展示所选图标
        val resolved = CuteIconCatalog.resolveCategoryIcon(
            iconField = "art:coffee_tea",
            categoryName = "早餐",
            parentCategoryName = "餐饮"
        )
        assertEquals("art:coffee_tea", resolved.key)

        // 用户给自定义账本显式选了旅行账本图标
        val ledgerResolved = CuteIconCatalog.resolveLedgerIcon(
            iconField = "art:ledger_travel",
            ledgerName = "日常"
        )
        assertEquals("art:ledger_travel", ledgerResolved.key)
    }

    @Test
    fun legacyEmojiDatabase_resolvesContextuallyAndFallsBackGracefully() {
        // 历史数据库中二级分类统一存父级 Emoji，如 "🍜"
        assertEquals(
            "art:breakfast",
            CuteIconCatalog.resolveCategoryIcon("🍜", "早餐", "餐饮").key
        )
        assertEquals(
            "art:pet_med",
            CuteIconCatalog.resolveCategoryIcon("🐾", "医疗", "宠物").key
        )
        assertEquals(
            "art:medical",
            CuteIconCatalog.resolveCategoryIcon("🏥", "医疗", null).key
        )
        assertEquals(
            "art:coffee_tea",
            CuteIconCatalog.resolveCategoryIcon("🍜", "瑞幸拿铁", "餐饮").key
        )
        // 兼容真机旧库里的 🛒 / 💊 / 🔧 预置 Emoji
        assertEquals(
            "art:shopping",
            CuteIconCatalog.resolveCategoryIcon("🛒", "购物", null).key
        )
        assertEquals(
            "art:clothes",
            CuteIconCatalog.resolveCategoryIcon("🛒", "服饰", "购物").key
        )
        assertEquals(
            "art:clinic",
            CuteIconCatalog.resolveCategoryIcon("💊", "门诊", "医疗").key
        )
        assertEquals(
            "art:car_maint",
            CuteIconCatalog.resolveCategoryIcon("🔧", "保养", "汽车").key
        )
        assertEquals(
            "art:ledger_daily",
            CuteIconCatalog.resolveLedgerIcon("📖", "日常").key
        )

        // 已去除旧版 Emoji 图标：任意旧 Emoji 均自动升级为对应 3D 图标或默认兜底 3D 图标
        assertEquals(
            "art:breakfast",
            CuteIconCatalog.resolveCategoryIcon("🥑", "早餐", "餐饮").key
        )
        assertEquals(
            "art:misc",
            CuteIconCatalog.resolveCategoryIcon("🌟", "我的神秘愿望", "其他").key
        )
        assertEquals(
            "art:other",
            CuteIconCatalog.resolveCategoryIcon("🌟", "我的神秘愿望", null).key
        )
    }
}
