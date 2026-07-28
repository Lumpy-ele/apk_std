package com.example.hearthstonereminder

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.example.hearthstonereminder.data.Config

/**
 * [ConfigManager] 单元测试。
 *
 * 直接注入内存版 [FakeSharedPreferences]，无需 Context / Robolectric / Mockito。
 */
class ConfigManagerTest {

    private lateinit var fakePrefs: FakeSharedPreferences
    private lateinit var configManager: ConfigManager

    @Before
    fun setUp() {
        fakePrefs = FakeSharedPreferences()
        configManager = ConfigManager(fakePrefs)
    }

    @Test
    fun `loadConfig returns defaults when never saved`() {
        val config = configManager.loadConfig()

        assertEquals("", config.botBaseUrl)
        assertEquals(0L, config.targetQQ)
        assertTrue(config.notifyOnStart)
        assertFalse(config.notifyOnEnd)
        assertEquals(30000L, config.pollIntervalMs)
        assertEquals(5000L, config.pollIntervalFallbackMs)
        assertTrue(config.accessibilityEnabled)
    }

    @Test
    fun `isConfigured returns false when nothing saved`() {
        assertFalse(configManager.isConfigured())
    }

    @Test
    fun `isConfigured returns false when only bot url set`() {
        configManager.saveConfig(Config(botBaseUrl = "http://localhost:5700", targetQQ = 0L))
        assertFalse(configManager.isConfigured())
    }

    @Test
    fun `isConfigured returns false when only target qq set`() {
        configManager.saveConfig(Config(botBaseUrl = "", targetQQ = 123456L))
        assertFalse(configManager.isConfigured())
    }

    @Test
    fun `isConfigured returns false when bot url is blank`() {
        configManager.saveConfig(Config(botBaseUrl = "   ", targetQQ = 123456L))
        assertFalse(configManager.isConfigured())
    }

    @Test
    fun `saveConfig and loadConfig round trip`() {
        val original = Config(
            botBaseUrl = "http://192.168.1.100:5700",
            targetQQ = 1234567890L,
            notifyOnStart = false,
            notifyOnEnd = true,
            pollIntervalMs = 8000L,
            pollIntervalFallbackMs = 4000L,
            accessibilityEnabled = false
        )

        configManager.saveConfig(original)
        val loaded = configManager.loadConfig()

        assertEquals(original, loaded)
    }

    @Test
    fun `isConfigured returns true after saving complete config`() {
        configManager.saveConfig(
            Config(
                botBaseUrl = "http://192.168.1.100:5700",
                targetQQ = 1234567890L
            )
        )
        assertTrue(configManager.isConfigured())
    }

    @Test
    fun `saveConfig overwrites previous values`() {
        configManager.saveConfig(
            Config(
                botBaseUrl = "http://old:5700",
                targetQQ = 111L,
                notifyOnStart = true,
                notifyOnEnd = false,
                pollIntervalMs = 3000L,
                pollIntervalFallbackMs = 2000L,
                accessibilityEnabled = true
            )
        )
        configManager.saveConfig(
            Config(
                botBaseUrl = "http://new:5700",
                targetQQ = 222L,
                notifyOnStart = false,
                notifyOnEnd = true,
                pollIntervalMs = 7000L,
                pollIntervalFallbackMs = 6000L,
                accessibilityEnabled = false
            )
        )

        val loaded = configManager.loadConfig()
        assertEquals("http://new:5700", loaded.botBaseUrl)
        assertEquals(222L, loaded.targetQQ)
        assertFalse(loaded.notifyOnStart)
        assertTrue(loaded.notifyOnEnd)
        assertEquals(7000L, loaded.pollIntervalMs)
        assertEquals(6000L, loaded.pollIntervalFallbackMs)
        assertFalse(loaded.accessibilityEnabled)
    }

    @Test
    fun `clearConfig removes all stored values`() {
        configManager.saveConfig(
            Config(
                botBaseUrl = "http://localhost:5700",
                targetQQ = 999L
            )
        )
        assertTrue(configManager.isConfigured())

        configManager.clearConfig()

        assertFalse(configManager.isConfigured())
        val config = configManager.loadConfig()
        assertEquals("", config.botBaseUrl)
        assertEquals(0L, config.targetQQ)
    }

    @Test
    fun `config persists across new ConfigManager instance`() {
        // 模拟 App 重启：用同一个 SharedPreferences 重新创建 ConfigManager
        configManager.saveConfig(
            Config(
                botBaseUrl = "http://192.168.1.50:5800",
                targetQQ = 9876543210L,
                notifyOnStart = false,
                notifyOnEnd = true,
                pollIntervalMs = 10000L,
                pollIntervalFallbackMs = 3000L,
                accessibilityEnabled = false
            )
        )

        val newManager = ConfigManager(fakePrefs)
        val loaded = newManager.loadConfig()

        assertEquals("http://192.168.1.50:5800", loaded.botBaseUrl)
        assertEquals(9876543210L, loaded.targetQQ)
        assertFalse(loaded.notifyOnStart)
        assertTrue(loaded.notifyOnEnd)
        assertEquals(10000L, loaded.pollIntervalMs)
        assertEquals(3000L, loaded.pollIntervalFallbackMs)
        assertFalse(loaded.accessibilityEnabled)
        assertTrue(newManager.isConfigured())
    }

    /**
     * 轻量级内存 SharedPreferences：仅实现 put/get/clear 等本测试需要的方法。
     */
    private class FakeSharedPreferences : SharedPreferences {

        private val map: MutableMap<String, Any?> = mutableMapOf()
        private val listeners: MutableSet<SharedPreferences.OnSharedPreferenceChangeListener> =
            mutableSetOf()

        override fun getAll(): Map<String, *> = map.toMap()
        override fun getString(key: String, defValue: String?): String? =
            (map[key] as? String) ?: defValue
        override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
            (map[key] as? Set<String>) ?: defValues
        override fun getInt(key: String, defValue: Int): Int =
            (map[key] as? Int) ?: defValue
        override fun getLong(key: String, defValue: Long): Long =
            (map[key] as? Long) ?: defValue
        override fun getFloat(key: String, defValue: Float): Float =
            (map[key] as? Float) ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean =
            (map[key] as? Boolean) ?: defValue
        override fun contains(key: String): Boolean = map.containsKey(key)

        override fun edit(): SharedPreferences.Editor = Editor()

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener
        ) {
            listeners.add(listener)
        }

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener
        ) {
            listeners.remove(listener)
        }

        private inner class Editor : SharedPreferences.Editor {
            override fun putString(key: String, value: String?): SharedPreferences.Editor {
                map[key] = value
                return this
            }

            override fun putStringSet(
                key: String,
                values: Set<String>?
            ): SharedPreferences.Editor {
                map[key] = values
                return this
            }

            override fun putInt(key: String, value: Int): SharedPreferences.Editor {
                map[key] = value
                return this
            }

            override fun putLong(key: String, value: Long): SharedPreferences.Editor {
                map[key] = value
                return this
            }

            override fun putFloat(key: String, value: Float): SharedPreferences.Editor {
                map[key] = value
                return this
            }

            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor {
                map[key] = value
                return this
            }

            override fun remove(key: String): SharedPreferences.Editor {
                map.remove(key)
                return this
            }

            override fun clear(): SharedPreferences.Editor {
                map.clear()
                return this
            }

            override fun commit(): Boolean = true

            override fun apply() {}
        }
    }
}
