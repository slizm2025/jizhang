package com.example.jizhang.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jizhang.R

data class CuteIconEntry(
    val key: String,            // 存入数据库的标识，如 "art:breakfast"
    val label: String,          // 选择器中展示的简短中文语境名
    val group: String,          // 场景分组
    @DrawableRes val resId: Int,
    val bgTint: Color = Color(0xFFF3F6F4)
)

/**
 * 统一可爱图标注册中心（单一事实来源）：
 * - 图标选择器、分类编辑预览、首页流水、记一笔网格、分类管理、搜索、统计、预算、账本管理全部共用同一套映射；
 * - 100% 兼容历史数据库中存的 Emoji（优先认 "art:<key>"，否则按预置/日常语境名精准匹配可爱图标，最后平滑回退到用户自选 Emoji）。
 */
object CuteIconCatalog {
    const val KEY_PREFIX = "art:"

    private val bgWarm = Color(0xFFFAF3E8)
    private val bgMint = Color(0xFFECF6F0)
    private val bgSky = Color(0xFFEDF5FB)
    private val bgCoral = Color(0xFFFDF0EE)
    private val bgLav = Color(0xFFF3EFF9)
    private val bgCream = Color(0xFFF7F4EE)

    val allEntries: List<CuteIconEntry> = listOf(
        // ===== 饮食饮品 =====
        CuteIconEntry("art:food", "餐饮", "饮食", R.drawable.ic_art_food, bgWarm),
        CuteIconEntry("art:breakfast", "早餐", "饮食", R.drawable.ic_sub_breakfast, bgWarm),
        CuteIconEntry("art:lunch", "午餐", "饮食", R.drawable.ic_sub_lunch, bgMint),
        CuteIconEntry("art:dinner", "晚餐", "饮食", R.drawable.ic_sub_dinner, bgCoral),
        CuteIconEntry("art:delivery", "外卖", "饮食", R.drawable.ic_sub_delivery, bgWarm),
        CuteIconEntry("art:afternoon_tea", "下午茶", "饮食", R.drawable.ic_sub_afternoon_tea, bgCoral),
        CuteIconEntry("art:coffee_tea", "咖啡奶茶", "饮食", R.drawable.ic_sub_coffee_tea, bgWarm),
        CuteIconEntry("art:drinks", "烟酒饮料", "饮食", R.drawable.ic_sub_drinks, bgMint),
        CuteIconEntry("art:milk", "牛奶", "饮食", R.drawable.ic_sub_milk, bgSky),
        CuteIconEntry("art:groceries", "食材", "饮食", R.drawable.ic_sub_groceries, bgMint),
        CuteIconEntry("art:fruit_snack", "水果零食", "饮食", R.drawable.ic_sub_fruit_snack, bgCoral),
        CuteIconEntry("art:snack", "零食", "饮食", R.drawable.ic_sub_snack, bgWarm),
        CuteIconEntry("art:bbq_night", "夜宵烧烤", "饮食", R.drawable.ic_sub_bbq_night, bgCoral),
        CuteIconEntry("art:hotpot", "火锅聚餐", "饮食", R.drawable.ic_sub_hotpot, bgCoral),
        CuteIconEntry("art:bread_dessert", "面包甜点", "饮食", R.drawable.ic_sub_bread_dessert, bgCoral),

        // ===== 交通出行 =====
        CuteIconEntry("art:transport", "交通", "出行", R.drawable.ic_art_transport, bgMint),
        CuteIconEntry("art:subway", "地铁公交", "出行", R.drawable.ic_sub_subway, bgMint),
        CuteIconEntry("art:bus", "大巴", "出行", R.drawable.ic_sub_bus, bgMint),
        CuteIconEntry("art:taxi", "打车", "出行", R.drawable.ic_sub_taxi, bgWarm),
        CuteIconEntry("art:fuel", "加油", "出行", R.drawable.ic_sub_fuel, bgMint),
        CuteIconEntry("art:ev_charge", "充电", "出行", R.drawable.ic_sub_ev_charge, bgMint),
        CuteIconEntry("art:parking", "停车", "出行", R.drawable.ic_sub_parking, bgSky),
        CuteIconEntry("art:toll", "高速过路", "出行", R.drawable.ic_sub_toll, bgCream),
        CuteIconEntry("art:train", "火车高铁", "出行", R.drawable.ic_sub_train, bgSky),
        CuteIconEntry("art:flight", "机票", "出行", R.drawable.ic_sub_flight, bgSky),
        CuteIconEntry("art:bike", "共享单车", "出行", R.drawable.ic_sub_bike, bgMint),
        CuteIconEntry("art:hotel", "住宿酒店", "出行", R.drawable.ic_sub_hotel, bgMint),
        CuteIconEntry("art:travel_primary", "旅游出行", "出行", R.drawable.ic_art_ledger_travel, bgWarm),
        CuteIconEntry("art:souvenir", "纪念品", "出行", R.drawable.ic_sub_souvenir, bgWarm),

        // ===== 购物服饰 =====
        CuteIconEntry("art:shopping", "购物", "购物", R.drawable.ic_art_shopping, bgCoral),
        CuteIconEntry("art:daily_goods", "日用品", "购物", R.drawable.ic_sub_daily_goods, bgSky),
        CuteIconEntry("art:clothes", "服饰", "购物", R.drawable.ic_sub_clothes, bgCoral),
        CuteIconEntry("art:shoes_bag", "鞋包配饰", "购物", R.drawable.ic_sub_shoes_bag, bgCoral),
        CuteIconEntry("art:digital", "数码", "购物", R.drawable.ic_sub_digital, bgSky),
        CuteIconEntry("art:appliance", "家电", "购物", R.drawable.ic_sub_appliance, bgMint),
        CuteIconEntry("art:furniture", "家具", "购物", R.drawable.ic_sub_furniture, bgWarm),
        CuteIconEntry("art:beauty_primary", "美妆", "购物", R.drawable.ic_art_beauty, bgCoral),
        CuteIconEntry("art:beauty", "美妆护肤", "购物", R.drawable.ic_sub_beauty, bgCoral),
        CuteIconEntry("art:haircut", "理发美容", "购物", R.drawable.ic_sub_haircut, bgCoral),
        CuteIconEntry("art:express", "快递寄件", "购物", R.drawable.ic_sub_express, bgWarm),

        // ===== 居家生活 =====
        CuteIconEntry("art:housing", "居住", "居家", R.drawable.ic_art_housing, bgWarm),
        CuteIconEntry("art:daily", "日常", "居家", R.drawable.ic_art_daily, bgWarm),
        CuteIconEntry("art:shower", "洗澡", "居家", R.drawable.ic_sub_shower, bgSky),
        CuteIconEntry("art:laundry", "洗衣机", "居家", R.drawable.ic_sub_laundry, bgMint),
        CuteIconEntry("art:telecom", "通讯", "居家", R.drawable.ic_durable_phone, bgMint),
        CuteIconEntry("art:rent", "房租", "居家", R.drawable.ic_sub_rent, bgWarm),
        CuteIconEntry("art:mortgage", "房贷", "居家", R.drawable.ic_sub_mortgage, bgMint),
        CuteIconEntry("art:water", "水费", "居家", R.drawable.ic_sub_water, bgSky),
        CuteIconEntry("art:electric", "电费", "居家", R.drawable.ic_sub_electric, bgWarm),
        CuteIconEntry("art:gas", "燃气", "居家", R.drawable.ic_sub_gas, bgCoral),
        CuteIconEntry("art:property", "物业", "居家", R.drawable.ic_sub_property, bgCream),
        CuteIconEntry("art:broadband", "宽带话费", "居家", R.drawable.ic_sub_broadband, bgMint),
        CuteIconEntry("art:housekeeping", "家政保洁", "居家", R.drawable.ic_sub_housekeeping, bgWarm),
        CuteIconEntry("art:plant", "绿植花艺", "居家", R.drawable.ic_sub_plant, bgMint),

        // ===== 医疗健康 =====
        CuteIconEntry("art:medical", "医疗", "医疗", R.drawable.ic_art_medical, bgCoral),
        CuteIconEntry("art:clinic", "门诊", "医疗", R.drawable.ic_sub_clinic, bgMint),
        CuteIconEntry("art:hospital", "住院", "医疗", R.drawable.ic_sub_hospital, bgMint),
        CuteIconEntry("art:medicine", "药品", "医疗", R.drawable.ic_sub_medicine, bgCoral),
        CuteIconEntry("art:checkup", "体检", "医疗", R.drawable.ic_sub_checkup, bgCoral),
        CuteIconEntry("art:dental", "牙科", "医疗", R.drawable.ic_sub_dental, bgSky),
        CuteIconEntry("art:insurance", "保险", "医疗", R.drawable.ic_sub_insurance, bgMint),
        CuteIconEntry("art:glasses", "眼镜护理", "医疗", R.drawable.ic_sub_glasses, bgSky),

        // ===== 休闲娱乐 =====
        CuteIconEntry("art:entertainment", "娱乐", "娱乐", R.drawable.ic_art_entertainment, bgCoral),
        CuteIconEntry("art:movie", "电影", "娱乐", R.drawable.ic_sub_movie, bgCream),
        CuteIconEntry("art:game", "游戏", "娱乐", R.drawable.ic_sub_game, bgLav),
        CuteIconEntry("art:show", "演出", "娱乐", R.drawable.ic_sub_show, bgCoral),
        CuteIconEntry("art:travel", "旅游", "娱乐", R.drawable.ic_sub_travel, bgWarm),
        CuteIconEntry("art:fitness", "运动健身", "娱乐", R.drawable.ic_sub_fitness, bgMint),
        CuteIconEntry("art:membership_primary", "会员租用", "娱乐", R.drawable.ic_art_membership, bgMint),
        CuteIconEntry("art:membership", "订阅会员", "娱乐", R.drawable.ic_sub_membership, bgWarm),
        CuteIconEntry("art:ktv", "K歌聚会", "娱乐", R.drawable.ic_sub_ktv, bgLav),
        CuteIconEntry("art:camera", "摄影爱好", "娱乐", R.drawable.ic_sub_camera, bgMint),

        // ===== 人情社交 =====
        CuteIconEntry("art:gift", "人情", "社交", R.drawable.ic_art_gift, bgCoral),
        CuteIconEntry("art:redpacket", "红包", "社交", R.drawable.ic_sub_redpacket, bgCoral),
        CuteIconEntry("art:donation", "捐款", "社交", R.drawable.ic_sub_donation, bgCoral),
        CuteIconEntry("art:gift_box", "礼物", "社交", R.drawable.ic_sub_gift_box, bgCoral),
        CuteIconEntry("art:treat", "请客", "社交", R.drawable.ic_sub_treat, bgWarm),
        CuteIconEntry("art:parents", "孝敬父母", "社交", R.drawable.ic_sub_parents, bgCoral),
        CuteIconEntry("art:dating", "恋爱约会", "社交", R.drawable.ic_sub_dating, bgCoral),
        CuteIconEntry("art:wedding", "随礼婚礼", "社交", R.drawable.ic_sub_wedding, bgSky),

        // ===== 学习办公 =====
        CuteIconEntry("art:study", "学习", "学习", R.drawable.ic_art_study, bgMint),
        CuteIconEntry("art:books", "书籍", "学习", R.drawable.ic_sub_books, bgCream),
        CuteIconEntry("art:course", "课程", "学习", R.drawable.ic_sub_course, bgMint),
        CuteIconEntry("art:cert", "考证", "学习", R.drawable.ic_sub_cert, bgWarm),
        CuteIconEntry("art:software", "软件工具", "学习", R.drawable.ic_sub_software, bgSky),
        CuteIconEntry("art:stationery", "文具办公", "学习", R.drawable.ic_sub_stationery, bgWarm),
        CuteIconEntry("art:print", "打印复印", "学习", R.drawable.ic_sub_print, bgMint),

        // ===== 宠物 / 育儿 / 汽车 =====
        CuteIconEntry("art:pet", "宠物", "宠育车", R.drawable.ic_art_pet, bgCream),
        CuteIconEntry("art:pet_food", "粮食用品", "宠育车", R.drawable.ic_sub_pet_food, bgCoral),
        CuteIconEntry("art:pet_med", "宠物医疗", "宠育车", R.drawable.ic_sub_pet_med, bgCoral),
        CuteIconEntry("art:pet_groom", "宠物美容", "宠育车", R.drawable.ic_sub_pet_groom, bgSky),
        CuteIconEntry("art:baby", "育儿", "宠育车", R.drawable.ic_art_baby, bgWarm),
        CuteIconEntry("art:baby_milk", "奶粉尿布", "宠育车", R.drawable.ic_sub_baby_milk, bgSky),
        CuteIconEntry("art:baby_edu", "早教教育", "宠育车", R.drawable.ic_sub_baby_edu, bgWarm),
        CuteIconEntry("art:baby_toy", "玩具", "宠育车", R.drawable.ic_sub_baby_toy, bgWarm),
        CuteIconEntry("art:baby_clothes", "童装衣物", "宠育车", R.drawable.ic_sub_baby_clothes, bgWarm),
        CuteIconEntry("art:car", "汽车", "宠育车", R.drawable.ic_art_car, bgMint),
        CuteIconEntry("art:car_maint", "保养", "宠育车", R.drawable.ic_sub_car_maint, bgWarm),
        CuteIconEntry("art:car_repair", "维修", "宠育车", R.drawable.ic_sub_car_repair, bgSky),
        CuteIconEntry("art:car_fine", "违章", "宠育车", R.drawable.ic_sub_car_fine, bgCoral),
        CuteIconEntry("art:car_wash", "洗车", "宠育车", R.drawable.ic_sub_car_wash, bgMint),

        // ===== AI / VPS 云服务 =====
        CuteIconEntry("art:ai", "AI", "AI / VPS", R.drawable.ic_art_ai, bgMint),
        CuteIconEntry("art:ai_gemini", "Gemini", "AI / VPS", R.drawable.ic_sub_ai_gemini, bgLav),
        CuteIconEntry("art:ai_deepseek", "DeepSeek", "AI / VPS", R.drawable.ic_sub_ai_deepseek, bgSky),
        CuteIconEntry("art:ai_claude", "Claude", "AI / VPS", R.drawable.ic_sub_ai_claude, bgCoral),
        CuteIconEntry("art:ai_gpt", "GPT", "AI / VPS", R.drawable.ic_sub_ai_gpt, bgMint),
        CuteIconEntry("art:ai_relay", "中转站", "AI / VPS", R.drawable.ic_sub_ai_relay, bgWarm),
        CuteIconEntry("art:ai_grok", "Grok", "AI / VPS", R.drawable.ic_sub_ai_grok, bgCream),
        CuteIconEntry("art:ai_cursor", "AI编程", "AI / VPS", R.drawable.ic_sub_ai_cursor, bgSky),
        CuteIconEntry("art:ai_drawing", "AI绘图", "AI / VPS", R.drawable.ic_sub_ai_drawing, bgCoral),
        CuteIconEntry("art:vps", "VPS", "AI / VPS", R.drawable.ic_art_vps, bgMint),
        CuteIconEntry("art:vps_cloud", "云主机", "AI / VPS", R.drawable.ic_sub_vps_cloud, bgSky),
        CuteIconEntry("art:vps_nat", "NAT", "AI / VPS", R.drawable.ic_sub_vps_nat, bgMint),
        CuteIconEntry("art:vps_domain", "域名", "AI / VPS", R.drawable.ic_sub_vps_domain, bgSky),
        CuteIconEntry("art:vps_cdn", "CDN流量", "AI / VPS", R.drawable.ic_sub_vps_cdn, bgSky),
        CuteIconEntry("art:vps_storage", "云存储", "AI / VPS", R.drawable.ic_sub_vps_storage, bgWarm),
        CuteIconEntry("art:vps_proxy", "节点专线", "AI / VPS", R.drawable.ic_sub_vps_proxy, bgSky),
        CuteIconEntry("art:vps_db", "数据库", "AI / VPS", R.drawable.ic_sub_vps_db, bgSky),
        CuteIconEntry("art:vps_ssl", "安全证书", "AI / VPS", R.drawable.ic_sub_vps_ssl, bgMint),

        // ===== 收入 / 账本 / 其他 =====
        CuteIconEntry("art:income", "收入", "收入账本", R.drawable.ic_art_income, bgMint),
        CuteIconEntry("art:savings", "存小荷包", "收入账本", R.drawable.ic_art_savings, bgWarm),
        CuteIconEntry("art:salary", "工资", "收入账本", R.drawable.ic_sub_salary, bgMint),
        CuteIconEntry("art:bonus", "奖金", "收入账本", R.drawable.ic_sub_bonus, bgWarm),
        CuteIconEntry("art:parttime", "兼职", "收入账本", R.drawable.ic_sub_parttime, bgMint),
        CuteIconEntry("art:invest", "投资收益", "收入账本", R.drawable.ic_sub_invest, bgCoral),
        CuteIconEntry("art:reimburse", "报销回款", "收入账本", R.drawable.ic_sub_reimburse, bgMint),
        CuteIconEntry("art:redpacket_in", "红包收入", "收入账本", R.drawable.ic_sub_redpacket_in, bgCoral),
        CuteIconEntry("art:refund", "退款", "收入账本", R.drawable.ic_sub_refund, bgMint),
        CuteIconEntry("art:allowance", "生活费", "收入账本", R.drawable.ic_sub_allowance, bgCoral),
        CuteIconEntry("art:scholarship", "奖学金", "收入账本", R.drawable.ic_sub_scholarship, bgWarm),
        CuteIconEntry("art:other", "其他", "收入账本", R.drawable.ic_art_other, bgCream),
        CuteIconEntry("art:misc", "杂项支出", "收入账本", R.drawable.ic_sub_misc, bgCream),
        CuteIconEntry("art:ledger_daily", "日常账本", "收入账本", R.drawable.ic_art_ledger_daily, bgMint),
        CuteIconEntry("art:ledger_renovation", "装修账本", "收入账本", R.drawable.ic_art_ledger_renovation, bgWarm),
        CuteIconEntry("art:ledger_travel", "旅行账本", "收入账本", R.drawable.ic_art_ledger_travel, bgCoral)
    )

