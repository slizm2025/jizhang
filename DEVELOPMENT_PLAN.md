# 个人记账 App —— 技术开发方案

## 2026-10-18 恢复安全与导出优化

- 外部导入与本地快照恢复共用同一恢复流程和互斥锁；先解析校验，再保存覆盖前快照，数据库事务成功后才清理至最近三份。
- 解析失败不产生快照；事务失败只删除本次新建快照，不删除任何原有快照。取消或中断时宁可暂留额外快照，也不提前淘汰历史备份。
- 快照先写临时文件并同步到磁盘，再发布为可见 JSON；清理异常不能把已经成功的恢复误报为失败。
- JSON 编解码与 CSV 构造在后台线程执行；多表导出先在同一事务读取一致数据，再释放事务进行编码。
- CSV 保持原有 BOM、列顺序与精确金额，所有字段统一转义逗号、引号与换行。
- 统计页与首页使用相同账本回退规则；`null` 仍表示全部账本，包含已归档账本的历史流水。
- 数据库版本、表结构、迁移路径与 JSON schemaVersion 不变，沿用前述旧记录兼容约定。

## 2026-10-16 实现修复与兼容约定

- 数据库保持 version 3、原有表结构与 1→2→3 迁移；不重写历史流水、ID、金额、发生时间或关联关系。
- 首页当前账本为 `null` 时表示全部账本；已失效的具体账本回退到首个未归档账本。新增流水使用同一回退规则，但必须指定未归档账本。
- 编辑历史流水时允许保留原有已归档账本、已隐藏分类及其父分类、图片路径与标签；不得因它们不在新增选项中而改写原值。
- 「不计入」复用支出分类，同时兼容备份中已有的 `type = 2` 分类；流水本身仍保存 `type = 2`，不参与统计和预算。
- 统计图进入明细时使用当前日、周或月的实际区间。
- 流水与标签的联合写操作使用同一 Room 事务。
- 导入前快照提供列表与确认恢复入口；兼容既有快照文件和 JSON schemaVersion 1，快照命名避免同分钟覆盖，保留最近三份。
- 旧版 JSON 中预算的空账本或分类按原有迁移规则转为 `0`；重复预算保留同范围内最大 ID，不改写流水。
- 金额编辑与键盘计算使用精确十进制，避免历史大额 Long 金额或设备语言变化导致精度损失。

> 版本：v1.4
> 日期：2026-08-27（v1.1 Apple Design 审查；v1.2 预算唯一约束 / 文档回写；v1.3 预算行 1:1 语义 / 图表命中判定；v1.4 转场改弹簧驱动）
> 状态：**已定稿，后续开发以本文档为唯一依据**
>
> 本文档中的「决策」条目均已经过需求澄清确认，不得在开发过程中随意变更。
> 如需变更，先修改本文档并说明理由，再改代码。

---

## 0. 项目定位（一句话）

> 一个**纯单机**的安卓记账应用，供**单个用户在一台手机上**使用，支持**多账本**、
> **两级分类**的收支流水记录，并提供**月度消费分析**与**分类预算预警**。

---

## 1. 需求边界（最重要的一节）

### 1.1 已确认要做

| # | 需求 | 说明 |
|---|---|---|
| R1 | 简单的收支记录 | 记一笔的操作路径必须极短，目标 3 秒内完成 |
| R2 | 记录每笔收支的类型 | 两级分类体系（12 个一级 / 约 60 个二级），可增删改 |
| R3 | 消费分析 | 月度概览、分类占比饼图、多月趋势、环比同比 |
| R4 | 多账本 | 如「日常」「装修」「旅行-青海」，可增删改、可归档 |
| R5 | 分类预算与超支预警 | 按分类设置**自然月**预算，进度条 + 颜色预警 |
| R6 | 标签 | 横切维度，替代借贷/报销模块（如 `报销中`/`借出-张三`） |
| R7 | 手动导出/导入 | JSON 完整备份 + CSV 给 Excel；导入用于换手机迁移 |

### 1.2 明确不做（已与需求方确认放弃）

| 不做的功能 | 放弃理由 |
|---|---|
| **账户模型**（现金/银行卡/支付宝） | 需求方明确不要，接受每笔记账少填一个字段 |
| **净资产 / 账户余额变化曲线** | 依赖账户模型，前提不成立，故不存在 |
| **转账类型** | 无账户则转账无语义，退化为「不计入统计」类型 |
| **借贷、报销、退款专用模块** | 一个月用不到几次，用**标签**代替，零开发成本 |
| **多币种、汇率** | 单人国内使用，恒定 CNY |
| **云同步、账号体系、多人共享** | 纯单机，同步会让复杂度翻倍 |
| **账单自动导入**（支付宝/微信 CSV、短信解析） | 解析规则需长期维护且平台格式频繁变更 |
| **周期记账 / 计划付款** | 第一期不做，视实际使用情况再评估 |

> ⚠️ **反悔成本提示**：上表中「账户模型」是唯一一个**后期补做代价极高**的项目
> ——它会改变 `Record` 表结构并需要回填所有历史数据。如果在使用 3 个月后
> 改变主意，请把它当成一次正式的数据迁移来做，而不是加个字段了事。

