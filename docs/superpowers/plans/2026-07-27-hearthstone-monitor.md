# 炉石错峰提醒助手 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 开发一个 Android 应用，监测《炉石传说》运行状态并通过 QQ 机器人发送通知，实现家庭错峰游玩。

**Architecture:** 使用 UsageStatsManager 轮询监测前台应用包名，通过前台服务保活，检测到炉石启动时调用 QQ Bot HTTP API 发送消息。配置存储在 SharedPreferences，UI 为单页面设置。

**Tech Stack:** Kotlin, Coroutines, Retrofit, AndroidX, go-cqhttp/Lagrange.Core

---

## 项目目录结构

```
hearthstone-monitor/
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── AndroidManifest.xml
│   │   │   ├── java/com/example/hearthstonemonitor/
│   │   │   │   ├── MainActivity.kt          # 主界面（配置 + 状态显示）
│   │   │   │   ├── MonitoringService.kt     # 前台服务：轮询 + 状态监测
│   │   │   │   ├── UsageStatsHelper.kt      # UsageStatsManager 封装
│   │   │   │   ├── Notifier.kt              # QQ Bot HTTP 请求封装
│   │   │   │   ├── Config.kt                # 配置数据类
│   │   │   │   └── ConfigManager.kt         # SharedPreferences 读写
│   │   │   └── res/
│   │   │       ├── layout/activity_main.xml
│   │   │       ├── values/strings.xml
│   │   │       └── drawable/ic_launcher_background.xml
│   │   └── test/                            # 单元测试
│   └── build.gradle.kts
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── gradlew
```

---

## 阶段划分与验收标准

| 阶段 | 目标 | 验收标准 |
|------|------|----------|
| **Phase 1: 项目初始化** | 创建 Android 项目框架 | 项目可编译，Gradle 同步成功 |
| **Phase 2: 配置管理** | 实现配置数据类与 SharedPreferences 读写 | 配置可保存/读取，支持 botBaseUrl、targetQQ 等字段 |
| **Phase 3: 状态监测** | 实现 UsageStats 查询与前台服务轮询 | 能正确识别炉石包名，状态变化触发回调 |
| **Phase 4: QQ 通知** | 实现 HTTP 调用 QQ Bot API | 成功发送测试消息，机器人收到并转发 |
| **Phase 5: 主界面** | 实现配置页面与服务控制 | 用户可输入配置、启动/停止服务、查看当前状态 |
| **Phase 6: 权限引导** | 引导用户开启必要权限 | App 启动时检测并跳转权限设置页面 |

---

## Task 1: 项目初始化

**Files:**
- Create: `app/build.gradle.kts`
- Create: `build.gradle.kts`
- Create: `settings.gradle.kts`
- Create: `gradle.properties`
- Create: `app/src/main/AndroidManifest.xml`

**Phase 1 验收标准:** 项目可编译，Gradle 同步成功，包含基本依赖（Kotlin、Coroutines、Retrofit、AndroidX）

- [ ] **Step 1: 创建 settings.gradle.kts**

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "HearthstoneMonitor"
include(":app")
```

- [ ] **Step 2: 创建 build.gradle.kts (root)**

```kotlin
plugins {
    id("com.android.application") version "8.5.1" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}
```

- [ ] **Step 3: 创建 gradle.properties**

```properties
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
android.enableJetifier=true
kotlin.code.style=official
```

- [ ] **Step 4: 创建 app/build.gradle.kts**

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.hearthstonemonitor"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.hearthstonemonitor"
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    viewBinding {
        enable = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}
```

- [ ] **Step 5: 创建 AndroidManifest.xml**

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.PACKAGE_USAGE_STATS"
        tools:ignore="ProtectedPermissions" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />

    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.HearthstoneMonitor">
        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <service
            android:name=".MonitoringService"
            android:foregroundServiceType="dataSync"
            android:exported="false" />
    </application>

</manifest>
```

- [ ] **Step 6: 创建主题样式**

Create `app/src/main/res/values/themes.xml`:
```xml
<resources xmlns:tools="http://schemas.android.com/tools">
    <style name="Theme.HearthstoneMonitor" parent="Theme.MaterialComponents.DayNight.NoActionBar">
        <item name="colorPrimary">@color/purple_500</item>
        <item name="colorSecondary">@color/purple_700</item>
        <item name="statusBarColor">@color/purple_500</item>
    </style>
</resources>
```

- [ ] **Step 7: 创建颜色资源**

Create `app/src/main/res/values/colors.xml`:
```xml
<resources>
    <color name="purple_500">#6200EE</color>
    <color name="purple_700">#3700B3</color>
    <color name="teal_200">#03DAC5</color>
    <color name="white">#FFFFFF</color>
    <color name="black">#000000</color>
    <color name="gray">#9E9E9E</color>
