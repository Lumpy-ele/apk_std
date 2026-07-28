package com.example.hearthstonereminder

import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.hearthstonereminder.data.Config
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText

class MainActivity : AppCompatActivity() {

    private lateinit var configManager: ConfigManager

    private lateinit var etBotUrl: TextInputEditText
    private lateinit var etTargetQQ: TextInputEditText
    private lateinit var swNotifyOnStart: MaterialSwitch
    private lateinit var swNotifyOnEnd: MaterialSwitch
    private lateinit var btnSaveConfig: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        configManager = ConfigManager.create(this)

        bindViews()
        loadConfigToUi()
        setupListeners()
    }

    private fun bindViews() {
        etBotUrl = findViewById(R.id.et_bot_url)
        etTargetQQ = findViewById(R.id.et_target_qq)
        swNotifyOnStart = findViewById(R.id.sw_notify_on_start)
        swNotifyOnEnd = findViewById(R.id.sw_notify_on_end)
        btnSaveConfig = findViewById(R.id.btn_save_config)
    }

    /** 启动时从 SharedPreferences 加载配置并填充到表单。 */
    private fun loadConfigToUi() {
        val config = configManager.loadConfig()
        etBotUrl.setText(config.botBaseUrl)
        if (config.targetQQ != 0L) {
            etTargetQQ.setText(config.targetQQ.toString())
        }
        swNotifyOnStart.isChecked = config.notifyOnStart
        swNotifyOnEnd.isChecked = config.notifyOnEnd
    }

    private fun setupListeners() {
        btnSaveConfig.setOnClickListener { saveConfigFromUi() }
    }

    /** 从表单读取输入并保存到 SharedPreferences。 */
    private fun saveConfigFromUi() {
        val botUrl = etBotUrl.text?.toString()?.trim().orEmpty()
        val targetQQText = etTargetQQ.text?.toString()?.trim().orEmpty()
        val targetQQ = targetQQText.toLongOrNull() ?: 0L

        if (botUrl.isBlank() || targetQQ <= 0L) {
            Toast.makeText(this, R.string.config_invalid, Toast.LENGTH_SHORT).show()
            return
        }

        val current = configManager.loadConfig()
        val config = Config(
            botBaseUrl = botUrl,
            targetQQ = targetQQ,
            notifyOnStart = swNotifyOnStart.isChecked,
            notifyOnEnd = swNotifyOnEnd.isChecked,
            // 保留运行时字段，避免保存基础配置时被默认值覆盖
            pollIntervalMs = current.pollIntervalMs,
            pollIntervalFallbackMs = current.pollIntervalFallbackMs,
            accessibilityEnabled = current.accessibilityEnabled
        )
        configManager.saveConfig(config)

        Toast.makeText(this, R.string.config_saved, Toast.LENGTH_SHORT).show()
    }
}