### 1.3 已确认的关键取舍

| 决策点 | 结论 |
|---|---|
| 账本隔离度 | **共享分类，独立统计** —— 分类只维护一套，全账本通用 |
| 统计范围 | **可切换**：当前账本 / 全部账本汇总 |
| 统计周期 | **自然月**（1 号 00:00 至月末 23:59:59） |
| 备份方式 | 手动导出 JSON/CSV 到手机目录 + **App 内超期未备份提醒** |
| 目标设备 | Android 12 及以上 |
| 代码来源 | 由 AI 生成，需求方负责构建、安装、验收 |

---

## 2. 对 ivy-wallet 的借鉴结论

参考项目：<https://github.com/Ivy-Apps/ivy-wallet>（已 clone 并阅读源码）

### 2.1 采纳

| 借鉴点 | 说明 |
|---|---|
| **标签多对多表设计** | 采纳其 `TagEntity` + `TagAssociationEntity` 双表方案，而非在流水表里存逗号分隔字符串。可建索引，可高效反查 |
| **预算关联多个分类** | 采纳其 `BudgetEntity` 一个预算可覆盖多个分类的思路（本项目简化为「单分类 or 全账本总预算」） |
| **分类的 orderNum 排序字段** | 采纳，用于拖拽排序 |
| **软删除思路** | 采纳但改良：分类用 `hidden` 标记而非物理删除，保护历史流水的引用完整性 |
| Kotlin + Compose + Room + DataStore 的基础组合 | 采纳 |

### 2.2 明确不采纳

| 不采纳 | 理由 |
|---|---|
| **`amount: Double`** | ivy 用 Double 存金额是历史包袱。浮点误差会导致一年后对账对不上且**无法修复历史数据**。本项目用 `Long` 存「分」 |
| **扁平分类**（其 `CategoryEntity` 无 `parentId`） | 不满足「几十个二级分类」的需求。本项目用 `parentId` 自引用实现两级 |
| **40+ 个 Gradle 模块** | 对 30 人开源团队合理；对单人 AI 生成项目，每个模块都是额外的构建失败点。本项目**单模块** |
| **Hilt / Dagger** | 注解处理器是构建失败重灾区。本项目用手写 ServiceLocator，约 30 行代码 |
| **Arrow-kt** | 函数式错误处理，对本项目规模是过度设计 |
| **Ktor / Firebase / Crashlytics** | 纯单机无网络需求 |
| **Paparazzi / Molecule / Detekt** | 测试与质量工具链，单人自用项目不需要 |
| **Account 模型** | ivy 有 Account 但**没有 Ledger（账本）**概念。本项目需求正好相反 |

> **核心结论：多账本（Ledger）这块 ivy-wallet 没有任何现成实现可以抄，是本项目自主设计的部分。**

---

## 3. 技术选型

| 层次 | 选型 | 版本 | 理由 |
|---|---|---|---|
| 语言 | Kotlin | 2.0.x | 安卓原生唯一合理选择 |
| UI | Jetpack Compose + Material 3 | Compose BOM 2024.09+ | 声明式，AI 生成代码质量最高，无 XML 布局调试问题 |
| 数据库 | Room | 2.6.1 | 编译期校验 SQL；错误暴露在编译期而非运行时崩溃 |
| 异步 | Kotlin Coroutines + Flow | 1.8.x | Room 原生返回 Flow，数据变更自动驱动 UI 刷新 |
| 图表 | Compose **Canvas 手绘** | — | 饼图 / 折线场景足够简单，不引入 Vico。依赖已从工程中移除 |
| 导航 | Navigation Compose | 2.8.x | 单 Activity 架构 |
| 轻量配置 | DataStore Preferences | 1.1.x | 存当前账本 id、上次备份时间、主题 |
| 序列化 | kotlinx.serialization | 1.7.x | JSON 备份导入导出 |
| 依赖注入 | **无框架**，手写 ServiceLocator | — | 规避 kapt/ksp 注解处理器构建风险 |
| 架构 | 单 Activity + Compose Navigation + ViewModel + Repository | — | 三层，不过度分层 |

### 3.1 构建配置基线

```
minSdk        = 31        # Android 12，需求方设备
targetSdk     = 34
compileSdk    = 34
jvmTarget     = 17        # 必须 JDK 17，不要 21
Gradle        = 8.7+
AGP           = 8.5.x
```

项目根目录必须有 `gradle.properties`，且至少包含：

```
android.useAndroidX=true
```

缺少这一行会在 `checkDebugAarMetadata` 直接失败，无法安装运行。

### 3.2 为什么不选其它方案

- **不选 Flutter / React Native**：需求方不写代码，选型的唯一标准是「AI 一次写对的概率」
  和「出错时能否看懂」。Compose + Room 是当前训练数据最密集、API 最稳定的组合，
  且不需要引入 Node/Dart 第二套工具链。
- **不选 PWA / 网页应用**：浏览器本地存储（IndexedDB）会被安卓系统在存储紧张时清理，
  对一个要存三年账的应用是不可接受的数据风险。

---

## 4. 项目结构（单模块）

