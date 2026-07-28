# AGENTS.md — 炉石错峰提醒助手

## 1. 项目概述

**用途**：个人家庭场景，避免两人同时使用同一《炉石传说》账号导致被顶号/强制退出。
**核心逻辑**：监测炉石 App 的运行状态，当一方启动游戏时，自动通过 QQ 通知另一方“已开始游玩”，实现错峰使用。

---

## 2. 需求清单

| 编号 | 需求描述 | 优先级 |
|------|----------|--------|
| R1 | 实时监测《炉石传说》应用前后台状态 | P0 |
| R2 | 游戏启动/切换至前台时，自动发送 QQ 消息提醒对方 | P0 |
| R3 | 配置对方的 QQ 号（或 QQ 机器人接口）作为通知目标 | P0 |
| R4 | 可选：游戏退出/切后台时发送“已结束”通知 | P1 |
| R5 | 低功耗、无感运行：安装配置后无需常开 App，由系统托管无障碍服务承担监测 | P1 |
| R6 | 简化开发，优先使用现有 SDK/API，不自行实现复杂协议 | P0 |

---

## 3. 技术方案

### 3.1 监测炉石运行状态

Android 获取其他应用前台状态有几种方式：

| 方案 | 原理 | 复杂度 | 兼容性 | 推荐度 |
|------|------|--------|--------|--------|
| **UsageStatsManager** | 系统提供的应用使用统计 API | 低 | Android 5.0+，需用户授权 | ★★★★★ |
| **AccessibilityService** | 无障碍服务监听窗口变化 | 低 | 全版本，需用户手动开启 | ★★★★☆ |
| 轮询 ActivityManager.getRunningTasks | 读取运行任务栈 | 低 | Android 5.0+ 受限 | ★★☆☆☆ |

**推荐组合（方案 A：混合无感监测）**：
- **主方案**：`AccessibilityService` 监听 `TYPE_WINDOW_STATE_CHANGED` 事件，事件驱动识别炉石包名。由系统进程托管，App 被杀仍能运行，毫秒级响应、近乎零耗电，用户无感。
- **兜底方案**：`MonitoringService` 前台服务内用 `UsageStatsManager` 每 30 秒轮询一次，覆盖 MIUI 偶发丢事件、悬浮窗/分屏场景事件不全的情况。
- **降级策略**：无障碍未开启或被系统重置时，自动加大轮询频率（5 秒）作为唯一数据源，并在主界面提醒用户重新开启无障碍。

> 选择理由：目标设备为小米/红米（MIUI/澎湃OS），不使用 ADB/Shizuku。AccessibilityService 一旦在系统设置里开启，由系统持续托管，比普通前台服务更难被杀；事件驱动让 App 99% 时间空闲，符合"无感"。

### 3.2 QQ 消息发送方案

QQ 官方未提供个人对个人的直接 API，有以下几种简化快捷方案：

| 方案 | 实现方式 | 前提条件 | 推荐度 |
|------|----------|----------|--------|
| **QQ Bot (go-cqhttp / Mirai / Lagrange)** | 自建 QQ 机器人，通过 HTTP API 发送消息 | 需准备一个小号作为机器人 | ★★★★★ |
| **企业微信/钉钉 webhook** | 若对方接受，可换用支持 webhook 的 IM | 注册企业微信/钉钉机器人 | ★★★★☆ |
| **系统分享 (Intent)** | 触发系统分享弹窗手动发送 | 非自动化，不符合需求 | ★☆☆☆☆ |

**推荐方案**：
采用 **go-cqhttp** 或 **Lagrange.Core** 部署一个 QQ 机器人：
1. 准备一个小号作为机器人账号。
2. 在同一局域网内（或云服务器/Termux/Android 本地）运行 go-cqhttp。
3. App 检测到炉石启动后，通过 HTTP POST 调用机器人 API 发送消息。

**接口示例**：
```http
POST http://<机器人地址>:<端口>/send_private_msg
Content-Type: application/json

{
  "user_id": 对方QQ号,
  "message": "【炉石提醒】我已开始玩炉石传说，请勿登录避免冲突。"
}
```

### 3.3 架构设计