    val groups: List<String> = listOf(
        "全部", "AI / VPS", "饮食", "出行", "购物", "居家", "医疗", "娱乐", "社交", "学习", "宠育车", "收入账本", "Emoji"
    )

    private val byKey: Map<String, CuteIconEntry> = allEntries.associateBy { it.key }

    fun findByKey(iconKey: String?): CuteIconEntry? {
        if (iconKey.isNullOrBlank()) return null
        return byKey[iconKey.trim()]
    }

    fun isCustomKey(icon: String?): Boolean = icon?.startsWith(KEY_PREFIX) == true

    private val legacyPresetEmojis: Set<String> = setOf(
        // 旧版预置一级与二级默认 Emoji（去掉 \uFE0F 变体选择符以统一匹配）
        "🍜", "🍚", "🥐", "🍱", "🍲", "☕", "🧃", "🥦", "🍺", "🍎", "🍓", "🍰", "🍔", "🥛", "🍪", "🍿", "🥤", "🧋", "🍦", "🍩",
        "🚗", "🚕", "🚌", "🚇", "🚄", "✈", "🚲", "🛵", "⛽", "🅿", "🛣", "🚢", "🚙",
        "🛒", "🛍", "🧴", "👔", "👗", "📱", "💻", "📺", "🛋", "💄", "👟", "⌚", "💐", "🌸", "🌻",
        "🏠", "🏡", "🔑", "🏦", "🏢", "⚡", "💧", "🔥", "📶", "🧹", "🛏", "🚪", "🪴", "🚿", "🛁", "🫧", "🧺", "🧼", "📞", "☎", "🏨",
        "💊", "🩺", "📋", "🦷", "🏥", "🛡", "🩹", "💉", "🧬", "🧪", "🩻",
        "🎮", "🎬", "🎟", "🏖", "🏋", "🎵", "🎧", "📷", "⚽", "🏸", "🎨", "🎪", "🗺", "🧳", "🏝", "⛱",
        "🎁", "🧧", "🍻", "💌", "🎉", "🎈", "🎂", "💍", "🤝", "🎀", "❤", "🩷", "🤲", "🏮", "🔮",
        "📚", "📖", "🎓", "📜", "✏", "📐", "💼", "📝", "📊", "📁", "🗂",
        "🐾", "🐱", "🐶", "🥫", "✂", "👶", "🍼", "🧸", "👕", "🧩", "🚼",
        "🔧", "🛢", "📑", "🎫", "📦", "🏷", "💰", "💵", "💸", "💳", "📈", "🏆", "⏱", "🧾", "🔄", "🏧", "🪙", "💎", "🔒",
        "🔨", "🍽", "👑", "🏅", "🐷", "👛", "🪞",
        "📅", "📆", "🗓", "📓", "📔", "📒", "🌺", "🌷", "🌹", "💅", "🌼", "🌟", "⭐", "💛", "🤑", "🌞",
        "💕", "💖", "🙏", "🍀", "🌿", "🍃", "🚑", "🎐", "🎎"
    )

