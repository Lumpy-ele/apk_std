package com.example.hearthstonereminder.data

data class Config(
    val botBaseUrl: String = "",                        // 如: http://192.168.1.100:5700
    val targetQQ: Long = 0L,                            // 对方 QQ 号
    val notifyOnStart: Boolean = true,                  // 游戏开始时是否通知
    val notifyOnEnd: Boolean = false,                   // 游戏结束时是否通知
    val pollIntervalMs: Long = 30000L,                  // 兜底轮询间隔（无障碍正常时）
    val pollIntervalFallbackMs: Long = 5000L,           // 降级轮询间隔（无障碍未开启/异常时）
    val accessibilityEnabled: Boolean = true            // 是否已启用无障碍（运行时检测回写）
)
