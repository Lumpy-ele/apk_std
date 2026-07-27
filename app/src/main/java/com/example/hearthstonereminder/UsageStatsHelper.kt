package com.example.hearthstonereminder

import android.app.usage.UsageStatsManager
import android.content.Context

class UsageStatsHelper(context: Context) {

    private val usageStatsManager: UsageStatsManager? =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    fun getForegroundPackage(): String? {
        // TODO: 查询 UsageStatsManager 获取当前前台应用包名
        return null
    }

    companion object {
        fun hasUsageStatsPermission(context: Context): Boolean {
            // TODO: 检查是否已授权 PACKAGE_USAGE_STATS
            return false
        }
    }
}
