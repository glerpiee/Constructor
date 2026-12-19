package com.bot.telegram.constructor.generator.templates.cpp_project

import com.bot.telegram.constructor.generator.templates.BotTemplate
import com.bot.telegram.constructor.model.BotLanguage
import com.bot.telegram.constructor.model.BotProject

/**
 * Шаблон нативного C++ проекта (Clang++ / Make / C++20).
 * Компилирует высокопроизводительный бинарник непосредственно внутри среды Linux/Termux.
 */
object CppProjectTemplate : BotTemplate {
    override val id: String = "cpp_project"
    override val name: String = "C++ Project (Clang++ / C++20)"
    override val description: String = "Telegram Bot API на C++20 с libcurl или WinHTTP"
    override val language: BotLanguage = BotLanguage.CPP

    override fun generateFiles(project: BotProject): Map<String, String> =
        com.bot.telegram.constructor.generator.GraphProgram.files(project)
}
