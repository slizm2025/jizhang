package com.example.jizhang

import android.app.Application
import com.example.jizhang.di.ServiceLocator

class JiZhangApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
        // 注意：预置数据的写入只在 AppDatabase 的 Room Callback.onCreate 中进行一次，
        // 此处不得重复触发 seedDatabase()，否则两个协程会同时读到 count() == 0 而灌入两份数据。
    }
}