```
app/
└── src/main/java/com/example/jizhang/
    ├── JiZhangApp.kt                 # Application，初始化 ServiceLocator
    ├── MainActivity.kt               # 唯一 Activity
    ├── di/
    │   └── ServiceLocator.kt         # 手写依赖容器
    ├── data/
    │   ├── db/
    │   │   ├── AppDatabase.kt
    │   │   ├── entity/               # Ledger / Category / Record / Tag / RecordTag / Budget
    │   │   ├── dao/                  # 对应 6 个 DAO
    │   │   └── Converters.kt
    │   ├── repo/                     # LedgerRepo / CategoryRepo / RecordRepo / StatsRepo / BudgetRepo
    │   ├── preset/
    │   │   └── PresetCategories.kt   # 预置分类种子数据
    │   └── backup/
    │       ├── BackupModels.kt       # @Serializable 备份 DTO
    │       ├── JsonBackup.kt
    │       └── CsvExport.kt
    ├── ui/
    │   ├── theme/
    │   ├── common/                   # 金额显示、日期选择、图标选择等复用组件
    │   ├── nav/AppNav.kt
    │   ├── record/                   # 记一笔 / 编辑
    │   ├── list/                     # 流水列表
    │   ├── ledger/                   # 账本管理
    │   ├── category/                 # 分类管理
    │   ├── stats/                    # 分析页（饼图/折线/环比）
    │   ├── budget/                   # 预算
    │   ├── search/                   # 搜索筛选
    │   └── settings/                 # 设置 / 备份
    └── util/
        ├── Money.kt                  # 分 ↔ 元 的转换与格式化，全局唯一入口
        └── DateRange.kt              # 自然月区间计算，全局唯一入口
```

**两个强制约定：**
1. 任何金额的显示与解析**必须**经过 `util/Money.kt`，禁止在 UI 层散落 `/100.0`。
2. 任何「本月/上月/近 N 月」的时间区间**必须**经过 `util/DateRange.kt`，禁止各页面自己算。

---

## 5. 数据模型（地基，最先实现）

### 5.1 实体定义

```kotlin
// ---------- 账本 ----------
@Entity(tableName = "ledgers")
data class LedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,                  // "日常" / "装修" / "旅行-青海"
    val icon: String,                  // emoji 字符，规避图片资源管理
    val colorArgb: Int,
    val archived: Boolean = false,     // 归档而非删除
    val sortOrder: Int = 0,
    val createdAt: Long
)

// ---------- 分类（全局共享，两级） ----------
@Entity(
    tableName = "categories",
    indices = [Index("parentId")]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parentId: Long?,               // null = 一级分类
    val name: String,
    val icon: String,                  // emoji
    val colorArgb: Int,
    val type: Int,                     // 0=支出 1=收入
    val sortOrder: Int = 0,
    val hidden: Boolean = false,       // 只隐藏不物理删除
    val isPreset: Boolean = false
)

// ---------- 流水（核心表） ----------
@Entity(
    tableName = "records",
    indices = [
        Index("ledgerId", "occurredAt"),   // 覆盖「某账本某时间段」的主查询
        Index("categoryId"),
        Index("occurredAt")                // 覆盖全账本汇总
    ]
)
data class RecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerId: Long,
    val categoryId: Long,              // 指向二级分类；无二级时指向一级
    val amountCents: Long,             // ★ 分为单位的正整数，永远 >= 0
    val type: Int,                     // 0=支出 1=收入 2=不计入统计
    val occurredAt: Long,              // epoch millis，交易实际发生时间
    val note: String = "",
    val imagePath: String? = null,     // 应用私有目录相对路径
    val createdAt: Long,
    val updatedAt: Long
)

// ---------- 标签 ----------
@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,                  // "报销中" / "借出-张三" / "可省"
    val colorArgb: Int,
    val sortOrder: Int = 0,
    val createdAt: Long
)

@Entity(
    tableName = "record_tags",
    primaryKeys = ["recordId", "tagId"],
    indices = [Index("tagId")],
    foreignKeys = [
        ForeignKey(RecordEntity::class, ["id"], ["recordId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TagEntity::class,    ["id"], ["tagId"],    onDelete = ForeignKey.CASCADE)
    ]
)
data class RecordTagEntity(
    val recordId: Long,
    val tagId: Long
)

// ---------- 预算 ----------
@Entity(
    tableName = "budgets",
    indices = [Index(value = ["ledgerId", "categoryId", "yearMonth"], unique = true)]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerId: Long = 0,            // 0 = 跨全部账本（禁止用 NULL：SQLite UNIQUE 视 NULL 互不相等）
    val categoryId: Long = 0,          // 0 = 该范围的总预算（禁止用 NULL，理由同上）
    val yearMonth: Int,                // 202608
    val amountCents: Long
)
```

> SQLite 的 UNIQUE 索引里 `NULL != NULL`。若 `ledgerId` / `categoryId` 可空，同一「全部账本 + 总预算 + 某月」会无限重复插入，界面读到最旧一行，表现为「保存不生效」。sentinel `0` 与流水表真实 id（从 1 起）不冲突。

### 5.2 不可动摇的三条数据决策