</resources>
```

- [ ] **Step 8: 创建字符串资源**

Create `app/src/main/res/values/strings.xml`:
```xml
<resources>
    <string name="app_name">炉石错峰提醒</string>
    <string name="bot_url_hint">QQ 机器人地址，如 http://192.168.1.100:5700</string>
    <string name="qq_hint">对方 QQ 号</string>
    <string name="start_service">启动监测</string>
    <string name="stop_service">停止监测</string>
    <string name="status_idle">当前状态：空闲</string>
    <string name="status_playing">当前状态：正在玩炉石</string>
    <string name="status_monitoring">监测中</string>
    <string name="status_not_monitoring">未监测</string>
    <string name="save_config">保存配置</string>
    <string name="test_notification">测试通知</string>
    <string name="permission_usage_stats">需要开启使用记录访问权限</string>
    <string name="permission_battery">需要允许忽略电池优化</string>
    <string name="foreground_notification_title">炉石监测中</string>
    <string name="foreground_notification_text">正在监测炉石传说运行状态</string>
</resources>
```

- [ ] **Step 9: 验证项目可编译**

Run: `./gradlew :app:compileDebugKotlin`
Expected: SUCCESS

- [ ] **Step 10: Commit**

```bash
git add build.gradle.kts settings.gradle.kts gradle.properties app/build.gradle.kts app/src/main/AndroidManifest.xml app/src/main/res/
git commit -m "chore: initialize Android project with dependencies"
```

---

## Task 2: 配置管理模块

**Files:**
- Create: `app/src/main/java/com/example/hearthstonemonitor/Config.kt`
- Create: `app/src/main/java/com/example/hearthstonemonitor/ConfigManager.kt`

**Phase 2 验收标准:** Config 数据类包含所有必要字段，ConfigManager 能正确读写 SharedPreferences

- [ ] **Step 1: 创建 Config 数据类**

```kotlin
data class Config(
    val botBaseUrl: String = "",
    val targetQQ: Long = 0L,
    val notifyOnStart: Boolean = true,
    val notifyOnEnd: Boolean = false,
    val pollIntervalMs: Long = 5000L
)
```

- [ ] **Step 2: 创建 ConfigManager**

```kotlin
import android.content.Context
import android.content.SharedPreferences

class ConfigManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("hearthstone_monitor_config", Context.MODE_PRIVATE)

    fun save(config: Config) {
        prefs.edit()
            .putString("bot_base_url", config.botBaseUrl)
            .putLong("target_qq", config.targetQQ)
            .putBoolean("notify_on_start", config.notifyOnStart)
            .putBoolean("notify_on_end", config.notifyOnEnd)
            .putLong("poll_interval_ms", config.pollIntervalMs)
            .apply()
    }

    fun load(): Config {
        return Config(
            botBaseUrl = prefs.getString("bot_base_url", "") ?: "",
            targetQQ = prefs.getLong("target_qq", 0L),
            notifyOnStart = prefs.getBoolean("notify_on_start", true),
            notifyOnEnd = prefs.getBoolean("notify_on_end", false),
            pollIntervalMs = prefs.getLong("poll_interval_ms", 5000L)
        )
    }
}
```

- [ ] **Step 3: 编写单元测试**

Create `app/src/test/java/com/example/hearthstonemonitor/ConfigManagerTest.kt`:
```kotlin
import org.junit.Test
import org.junit.Assert.*

class ConfigManagerTest {
    
    @Test
    fun testConfigDataClass() {
        val config = Config(
            botBaseUrl = "http://localhost:5700",
            targetQQ = 1234567890L,
            notifyOnStart = true,
            notifyOnEnd = false,
            pollIntervalMs = 5000L
        )
        
        assertEquals("http://localhost:5700", config.botBaseUrl)
        assertEquals(1234567890L, config.targetQQ)
        assertTrue(config.notifyOnStart)
        assertFalse(config.notifyOnEnd)
        assertEquals(5000L, config.pollIntervalMs)
    }
    
    @Test
    fun testConfigDefaults() {
        val config = Config()
        assertEquals("", config.botBaseUrl)
        assertEquals(0L, config.targetQQ)
        assertTrue(config.notifyOnStart)
        assertFalse(config.notifyOnEnd)
        assertEquals(5000L, config.pollIntervalMs)
    }
}
```

- [ ] **Step 4: 运行测试**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/example/hearthstonemonitor/Config.kt app/src/main/java/com/example/hearthstonemonitor/ConfigManager.kt app/src/test/java/com/example/hearthstonemonitor/ConfigManagerTest.kt
git commit -m "feat: add Config data class and ConfigManager with SharedPreferences"
```

---

## Task 3: 状态监测工具

**Files:**
- Create: `app/src/main/java/com/example/hearthstonemonitor/UsageStatsHelper.kt`
- Create: `app/src/main/java/com/example/hearthstonemonitor/HearthstoneConstants.kt`

