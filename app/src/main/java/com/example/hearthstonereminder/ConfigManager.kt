package com.example.hearthstonereminder

import android.content.Context
import android.content.SharedPreferences
import com.example.hearthstonereminder.data.Config

/**
 * 配置管理器：负责将 [Config] 持久化到 SharedPreferences，
 * 并在 App 重启后恢复配置。
 *
 * 主构造函数直接接受 [SharedPreferences]，便于测试注入；
 * 生产环境可通过 [create] 工厂方法从 [Context] 创建。
 */
class ConfigManager(private val prefs: SharedPreferences) {

    /**
     * 保存配置到 SharedPreferences。
     */
    fun saveConfig(config: Config) {
        prefs.edit()
            .putString(KEY_BOT_BASE_URL, config.botBaseUrl)
            .putLong(KEY_TARGET_QQ, config.targetQQ)
            .putBoolean(KEY_NOTIFY_ON_START, config.notifyOnStart)
            .putBoolean(KEY_NOTIFY_ON_END, config.notifyOnEnd)
            .putLong(KEY_POLL_INTERVAL_MS, config.pollIntervalMs)
            .putLong(KEY_POLL_INTERVAL_FALLBACK_MS, config.pollIntervalFallbackMs)
            .putBoolean(KEY_ACCESSIBILITY_ENABLED, config.accessibilityEnabled)
            .apply()
    }

    /**
     * 从 SharedPreferences 读取配置。
     * 若从未保存过配置，返回带默认值的 [Config]。
     */
    fun loadConfig(): Config {
        return Config(
            botBaseUrl = prefs.getString(KEY_BOT_BASE_URL, "") ?: "",
            targetQQ = prefs.getLong(KEY_TARGET_QQ, 0L),
            notifyOnStart = prefs.getBoolean(KEY_NOTIFY_ON_START, true),
            notifyOnEnd = prefs.getBoolean(KEY_NOTIFY_ON_END, false),
            pollIntervalMs = prefs.getLong(KEY_POLL_INTERVAL_MS, DEFAULT_POLL_INTERVAL_MS),
            pollIntervalFallbackMs = prefs.getLong(
                KEY_POLL_INTERVAL_FALLBACK_MS,
                DEFAULT_POLL_INTERVAL_FALLBACK_MS
            ),
            accessibilityEnabled = prefs.getBoolean(KEY_ACCESSIBILITY_ENABLED, DEFAULT_ACCESSIBILITY_ENABLED)
        )
    }

    /**
     * 判断必要配置是否完整：机器人地址非空且目标 QQ 号有效。
     * 通知开关与轮询间隔有默认值，不参与校验。
     */
    fun isConfigured(): Boolean {
        val config = loadConfig()
        return config.botBaseUrl.isNotBlank() && config.targetQQ > 0L
    }

    /**
     * 清空所有配置（用于调试/重置）。
     */
    fun clearConfig() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val PREFS_NAME = "hearthstone_reminder_config"

        private const val KEY_BOT_BASE_URL = "bot_base_url"
        private const val KEY_TARGET_QQ = "target_qq"
        private const val KEY_NOTIFY_ON_START = "notify_on_start"
        private const val KEY_NOTIFY_ON_END = "notify_on_end"
        private const val KEY_POLL_INTERVAL_MS = "poll_interval_ms"
        private const val KEY_POLL_INTERVAL_FALLBACK_MS = "poll_interval_fallback_ms"
        private const val KEY_ACCESSIBILITY_ENABLED = "accessibility_enabled"

        private const val DEFAULT_POLL_INTERVAL_MS = 30000L
        private const val DEFAULT_POLL_INTERVAL_FALLBACK_MS = 5000L
        private const val DEFAULT_ACCESSIBILITY_ENABLED = true

        /** 生产环境通过 [Context] 创建实例。 */
        fun create(context: Context): ConfigManager {
            return ConfigManager(
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            )
        }
    }
}