    private fun normalizeEmoji(raw: String): String = raw.trim().replace("\uFE0F", "")

    /**
     * 根据数据库存储的 icon 字段与分类语境名，解析最终应展示的可爱图标。
     * 规则：
     * 1. 若 icon 本身就是 "art:..."，绝对优先（确保用户在选择器里选的图标100%生效且与选择器完全一致）；
     * 2. 若 icon 为空或旧版预置默认 Emoji，按分类名与父分类名自动匹配贴合语境的可爱图标（无缝升级历史库）；
     * 3. 若用户从 Emoji 标签页明确自选了其他 Emoji，返回 null 并尊重用户选择，确保与图标选择器完全一致。
     */
    fun resolveCategoryIcon(
        iconField: String?,
        categoryName: String,
        parentCategoryName: String? = null
    ): CuteIconEntry? {
        findByKey(iconField)?.let { return it }

        val raw = normalizeEmoji(iconField.orEmpty())
        if (raw.isNotEmpty() && raw !in legacyPresetEmojis) {
            return null
        }

        val name = categoryName.trim()
        val isPrimary = parentCategoryName == null
        val key = when {
            // 同名一级分类优先匹配 3D 泥塑主图标
            name == "美妆" && isPrimary -> "art:beauty_primary"
            name == "旅游" && isPrimary -> "art:travel_primary"
            name.contains("会员") && isPrimary -> "art:membership_primary"
            // 区分宠物医疗 vs 医疗一级分类
            name == "医疗" && parentCategoryName == "宠物" -> "art:pet_med"
            name == "美容" && parentCategoryName == "宠物" -> "art:pet_groom"
            name == "教育" && parentCategoryName == "育儿" -> "art:baby_edu"
            name == "衣物" && parentCategoryName == "育儿" -> "art:baby_clothes"
            name == "保险" && parentCategoryName == "汽车" -> "art:insurance"
            else -> exactNameToKey[name] ?: matchByKeyword(name)
        }
        return key?.let { byKey[it] }
    }

