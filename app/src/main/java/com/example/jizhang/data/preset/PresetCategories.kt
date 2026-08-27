package com.example.jizhang.data.preset

import android.graphics.Color
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.TagEntity

data class PresetSubCategory(
    val name: String,
    val icon: String
)

data class PresetPrimaryCategory(
    val name: String,
    val icon: String,
    val colorArgb: Int,
    val type: Int,
    val sortOrder: Int,
    val subCategories: List<PresetSubCategory>
)

object PresetCategories {
    // 默认初始账本
    fun getDefaultLedgers(): List<LedgerEntity> {
        val now = System.currentTimeMillis()
        return listOf(
            LedgerEntity(name = "日常", icon = "📖", colorArgb = 0xFF4CAF50.toInt(), archived = false, sortOrder = 0, createdAt = now),
            LedgerEntity(name = "装修", icon = "🔨", colorArgb = 0xFFFF9800.toInt(), archived = false, sortOrder = 1, createdAt = now),
            LedgerEntity(name = "旅行", icon = "✈️", colorArgb = 0xFF2196F3.toInt(), archived = false, sortOrder = 2, createdAt = now)
        )
    }

    // 默认预置标签
    fun getDefaultTags(): List<TagEntity> {
        val now = System.currentTimeMillis()
        val tagNames = listOf("报销中", "已报销", "借出", "借入", "可省", "大额")
        val colors = listOf(
            0xFFFF5722.toInt(),
            0xFF4CAF50.toInt(),
            0xFF9C27B0.toInt(),
            0xFF3F51B5.toInt(),
            0xFFFF9800.toInt(),
            0xFFE91E63.toInt()
        )
        return tagNames.mapIndexed { index, name ->
            TagEntity(name = name, colorArgb = colors[index % colors.size], sortOrder = index, createdAt = now)
        }
    }