```
┌──────────────────────────────────────────────────────────┐
│ 系统托管层（无界面，App 被杀仍运行）                        │
│  ┌────────────────────────────────────────────────────┐  │
│  │ HearthstoneAccessibilityService                     │  │
│  │  onAccessibilityEvent(TYPE_WINDOW_STATE_CHANGED)   │  │
│  │  → 识别炉石包名 → 推状态事件给 MonitoringService     │  │
│  └──────────────────────┬─────────────────────────────┘  │
└─────────────────────────┼────────────────────────────────┘
                          │ 事件（毫秒级，主路径）
                          ▼
┌──────────────────────────────────────────────────────────┐
│ 应用进程层（前台服务，静默通知 IMPORTANCE_MIN）             │
│  ┌────────────────────────────────────────────────────┐  │
│  │ MonitoringService (ForegroundService)               │  │
│  │  - 状态机 Idle ↔ Playing（去重，避免重复发送）        │  │
│  │  - 兜底轮询：UsageStatsHelper 每 30s 校验一次         │  │
│  │  - 无障碍异常时降级 5s 轮询                           │  │
│  └──────────────────────┬─────────────────────────────┘  │
│                         │ HTTP POST                       │
│  ┌──────────────────────▼─────────────────────────────┐  │
│  │ Notifier → QQ Bot API                               │  │
│  └────────────────────────────────────────────────────┘  │
└─────────────────────────┬────────────────────────────────┘
                          ▼ HTTP
┌──────────────────────────────────────────────────────────┐
│ go-cqhttp / Lagrange 机器人（本地 Termux / NAS / 云）       │
│  (QQ 小号)                                                │
└─────────────────────────┬────────────────────────────────┘
                          ▼ QQ 协议
                    [对方 QQ 账号]
```

---

## 4. 核心模块设计

### 4.1 包名与常量

```kotlin
// 炉石传说国服包名（视安装版本确认）
const val HEARTHSTONE_PACKAGE = "com.blizzard.wtcg.hearthstone"

// 炉石传说外服包名（如有需要）
const val HEARTHSTONE_PACKAGE_INTL = "com.blizzard.wtcg.hearthstone.android"
```

### 4.2 状态监测（无障碍事件驱动 + 前台服务兜底）

**HearthstoneAccessibilityService**（系统托管，无界面，App 被杀仍运行——无感的关键）：
```kotlin
class HearthstoneAccessibilityService : AccessibilityService() {
    // 监听 TYPE_WINDOW_STATE_CHANGED
    // 命中炉石包名 → 通过 LocalBroadcast / MutableStateFlow 推给 MonitoringService
    // 不发 HTTP、不维护状态机，职责单一
}
```

**res/xml/accessibility_service_config.xml**：
```xml
<accessibility-service
    android:accessibilityEventTypes="typeWindowStateChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagDefault"
    android:canRetrieveWindowContent="false"
    android:notificationTimeout="100"
    android:packageNames="" />
```
> `packageNames` 留空监听全部应用（便于感知"切后台"事件）；填炉石包名更省电但会丢失退出事件，建议留空由状态机判断。`canRetrieveWindowContent=false` 不读取窗口内容，仅用包名，最小化隐私。

**MonitoringService**（前台服务，状态机 + 发送 + 兜底轮询）：
```kotlin
class MonitoringService : Service() {
    // 事件来源 1：HearthstoneAccessibilityService 推送（毫秒级，主路径）
    // 事件来源 2：UsageStatsHelper 兜底轮询（默认 30s，无障碍异常时降级 5s）
    // 状态机 Idle ↔ Playing，去重避免重复发送
    // 前台通知用 IMPORTANCE_MIN（静默，不弹窗不响铃）
}
```

**状态机**：
```
[Idle] --炉石前台--> [Playing] --发送"开始"通知
[Playing] --炉石后台/退出--> [Idle] --发送"结束"通知（可选）
```

**通信方式**：无障碍服务运行在系统进程，与 `MonitoringService`（应用进程）通过 `LocalBroadcastManager` 或共享 `MutableStateFlow` 通信；服务未启动时，无障碍服务先 `startForegroundService` 拉起它再投递事件。

### 4.3 配置管理 (ConfigManager)

```kotlin
data class Config(
    val botBaseUrl: String,      // 如: http://192.168.1.100:5700
    val targetQQ: Long,          // 对方 QQ 号
    val notifyOnStart: Boolean = true,
    val notifyOnEnd: Boolean = false,
    val pollIntervalMs: Long = 30000L,         // 兜底轮询间隔（无障碍正常时）
    val pollIntervalFallbackMs: Long = 5000L,  // 降级轮询间隔（无障碍未开启/异常时）
    val accessibilityEnabled: Boolean = true   // 是否已启用无障碍（运行时检测回写）
)
```