    fun resolveLedgerIcon(iconField: String?, ledgerName: String?): CuteIconEntry? {
        findByKey(iconField)?.let { return it }
        val raw = normalizeEmoji(iconField.orEmpty())
        if (raw.isNotEmpty() && raw !in legacyPresetEmojis) {
            return null
        }
        val name = ledgerName?.trim().orEmpty()
        val key = when {
            name == "日常" || name.contains("日常") -> "art:ledger_daily"
            name == "装修" || name.contains("装修") -> "art:ledger_renovation"
            name == "旅行" || name.contains("旅行") || name.contains("旅游") -> "art:ledger_travel"
            else -> null
        }
        return key?.let { byKey[it] }
    }

    private val exactNameToKey: Map<String, String> = mapOf(
        // 一级分类
        "餐饮" to "art:food",
        "日常" to "art:daily",
        "交通" to "art:transport",
        "购物" to "art:shopping",
        "居住" to "art:housing",
        "医疗" to "art:medical",
        "娱乐" to "art:entertainment",
        "人情" to "art:gift",
        "学习" to "art:study",
        "宠物" to "art:pet",
        "育儿" to "art:baby",
        "汽车" to "art:car",
        "通讯" to "art:telecom",
        "通信" to "art:telecom",
        "会员租用" to "art:membership_primary",
        "存小荷包" to "art:savings",
        "小荷包" to "art:savings",
        "储蓄" to "art:savings",
        "存钱" to "art:savings",
        "其他" to "art:other",
        "收入" to "art:income",

        // 餐饮二级
        "早餐" to "art:breakfast",
        "午餐" to "art:lunch",
        "晚餐" to "art:dinner",
        "外卖" to "art:delivery",
        "下午茶" to "art:afternoon_tea",
        "咖啡奶茶" to "art:coffee_tea",
        "奶茶" to "art:coffee_tea",
        "咖啡" to "art:coffee_tea",
        "烟酒饮料" to "art:drinks",
        "饮料" to "art:drinks",
        "牛奶" to "art:milk",
        "鲜奶" to "art:milk",
        "食材" to "art:groceries",
        "水果零食" to "art:fruit_snack",
        "水果" to "art:fruit_snack",
        "零食" to "art:snack",
        "夜宵烧烤" to "art:bbq_night",
        "夜宵" to "art:bbq_night",
        "火锅聚餐" to "art:hotpot",
        "火锅" to "art:hotpot",
        "面包甜点" to "art:bread_dessert",
        "甜点" to "art:bread_dessert",
        "甜品" to "art:bread_dessert",

        // 交通与旅游二级
        "地铁公交" to "art:subway",
        "大巴" to "art:bus",
        "长途大巴" to "art:bus",
        "客车" to "art:bus",
        "打车" to "art:taxi",
        "加油" to "art:fuel",
        "新能源充电" to "art:ev_charge",
        "充电" to "art:ev_charge",
        "停车" to "art:parking",
        "高速过路" to "art:toll",
        "火车" to "art:train",
        "火车高铁" to "art:train",
        "机票" to "art:flight",
        "共享单车" to "art:bike",
        "住宿酒店" to "art:hotel",
        "酒店住宿" to "art:hotel",
        "酒店" to "art:hotel",
        "门票" to "art:show",
        "纪念品" to "art:souvenir",
        "伴手礼" to "art:souvenir",

        // 购物与美妆二级
        "日用品" to "art:daily_goods",
        "洗护" to "art:daily_goods",
        "服饰" to "art:clothes",
        "鞋服" to "art:clothes",
        "鞋包配饰" to "art:shoes_bag",
        "数码" to "art:digital",
        "家电" to "art:appliance",
        "家具" to "art:furniture",
        "美妆" to "art:beauty",
        "美妆护肤" to "art:beauty",
        "化妆品" to "art:beauty",
        "鲜花" to "art:plant",
        "理发美容" to "art:haircut",
        "理发" to "art:haircut",
        "快递寄件" to "art:express",
        "快递" to "art:express",

        // 居家、日常与通讯二级
        "洗澡" to "art:shower",
        "淋浴" to "art:shower",
        "洗衣机" to "art:laundry",
        "洗衣" to "art:laundry",
        "房租" to "art:rent",
        "房贷" to "art:mortgage",
        "水费" to "art:water",
        "电费" to "art:electric",
        "燃气" to "art:gas",
        "物业" to "art:property",
        "宽带话费" to "art:broadband",
        "宽带" to "art:broadband",
        "话费" to "art:broadband",
        "家政保洁" to "art:housekeeping",
        "绿植花艺" to "art:plant",

        // 医疗二级
        "门诊" to "art:clinic",
        "住院" to "art:hospital",
        "药品" to "art:medicine",
        "体检" to "art:checkup",
        "牙科" to "art:dental",
        "保险" to "art:insurance",
        "眼镜护理" to "art:glasses",

        // 娱乐二级
        "电影" to "art:movie",
        "游戏" to "art:game",
        "演出" to "art:show",
        "旅游" to "art:travel",
        "运动健身" to "art:fitness",
        "健身" to "art:fitness",
        "订阅会员" to "art:membership",
        "会员" to "art:membership",
        "K歌聚会" to "art:ktv",
        "摄影爱好" to "art:camera",

        // 人情二级
        "红包" to "art:redpacket",
        "捐款" to "art:donation",
        "公益" to "art:donation",
        "慈善" to "art:donation",
        "礼物" to "art:gift_box",
        "请客" to "art:treat",
        "孝敬父母" to "art:parents",
        "恋爱约会" to "art:dating",
        "约会" to "art:dating",
        "随礼婚礼" to "art:wedding",

        // 学习二级
        "书籍" to "art:books",
        "课程" to "art:course",
        "考证" to "art:cert",
        "软件工具" to "art:software",
        "文具办公" to "art:stationery",
        "打印复印" to "art:print",

        // 宠物/育儿/汽车二级
        "粮食用品" to "art:pet_food",
        "宠物医疗" to "art:pet_med",
        "美容" to "art:pet_groom",
        "宠物美容" to "art:pet_groom",
        "奶粉尿布" to "art:baby_milk",
        "教育" to "art:baby_edu",
        "早教教育" to "art:baby_edu",
        "玩具" to "art:baby_toy",
        "衣物" to "art:baby_clothes",
        "童装衣物" to "art:baby_clothes",
        "保养" to "art:car_maint",
        "维修" to "art:car_repair",
        "违章" to "art:car_fine",
        "洗车" to "art:car_wash",

        // AI / VPS
        "AI" to "art:ai",
        "Gemini" to "art:ai_gemini",
        "DeepSeek" to "art:ai_deepseek",
        "Claude" to "art:ai_claude",
        "GPT" to "art:ai_gpt",
        "ChatGPT" to "art:ai_gpt",
        "OpenAI" to "art:ai_gpt",
        "中转站" to "art:ai_relay",
        "API中转" to "art:ai_relay",
        "Grok" to "art:ai_grok",
        "AI编程" to "art:ai_cursor",
        "Cursor" to "art:ai_cursor",
        "AI绘图" to "art:ai_drawing",
        "VPS" to "art:vps",
        "云主机" to "art:vps_cloud",
        "云服务器" to "art:vps_cloud",
        "NAT" to "art:vps_nat",
        "域名" to "art:vps_domain",
        "CDN" to "art:vps_cdn",
        "CDN流量" to "art:vps_cdn",
        "云存储" to "art:vps_storage",
        "对象存储" to "art:vps_storage",
        "网盘" to "art:vps_storage",
        "节点专线" to "art:vps_proxy",
        "数据库" to "art:vps_db",
        "安全证书" to "art:vps_ssl",

        // 收入与其他
        "其他支出" to "art:misc",
        "工资" to "art:salary",
        "奖金" to "art:bonus",
        "兼职" to "art:parttime",
        "投资收益" to "art:invest",
        "报销回款" to "art:reimburse",
        "红包收入" to "art:redpacket_in",
        "退款" to "art:refund",
        "生活费" to "art:allowance",
        "奖学金" to "art:scholarship",
        "其他收入" to "art:misc"
    )

