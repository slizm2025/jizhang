package com.example.jizhang.data.preset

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
    // 默认初始账本（与 CuteIconCatalog 中的自定义可爱图标一一对应）
    fun getDefaultLedgers(): List<LedgerEntity> {
        val now = System.currentTimeMillis()
        return listOf(
            LedgerEntity(name = "日常", icon = "art:ledger_daily", colorArgb = 0xFF266A46.toInt(), archived = false, sortOrder = 0, createdAt = now),
            LedgerEntity(name = "装修", icon = "art:ledger_renovation", colorArgb = 0xFFC98A32.toInt(), archived = false, sortOrder = 1, createdAt = now),
            LedgerEntity(name = "旅行", icon = "art:ledger_travel", colorArgb = 0xFF3C7A72.toInt(), archived = false, sortOrder = 2, createdAt = now)
        )
    }

    // 默认预置标签
    fun getDefaultTags(): List<TagEntity> {
        val now = System.currentTimeMillis()
        val tagNames = listOf("报销中", "已报销", "借出", "借入", "可省", "大额")
        val colors = listOf(
            0xFFC85549.toInt(),
            0xFF266A46.toInt(),
            0xFF736694.toInt(),
            0xFF3C7A72.toInt(),
            0xFFC98A32.toInt(),
            0xFFCC7183.toInt()
        )
        return tagNames.mapIndexed { index, name ->
            TagEntity(name = name, colorArgb = colors[index % colors.size], sortOrder = index, createdAt = now)
        }
    }

    // 12 个支出一级 + 全场景简约可爱二级分类；1 个收入一级 + 常用收入二级分类
    val presetExpenseCategories = listOf(
        PresetPrimaryCategory(
            name = "餐饮",
            icon = "art:food",
            colorArgb = 0xFFE39F42.toInt(),
            type = 0,
            sortOrder = 0,
            subCategories = listOf(
                PresetSubCategory("早餐", "art:breakfast"),
                PresetSubCategory("午餐", "art:lunch"),
                PresetSubCategory("晚餐", "art:dinner"),
                PresetSubCategory("外卖", "art:delivery"),
                PresetSubCategory("咖啡奶茶", "art:coffee_tea"),
                PresetSubCategory("下午茶", "art:afternoon_tea"),
                PresetSubCategory("水果零食", "art:fruit_snack"),
                PresetSubCategory("夜宵烧烤", "art:bbq_night"),
                PresetSubCategory("火锅聚餐", "art:hotpot"),
                PresetSubCategory("面包甜点", "art:bread_dessert"),
                PresetSubCategory("烟酒饮料", "art:drinks"),
                PresetSubCategory("食材", "art:groceries")
            )
        ),
        PresetPrimaryCategory(
            name = "交通",
            icon = "art:transport",
            colorArgb = 0xFF449086.toInt(),
            type = 0,
            sortOrder = 1,
            subCategories = listOf(
                PresetSubCategory("地铁公交", "art:subway"),
                PresetSubCategory("打车", "art:taxi"),
                PresetSubCategory("加油", "art:fuel"),
                PresetSubCategory("新能源充电", "art:ev_charge"),
                PresetSubCategory("停车", "art:parking"),
                PresetSubCategory("高速过路", "art:toll"),
                PresetSubCategory("火车高铁", "art:train"),
                PresetSubCategory("机票", "art:flight"),
                PresetSubCategory("共享单车", "art:bike"),
                PresetSubCategory("住宿酒店", "art:hotel")
            )
        ),
        PresetPrimaryCategory(
            name = "购物",
            icon = "art:shopping",
            colorArgb = 0xFFDC685B.toInt(),
            type = 0,
            sortOrder = 2,
            subCategories = listOf(
                PresetSubCategory("日用品", "art:daily_goods"),
                PresetSubCategory("服饰", "art:clothes"),
                PresetSubCategory("鞋包配饰", "art:shoes_bag"),
                PresetSubCategory("数码", "art:digital"),
                PresetSubCategory("家电", "art:appliance"),
                PresetSubCategory("家具", "art:furniture"),
                PresetSubCategory("美妆护肤", "art:beauty"),
                PresetSubCategory("理发美容", "art:haircut"),
                PresetSubCategory("快递寄件", "art:express")
            )
        ),
        PresetPrimaryCategory(
            name = "居住",
            icon = "art:housing",
            colorArgb = 0xFF347D55.toInt(),
            type = 0,
            sortOrder = 3,
            subCategories = listOf(
                PresetSubCategory("房租", "art:rent"),
                PresetSubCategory("房贷", "art:mortgage"),
                PresetSubCategory("水费", "art:water"),
                PresetSubCategory("电费", "art:electric"),
                PresetSubCategory("燃气", "art:gas"),
                PresetSubCategory("物业", "art:property"),
                PresetSubCategory("宽带话费", "art:broadband"),
                PresetSubCategory("家政保洁", "art:housekeeping"),
                PresetSubCategory("绿植花艺", "art:plant")
            )
        ),
        PresetPrimaryCategory(
            name = "医疗",
            icon = "art:medical",
            colorArgb = 0xFFD45D51.toInt(),
            type = 0,
            sortOrder = 4,
            subCategories = listOf(
                PresetSubCategory("门诊", "art:clinic"),
                PresetSubCategory("药品", "art:medicine"),
                PresetSubCategory("体检", "art:checkup"),
                PresetSubCategory("牙科", "art:dental"),
                PresetSubCategory("保险", "art:insurance"),
                PresetSubCategory("眼镜护理", "art:glasses")
            )
        ),
        PresetPrimaryCategory(
            name = "娱乐",
            icon = "art:entertainment",
            colorArgb = 0xFF8B78B5.toInt(),
            type = 0,
            sortOrder = 5,
            subCategories = listOf(
                PresetSubCategory("电影", "art:movie"),
                PresetSubCategory("游戏", "art:game"),
                PresetSubCategory("演出", "art:show"),
                PresetSubCategory("旅游", "art:travel"),
                PresetSubCategory("运动健身", "art:fitness"),
                PresetSubCategory("订阅会员", "art:membership"),
                PresetSubCategory("K歌聚会", "art:ktv"),
                PresetSubCategory("摄影爱好", "art:camera")
            )
        ),
        PresetPrimaryCategory(
            name = "人情",
            icon = "art:gift",
            colorArgb = 0xFFE58B9A.toInt(),
            type = 0,
            sortOrder = 6,
            subCategories = listOf(
                PresetSubCategory("红包", "art:redpacket"),
                PresetSubCategory("礼物", "art:gift_box"),
                PresetSubCategory("请客", "art:treat"),
                PresetSubCategory("孝敬父母", "art:parents"),
                PresetSubCategory("恋爱约会", "art:dating"),
                PresetSubCategory("随礼婚礼", "art:wedding")
            )
        ),
        PresetPrimaryCategory(
            name = "学习",
            icon = "art:study",
            colorArgb = 0xFF5C99C7.toInt(),
            type = 0,
            sortOrder = 7,
            subCategories = listOf(
                PresetSubCategory("书籍", "art:books"),
                PresetSubCategory("课程", "art:course"),
                PresetSubCategory("考证", "art:cert"),
                PresetSubCategory("软件工具", "art:software"),
                PresetSubCategory("文具办公", "art:stationery"),
                PresetSubCategory("打印复印", "art:print")
            )
        ),
        PresetPrimaryCategory(
            name = "宠物",
            icon = "art:pet",
            colorArgb = 0xFF8D6E63.toInt(),
            type = 0,
            sortOrder = 8,
            subCategories = listOf(
                PresetSubCategory("粮食用品", "art:pet_food"),
                PresetSubCategory("医疗", "art:pet_med"),
                PresetSubCategory("美容", "art:pet_groom")
            )
        ),
        PresetPrimaryCategory(
            name = "育儿",
            icon = "art:baby",
            colorArgb = 0xFFE3A346.toInt(),
            type = 0,
            sortOrder = 9,
            subCategories = listOf(
                PresetSubCategory("奶粉尿布", "art:baby_milk"),
                PresetSubCategory("教育", "art:baby_edu"),
                PresetSubCategory("玩具", "art:baby_toy"),
                PresetSubCategory("衣物", "art:baby_clothes")
            )
        ),
        PresetPrimaryCategory(
            name = "汽车",
            icon = "art:car",
            colorArgb = 0xFF64766C.toInt(),
            type = 0,
            sortOrder = 10,
            subCategories = listOf(
                PresetSubCategory("保养", "art:car_maint"),
                PresetSubCategory("维修", "art:car_repair"),
                PresetSubCategory("洗车", "art:car_wash"),
                PresetSubCategory("保险", "art:insurance"),
                PresetSubCategory("违章", "art:car_fine")
            )
        ),
        PresetPrimaryCategory(
            name = "AI",
            icon = "art:ai",
            colorArgb = 0xFF3C7A72.toInt(),
            type = 0,
            sortOrder = 11,
            subCategories = listOf(
                PresetSubCategory("Gemini", "art:ai_gemini"),
                PresetSubCategory("DeepSeek", "art:ai_deepseek"),
                PresetSubCategory("Claude", "art:ai_claude"),
                PresetSubCategory("GPT", "art:ai_gpt"),
                PresetSubCategory("中转站", "art:ai_relay"),
                PresetSubCategory("Grok", "art:ai_grok"),
                PresetSubCategory("AI编程", "art:ai_cursor"),
                PresetSubCategory("AI绘图", "art:ai_drawing")
            )
        ),
        PresetPrimaryCategory(
            name = "VPS",
            icon = "art:vps",
            colorArgb = 0xFF549CA8.toInt(),
            type = 0,
            sortOrder = 12,
            subCategories = listOf(
                PresetSubCategory("云主机", "art:vps_cloud"),
                PresetSubCategory("NAT", "art:vps_nat"),
                PresetSubCategory("域名", "art:vps_domain"),
                PresetSubCategory("CDN流量", "art:vps_cdn"),
                PresetSubCategory("云存储", "art:vps_storage"),
                PresetSubCategory("节点专线", "art:vps_proxy"),
                PresetSubCategory("数据库", "art:vps_db"),
                PresetSubCategory("安全证书", "art:vps_ssl")
            )
        ),
        PresetPrimaryCategory(
            name = "其他",
            icon = "art:other",
            colorArgb = 0xFF9EAEA5.toInt(),
            type = 0,
            sortOrder = 13,
            subCategories = listOf(
                PresetSubCategory("其他支出", "art:misc")
            )
        )
    )

    val presetIncomeCategories = listOf(
        PresetPrimaryCategory(
            name = "收入",
            icon = "art:income",
            colorArgb = 0xFF266A46.toInt(),
            type = 1,
            sortOrder = 0,
            subCategories = listOf(
                PresetSubCategory("工资", "art:salary"),
                PresetSubCategory("生活费", "art:allowance"),
                PresetSubCategory("奖金", "art:bonus"),
                PresetSubCategory("兼职", "art:parttime"),
                PresetSubCategory("奖学金", "art:scholarship"),
                PresetSubCategory("投资收益", "art:invest"),
                PresetSubCategory("报销回款", "art:reimburse"),
                PresetSubCategory("红包收入", "art:redpacket_in"),
                PresetSubCategory("退款", "art:refund"),
                PresetSubCategory("其他收入", "art:misc")
            )
        )
    )
}