### 4.4 通知发送器 (Notifier)

```kotlin
class Notifier(private val config: Config) {
    suspend fun sendStartNotification() {
        postMessage("【炉石提醒】我已开始玩炉石传说，请勿登录避免冲突。")
    }

    suspend fun sendEndNotification() {
        postMessage("【炉石提醒】我已结束游玩，现在可以登录了。")
    }

    private suspend fun postMessage(text: String) { ... }
}
```

---

## 5. 项目目录结构

```
hearthstone-reminder/                    # Android Studio 项目根目录
├── app/                                 # 主应用模块
│   ├── src/
│   │   └── main/
│   │       ├── AndroidManifest.xml      # 权限声明、组件注册
│   │       ├── java/com/example/hearthstonereminder/
│   │       │   ├── MainActivity.kt              # 主界面（配置+控制+权限引导）
│   │       │   ├── HearthstoneAccessibilityService.kt # 无障碍服务：事件源（系统托管）
│   │       │   ├── MonitoringService.kt         # 前台服务：状态机+发送+兜底轮询
│   │       │   ├── ConfigManager.kt             # 配置管理（SharedPreferences）
│   │       │   ├── Notifier.kt                  # QQ Bot 通知发送器
│   │       │   ├── UsageStatsHelper.kt          # UsageStatsManager 封装（兜底轮询）
│   │       │   ├── AccessibilityHelper.kt       # 无障碍开启状态检测/跳转设置
│   │       │   ├── constants/                   # 常量定义
│   │       │   │   └── AppConstants.kt          # 炉石包名等常量
│   │       │   └── data/                        # 数据模型
│   │       │       └── Config.kt                # 配置数据类
│   │       └── res/
│   │           ├── xml/
│   │           │   └── accessibility_service_config.xml # 无障碍服务配置
│   │           ├── layout/
│   │           │   └── activity_main.xml        # 主界面布局
│   │           ├── values/
│   │           │   ├── strings.xml              # 字符串资源
│   │           │   └── colors.xml               # 颜色资源
│   │           └── drawable/                    # 图标资源
│   └── build.gradle.kts                 # 依赖配置
├── gradle/
├── build.gradle.kts                     # 项目级构建配置
├── settings.gradle.kts                  # 模块配置
└── README.md                            # 项目说明

docs/                                    # 文档目录
└── superpowers/
    └── plans/                           # 实现计划文档
```

---

## 6. 开发阶段划分

### 阶段 1：项目初始化与权限配置

**目标**：创建 Android 项目，配置必要权限，搭建基础框架。

**验收标准**：
| 检查项 | 验收条件 |
|--------|----------|
| 项目创建 | Android Studio 项目创建成功，Kotlin 语言，minSDK 21 |
| 权限声明 | `AndroidManifest.xml` 包含 `INTERNET`、`PACKAGE_USAGE_STATS`、`FOREGROUND_SERVICE`，并注册 `HearthstoneAccessibilityService`（含 `BIND_ACCESSIBILITY_SERVICE` 权限与 `accessibility_service_config.xml`） |
| 依赖配置 | `build.gradle.kts` 添加 `retrofit` 或 `ktor-client`、`kotlinx-coroutines` |
| 目录结构 | 目录结构符合上述设计，关键文件（含 `res/xml/accessibility_service_config.xml`）已创建 |

**设备同步与测试步骤**：
1. 使用 Android Studio 打开项目，等待 Gradle Sync 完成
2. 通过 USB 连接 Android 设备（开启 USB 调试），选择设备运行 `app` 模块
3. 验证 App 能正常安装并打开主界面

**完成标志**：项目可正常编译构建，App 能在设备上安装启动。

---

### 阶段 2：配置管理模块

**目标**：实现配置存储与读取功能，支持 QQ Bot 地址、目标 QQ 号等配置项。

**验收标准**：
| 检查项 | 验收条件 |
|--------|----------|
| Config 数据类 | 定义完整：`botBaseUrl`、`targetQQ`、`notifyOnStart`、`notifyOnEnd`、`pollIntervalMs`、`pollIntervalFallbackMs`、`accessibilityEnabled` |
| ConfigManager | 实现 `saveConfig()`、`loadConfig()`、`isConfigured()` 方法 |
| SharedPreferences | 配置持久化到 SP，重启 App 后配置不丢失 |

