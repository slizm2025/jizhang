package com.example.jizhang.ui.nav

sealed class Screen(val route: String) {
    data object FluidSplash : Screen("fluid_splash")
    data object List : Screen("list")
    data object AddRecord : Screen("add_record?recordId={recordId}&epochDay={epochDay}&accountId={accountId}") {
        fun createRoute(
            recordId: Long? = null,
            epochDay: Long? = null,
            accountId: Long? = null
        ): String {
            val params = buildList {
                if (recordId != null) add("recordId=$recordId")
                if (epochDay != null) add("epochDay=$epochDay")
                if (accountId != null) add("accountId=$accountId")
            }
            return if (params.isEmpty()) "add_record" else "add_record?${params.joinToString("&")}"
        }
    }
    data object Stats : Screen("stats")
    data object Budget : Screen("budget")
    data object LedgerManage : Screen("ledger_manage")
    data object CategoryManage : Screen("category_manage")
    data object Accounts : Screen("accounts")
    data object AccountDetail : Screen("account_detail/{accountId}") {
        fun createRoute(accountId: Long): String = "account_detail/$accountId"
    }
    data object Search : Screen("search?categoryId={categoryId}&type={type}&from={from}&to={to}&ledgerId={ledgerId}&keyword={keyword}&accountId={accountId}&exactNote={exactNote}") {
        const val baseRoute = "search"
        const val ACCOUNT_FILTER_NONE = -2L
        const val ACCOUNT_FILTER_UNASSIGNED = -1L

        fun createRoute(
            categoryId: Long = -1L,
            type: Int = -1,
            from: Long = -1L,
            to: Long = -1L,
            ledgerId: Long? = null,
            keyword: String? = null,
            accountId: Long? = null,
            exactNote: Boolean = false
        ): String {
            val encodedKeyword = if (!keyword.isNullOrBlank()) {
                java.net.URLEncoder.encode(keyword, "UTF-8").replace("+", "%20")
            } else {
                ""
            }
            val accountArg = accountId ?: ACCOUNT_FILTER_NONE
            return "search?categoryId=$categoryId&type=$type&from=$from&to=$to&ledgerId=${ledgerId ?: -1L}&keyword=$encodedKeyword&accountId=$accountArg&exactNote=$exactNote"
        }
    }
    data object Settings : Screen("settings")
    data object Profile : Screen("profile")
    data object RecurringBills : Screen("recurring_bills")
    data object DurableItems : Screen("durable_items")
    data object WebDavSync : Screen("webdav_sync")
}