1. **金额一律用 `Long` 存「分」。**
   用 `Double` 存元，`0.1 + 0.2 = 0.30000000000000004`，一年后对账对不上，
   且历史数据**无法修复**。ivy-wallet 在这里踩了坑，不要重蹈覆辙。

2. **分类不物理删除，只置 `hidden = true`。**
   物理删除会让引用它的历史流水变成孤儿，所有统计直接崩溃。

3. **`occurredAt` 与 `createdAt` 必须分开。**
   今天补记昨天的账，统计必须按昨天算。

### 5.3 类型枚举

```kotlin
object RecordType {
    const val EXPENSE = 0   // 支出，计入消费统计
    const val INCOME  = 1   // 收入，计入收入统计
    const val EXCLUDE = 2   // 不计入统计（自己转钱、理财赎回等）
}
```

> `EXCLUDE` 是放弃「转账/账户模型」后的兜底设计：这类流水会出现在列表里，
> 但**不进入任何统计与预算计算**。所有统计 SQL 必须显式过滤 `type != 2`。

### 5.4 数据库版本与迁移

`AppDatabase.version` 当前为 **3**。`exportSchema = true`，schema JSON 在 `app/schemas/`。**严禁** `fallbackToDestructiveMigration`。

| 版本 | 变更 | Migration |
|---|---|---|
| 1 | 初版。`budgets.ledgerId` / `categoryId` 均可空 | — |
| 2 | `ledgerId` 改为 `NOT NULL`，`0` = 跨全部账本；去重后建 UNIQUE | `MIGRATION_1_2` |
| 3 | `categoryId` 改为 `NOT NULL`，`0` = 总预算；去重后重建 UNIQUE | `MIGRATION_2_3` |

`MIGRATION_1_2` 只解决了分类预算的 UNIQUE（`ledgerId` 不再为 NULL），总预算仍是 `categoryId IS NULL`，UNIQUE 仍然失效。`MIGRATION_2_3` 把 sentinel 策略做完整。

写入预算必须走 `ON CONFLICT(ledgerId, categoryId, yearMonth) DO UPDATE`（或等价 upsert），禁止裸 `INSERT` 一条新行。

---

## 6. 预置分类种子数据

首次启动时写入。全部标记 `isPreset = true`，用户可改名、可隐藏、可加新的。

### 支出（12 个一级）

| 一级 | 二级 |
|---|---|
| 🍜 餐饮 | 早餐 / 午餐 / 晚餐 / 外卖 / 下午茶 / 烟酒饮料 / 食材 |
| 🚗 交通 | 地铁公交 / 打车 / 加油 / 停车 / 高速过路 / 火车 / 机票 / 共享单车 |
| 🛒 购物 | 日用品 / 服饰 / 数码 / 家电 / 家具 / 美妆 |
| 🏠 居住 | 房租 / 房贷 / 水费 / 电费 / 燃气 / 物业 / 宽带话费 |
| 💊 医疗 | 门诊 / 药品 / 体检 / 牙科 / 保险 |
| 🎮 娱乐 | 电影 / 游戏 / 演出 / 旅游 / 运动健身 / 订阅会员 |
| 🎁 人情 | 红包 / 礼物 / 请客 / 孝敬父母 |
| 📚 学习 | 书籍 / 课程 / 考证 / 软件工具 |
| 🐾 宠物 | 粮食用品 / 医疗 / 美容 |
| 👶 育儿 | 奶粉尿布 / 教育 / 玩具 / 衣物 |
| 🔧 汽车 | 保养 / 维修 / 保险 / 违章 |
| 📦 其他 | 其他支出 |

### 收入（1 个一级）

| 一级 | 二级 |
|---|---|
| 💰 收入 | 工资 / 奖金 / 兼职 / 投资收益 / 报销回款 / 红包收入 / 退款 / 其他收入 |

### 预置标签

`报销中`、`已报销`、`借出`、`借入`、`可省`、`大额`

---

## 7. 核心查询设计

统一用「可空参数」技巧同时支持「当前账本」和「全部账本汇总」，避免写两套 SQL：

```kotlin
// 某时间段内按分类汇总（分析页饼图 / 排行榜的数据源）
@Query("""
    SELECT c.id AS categoryId, c.name AS categoryName, c.icon, c.colorArgb,
           SUM(r.amountCents) AS totalCents, COUNT(*) AS cnt
    FROM records r
    JOIN categories c ON c.id = r.categoryId
    WHERE r.type = :type
      AND r.occurredAt >= :from AND r.occurredAt < :to
      AND (:ledgerId IS NULL OR r.ledgerId = :ledgerId)
    GROUP BY c.id
    ORDER BY totalCents DESC
""")
fun sumByCategory(
    type: Int, from: Long, to: Long, ledgerId: Long?
): Flow<List<CategorySumRow>>

// 按月汇总（多月趋势折线的数据源）
@Query("""
    SELECT strftime('%Y%m', r.occurredAt / 1000, 'unixepoch', 'localtime') AS ym,
           SUM(CASE WHEN r.type = 0 THEN r.amountCents ELSE 0 END) AS expenseCents,
           SUM(CASE WHEN r.type = 1 THEN r.amountCents ELSE 0 END) AS incomeCents
    FROM records r
    WHERE r.type IN (0, 1)
      AND r.occurredAt >= :from AND r.occurredAt < :to
      AND (:ledgerId IS NULL OR r.ledgerId = :ledgerId)
    GROUP BY ym
    ORDER BY ym
""")
fun sumByMonth(from: Long, to: Long, ledgerId: Long?): Flow<List<MonthSumRow>>
```

