package com.example.jizhang.ui.nav

sealed class Screen(val route: String) {
    data object FluidSplash : Screen("fluid_splash")
    data object List : Screen("list")
    data object AddRecord : Screen("add_record?recordId={recordId}&epochDay={epochDay}") {
        fun createRoute(recordId: Long? = null, epochDay: Long? = null): String {
            val params = buildList {
                if (recordId != null) add("recordId=$recordId")
                if (epochDay != null) add("epochDay=$epochDay")
            }
            return if (params.isEmpty()) "add_record" else "add_record?${params.joinToString("&")}"
        }
    }
    data object Stats : Screen("stats")
    data object Budget : Screen("budget")
    data object LedgerManage : Screen("ledger_manage")
    data object CategoryManage : Screen("category_manage")
    data object Search : Screen("search?categoryId={categoryId}&type={type}&from={from}&to={to}&ledgerId={ledgerId}&keyword={keyword}") {
        const val baseRoute = "search"
        fun createRoute(
            categoryId: Long = -1L,
            type: Int = -1,
            from: Long = -1L,
            to: Long = -1L,
            ledgerId: Long? = null,
            keyword: String? = null
        ): String {
            val encodedKeyword = if (!keyword.isNullOrBlank()) {
                java.net.URLEncoder.encode(keyword, "UTF-8").replace("+", "%20")
            } else {
                ""
            }
            return "search?categoryId=$categoryId&type=$type&from=$from&to=$to&ledgerId=${ledgerId ?: -1L}&keyword=$encodedKeyword"
        }
    }
    data object Settings : Screen("settings")
    data object Profile : Screen("profile")
    data object RecurringBills : Screen("recurring_bills")
    data object DurableItems : Screen("durable_items")
    data object WebDavSync : Screen("webdav_sync")
}
