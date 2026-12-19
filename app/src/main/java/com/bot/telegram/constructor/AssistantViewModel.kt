package com.bot.telegram.constructor

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bot.telegram.constructor.ui.studio.assistant.createAssistant
import kotlinx.coroutines.launch

/** Retains drafts and in-flight replies across window size changes, without saving credentials in a Bundle. */
class AssistantViewModel(application: Application) : AndroidViewModel(application) {
    val controller = createAssistant(viewModelScope, application.noBackupFilesDir.resolve("assistant"), desktop = false)

    init {
        viewModelScope.launch { controller.load() }
    }
}
