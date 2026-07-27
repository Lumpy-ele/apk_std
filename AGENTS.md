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
| R5 | 低功耗运行，避免常驻后台被系统杀死 | P1 |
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

**推荐组合**：
- **主方案**：`UsageStatsManager` 轮询最近使用应用包名（`com.blizzard.wtcg.hearthstone`）
- **备用方案**：`AccessibilityService` 作为兜底，确保部分国产 ROM 杀后台后仍能感知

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
┌─────────────────┐
│   Android App   │
│  ┌───────────┐  │
│  │ 状态监测器 │  │  ← UsageStatsManager / AccessibilityService
│  │ (轮询/事件)│  │
│  └─────┬─────┘  │
│        │ 触发   │
│  ┌─────┴─────┐  │
│  │ 通知发送器 │  │  ← HTTP Client 调用 QQ Bot API
│  └───────────┘  │
└─────────────────┘
         │
         ▼ HTTP
┌─────────────────┐
│  go-cqhttp 机器人│  ← 可部署在本地 Termux、NAS、或云服务器
│  (QQ 小号)      │
└─────────────────┘
         │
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

### 4.2 状态监测服务 (MonitoringService)

```kotlin
class MonitoringService : Service() {
    // 轮询间隔：5-10 秒
    // 检测到包名变化时触发通知
    // 状态缓存：避免重复发送
}
```

**状态机**：
```
[Idle] --检测到炉石前台--> [Playing] --发送"开始"通知
[Playing] --检测到炉石后台--> [Idle] --发送"结束"通知（可选）
```

### 4.3 配置管理 (ConfigManager)

```kotlin
data class Config(
    val botBaseUrl: String,      // 如: http://192.168.1.100:5700
    val targetQQ: Long,          // 对方 QQ 号
    val notifyOnStart: Boolean = true,
    val notifyOnEnd: Boolean = false,
    val pollIntervalMs: Long = 5000L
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
│   │       │   ├── MainActivity.kt      # 主界面（配置+控制）
│   │       │   ├── MonitoringService.kt # 前台服务：轮询+状态监测
│   │       │   ├── ConfigManager.kt     # 配置管理（SharedPreferences）
│   │       │   ├── Notifier.kt          # QQ Bot 通知发送器
│   │       │   ├── UsageStatsHelper.kt  # UsageStatsManager 封装
│   │       │   ├── constants/           # 常量定义
│   │       │   │   └── AppConstants.kt  # 炉石包名等常量
│   │       │   └── data/                # 数据模型
│   │       │       └── Config.kt        # 配置数据类
│   │       └── res/
│   │           ├── layout/
│   │           │   └── activity_main.xml # 主界面布局
│   │           ├── values/
│   │           │   ├── strings.xml      # 字符串资源
│   │           │   └── colors.xml       # 颜色资源
│   │           └── drawable/            # 图标资源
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
| 权限声明 | `AndroidManifest.xml` 包含 `INTERNET`、`PACKAGE_USAGE_STATS`、`FOREGROUND_SERVICE` |
| 依赖配置 | `build.gradle.kts` 添加 `retrofit` 或 `ktor-client`、`kotlinx-coroutines` |
| 目录结构 | 目录结构符合上述设计，关键文件已创建 |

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
| Config 数据类 | 定义完整：`botBaseUrl`、`targetQQ`、`notifyOnStart`、`notifyOnEnd`、`pollIntervalMs` |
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

### 阶段 3：状态监测模块

**目标**：实现炉石传说应用运行状态监测功能。

**验收标准**：
| 检查项 | 验收条件 |
|--------|----------|
| UsageStatsHelper | 封装 `getForegroundPackage()` 方法，返回当前前台包名 |
| 权限引导 | App 启动时检查权限，未授权则跳转系统设置页面 |
| 包名常量 | 定义 `HEARTHSTONE_PACKAGE`、`HEARTHSTONE_PACKAGE_INTL` |

**设备同步与测试步骤**：
1. 安装并启动 App，首次打开会引导授权「使用记录访问权限」
2. 手动授权后，在 App 中点击测试按钮，验证能正确返回当前包名
3. 打开其他 App（如微信），再次测试，验证返回值为其他包名
4. **关键验证**：打开炉石传说，验证返回值为 `com.blizzard.wtcg.hearthstone`

**adb 调试命令**：
```bash
# 查看当前前台活动（验证工具类返回值是否正确）
adb shell dumpsys activity activities | grep "mResumedActivity"
```

**完成标志**：手动调用 `getForegroundPackage()` 能正确返回当前前台应用包名。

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
| MonitoringService | 继承 `Service`，实现前台服务启动逻辑 |
| 轮询机制 | 按配置间隔轮询前台包名，检测炉石状态变化 |
| 状态机 | 实现 `Idle ↔ Playing` 状态转换，正确触发通知 |
| 前台保活 | 启动服务后显示常驻通知，系统不自动杀死 |
| 主界面 | `MainActivity` 显示配置表单、服务开关、当前状态 |

**设备同步与测试步骤**：
1. 在 App 中点击「启动监测」按钮，验证状态栏出现常驻通知
2. **关键验证**：打开炉石传说，5-10 秒内收到 QQ 提醒消息
3. 切换回 App，验证界面状态已更新为「监测中」
4. 关闭炉石传说，验证界面状态恢复为「空闲」（如启用结束通知则收到消息）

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
2. **申请权限**：
   - `PACKAGE_USAGE_STATS`（UsageStatsManager）
   - `INTERNET`（访问 QQ Bot）
   - `FOREGROUND_SERVICE`（保活）
3. **实现 UsageStats 查询**：封装一个工具类，返回当前前台包名。
4. **搭建 QQ 机器人**（推荐 Lagrange.Core，无头且易于部署）：
   - 在 PC 或 Termux 中运行。
   - 记录 HTTP API 地址。
5. **App 内填写配置**：机器人地址 + 对方 QQ 号。
6. **启动前台服务**：轮询 + 状态变更时调用 HTTP 接口。

### 5.2 推荐技术栈

| 层级 | 技术选型 |
|------|----------|
| 语言 | Kotlin |
| 异步 | Kotlin Coroutines |
| 网络 | Retrofit 或 Ktor Client |
| 后台保活 | ForegroundService + Notification |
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

<service android:name=".MonitoringService"
    android:foregroundServiceType="dataSync" />
```

### 6.2 运行时引导

App 启动时检查并引导用户开启：
1. **使用记录访问权限**：跳转 `Settings.ACTION_USAGE_ACCESS_SETTINGS`
2. **忽略电池优化**：跳转 `Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
3. （可选）**无障碍服务**：如采用 AccessibilityService 方案

---

## 7. 风险提示

1. **QQ 机器人封号风险**：使用 go-cqhttp / Lagrange 等第三方协议存在被腾讯检测风险，建议使用不常用的小号作为机器人。
2. **后台限制**：国产 ROM（MIUI、ColorOS 等）对后台服务限制严格，需引导用户手动设置“允许后台运行”和“自启动”。
3. **隐私合规**：仅监测炉石包名，不上传任何其他数据。

---

## 8. 后续可扩展（非 MVP）

- 接入微信企业机器人或钉钉 webhook 作为 QQ 的替代通道。
- 增加微信小程序推送（Server 酱、PushPlus 等）。
- 增加游玩时长统计与展示。
- 增加双人状态同步（双方都能看到对方是否在线）。