**设备同步与测试步骤**：
1. 运行 `adb install -r app/build/outputs/apk/debug/app-debug.apk` 安装最新版本
2. 在 App 中填写测试配置（机器人地址、QQ 号）并保存
3. 完全退出 App 后重新打开，验证配置是否自动恢复

**adb 调试命令**：
```bash
# 查看 SharedPreferences 内容（需 root 或使用 ContentProvider）
adb shell run-as com.example.hearthstonereminder cat shared_prefs/hearthstone_reminder_config.xml
```

**完成标志**：配置可写入、读取、判断是否已配置。

---

### 阶段 3：状态监测模块（无障碍为主 + 兜底轮询）

**目标**：实现炉石传说运行状态监测，主路径用无障碍事件，兜底用 UsageStats 轮询。

**验收标准**：
| 检查项 | 验收条件 |
|--------|----------|
| HearthstoneAccessibilityService | 监听 `TYPE_WINDOW_STATE_CHANGED`，命中炉石包名时推事件给 `MonitoringService` |
| accessibility_service_config.xml | 仅监听 `typeWindowStateChanged`，`canRetrieveWindowContent=false` |
| UsageStatsHelper | 封装 `getForegroundPackage()`，作为兜底轮询数据源 |
| AccessibilityHelper | 检测无障碍是否开启，未开启则跳转 `Settings.ACTION_ACCESSIBILITY_SETTINGS` |
| 包名常量 | 定义 `HEARTHSTONE_PACKAGE`、`HEARTHSTONE_PACKAGE_INTL` |

**设备同步与测试步骤**：
1. 安装并启动 App，按引导开启「使用记录访问权限」和「无障碍服务」（在系统设置中找到"炉石错峰提醒"并开启）
2. 在 App 中点击测试按钮，验证 `getForegroundPackage()` 返回当前包名
3. 打开其他 App（如微信），观察日志验证无障碍事件被捕获但未命中炉石
4. **关键验证**：打开炉石传说，日志显示无障碍事件命中 `com.blizzard.wtcg.hearthstone`，状态切到 Playing
5. 临时关闭无障碍，验证兜底轮询（30s 内）仍能检出炉石前台

**adb 调试命令**：
```bash
# 查看当前前台活动（验证兜底轮询返回值）
adb shell dumpsys activity activities | grep "mResumedActivity"

# 查看无障碍服务是否已启用
adb shell settings get secure enabled_accessibility_services

# 查看无障碍事件日志
adb logcat -s HearthstoneAccessibilityService:D
```

**完成标志**：无障碍开启时毫秒级检出炉石前台；无障碍关闭时兜底轮询在 30s 内检出。

---

### 阶段 4：QQ 通知发送模块

**目标**：实现通过 QQ Bot HTTP API 发送消息的功能。

**验收标准**：
| 检查项 | 验收条件 |
|--------|----------|
| Notifier 类 | 实现 `sendStartNotification()`、`sendEndNotification()` 方法 |
| HTTP 调用 | 使用 Retrofit/Ktor 调用 `POST /send_private_msg` 接口 |
| 状态缓存 | 避免重复发送通知（同一状态下不重复调用） |

**设备同步与测试步骤**：
1. 在设备上启动 QQ Bot（go-cqhttp/Lagrange），确保与设备在同一局域网
2. 在 App 中配置机器人地址（如 `http://192.168.1.100:5700`）和目标 QQ 号
3. 点击发送测试消息按钮，验证手机 QQ 能收到提醒消息
4. 连续点击多次，验证不会重复发送

**adb 调试命令**：
```bash
# 查看应用日志（过滤 HTTP 请求）
adb logcat -s Notifier:D
```

**完成标志**：传入有效配置后，调用 `sendStartNotification()` 能成功发送 QQ 消息。

---

### 阶段 5：前台服务与主界面

**目标**：实现 MonitoringService 前台服务，集成状态监测与通知发送。

