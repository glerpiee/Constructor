package com.bot.telegram.constructor.generator.templates

import com.bot.telegram.constructor.model.BotLanguage
import com.bot.telegram.constructor.model.BotProject

/**
 * Базовый контракт для шаблона генерации бота.
 * Каждый шаблон генерирует полностью изолированный набор файлов,
 * зависимостей (requirements.txt / package.json), скриптов старта (start.sh)
 * и переменных окружения (.env).
 */
interface BotTemplate {
    val id: String
    val name: String
    val description: String
    val language: BotLanguage

    /**
     * Генерирует словарь путей и содержимого файлов проекта.
     * Пути относительны к корневому каталогу бота (/data/data/com.termux/files/projects/<bot_id>/).
     */
    fun generateFiles(project: BotProject): Map<String, String>
}