> `ledgerId = null` 即「全部账本汇总」。
> **所有统计查询必须显式排除 `type = 2`（EXCLUDE）。**

---

## 8. 页面清单

| 页面 | 关键内容 |
|---|---|
| **首页 / 流水列表** | 顶部账本切换器 + 本月收支结余三数字；按日分组的流水列表，每日显示当日小计；下拉切月；右下角悬浮「+」 |
| **记一笔** | 自建数字键盘（支持 `+ -` 简单运算）、分类宫格（常用分类置顶）、日期、备注、标签、账本。**默认值全部预填，理想路径只需点分类+输金额+确认** |
| **分析页** | 范围切换（当前账本/全部汇总）；月份切换；分类占比饼图（可点扇区下钻）；近 12 月趋势折线；本月 vs 上月 vs 去年同月的环比同比卡片；最费钱分类 Top 5 / 单笔最大支出 Top 10 |
| **预算页** | 分类预算列表 + 进度条；<80% 绿、80~100% 黄、>100% 红；总预算卡片 |
| **账本管理** | 增删改、归档、拖拽排序、图标与颜色 |
| **分类管理** | 两级树形展示；增删改（删=隐藏）、拖拽排序、emoji 图标选择 |
| **搜索筛选** | 金额区间、日期区间、分类、标签、备注关键字、账本 |
| **设置 / 备份** | 导出 JSON、导出 CSV、导入 JSON、备份提醒设置、主题 |

---

## 9. 开发分期与验收标准

> **强制要求：严禁一次性生成整个 App。** 必须按阶段推进，每阶段跑通验收标准后
> 才能进入下一阶段。这是为了在出错时能定位到具体阶段。

### 第 0 期：开发环境（由需求方完成）

按顺序执行，不要跳步：

1. 安装 **JDK 17**（不要 21，AGP 对 21 支持有坑）
2. 安装 **Android Studio** 最新稳定版，首次启动下载 SDK
3. 在 `settings.gradle.kts` / `gradle.properties` 配置**阿里云镜像源**
   —— 不做这步，Gradle 同步大概率卡死
4. 手机开启 **开发者选项 → USB 调试**，连线，Android Studio 中可见设备
5. 新建空 Compose 项目，点运行

**验收标准：手机屏幕上出现 "Hello World"。**
在此之前写任何业务代码都是浪费。卡住时把终端报错原文提供给 AI。

> 签名 keystore：自用不上架，用 `Build → Generate Signed Bundle/APK` 生成一个并**妥善备份**。
> **keystore 丢失 = 无法覆盖安装升级 = 只能卸载重装 = 丢失全部数据。**

### 第 1 期：数据层

- 6 个 Entity + 6 个 DAO + `AppDatabase`
- 预置分类与标签的首次启动种子写入
- `util/Money.kt`、`util/DateRange.kt`
- ServiceLocator + Repository 层

**验收标准**：一个临时调试页面，能新建账本、插入一条流水、读出并正确显示金额。

### 第 2 期：核心闭环（**此期结束即开始真实使用**）

- 记一笔页（含数字键盘、分类宫格）
- 流水列表页（按日分组、日小计、长按编辑/删除）
- 账本切换与账本管理
- 分类管理

**验收标准**：装到手机上，能完整记录并管理一周的真实账目，无需再连电脑。

> ⚠️ **第 2 期结束后请立即开始真实记账，并连续使用至少两周再进入第 3 期。**
> 真实使用两周暴露出的痛点（某个分类点不到、日期默认值不对、键盘手感差），
> 比现在纸面上规划的任何图表功能都重要。第 3 期的优先级应根据这两周的反馈调整。

### 第 3 期：分析

- 分析页：分类占比饼图 + 扇区下钻
- 近 12 月趋势折线
- 环比 / 同比对比卡片
- 排行榜（最费钱分类 Top 5、单笔最大 Top 10）
- 当前账本 / 全部账本汇总切换

**验收标准**：饼图各扇区金额之和 = 当月支出总额；手工核对一个月的数据完全一致。

### 第 4 期：预算与长期可用性

- 分类月度预算 + 进度条 + 三色预警
- 导出 JSON / CSV，导入 JSON
- 超期未备份提醒横幅
- 搜索与多条件筛选

**验收标准**：导出 JSON → 卸载 App → 重装 → 导入 → 数据完全一致（逐表比对行数与金额总和）。

### 第 5 期（可选）

- 桌面小组件「快速记一笔」
- 通知栏常驻快捷入口
- 深色模式

> 降低记账摩擦的功能（小组件/通知栏）对「能否长期坚持记账」的价值，
> 高于任何一个新增图表。

---

## 10. 备份方案