    private fun matchByKeyword(name: String): String? {
        val lower = name.lowercase()
        return when {
            lower.contains("gemini") -> "art:ai_gemini"
            lower.contains("deepseek") -> "art:ai_deepseek"
            lower.contains("claude") || lower.contains("anthropic") -> "art:ai_claude"
            lower.contains("gpt") || lower.contains("openai") -> "art:ai_gpt"
            lower.contains("grok") || lower.contains("xai") -> "art:ai_grok"
            lower.contains("cursor") || lower.contains("copilot") || name.contains("编程") -> "art:ai_cursor"
            name.contains("中转") || lower.contains("relay") || lower.contains("api") -> "art:ai_relay"
            name.contains("绘图") || lower.contains("midjourney") -> "art:ai_drawing"
            lower == "ai" || lower.contains("人工智能") || lower.contains("大模型") -> "art:ai"
            lower.contains("nat") || name.contains("小鸡") -> "art:vps_nat"
            name.contains("云主机") || name.contains("云服务器") || lower.contains("ecs") || lower.contains("ec2") -> "art:vps_cloud"
            name.contains("域名") || lower.contains("dns") || lower.contains("domain") -> "art:vps_domain"
            lower.contains("cdn") || name.contains("流量包") -> "art:vps_cdn"
            name.contains("网盘") || name.contains("存储") || lower.contains("oss") || lower.contains("s3") || lower.contains("r2") -> "art:vps_storage"
            name.contains("节点") || name.contains("专线") || name.contains("机场") || lower.contains("proxy") -> "art:vps_proxy"
            name.contains("数据库") || lower.contains("mysql") || lower.contains("postgres") || lower.contains("redis") -> "art:vps_db"
            lower.contains("ssl") || name.contains("证书") -> "art:vps_ssl"
            lower.contains("vps") || name.contains("服务器") -> "art:vps"
            name.contains("奶茶") || name.contains("咖啡") || name.contains("拿铁") || name.contains("美式") || name.contains("瑞幸") -> "art:coffee_tea"
            name.contains("牛奶") || name.contains("鲜奶") || name.contains("酸奶") -> "art:milk"
            name.contains("零食") -> "art:snack"
            name.contains("水果") -> "art:fruit_snack"
            name.contains("饮料") || name.contains("饮品") -> "art:drinks"
            name.contains("夜宵") || name.contains("烧烤") -> "art:bbq_night"
            name.contains("火锅") -> "art:hotpot"
            name.contains("甜点") || name.contains("甜品") || name.contains("蛋糕") || name.contains("面包") -> "art:bread_dessert"
            name.contains("洗澡") || name.contains("淋浴") || name.contains("洗浴") -> "art:shower"
            name.contains("洗衣") -> "art:laundry"
            name.contains("洗护") -> "art:daily_goods"
            name.contains("鞋服") || name.contains("衣服") -> "art:clothes"
            name.contains("化妆") || name.contains("护肤") -> "art:beauty"
            name.contains("宽带") || name.contains("话费") -> "art:broadband"
            name.contains("通讯") || name.contains("通信") -> "art:telecom"
            name.contains("租用") -> "art:membership_primary"
            name.contains("荷包") || name.contains("存钱") || name.contains("储蓄") -> "art:savings"
            name.contains("大巴") -> "art:bus"
            name.contains("住院") -> "art:hospital"
            name.contains("捐款") || name.contains("捐赠") || name.contains("公益") -> "art:donation"
            name.contains("门票") -> "art:show"
            name.contains("纪念品") || name.contains("伴手礼") -> "art:souvenir"
            name.contains("快递") || name.contains("邮费") -> "art:express"
            name.contains("理发") || name.contains("剪头") -> "art:haircut"
            name.contains("充电") -> "art:ev_charge"
            name.contains("洗车") -> "art:car_wash"
            name.contains("酒店") || name.contains("民宿") -> "art:hotel"
            name.contains("家政") || name.contains("保洁") -> "art:housekeeping"
            name.contains("绿植") || name.contains("鲜花") -> "art:plant"
            name.contains("眼镜") -> "art:glasses"
            name.contains("约会") || name.contains("恋爱") -> "art:dating"
            name.contains("文具") || name.contains("办公") -> "art:stationery"
            name.contains("打印") -> "art:print"
            name.contains("奖学金") -> "art:scholarship"
            name.contains("生活费") -> "art:allowance"
            else -> null
        }
    }
}