**验收标准**：
| 检查项 | 验收条件 |
|--------|----------|
| MonitoringService | 继承 `Service`，实现前台服务启动逻辑，接收无障碍事件 + 兜底轮询双源 |
| 轮询机制 | 默认 30s 兜底轮询；无障碍异常时降级 5s |
| 状态机 | 实现 `Idle ↔ Playing` 状态转换，去重，正确触发通知 |
| 前台保活 | 启动服务后显示静默常驻通知（`IMPORTANCE_MIN`，不弹窗不响铃） |
| 主界面 | `MainActivity` 显示配置表单、服务开关、当前状态、无障碍/权限引导入口 |

**设备同步与测试步骤**：
1. 在 App 中点击「启动监测」按钮，验证状态栏出现静默常驻通知（不弹窗）
2. **关键验证**：打开炉石传说，秒级收到 QQ 提醒消息（无障碍事件触发）
3. 切换回 App，验证界面状态已更新为「正在玩炉石」
4. 关闭炉石传说，验证界面状态恢复为「空闲」（如启用结束通知则收到消息）
5. 关闭无障碍服务，验证兜底轮询在 30s 内仍能检出并提醒

**adb 调试命令**：
```bash
# 查看服务状态
adb shell dumpsys activity services | grep MonitoringService

# 查看应用通知
adb shell dumpsys notification | grep com.example.hearthstonereminder

# 强制停止服务（测试重启）
adb shell am stopservice com.example.hearthstonereminder/.MonitoringService
```

**完成标志**：启动服务后，打开炉石能收到 QQ 提醒消息。

---

### 阶段 6：集成测试与优化

**目标**：端到端测试，优化用户体验与后台保活。

**验收标准**：
| 检查项 | 验收条件 |
|--------|----------|
| 端到端测试 | 启动 App → 配置机器人 → 启动服务 → 打开炉石 → 收到 QQ 通知 |
| 后台保活 | 切换 App 到后台，服务持续运行，检测正常 |
| 电池优化引导 | 引导用户开启忽略电池优化 |
| 错误处理 | 网络异常时静默失败，不崩溃 |

**设备同步与测试步骤**：
1. **完整流程测试**：重启设备 → 打开 App → 启动服务 → 打开炉石 → 收到通知
2. **后台保活测试**：启动服务后，使用其他 App 30 分钟，返回验证服务仍在运行
3. **电池优化设置**：按 App 引导开启「忽略电池优化」和「自启动」
4. **网络异常测试**：关闭设备 Wi-Fi，打开炉石，验证 App 不崩溃

**adb 调试命令**：
```bash
# 模拟后台运行（Home键）
adb shell input keyevent 3

# 唤醒并返回 App
adb shell input keyevent 26  # 亮屏
adb shell am start -n com.example.hearthstonereminder/.MainActivity

# 查看服务运行状态（长时间测试）
watch -n 10 "adb shell dumpsys activity services | grep MonitoringService"
```

**完成标志**：完整流程跑通，服务稳定运行。

---

## 6.1 设备测试环境准备

**前置条件**：
- Android 设备（Android 5.0+，推荐 Android 10+）
- 已开启「开发者选项」和「USB 调试」
- 已安装 Android Studio（含 Android SDK）
- QQ Bot 运行在同一局域网（推荐在设备上用 Termux 运行 go-cqhttp）

**QQ Bot 本地部署方案（推荐）**：
1. 在 Android 设备上安装 Termux
2. 在 Termux 中运行 `pkg install git openssl`
3. 下载并运行 go-cqhttp 或 Lagrange.Core
4. 使用 `adb reverse tcp:5700 tcp:5700` 转发端口，App 可访问 `http://localhost:5700`

---

## 7. 快速启动指南（简化开发）

### 7.1 最小可行产品 (MVP) 步骤

1. **创建 Android 项目**：Empty Activity，Kotlin，最低 API 21。
2. **申请权限与注册组件**：
   - `PACKAGE_USAGE_STATS`（兜底轮询）、`INTERNET`、`FOREGROUND_SERVICE`
   - 注册 `HearthstoneAccessibilityService`（含 `accessibility_service_config.xml`）
   - 注册 `MonitoringService`（前台服务，`foregroundServiceType=dataSync`）
3. **实现无障碍事件源**：`HearthstoneAccessibilityService` 监听 `TYPE_WINDOW_STATE_CHANGED`，命中炉石包名推事件。
4. **实现兜底轮询**：`UsageStatsHelper.getForegroundPackage()`，默认 30s 一次，无障碍异常时 5s。
5. **搭建 QQ 机器人**（推荐 Lagrange.Core，无头且易于部署）：
   - 在 PC 或 Termux 中运行。
   - 记录 HTTP API 地址。