**Phase 3 验收标准:** UsageStatsHelper 能正确获取当前前台应用包名，常量定义正确

- [ ] **Step 1: 创建常量文件**

```kotlin
const val HEARTHSTONE_PACKAGE = "com.blizzard.wtcg.hearthstone"
const val HEARTHSTONE_PACKAGE_INTL = "com.blizzard.wtcg.hearthstone.android"

val HEARTHSTONE_PACKAGES = listOf(HEARTHSTONE_PACKAGE, HEARTHSTONE_PACKAGE_INTL)
```

- [ ] **Step 2: 创建 UsageStatsHelper**

```kotlin
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.text.format.DateUtils

class UsageStatsHelper(private val context: Context) {

    fun getForegroundPackage(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            return null
        }

        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

        val endTime = System.currentTimeMillis()
        val startTime = endTime - DateUtils.DAY_IN_MILLIS

        val queryUsageStats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            startTime,
            endTime
        )

        if (queryUsageStats.isEmpty()) {
            return null
        }

        var recentStats: UsageStats? = null
        for (usageStats in queryUsageStats) {
            if (recentStats == null ||
                usageStats.lastTimeUsed > recentStats.lastTimeUsed
            ) {
                recentStats = usageStats
            }
        }

        return recentStats?.packageName
    }

    fun isHearthstoneForeground(): Boolean {
        val foregroundPackage = getForegroundPackage()
        return HEARTHSTONE_PACKAGES.contains(foregroundPackage)
    }

    fun hasUsageStatsPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            return true
        }

        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

        val endTime = System.currentTimeMillis()
        val startTime = endTime - DateUtils.DAY_IN_MILLIS

        val stats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            startTime,
            endTime
        )

        return stats.isNotEmpty()
    }
}
```

- [ ] **Step 3: 编写单元测试**

Create `app/src/test/java/com/example/hearthstonemonitor/HearthstoneConstantsTest.kt`:
```kotlin
import org.junit.Test
import org.junit.Assert.*

class HearthstoneConstantsTest {
    
    @Test
    fun testPackageConstants() {
        assertEquals("com.blizzard.wtcg.hearthstone", HEARTHSTONE_PACKAGE)
        assertEquals("com.blizzard.wtcg.hearthstone.android", HEARTHSTONE_PACKAGE_INTL)
    }
    
    @Test
    fun testPackageListContainsBoth() {
        assertTrue(HEARTHSTONE_PACKAGES.contains(HEARTHSTONE_PACKAGE))
        assertTrue(HEARTHSTONE_PACKAGES.contains(HEARTHSTONE_PACKAGE_INTL))
        assertEquals(2, HEARTHSTONE_PACKAGES.size)
    }
}
```

- [ ] **Step 4: 运行测试**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/example/hearthstonemonitor/HearthstoneConstants.kt app/src/main/java/com/example/hearthstonemonitor/UsageStatsHelper.kt app/src/test/java/com/example/hearthstonemonitor/HearthstoneConstantsTest.kt
git commit -m "feat: add UsageStatsHelper for detecting foreground app and Hearthstone constants"
```

---

## Task 4: QQ 通知发送器

**Files:**
- Create: `app/src/main/java/com/example/hearthstonemonitor/Notifier.kt`
- Create: `app/src/main/java/com/example/hearthstonemonitor/QqBotApi.kt`

**Phase 4 验收标准:** Notifier 能正确构建 HTTP 请求，API 接口定义正确，测试消息能发送成功

- [ ] **Step 1: 创建 QQ Bot API 接口**

```kotlin
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Url

data class SendMessageRequest(
    val user_id: Long,
    val message: String
)

data class SendMessageResponse(
    val retcode: Int,
    val status: String,
    val data: Map<String, Any>?
)

interface QqBotApi {
    @POST
    fun sendPrivateMessage(
        @Url url: String,
        @Body request: SendMessageRequest
    ): Call<SendMessageResponse>
}
```

- [ ] **Step 2: 创建 Notifier**

```kotlin
import android.util.Log
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class Notifier(private val config: Config) {
    private val TAG = "Notifier"

    suspend fun sendStartNotification() {
        postMessage("【炉石提醒】我已开始玩炉石传说，请勿登录避免冲突。")
    }

    suspend fun sendEndNotification() {
        postMessage("【炉石提醒】我已结束游玩，现在可以登录了。")
    }

    suspend fun sendTestNotification() {
        postMessage("【炉石提醒】测试消息：通知功能正常。")
    }

    private suspend fun postMessage(text: String) {
        if (config.botBaseUrl.isEmpty() || config.targetQQ == 0L) {
            Log.w(TAG, "Bot URL or target QQ not configured")
            return
        }

        try {
            val retrofit = Retrofit