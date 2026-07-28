package com.example.hearthstonereminder.data

data class Config(
    val botBaseUrl: String = "",            // 如: http://192.168.1.100:5700
    val targetQQ: Long = 0L,                // 对方 QQ 号
    val notifyOnStart: Boolean = true,      // 游戏开始时是否通知
    val notifyOnEnd: Boolean = false,       // 游戏结束时是否通知
    val pollIntervalMs: Long = 5000L        // 轮询间隔（毫秒）
)
