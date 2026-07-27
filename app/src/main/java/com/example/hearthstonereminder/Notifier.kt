package com.example.hearthstonereminder

import com.example.hearthstonereminder.data.Config

class Notifier(private val config: Config) {

    suspend fun sendStartNotification() {
        // TODO: 发送"已开始游玩"通知
    }

    suspend fun sendEndNotification() {
        // TODO: 发送"已结束游玩"通知
    }

    private suspend fun postMessage(text: String) {
        // TODO: 通过 Retrofit 调用 QQ Bot API
    }
}