6. **App 内填写配置**：机器人地址 + 对方 QQ 号。
7. **启动前台服务**：接收无障碍事件 + 兜底轮询，状态变更时调用 HTTP 接口，前台通知用 `IMPORTANCE_MIN` 静默。
8. **MIUI 权限引导**：无障碍开关 → 自启动 → 省电策略无限制。

### 5.2 推荐技术栈

| 层级 | 技术选型 |
|------|----------|
| 语言 | Kotlin |
| 异步 | Kotlin Coroutines |
| 网络 | Retrofit 或 Ktor Client |
| 后台保活 | ForegroundService + Notification（IMPORTANCE_MIN 静默） |
| 事件监测 | AccessibilityService（主） + UsageStatsManager（兜底） |
| QQ Bot | Lagrange.Core 或 go-cqhttp |

### 5.3 避免过度设计

- 不引入数据库，配置用 `SharedPreferences` 即可。
- 不引入复杂 UI，单页面设置项足够。
- 不处理网络异常重试，失败静默即可。
- 不实现用户系统，双方各装一个 App，各自配置。

---

## 6. 权限与系统设置

### 6.1 AndroidManifest.xml

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.PACKAGE_USAGE_STATS"
    tools:ignore="ProtectedPermissions" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<!-- Android 14+ 前台服务类型权限 -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />

<!-- 前台服务：状态机 + 兜底轮询 + 发送 -->
<service android:name=".MonitoringService"
    android:foregroundServiceType="dataSync"
    android:exported="false" />

<!-- 无障碍服务：事件源（系统托管，无界面） -->
<service android:name=".HearthstoneAccessibilityService"
    android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"
    android:exported="false">
    <intent-filter>
        <action android:name="android.accessibilityservice.AccessibilityService" />
    </intent-filter>
    <meta-data
        android:name="android.accessibilityservice"
        android:resource="@xml/accessibility_service_config" />
</service>
```

### 6.2 运行时引导

App 启动时检查并引导用户开启（MIUI/澎湃OS 必做三步）：
1. **无障碍服务**（核心）：跳转 `Settings.ACTION_ACCESSIBILITY_SETTINGS`，找到"炉石错峰提醒"并开启。系统托管，App 被杀仍运行，是无感监测的关键。
2. **使用记录访问权限**（兜底轮询需要）：跳转 `Settings.ACTION_USAGE_ACCESS_SETTINGS`
3. **自启动允许**（MIUI 必做）：引导进入「应用信息 → 自启动」，开启自启动
4. **省电策略无限制**（MIUI 必做）：引导进入「应用信息 → 耗电保护」，设为"无限制"
5. **忽略电池优化**：跳转 `Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`

> App 启动时通过 `AccessibilityHelper.isAccessibilityEnabled()` 检测无障碍状态；若运行中被 MIUI 重置，主界面显眼提示"无障碍已关闭，请重新开启"，同时自动切换到 5s 降级轮询。

---

## 7. 风险提示

1. **QQ 机器人封号风险**：使用 go-cqhttp / Lagrange 等第三方协议存在被腾讯检测风险，建议使用不常用的小号作为机器人。
2. **MIUI 无障碍被重置**：MIUI/澎湃OS 系统升级或省电策略可能关闭无障碍服务，App 启动时需检测并提醒重新开启；兜底轮询保证此期间不致盲。
3. **国产 ROM 后台限制**：MIUI、ColorOS 等对前台服务限制严格，需引导用户设置"自启动"+"省电策略无限制"。
4. **事件丢失场景**：炉石悬浮窗/分屏可能漏发无障碍事件，由 30s 兜底轮询覆盖。
5. **隐私合规**：无障碍仅识别包名、`canRetrieveWindowContent=false` 不读取窗口内容；UsageStats 仅查包名；不上传任何其他数据。

---

## 8. 后续可扩展（非 MVP）

- 接入微信企业机器人或钉钉 webhook 作为 QQ 的替代通道。
- 增加微信小程序推送（Server 酱、PushPlus 等）。
- 增加游玩时长统计与展示。
- 增加双人状态同步（双方都能看到对方是否在线）。
