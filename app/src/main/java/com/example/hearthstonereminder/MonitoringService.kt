package com.example.hearthstonereminder

import android.app.Service
import android.content.Intent
import android.os.IBinder

class MonitoringService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // TODO: 启动前台服务并轮询检测炉石状态
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        // TODO: 停止轮询
    }
}
