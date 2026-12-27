package com.example

import android.content.Context
import com.example.data.JarvisDatabase
import com.example.data.JarvisRepository
import com.example.data.SettingsStore
import com.example.platform.AiRepository
import com.example.platform.AppControlManager
import com.example.platform.FirebaseAiRepository
import com.example.platform.TaskEngine
import com.example.voice.SilenceController
import com.example.voice.VoiceEngine

class JarvisAppContainer private constructor(context: Context) {
    private val appContext = context.applicationContext

    val database: JarvisDatabase = JarvisDatabase.getInstance(appContext)
    val settingsStore: SettingsStore = SettingsStore(appContext)
    val repository: JarvisRepository = JarvisRepository(database, settingsStore)
    val silenceController: SilenceController = SilenceController(appContext)
    val appControlManager: AppControlManager = AppControlManager(appContext)
    val aiRepository: AiRepository = FirebaseAiRepository()
    val taskEngine: TaskEngine = TaskEngine(repository, appControlManager, silenceController)

    // Voice callbacks are attached by the active ViewModel
    var onVoiceStopCallback: ((String) -> Unit)? = null
    var onVoiceWakeCallback: ((String) -> Unit)? = null
    var onVoiceCommandCallback: ((String) -> Unit)? = null
    var onVoiceSendUltronCallback: ((String) -> Unit)? = null
    var onVoiceReturnJarvisCallback: (() -> Unit)? = null

    val voiceEngine: VoiceEngine = VoiceEngine(
        context = appContext,
        silenceController = silenceController,
        onStopDetected = { phrase -> onVoiceStopCallback?.invoke(phrase) },
        onWakeDetected = { remainder -> onVoiceWakeCallback?.invoke(remainder) },
        onCommandTranscript = { transcript -> onVoiceCommandCallback?.invoke(transcript) },
        onSendUltron = { remainder -> onVoiceSendUltronCallback?.invoke(remainder) },
        onReturnJarvis = { onVoiceReturnJarvisCallback?.invoke() }
    )

    companion object {
        @Volatile
        private var INSTANCE: JarvisAppContainer? = null

        fun getInstance(context: Context): JarvisAppContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: JarvisAppContainer(context).also { INSTANCE = it }
            }
        }

        fun getOrNull(): JarvisAppContainer? = INSTANCE
    }
}