/**
 * 统一可爱图标徽章：在图标选择器、编辑弹窗、首页列表、记一笔网格、分类管理、搜索、统计、预算完全同款展示。
 */
@Composable
fun CuteIconBadge(
    entry: CuteIconEntry,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val corner = RoundedCornerShape((size.value * 0.30f).dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(corner)
            .background(entry.bgTint)
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), corner),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = entry.resId),
            contentDescription = entry.label,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding((size.value * 0.10f).dp)
        )
    }
}

/**
 * 精致分类头像徽章组件（全站统一调用）
 */
@Composable
fun CategoryAvatar(
    categoryName: String,
    fallbackEmoji: String,
    colorArgb: Int,
    modifier: Modifier = Modifier,
    parentCategoryName: String? = null,
    size: Dp = 40.dp
) {
    val resolved = CuteIconCatalog.resolveCategoryIcon(
        iconField = fallbackEmoji,
        categoryName = categoryName,
        parentCategoryName = parentCategoryName
    )
    if (resolved != null) {
        CuteIconBadge(entry = resolved, modifier = modifier, size = size)
    } else {
        val displayEmoji = if (CuteIconCatalog.isCustomKey(fallbackEmoji)) "📦" else fallbackEmoji
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(Color(colorArgb).copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displayEmoji,
                fontSize = (size.value * 0.48f).sp
            )
        }
    }
}

