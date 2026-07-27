package com.example.hearthstonereminder

import android.content.Context
import android.content.SharedPreferences
import com.example.hearthstonereminder.data.Config

class ConfigManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveConfig(config: Config) {
        // TODO: 保存配置到 SharedPreferences
    }

    fun loadConfig(): Config? {
        // TODO: 从 SharedPreferences 读取配置
        return null
    }

    fun isConfigured(): Boolean {
        // TODO: 判断配置是否完整
        return false
    }

    companion object {
        private const val PREFS_NAME = "hearthstone_reminder_config"
    }
}
