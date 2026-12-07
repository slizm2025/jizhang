package com.example.jizhang.data.db.entity

object RecordType {
    const val EXPENSE = 0   // 支出，计入消费统计
    const val INCOME = 1    // 收入，计入收入统计
    const val EXCLUDE = 2   // 不计入统计（自己转钱、理财赎回等）

    fun acceptsCategory(type: Int, categoryType: Int): Boolean =
        type == categoryType || (type == EXCLUDE && categoryType == EXPENSE)
}