需求方选择手动导出，因此**必须同时解决「会忘记备份」这一必然问题**，做成半手动：

1. App 每次冷启动检查距上次成功导出的天数
2. 超过 **7 天**，首页顶部显示**不可忽略的横幅**：「已 N 天未备份」，点击进入设置导出
3. 导出走 **SAF**（`ActivityResultContracts.CreateDocument`）：用户自己选目录与文件名，建议名为 `backup-YYYYMMDD-HHmm.json`
4. **不**再写死 `Documents/JiZhang/`，也**不**在应用私有目录滚存 10 份备份 —— 私有目录会随卸载删除，且 Android 11+ 对文件管理器/网盘不可见
5. 导入前在应用内部 `filesDir/snapshots/` 写一份快照（仅防误操作，保留最近 3 份）；灾难备份仍依赖用户选中的 SAF 位置
6. 需求方把导出文件拖入网盘，或用网盘 App 同步所选目录

额外开发量约半天，把「丢失三年数据」的概率从「迟早会发生」降到「几乎不会」。

### 备份 JSON 格式

```jsonc
{
  "schemaVersion": 1,
  "exportedAt": 1756281600000,
  "appVersion": "1.0.0",
  "ledgers":    [ /* LedgerEntity[] */ ],
  "categories": [ /* CategoryEntity[] */ ],
  "tags":       [ /* TagEntity[] */ ],
  "records":    [ /* RecordEntity[] */ ],
  "recordTags": [ /* RecordTagEntity[] */ ],
  "budgets":    [ /* BudgetEntity[] */ ]
}
```

**导入规则**：
- 校验 `schemaVersion`，不匹配则拒绝并明确提示，**绝不静默处理**
- 导入前**自动生成一份当前数据的快照备份**，防止误操作覆盖
- 导入模式：**全量覆盖**（先清空再写入）。不做增量合并 —— 合并需要冲突解决策略，
  对单机单用户场景是过度设计

### CSV 导出格式

```
日期,时间,账本,一级分类,二级分类,类型,金额(元),备注,标签
2026-08-27,12:30,日常,餐饮,午餐,支出,28.50,公司楼下,
```

CSV 为**单向导出**（仅供 Excel 查看分析），不支持导入。

---

## 11. 风险与应对

| 风险 | 影响 | 应对 |
|---|---|---|
| Gradle 同步失败 / 依赖下载超时 | 阻塞一切 | 第 0 期强制配置国内镜像源；这是最常见的卡点 |
| keystore 丢失 | 无法升级，只能卸载重装丢数据 | keystore 文件与备份 JSON 一同存网盘 |
| 手机丢失且未备份 | 全部数据丢失 | 第 4 期的备份提醒横幅是刚需，不是锦上添花 |
| 记账操作太繁琐导致弃用 | 项目实际失败 | 第 2 期后强制真实使用两周，以摩擦感为最高优先级迭代目标 |
| Room schema 变更导致崩溃 | 升级后打不开 | 开启 `exportSchema = true`，每次改表必须写 Migration，**严禁用 `fallbackToDestructiveMigration`** |
| 中途想加回「账户模型」 | 需大规模数据迁移 | 见 1.2 节的反悔成本提示；真要加请当作正式迁移立项 |

---

## 12. 后续开发执行约定

1. 本文档是开发的**唯一依据**。每次开发会话开始时先阅读本文档。
2. 严格按第 9 节的分期推进，**一期一验收**，不跳期、不合并期。
3. 任何偏离本文档的设计变更，**先改文档、写明理由，再改代码**。
4. 数据模型（第 5 节）的三条不可动摇决策，任何情况下不得违反。
5. 遇到构建错误，把**终端原始报错**完整提供，不要只描述现象。

---

## 附录：需求澄清记录

以下为定稿前确认的关键结论，用于追溯设计依据：

| 问题 | 结论 |
|---|---|
| 使用范围 | 纯单机，一台安卓手机 |
| 需求方是否写代码 | 不写，代码由 AI 生成；需求方负责构建与验收 |
| 「类型多」的含义 | ① 分类多（几十个二级分类）② 账目性质多 |
| 分析诉求 | 月度总额、分类占比饼图、预算预警、趋势对比 |
| 是否要账户模型 | **不要**，接受放弃净资产曲线 |
| 借贷 / 报销 | **不做**，用标签代替 |
| 开发环境 | 未安装，愿意投入一个晚上配置 |
| 备份方式 | 手动导出 JSON/CSV |
| 账本隔离度 | 共享分类，独立统计 |
| 统计范围 | 可切换：当前账本 / 全部账本汇总 |
| 统计周期 | 自然月 |
| 设备系统 | Android 12 及以上 → minSdk 31 |

> 注：需求方提供的参考站点 `https://bill.youqian.pro/#pic1` 因服务返回 429
> 未能成功抓取，本方案未参考其内容。该站点为产品落地页，主要提供 UI 观感，
> 不影响架构决策。如需对照补充 UI 细节，可后续重试抓取。

---

## 13. Apple Design 实现约定与审查修复（v1.1）