/**
 * 轻量内联分类小图标（用于横向胶囊标签、下拉菜单项、键盘顶部提示、环心聚焦）
 */
@Composable
fun CategoryInlineIcon(
    categoryName: String,
    fallbackEmoji: String,
    modifier: Modifier = Modifier,
    parentCategoryName: String? = null,
    size: Dp = 18.dp
) {
    val resolved = CuteIconCatalog.resolveCategoryIcon(
        iconField = fallbackEmoji,
        categoryName = categoryName,
        parentCategoryName = parentCategoryName
    )
    if (resolved != null) {
        Image(
            painter = painterResource(id = resolved.resId),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size)
        )
    } else {
        val displayEmoji = if (CuteIconCatalog.isCustomKey(fallbackEmoji)) "📦" else fallbackEmoji
        Text(
            text = displayEmoji,
            fontSize = (size.value * 0.78f).sp,
            modifier = modifier
        )
    }
}

/**
 * 账本大图标头像（用于账本管理页与编辑弹窗预览）
 */
@Composable
fun LedgerAvatar(
    ledgerName: String,
    fallbackEmoji: String,
    colorArgb: Int,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    val resolved = CuteIconCatalog.resolveLedgerIcon(
        iconField = fallbackEmoji,
        ledgerName = ledgerName
    )
    if (resolved != null) {
        CuteIconBadge(entry = resolved, modifier = modifier, size = size)
    } else {
        val displayEmoji = if (CuteIconCatalog.isCustomKey(fallbackEmoji)) "📖" else fallbackEmoji
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(Color(colorArgb).copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(text = displayEmoji, fontSize = (size.value * 0.50f).sp)
        }
    }
}

/**
 * 轻量内联账本图标（用于顶部账本切换胶囊、下拉列表）
 */
@Composable
fun LedgerInlineIcon(
    ledgerName: String?,
    fallbackEmoji: String,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    val resolved = CuteIconCatalog.resolveLedgerIcon(
        iconField = fallbackEmoji,
        ledgerName = ledgerName
    )
    if (resolved != null) {
        Image(
            painter = painterResource(id = resolved.resId),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size)
        )
    } else {
        val displayEmoji = if (CuteIconCatalog.isCustomKey(fallbackEmoji)) "📖" else fallbackEmoji
        Text(
            text = displayEmoji,
            fontSize = (size.value * 0.80f).sp,
            modifier = modifier
        )
    }
}

/**
 * 统一空状态手绘插画组件（茶盏与手账）
 */
@Composable
fun EmptyLedgerIllustration(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    imageSize: Dp = 136.dp,
    @DrawableRes imageRes: Int = R.drawable.illus_empty_ledger
) {
    Column(
        modifier = modifier.padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = imageRes),
            contentDescription = title,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(imageSize)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            fontSize = 15.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