    // 12 个支出一级 + 二级（均配备贴合语义的精美 Emoji 图标）；1 个收入一级 + 二级
    val presetExpenseCategories = listOf(
        PresetPrimaryCategory(
            name = "餐饮",
            icon = "🍜",
            colorArgb = 0xFFFF7043.toInt(),
            type = 0,
            sortOrder = 0,
            subCategories = listOf(
                PresetSubCategory("早餐", "🥐"),
                PresetSubCategory("午餐", "🍱"),
                PresetSubCategory("晚餐", "🍲"),
                PresetSubCategory("外卖", "🛵"),
                PresetSubCategory("下午茶", "☕"),
                PresetSubCategory("烟酒饮料", "🧃"),
                PresetSubCategory("食材", "🥦")
            )
        ),
        PresetPrimaryCategory(
            name = "交通",
            icon = "🚗",
            colorArgb = 0xFF42A5F5.toInt(),
            type = 0,
            sortOrder = 1,
            subCategories = listOf(
                PresetSubCategory("地铁公交", "🚇"),
                PresetSubCategory("打车", "🚕"),
                PresetSubCategory("加油", "⛽"),
                PresetSubCategory("停车", "🅿️"),
                PresetSubCategory("高速过路", "🛣️"),
                PresetSubCategory("火车", "🚄"),
                PresetSubCategory("机票", "✈️"),
                PresetSubCategory("共享单车", "🚲")
            )
        ),
        PresetPrimaryCategory(
            name = "购物",
            icon = "🛒",
            colorArgb = 0xFFAB47BC.toInt(),
            type = 0,
            sortOrder = 2,
            subCategories = listOf(
                PresetSubCategory("日用品", "🧴"),
                PresetSubCategory("服饰", "👔"),
                PresetSubCategory("数码", "📱"),
                PresetSubCategory("家电", "📺"),
                PresetSubCategory("家具", "🛋️"),
                PresetSubCategory("美妆", "💄")
            )
        ),
        PresetPrimaryCategory(
            name = "居住",
            icon = "🏠",
            colorArgb = 0xFF26A69A.toInt(),
            type = 0,
            sortOrder = 3,
            subCategories = listOf(
                PresetSubCategory("房租", "🔑"),
                PresetSubCategory("房贷", "🏦"),
                PresetSubCategory("水费", "💧"),
                PresetSubCategory("电费", "⚡"),
                PresetSubCategory("燃气", "🔥"),
                PresetSubCategory("物业", "🏢"),
                PresetSubCategory("宽带话费", "📶")
            )
        ),
        PresetPrimaryCategory(
            name = "医疗",
            icon = "💊",
            colorArgb = 0xFFEF5350.toInt(),
            type = 0,
            sortOrder = 4,
            subCategories = listOf(
                PresetSubCategory("门诊", "🩺"),
                PresetSubCategory("药品", "💊"),
                PresetSubCategory("体检", "📋"),
                PresetSubCategory("牙科", "🦷"),
                PresetSubCategory("保险", "🛡️")
            )
        ),
        PresetPrimaryCategory(
            name = "娱乐",
            icon = "🎮",
            colorArgb = 0xFFFFA726.toInt(),
            type = 0,
            sortOrder = 5,
            subCategories = listOf(
                PresetSubCategory("电影", "🎬"),
                PresetSubCategory("游戏", "🎮"),
                PresetSubCategory("演出", "🎟️"),
                PresetSubCategory("旅游", "🏖️"),
                PresetSubCategory("运动健身", "🏋️"),
                PresetSubCategory("订阅会员", "🎵")
            )
        ),
        PresetPrimaryCategory(
            name = "人情",
            icon = "🎁",
            colorArgb = 0xFFEC407A.toInt(),
            type = 0,
            sortOrder = 6,
            subCategories = listOf(
                PresetSubCategory("红包", "🧧"),
                PresetSubCategory("礼物", "🎁"),
                PresetSubCategory("请客", "🍻"),
                PresetSubCategory("孝敬父母", "💌")
            )
        ),
        PresetPrimaryCategory(
            name = "学习",
            icon = "📚",
            colorArgb = 0xFF5C6BC0.toInt(),
            type = 0,
            sortOrder = 7,
            subCategories = listOf(
                PresetSubCategory("书籍", "📖"),
                PresetSubCategory("课程", "🎓"),
                PresetSubCategory("考证", "📜"),
                PresetSubCategory("软件工具", "💻")
            )
        ),
        PresetPrimaryCategory(
            name = "宠物",
            icon = "🐾",
            colorArgb = 0xFF8D6E63.toInt(),
            type = 0,
            sortOrder = 8,
            subCategories = listOf(
                PresetSubCategory("粮食用品", "🥫"),
                PresetSubCategory("医疗", "🩺"),
                PresetSubCategory("美容", "✂️")
            )
        ),
        PresetPrimaryCategory(
            name = "育儿",
            icon = "👶",
            colorArgb = 0xFFFFCA28.toInt(),
            type = 0,
            sortOrder = 9,
            subCategories = listOf(
                PresetSubCategory("奶粉尿布", "🍼"),
                PresetSubCategory("教育", "🎨"),
                PresetSubCategory("玩具", "🧸"),
                PresetSubCategory("衣物", "👕")
            )
        ),
        PresetPrimaryCategory(
            name = "汽车",
            icon = "🔧",
            colorArgb = 0xFF78909C.toInt(),
            type = 0,
            sortOrder = 10,
            subCategories = listOf(
                PresetSubCategory("保养", "🛢️"),
                PresetSubCategory("维修", "🔧"),
                PresetSubCategory("保险", "📑"),
                PresetSubCategory("违章", "🎫")
            )
        ),
        PresetPrimaryCategory(
            name = "其他",
            icon = "📦",
            colorArgb = 0xFFBDBDBD.toInt(),
            type = 0,
            sortOrder = 11,
            subCategories = listOf(
                PresetSubCategory("其他支出", "🏷️")
            )
        )
    )

    val presetIncomeCategories = listOf(
        PresetPrimaryCategory(
            name = "收入",
            icon = "💰",
            colorArgb = 0xFF66BB6A.toInt(),
            type = 1,
            sortOrder = 0,
            subCategories = listOf(
                PresetSubCategory("工资", "💼"),
                PresetSubCategory("奖金", "🏆"),
                PresetSubCategory("兼职", "⏱️"),
                PresetSubCategory("投资收益", "📈"),
                PresetSubCategory("报销回款", "🧾"),
                PresetSubCategory("红包收入", "🧧"),
                PresetSubCategory("退款", "🔄"),
                PresetSubCategory("其他收入", "💵")
            )
        )
    )
}