> 理由：第 2～4 期功能闭环后，UI 按 Apple HIG 做视觉与动效打磨。审查发现若干实现偏差，
> 已对照源码核实后修复。本节记录**当前代码必须遵守的约定**，避免回退。

### 13.1 视觉与动效组件

| 组件 | 位置 | 约定 |
|---|---|---|
| `AppleSegmentedControl` | `ui/common/AppleComponents.kt` | iOS 胶囊分段；选中指示器使用弹簧位移；暴露 `selected` 语义 |
| `AppleCard` / `AppleListDivider` | 同上 | Inset Grouped 卡片 + 左侧缩进分割线；设置页等分组列表必须复用，禁止再手写一套 Card |
| `appleClickable` / `applePressAnimation` | `ui/common/AppleMotion.kt` | 单一 InteractionSource；按下立刻 `snapTo` 缩放，释放用弹簧回弹；**禁止**再叠一层 `pointerInput` / 第二套 press 动画 |
| `ProvideAppleAccessibility` | 同上，由 `JiZhangTheme` 注入 | 通过 `ContentObserver` **持续监听** `ANIMATOR_DURATION_SCALE`；为 0 时 `LocalReducedMotion = true` |
| 触觉反馈 | `NumericKeyboard` | 仅「完成 / 清空」触发，普通数字键不震动 |

### 13.2 预算「全部账本」口径（审查属实，已修）

`BudgetDao.getBudgetsForMonth(yearMonth, ledgerId)`：

- `ledgerId > 0`：该账本预算，并回退 `ledgerId = 0` 的全局预算
- `ledgerId = 0`：**全部账本视图**，仅返回全局预算行

`BudgetViewModel` 选取规则（单一路径，不分支）：

每个分类只取**一条**生效预算 —— 账本预算优先，否则用 `ledgerId = 0` 的全局预算。

> ⚠️ **禁止把多条预算加总成一行显示。**
> 曾经的实现在「全部账本」视图下把各账本预算求和成一行，代表行取其中一条。
> 由此产生两个缺陷：该视图下保存预算写的是 `ledgerId = 0`，而显示的是各账本之和，
> 表现为**「改了没反应」**；删除也只删掉代表那一条，一行数字凭空少一截。
> 一行必须 1:1 对应一条 `budgets` 记录，编辑与删除才有确定语义。
>
> 因此「全部账本」视图只显示全局预算，各账本的单独预算在对应账本视图里查看与修改，
> 并在页面顶部用一行说明文字告知这一范围，避免用户以为账本预算丢了。
> 该视图保留「新增预算」入口 —— 它是创建 `ledgerId = 0` 全局预算的唯一途径。

支出用量必须与预算行的账本范围对齐：`ledgerId = 0` 的全局预算按**全部账本**统计用量；本账本预算按本账本统计。禁止在单账本视图里用本账本支出去填全局预算进度（会系统性偏低）。

预算页切账本是**页面内状态**（`MutableStateFlow`），**禁止**写 `UserPreferences.currentLedgerId`。首页 / 记一笔才持久化当前账本；分析页同样不落盘。

### 13.2.1 自绘图表的命中判定

`drawArc` 的描边以椭圆边界为**中心线**、向两侧各扩 `stroke / 2`，因此可见环带是
`outer - stroke/2 .. outer + stroke/2`（外侧被画布裁掉）。

饼图点击命中带必须用 `outer - stroke/2 .. outer`。曾用整个 `stroke` 作内径，
导致命中区整体内偏半个笔宽：环的外侧一半点不动，环内侧一圈没画东西的地方反而可点。

扇区描边用 `StrokeCap.Butt`，不要 `Round` —— 圆头会让相邻扇区互相盖住，
边界与角度判定对不齐。

### 13.2.2 页面转场与触控反馈规格（v1.4）

依据 WWDC 2018《Designing Fluid Interfaces》。**这些数值是推导出来的，不是调出来的，不要随手改。**

**一律用弹簧，禁止用固定时长的 `tween`。** 预设时长的曲线无法响应新输入，观感机械；
弹簧从当前屏幕值出发，被打断/反向时不跳变。

Apple 用「阻尼比 + 响应时间」描述弹簧，Compose 用 `dampingRatio + stiffness`，换算（mass = 1）：

```
stiffness = (2π / response)²

response 0.40s → 247    0.35s → 322    0.30s → 439    0.25s → 632    0.12s → 2740
```

| 用途 | dampingRatio | response | stiffness |
|---|---|---|---|
| 页面 push / pop 位移 | 1.0（无回弹） | 0.35s | 322 |
| 模态卡片升起 | 0.8（略带弹性） | 0.30s | 439 |
| 模态卡片下沉 | 1.0 | 0.30s | 439 |
| 触控按下 | 1.0 | 0.12s | 2740 |
| 触控抬手回弹 | 1.0 | 0.25s | 632 |

硬约束：

1. **临界阻尼是默认值。** 回弹只给「手势本身带了动量」的交互（甩、拖拽释放）。
   点击触发的页面跳转和按钮按下都没有动量，加回弹显得轻浮。模态卡片是例外
   —— 它在语义上是被推上来的一张实体卡片，用 Apple 抽屉规格 0.8 / 0.3s。
