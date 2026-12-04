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
    data object Search : Screen("search?categoryId={categoryId}&type={type}&from={from}&to={to}&ledgerId={ledgerId}") {
        const val baseRoute = "search"
        fun createRoute(categoryId: Long, type: Int, from: Long, to: Long, ledgerId: Long?): String =
            "search?categoryId=$categoryId&type=$type&from=$from&to=$to&ledgerId=${ledgerId ?: -1L}"
    }
    data object Settings : Screen("settings")
    data object Profile : Screen("profile")
    data object RecurringBills : Screen("recurring_bills")
    data object WebDavSync : Screen("webdav_sync")
}