2. **进出共用同一条弹簧、走同一条路。** 从右侧推入必须向右侧退出；`pushEnter`/`popExit`
   与 `pushExit`/`popEnter` 严格互逆。曾经 push 用 360ms + EaseOut、pop 用 300ms + EaseInOut，
   长度和曲线都不对称，回程无法retrace来路。
3. **不透明整屏页面之间禁止交叉淡入淡出。** 两个不透明页面混合会让中间帧发灰。
   iOS 的 push 只有位移视差，没有淡入、没有缩放。曾经 push 同时叠了
   位移 −20% + 淡出到 0.85 + 缩放到 0.96 三个变换，互相打架，读起来是糊而不是层次。
4. **视差比例 30%。** 够读出「底层页面退到后面去了」，又不会离开视野太多。
5. **`IntOffset` 弹簧必须设 `visibilityThreshold = IntOffset.VisibilityThreshold`。**
   否则弹簧在亚像素级别拖长尾，表现为转场迟迟不结束。
6. **触控反馈发生在 pointer-down，不等抬手**，且**不用 `snapTo`** ——
   直接跳变到 0.96 是一次可见的「啪」，要用一条很快的弹簧压下去。
7. Reduced Motion 下去掉全部位移与视差，只留 150ms 交叉淡入淡出 —— 减弱动态效果
   不等于没有反馈，而是换成不引起眩晕的等价物。

未做（下一步候选）：**边缘滑动返回手势**。iOS 的「流体感」很大程度来自可以用手指
把页面拖回来、并在中途反向。这需要 1:1 跟手 + 释放时按速度投影落点 + 速度接力到弹簧，
是一项独立功能，不在本次转场打磨范围内。



- 文件读取必须在 `SettingsViewModel.readBackupFile()` 内用 `viewModelScope` + `Dispatchers.IO` 完成
- **禁止**在 Composable / ActivityResult 回调里 `CoroutineScope(Dispatchers.IO).launch`
- 选择器 MIME 限定 `application/json`；导出/导入按钮在 `isExporting || isImporting` 时忽略点击
- 待确认内容放在 `SettingsUiState.pendingImportJson`，确认后再 `importJsonBackup`

### 13.4 列表与图表

- 流水列表：每日 Header 与**每条记录**各自作为 Lazy 条目，禁止把整天记录塞进一个 `item`
- 环形图：按扇区角度命中；中空与环外不导航；TalkBack 用 `contentDescription` 朗读分类占比
- 搜索：输入框绑定即时 `_filter` / `uiState.filter`；**仅查询**走 `debounce(300)` + `distinctUntilChanged`，禁止把关键字 UI 也延后 300ms
- 预算弹窗：打开时若有一级分类，默认「分类预算」并预选第一项；无分类则默认「总预算」

### 13.5 审查结论对照（避免重复误修）

| 原审查项 | 核实 |
|---|---|
| FAB 同时绑 `onClick` 与 `appleBounceClick` 导致双击 | **不属实**（当前 FAB 仅 Material `onClick`） |
| 环形图点击永远跳第一名分类 | **已过时**（当时已按角度命中）；中空仍可点、无障碍缺失 **属实，已修** |
| 记一笔只显示二级分类 | **已过时**（已展示全部一级+二级） |
| Reduced Motion 只读一次 | **属实，已修** |
| 键盘双层 press 动画 | **属实，已修** |
| 分段选择器无滑动指示器 | **属实，已修** |

---

## 14. v1.2 设计回写与运行期修复

> 理由：代码已偏离 §3 / §3.1 / §5.1 / §5 / §10，且预算写入因 UNIQUE 对 NULL 失效导致「改总预算不生效」。按第 12 节约定先改文档再改代码。

| 原文档 | 现约定 | 理由 |
|---|---|---|
| §3 图表库 Vico 2.x | Compose Canvas 手绘饼图与折线 | 场景足够简单；Vico 依赖已删除 |
| §10 固定 `Documents/JiZhang/` + 保留 10 份 | SAF 用户选目录；内部快照仅 3 份防误导入 | 应用私有目录卸载即删，且 Android 11+ 对网盘不可见 |
| §3.1 未写 `gradle.properties` | 必须含 `android.useAndroidX=true` | 缺此项 `checkDebugAarMetadata` 直接失败 |
| §5.1 `BudgetEntity.ledgerId` / `categoryId` 可空 | 均 `NOT NULL`；`0` = 全部账本 / 总预算 | SQLite UNIQUE 视 NULL 互不相等，总预算会重复插入且界面读到旧行 |
| §5 未记版本升级 | version 1→2→3，见 §5.4 | 每次改表必须写 Migration |

运行期行为（v1.2 必须遵守）：

- 设置总预算：`categoryId = 0`，走 upsert，不得再 `insert` 新行
- 预算页 / 分析页切账本不改首页当前账本
- 全局预算进度按全账本支出计算
- 饼图点击必须同时判定角度与半径（环带 `innerR..outerR`）
- 总预算从 `effectiveBudgets` 取 `categoryId = 0` 的行；**不要**再提供 `getTotalBudgetForMonth` 作为正路
