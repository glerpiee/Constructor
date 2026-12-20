package com.bot.telegram.constructor.generator.templates.python_bot

import com.bot.telegram.constructor.generator.templates.BotTemplate
import com.bot.telegram.constructor.model.*

/**
 * Единый шаблон Python-ботов (Aiogram 3.x и Telebot).
 * Обеспечивает строгую изоляцию через виртуальное окружение .venv,
 * локальную установку requirements.txt и валидный Python-синтаксис.
 */
object PythonBotTemplate : BotTemplate {
    override val id: String = "python_bot"
    override val name: String = "Python Bot (aiogram 3.x / telebot)"
    override val description: String = "Telegram-бот на Python с изолированным виртуальным окружением .venv"
    override val language: BotLanguage = BotLanguage.PYTHON

    private fun literal(value: String) = kotlinx.serialization.json.JsonPrimitive(value).toString()

    override fun generateFiles(project: BotProject): Map<String, String> {
        val enabled = project.copy(blocks = project.blocks.filter { it.statusOverride != PuzzleNodeStatus.DISABLED })
        val isBasic = project.templateId == "python_basic" || project.templateId == "telegram_basic"
        return if (isBasic) {
            generateTelebotFiles(enabled)
        } else {
            generateAiogramFiles(enabled)
        }
    }

    private fun generateAiogramFiles(project: BotProject): Map<String, String> {

        val hasBridgeBlock = project.blocks.any(BotBlock::usesBridge)
        val existingEnv = project.customFiles[".env"] ?: ""
        val bot2Token = project.resolvedBotAccounts().getOrNull(1)?.botToken?.takeIf { it.isNotBlank() }
            ?: Regex("""BOT2_TOKEN\s*=\s*(.+)""").find(existingEnv)?.groupValues?.get(1)?.trim() ?: ""
        val bridgeChatId = Regex("""BRIDGE_TARGET_CHAT_ID\s*=\s*(.+)""").find(existingEnv)?.groupValues?.get(1)?.trim() ?: ""

        val mainPy = """
import asyncio
import logging
import sys
import os
from dotenv import load_dotenv

try:
    from aiogram import Bot, Dispatcher, F
    from aiogram.enums import ParseMode
    from aiogram.client.default import DefaultBotProperties
    from aiogram.types import BotCommand
except ImportError as e:
    import sys
    print("\n" + "=" * 56)
    print("  [Constructor] ПРЕДУПРЕЖДЕНИЕ: Aiogram 3")
    print("=" * 56)
    print("Библиотека 'aiogram 3.x' не может быть запущена на текущем устройстве:")
    print(f"Причина: {e}")
    print("\nAiogram 3 требует pydantic-core, компилируемый через Rust.")
    print("Под архитектурой aarch64 на Python 3.14 компилятор Rust недоступен.")
    print("\nРЕКОМЕНДАЦИЯ:")
    print("Используйте шаблон 'Telebot' в Constructor — он на 100% написан")
    print("на чистом Python, мгновенно запускается и не требует компиляции!")
    print("=" * 56 + "\n")
    sys.exit(1)

from handlers.routers import router

load_dotenv()

async def main():
    logging.basicConfig(
        level=logging.INFO,
        format="%(asctime)s - %(levelname)s - %(name)s - %(message)s",
    )
    
    token = os.getenv("BOT1_TOKEN") or os.getenv("BOT_TOKEN")
    if not token or token == "YOUR_BOT_TOKEN_HERE" or token.startswith("sample_"):
        raise RuntimeError("Укажите токен или откройте симулятор.")

    bot = Bot(
        token=token,
        default=DefaultBotProperties(
            parse_mode=ParseMode.HTML
        )
    )
    dp = Dispatcher()
    dp.include_router(router)

${if (hasBridgeBlock) """
    token2 = os.getenv("BOT2_TOKEN")
    if token2 and token2 != "YOUR_BOT2_TOKEN_HERE":
        bot2 = Bot(token=token2, default=DefaultBotProperties(parse_mode=ParseMode.HTML))
        dp["bot2"] = bot2
    else:
        dp["bot2"] = None
""" else ""}
    # Регистрация меню команд бота в Telegram
    try:
        commands = [
${project.commands.filter { it.isEnabled }.joinToString(",\n") { "            BotCommand(command=\"${it.command.trimStart('/')}\", description=\"${it.description}\")" }}
        ]
        if commands:
            await bot.set_my_commands(commands)
    except Exception as e:
        logging.warning(f"Не удалось установить команды: {e}")

    logging.info("=== Запуск ${project.name} (Python / aiogram 3.x) ===")
    await dp.start_polling(bot)

if __name__ == "__main__":
    try:
        asyncio.run(main())
    except (KeyboardInterrupt, SystemExit):
        logging.info("Бот остановлен.")
""".trimIndent()

        val sb = StringBuilder()
        sb.appendLine("""
from aiogram import Router, F, types
from aiogram.filters import Command, CommandStart
from aiogram.types import InlineKeyboardMarkup, InlineKeyboardButton, ReplyKeyboardMarkup, KeyboardButton
from aiogram.types import FSInputFile

router = Router()
""".trimIndent())

        for ((idx, block) in project.blocks.withIndex()) {
            val safeId = block.id.take(8).replace("-", "_")
            val funcName = "block_${idx + 1}_$safeId"
            val kbName = "kb_${idx + 1}_$safeId"

            val rawText = if (block.messageText.isNotBlank()) block.messageText else block.caption
            val escapedText = rawText.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")

            var hasKeyboard = false
            if (block.hasInlineKeyboard && block.inlineButtons.isNotEmpty()) {
                hasKeyboard = true
                sb.appendLine("$kbName = InlineKeyboardMarkup(inline_keyboard=[")
                for (row in block.inlineButtons) {
                    sb.append("    [")
                    val rowBtns = row.joinToString(", ") { btn ->
                        val emojiArg = if (!btn.customEmojiId.isNullOrBlank()) ", custom_emoji_id=\"${btn.customEmojiId}\"" else ""
                        when (btn.type) {
                            ButtonActionType.URL -> "InlineKeyboardButton(text=\"${btn.text}\", url=\"${btn.value}\"$emojiArg)"
                            ButtonActionType.WEB_APP -> "InlineKeyboardButton(text=\"${btn.text}\", web_app=types.WebAppInfo(url=\"${btn.webAppUrl ?: btn.value}\"))"
                            ButtonActionType.SWITCH_INLINE_QUERY -> "InlineKeyboardButton(text=\"${btn.text}\", switch_inline_query_current_chat=\"${btn.value}\"$emojiArg)"
                            else -> "InlineKeyboardButton(text=${literal(btn.text)}, callback_data=${literal(btn.callbackKey())}$emojiArg)"
                        }
                    }
                    sb.append(rowBtns)
                    sb.appendLine("],")
                }
                sb.appendLine("])\n")
            } else if (block.hasReplyKeyboard && block.replyButtons.isNotEmpty()) {
                hasKeyboard = true
                sb.appendLine("$kbName = ReplyKeyboardMarkup(keyboard=[")
                for (row in block.replyButtons) {
                    sb.append("    [")
                    val rowBtns = row.joinToString(", ") { btn ->
                        val contactArg = if (btn.requestContact) ", request_contact=True" else ""
                        val locationArg = if (btn.requestLocation) ", request_location=True" else ""
                        "KeyboardButton(text=\"${btn.text}\"$contactArg$locationArg)"
                    }
                    sb.append(rowBtns)
                    sb.appendLine("],")
                }
                sb.appendLine("], resize_keyboard=True, one_time_keyboard=False)\n")
            }

            val replyMarkupArg = if (hasKeyboard) ", reply_markup=$kbName" else ""
            val isCommand = block.triggerType == TriggerType.COMMAND
            val isStart = isCommand && (block.command.trim().removePrefix("/") == "start" || block.command.isBlank())
            val isCallback = block.triggerType == TriggerType.CALLBACK_QUERY
            val isBridge = block.usesBridge()

            if (isBridge) {
                if (isCallback) {
                    sb.appendLine("""
@router.callback_query(F.data == "${block.callbackDataTrigger.ifBlank { "bridge_send" }}")
async def $funcName(call: types.CallbackQuery, bot2: Bot = None):
    try:
        await call.answer("Переслано в Бот 2")
    except Exception:
        pass
    bridge_chat_id = os.getenv("BRIDGE_TARGET_CHAT_ID")
    if bot2 and bridge_chat_id and bridge_chat_id != "YOUR_CHAT_ID_HERE":
        try:
            user_info = f"@{call.from_user.username}" if call.from_user.username else f"ID: {call.from_user.id}"
            await bot2.send_message(
                chat_id=bridge_chat_id,
                text=f"🔔 <b>[МОСТ БОТ 1 ➔ БОТ 2]</b>\nОтправитель: {user_info} ({call.from_user.full_name})\nДействие: {call.data}"
            )
        except Exception as bridge_err:
            pass
    await call.message.answer(text="$escapedText", parse_mode="HTML"$replyMarkupArg)
""".trimIndent())
                } else {
                    val cmdName = block.command.ifBlank { "bridge" }.trim().removePrefix("/")
                    sb.appendLine("""
@router.message(Command("$cmdName"))
async def $funcName(message: types.Message, bot2: Bot = None):
    bridge_chat_id = os.getenv("BRIDGE_TARGET_CHAT_ID")
    if bot2 and bridge_chat_id and bridge_chat_id != "YOUR_CHAT_ID_HERE":
        try:
            user_info = f"@{message.from_user.username}" if message.from_user.username else f"ID: {message.from_user.id}"
            await bot2.send_message(
                chat_id=bridge_chat_id,
                text=f"🔔 <b>[МОСТ БОТ 1 ➔ БОТ 2]</b>\nКоманда: /{message.text}\nОт: {user_info}"
            )
        except Exception as bridge_err:
            pass
    await message.answer(text="$escapedText", parse_mode="HTML"$replyMarkupArg)
""".trimIndent())
                }
                sb.appendLine()
                continue
            }

            val decorator = when {
                isStart -> "@router.message(CommandStart())"
                isCommand -> "@router.message(Command(\"${block.command.trim().removePrefix("/")}\"))"
                isCallback -> "@router.callback_query(F.data == \"${block.callbackDataTrigger}\")"
                block.triggerType == TriggerType.TEXT_REGEX -> "@router.message(F.text.regexp(${literal(block.textPattern)}))"
                else -> "@router.message(F.text.lower() == ${literal(block.textPattern.lowercase())})"
            }

            val paramType = if (isCallback) "call: types.CallbackQuery" else "message: types.Message"
            val targetObj = if (isCallback) "call.message" else "message"

            when (block.mediaType) {
                MediaType.PHOTO -> {
                    val photoSrc = if (block.mediaSource.startsWith("http")) "\"${block.mediaSource}\"" else "FSInputFile(\"${block.mediaSource}\")"
                    sb.appendLine("""
$decorator
async def $funcName($paramType):
    await $targetObj.answer_photo(photo=$photoSrc, caption="$escapedText", parse_mode="HTML"$replyMarkupArg)
""".trimIndent())
                    if (isCallback) sb.appendLine("    await call.answer()")
                }
                MediaType.ANIMATION -> {
                    val animSrc = if (block.mediaSource.startsWith("http")) "\"${block.mediaSource}\"" else "FSInputFile(\"${block.mediaSource}\")"
                    sb.appendLine("""
$decorator
async def $funcName($paramType):
    await $targetObj.answer_animation(animation=$animSrc, caption="$escapedText", parse_mode="HTML"$replyMarkupArg)
""".trimIndent())
                    if (isCallback) sb.appendLine("    await call.answer()")
                }
                MediaType.STICKER -> {
                    val stickerSrc = if (block.mediaSource.startsWith("http")) "\"${block.mediaSource}\"" else "FSInputFile(\"${block.mediaSource}\")"
                    sb.appendLine("""
$decorator
async def $funcName($paramType):
    await $targetObj.answer_sticker(sticker=$stickerSrc$replyMarkupArg)
""".trimIndent())
                    if (isCallback) sb.appendLine("    await call.answer()")
                }
                MediaType.VIDEO, MediaType.VIDEO_NOTE -> {
                    val videoSrc = if (block.mediaSource.startsWith("http")) "\"${block.mediaSource}\"" else "FSInputFile(\"${block.mediaSource}\")"
                    val method = if (block.mediaType == MediaType.VIDEO_NOTE) "answer_video_note" else "answer_video"
                    val captionArg = if (block.mediaType == MediaType.VIDEO_NOTE) "" else ", caption=\"$escapedText\", parse_mode=\"HTML\""
                    sb.appendLine("""
$decorator
async def $funcName($paramType):
    await $targetObj.$method(video=$videoSrc$captionArg$replyMarkupArg)
""".trimIndent())
                    if (isCallback) sb.appendLine("    await call.answer()")
                }
                MediaType.DOCUMENT -> {
                    val docSrc = if (block.mediaSource.startsWith("http")) "\"${block.mediaSource}\"" else "FSInputFile(\"${block.mediaSource}\")"
                    sb.appendLine("""
$decorator
async def $funcName($paramType):
    await $targetObj.answer_document(document=$docSrc, caption="$escapedText", parse_mode="HTML"$replyMarkupArg)
""".trimIndent())
                    if (isCallback) sb.appendLine("    await call.answer()")
                }
                else -> {
                    sb.appendLine("""
$decorator
async def $funcName($paramType):
    await $targetObj.answer(text="$escapedText", parse_mode="HTML"$replyMarkupArg)
""".trimIndent())
                    if (isCallback) sb.appendLine("    await call.answer()")
                }
            }
            sb.appendLine()
        }

        // 1. Фильтрация требований: автоматическое исключение пакетов с Rust/C-компиляцией под Android
        val rawRequirements = project.customFiles["requirements.txt"] ?: "aiogram>=3.0,<4\npython-dotenv\n"
        val requirements = sanitizeRequirements(rawRequirements)

        val dotenv = if (hasBridgeBlock) {
            """
# Бот 1 (Основной)
BOT_TOKEN=${project.botToken.ifBlank { "YOUR_BOT_TOKEN_HERE" }}
BOT1_TOKEN=${project.botToken.ifBlank { "YOUR_BOT_TOKEN_HERE" }}

# Бот 2 (Связанный через мост)
BOT2_TOKEN=${bot2Token.ifBlank { "YOUR_BOT2_TOKEN_HERE" }}
BRIDGE_TARGET_CHAT_ID=${bridgeChatId.ifBlank { "YOUR_CHAT_ID_HERE" }}

BOT_ID=${project.id}
BOT_NAME=${project.name}
""".trimIndent() + "\n"
        } else {
            """
BOT_TOKEN=${project.botToken.ifBlank { "YOUR_BOT_TOKEN_HERE" }}
BOT_ID=${project.id}
BOT_NAME=${project.name}
""".trimIndent() + "\n"
        }

        return mapOf(
            "main.py" to mainPy,
            "requirements.txt" to requirements,
            ".env" to dotenv,
            "handlers/__init__.py" to "",
            "handlers/routers.py" to sb.toString()
        )
    }

    private fun generateTelebotFiles(project: BotProject): Map<String, String> {

        val botAccounts = project.resolvedBotAccounts()
        val hasBridgeBlock = project.blocks.any(BotBlock::usesBridge)
        val existingEnv = project.customFiles[".env"] ?: ""
        val bot2Token = botAccounts.getOrNull(1)?.botToken?.ifBlank { null }
            ?: Regex("""BOT2_TOKEN\s*=\s*(.+)""").find(existingEnv)?.groupValues?.get(1)?.trim()
            ?: ""
        val bridgeChatId = Regex("""BRIDGE_TARGET_CHAT_ID\s*=\s*(.+)""").find(existingEnv)?.groupValues?.get(1)?.trim() ?: ""

        val sb = StringBuilder()
        sb.appendLine("""
import json
import os
import sys
import logging
import time
import threading
import requests
from dotenv import load_dotenv
import telebot
from telebot import types

load_dotenv()

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
    handlers=[
        logging.StreamHandler(sys.stdout),
        logging.FileHandler("bot.log", encoding="utf-8")
    ]
)

DB_PATH = "bot_db.json"

def load_db():
    if not os.path.exists(DB_PATH):
        return {"users": {}, "shared": {}}
    try:
        with open(DB_PATH, "r", encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return {"users": {}, "shared": {}}

def save_db(data):
    try:
        with open(DB_PATH, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)
    except Exception as e:
        logging.warning(f"DB save warning: {e}")

def get_user_vars(uid):
    db = load_db()
    return db["users"].setdefault(str(uid), {"points": "0", "is_vip": "false"})

def update_db_var(uid, scope, key, op, val):
    db = load_db()
    bucket = db["shared"] if scope == "shared" else db["users"].setdefault(str(uid), {})
    cur = str(bucket.get(key, "0"))
    if op == "inc":
        try:
            nxt = str(int(float(cur)) + int(float(val)))
        except Exception:
            nxt = val
    elif op == "append":
        nxt = val if cur in ("", "0") else f"{cur}, {val}"
    else:
        nxt = str(val)
    bucket[key] = nxt
    save_db(db)
    return nxt

def condition_matches(uid, key, op, expected):
    db = load_db()
    actual = str(db["users"].get(str(uid), {}).get(key, db["shared"].get(key, "0")))
    def number(value):
        try:
            return float(value)
        except ValueError:
            return 0.0
    if op == "contains":
        return expected.lower() in actual.lower()
    if op == "!=":
        return actual != expected
    if op == ">=":
        return number(actual) >= number(expected)
    if op == ">":
        return number(actual) > number(expected)
    return actual == expected

steps = {}
def dispatch(step, chat_id, user_obj, message, call):
    seen = set()
    while step is not None:
        if step in seen or len(seen) >= 64:
            logging.warning("Stopped cyclic or oversized flow")
            return
        seen.add(step)
        step = steps[step](chat_id, user_obj, message, call)

def render_template(text, user, uid):
    db = load_db()
    u_vars = db.get("users", {}).get(str(uid), {})
    s_vars = db.get("shared", {})
    merged = {}
    merged.update(s_vars)
    merged.update(u_vars)
    if user:
        merged["first_name"] = getattr(user, "first_name", "") or "User"
        merged["username"] = getattr(user, "username", "") or str(uid)
        merged["user_id"] = str(uid)
    out = text
    for k, v in merged.items():
        out = out.replace("{" + str(k) + "}", str(v))
    return out

token = os.getenv("BOT1_TOKEN") or os.getenv("BOT_TOKEN")
if not token or token == "YOUR_BOT_TOKEN_HERE" or token.startswith("sample_"):
    raise RuntimeError("Укажите токен или откройте симулятор.")

bot = telebot.TeleBot(token, parse_mode="HTML")

""".trimIndent())
        if (hasBridgeBlock) sb.appendLine("""
token2 = os.getenv("BOT2_TOKEN")
bridge_chat_id = os.getenv("BRIDGE_TARGET_CHAT_ID")
bot2 = telebot.TeleBot(token2, parse_mode="HTML") if (token2 and token2 != "YOUR_BOT2_TOKEN_HERE") else None
bridge_bots = {}
for idx in range(2, 6):
    tk = os.getenv(f"BOT{idx}_TOKEN")
    if tk and not tk.startswith("YOUR_"):
        bridge_bots[f"BOT{idx}"] = telebot.TeleBot(tk, parse_mode="HTML")
""".trimIndent())

        sb.appendLine()

        if (project.commands.any { it.isEnabled }) {
            sb.appendLine("try:")
            sb.appendLine("    bot.set_my_commands([")
            for (cmd in project.commands.filter { it.isEnabled }) {
                sb.appendLine("        types.BotCommand(\"${cmd.command.trimStart('/')}\", \"${cmd.description}\"),")
            }
            sb.appendLine("    ])")
            sb.appendLine("except Exception as e:")
            sb.appendLine("    logging.warning(f\"Не удалось установить команды: {e}\")\n")
        }

        val active = project.blocks.filter { it.statusOverride != PuzzleNodeStatus.DISABLED }
        val indices = active.mapIndexed { i, b -> b.id to i }.toMap()
        fun target(id: String?): String = if (id.isNullOrBlank()) "None" else
            requireNotNull(indices[id]) { "Missing or disabled target: $id" }.toString()
        val routes = linkedMapOf<String, String>()
        for (node in active.filter { it.hasInlineKeyboard }) {
            for (button in node.inlineButtons.flatten()) {
                if (button.type != ButtonActionType.CALLBACK_DATA || button.targetBlockId.isNullOrBlank()) continue
                val key = button.callbackKey()
                val step = target(button.targetBlockId)
                require(routes.put(key, step)?.let { it == step } != false) { "Ambiguous callback: $key" }
            }
        }
        if (routes.isNotEmpty()) {
            sb.appendLine("button_routes = {")
            for ((key, step) in routes) sb.appendLine("    ${literal(key)}: $step,")
            sb.appendLine("}")
            sb.appendLine("""
@bot.callback_query_handler(func=lambda call: call.data in button_routes)
def linked_button(call):
    bot.answer_callback_query(call.id)
    if call.message:
        dispatch(button_routes[call.data], call.message.chat.id, call.from_user, call.message, call)
""".trimIndent())
        }
        val hasStarsPayment = project.blocks.any { it.resolvedActionKind() == BlockActionKind.PAYMENT_STARS }
        if (hasStarsPayment) {
            sb.appendLine("""
@bot.pre_checkout_query_handler(func=lambda query: True)
def handle_pre_checkout(pre_checkout_query):
    bot.answer_pre_checkout_query(pre_checkout_query.id, ok=True)
""".trimIndent())
            sb.appendLine()
        }

        for ((idx, block) in active.withIndex()) {
            val safeId = "node"
            val funcName = "handle_block_${idx + 1}_$safeId"
            val kbName = "kb_${idx + 1}_$safeId"
            val kind = block.resolvedActionKind()

            val rawText = if (block.messageText.isNotBlank()) block.messageText else block.caption
            val escapedText = rawText.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
            val altEscaped = (block.alternateBlockId ?: "").replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")

            var hasKeyboard = false
            if (block.hasInlineKeyboard && block.inlineButtons.isNotEmpty()) {
                hasKeyboard = true
                sb.appendLine("$kbName = types.InlineKeyboardMarkup()")
                for (row in block.inlineButtons) {
                    sb.appendLine("row_btns = []")
                    for (btn in row) {
                        when (btn.type) {
                            ButtonActionType.URL -> {
                                sb.appendLine("row_btns.append(types.InlineKeyboardButton(text=\"${btn.text}\", url=\"${btn.value}\"))")
                            }
                            ButtonActionType.WEB_APP -> {
                                sb.appendLine("row_btns.append(types.InlineKeyboardButton(text=\"${btn.text}\", web_app=types.WebAppInfo(url=\"${btn.webAppUrl ?: btn.value}\")))")
                            }
                            ButtonActionType.SWITCH_INLINE_QUERY -> {
                                sb.appendLine("row_btns.append(types.InlineKeyboardButton(text=\"${btn.text}\", switch_inline_query_current_chat=\"${btn.value}\"))")
                            }
                            else -> {
                                sb.appendLine("row_btns.append(types.InlineKeyboardButton(text=${literal(btn.text)}, callback_data=${literal(btn.callbackKey())}))")
                            }
                        }
                    }
                    sb.appendLine("$kbName.row(*row_btns)")
                }
                sb.appendLine()
            } else if (block.hasReplyKeyboard && block.replyButtons.isNotEmpty()) {
                hasKeyboard = true
                sb.appendLine("$kbName = types.ReplyKeyboardMarkup(resize_keyboard=True, one_time_keyboard=False)")
                for (row in block.replyButtons) {
                    sb.appendLine("row_btns = []")
                    for (btn in row) {
                        val contactArg = if (btn.requestContact) ", request_contact=True" else ""
                        val locationArg = if (btn.requestLocation) ", request_location=True" else ""
                        sb.appendLine("row_btns.append(types.KeyboardButton(text=\"${btn.text}\"$contactArg$locationArg))")
                    }
                    sb.appendLine("$kbName.row(*row_btns)")
                }
                sb.appendLine()
            }

            val replyMarkupArg = if (hasKeyboard) ", reply_markup=$kbName" else ""
            val isCommand = block.triggerType == TriggerType.COMMAND
            val isStart = isCommand && (block.command.trim().removePrefix("/") == "start" || block.command.isBlank())
            val isCallback = block.triggerType == TriggerType.CALLBACK_QUERY
            val isBridge = block.usesBridge()

            if (kind == BlockActionKind.TIMER) {
                val interval = block.timerIntervalSec.coerceAtLeast(5)
                sb.appendLine("""
def _timer_$funcName():
    while True:
        time.sleep($interval)
        logging.info("[Timer] Выполнен блок: ${block.title.replace("\"", "\\\"")}")

threading.Thread(target=_timer_$funcName, daemon=True).start()
""".trimIndent())
            }

            if (isCallback) {
                sb.appendLine("@bot.callback_query_handler(func=lambda call: call.data == \"${block.callbackDataTrigger.ifBlank { "btn_action" }}\")")
                sb.appendLine("def $funcName(call):")
                sb.appendLine("    chat_id = call.message.chat.id")
                sb.appendLine("    user_obj = call.from_user")
                sb.appendLine("    uid = call.from_user.id")
                sb.appendLine("    try:")
                sb.appendLine("        bot.answer_callback_query(call.id)")
                sb.appendLine("    except Exception:")
                sb.appendLine("        pass")
            } else if (isStart) {
                sb.appendLine("@bot.message_handler(commands=['start'])")
                sb.appendLine("def $funcName(message):")
                sb.appendLine("    chat_id = message.chat.id")
                sb.appendLine("    user_obj = message.from_user")
                sb.appendLine("    uid = message.from_user.id")
            } else if (isCommand) {
                val cmdName = block.command.ifBlank { "menu" }.trim().removePrefix("/")
                sb.appendLine("@bot.message_handler(commands=['$cmdName'])")
                sb.appendLine("def $funcName(message):")
                sb.appendLine("    chat_id = message.chat.id")
                sb.appendLine("    user_obj = message.from_user")
                sb.appendLine("    uid = message.from_user.id")
            } else {
                val pattern = literal(block.textPattern)
                if (block.triggerType == TriggerType.TEXT_REGEX)
                    sb.appendLine("@bot.message_handler(regexp=$pattern)")
                else
                    sb.appendLine("@bot.message_handler(func=lambda msg: bool(msg.text) and msg.text.casefold() == $pattern.casefold())")
                sb.appendLine("def $funcName(message):")
                sb.appendLine("    chat_id = message.chat.id")
                sb.appendLine("    user_obj = message.from_user")
                sb.appendLine("    uid = message.from_user.id")
            }

            val event = if (isCallback) "call.message, call" else "message, None"
            sb.appendLine("    dispatch($idx, chat_id, user_obj, $event)")
            sb.appendLine("def step_$idx(chat_id, user_obj, message, call):")
            sb.appendLine("    uid = user_obj.id")
            val failure = target(block.noTargetId ?: block.alternateBlockId?.takeIf { it in indices })
            val next = target(block.yesTargetId ?: block.nextBlockId)

            when (kind) {
                BlockActionKind.DB_OPERATION, BlockActionKind.BRIDGE_SYNC_VAR -> {
                    val varKey = block.conditionVar.ifBlank { block.bridgePayloadVar }.ifBlank { "counter" }
                    val scopeArg = if (kind == BlockActionKind.BRIDGE_SYNC_VAR) "shared" else block.dbScope
                    sb.appendLine("    update_db_var(uid, \"$scopeArg\", \"$varKey\", \"${block.dbOperation}\", \"${block.dbValue}\")")
                }
                BlockActionKind.HTTP_API -> {
                    val urlEsc = block.httpUrl.replace("\"", "\\\"")
                    val bodyEsc = block.httpBodyTemplate.replace("\"", "\\\"")
                    val targetVar = block.httpSaveToVar.ifBlank { "ai_reply" }
                    sb.appendLine("    try:")
                    sb.appendLine("        resp = requests.request(\"${block.httpMethod}\", \"$urlEsc\", data=\"$bodyEsc\".encode(\"utf-8\"), timeout=15)")
                    sb.appendLine("        update_db_var(uid, \"user\", \"$targetVar\", \"set\", resp.text[:800])")
                    sb.appendLine("    except Exception as http_err:")
                    sb.appendLine("        update_db_var(uid, \"user\", \"$targetVar\", \"set\", f\"HTTP Error: {http_err}\")")
                }
                BlockActionKind.CUSTOM_CODE -> {
                    sb.appendLine("    user_vars = get_user_vars(uid)")
                    block.customCodeSnippet.lines().forEach { line ->
                        sb.appendLine("    $line")
                    }
                    sb.appendLine("    db = load_db()")
                    sb.appendLine("    db[\"users\"][str(uid)] = user_vars")
                    sb.appendLine("    save_db(db)")
                }
                BlockActionKind.PAYMENT_STARS -> {
                    val itemEsc = block.paymentItemTitle.replace("\"", "\\\"")
                    sb.appendLine("    try:")
                    sb.appendLine("        bot.send_invoice(chat_id, title=\"$itemEsc\", description=\"Оплата Telegram Stars\", invoice_payload=\"${block.callbackDataTrigger}\", provider_token=\"\", currency=\"XTR\", prices=[types.LabeledPrice(label=\"$itemEsc\", amount=${block.paymentStarsAmount.coerceAtLeast(1)})])")
                    sb.appendLine("        return")
                    sb.appendLine("    except Exception as pay_err:")
                    sb.appendLine("        logging.error(\"Unable to send invoice\")")
                    sb.appendLine("        return")
                }
                BlockActionKind.CHECK_SUBSCRIPTION -> {
                    val ch = block.subscriptionChannel.ifBlank { "@my_channel" }
                    sb.appendLine("    try:")
                    sb.appendLine("        member = bot.get_chat_member(\"$ch\", uid)")
                    sb.appendLine("        is_sub = member.status in (\"member\", \"administrator\", \"creator\")")
                    sb.appendLine("    except Exception:")
                    sb.appendLine("        is_sub = False")
                    sb.appendLine("    if not is_sub:")
                    sb.appendLine("        bot.send_message(chat_id, render_template(\"${altEscaped.ifBlank { "Подпишитесь на канал!" }}\", user_obj, uid))")
                    sb.appendLine("        return $failure")
                }
                BlockActionKind.EDIT_OR_DELETE_MSG -> {
                    if (isCallback) {
                        sb.appendLine("    try:")
                        sb.appendLine("        bot.edit_message_text(render_template(\"$escapedText\", user_obj, uid), chat_id, message.message_id$replyMarkupArg)")
                        sb.appendLine("        return")
                        sb.appendLine("    except Exception:")
                        sb.appendLine("        pass")
                    }
                }
                BlockActionKind.MODERATION -> {
                    sb.appendLine("    try:")
                    sb.appendLine("        bot.delete_message(chat_id, message.message_id)")
                    sb.appendLine("    except Exception:")
                    sb.appendLine("        pass")
                }
                else -> {}
            }

            if (isBridge) {
                sb.appendLine("    relay_bot = bridge_bots.get(\"BOT2\") or bot2")
                sb.appendLine("    if relay_bot and bridge_chat_id and bridge_chat_id != \"YOUR_CHAT_ID_HERE\":")
                sb.appendLine("        try:")
                sb.appendLine("            user_info = f\"@{getattr(user_obj, 'username', '') or uid}\"")
                sb.appendLine("            relay_bot.send_message(chat_id=bridge_chat_id, text=f\"🔔 <b>[МОСТ -> ${block.bridgeTargetBotName}]</b>\\nОтправитель: {user_info}\\nБлок: ${block.title}\")")
                sb.appendLine("        except Exception as bridge_err:")
                sb.appendLine("            logging.error(f\"Ошибка пересылки моста: {bridge_err}\")")
            }

            if (block.conditionVar.isNotBlank() && kind == BlockActionKind.STANDARD && block.conditionVar != "__ADMIN_ONLY__") {
                sb.appendLine("    if not condition_matches(uid, ${literal(block.conditionVar)}, ${literal(block.conditionOperator)}, ${literal(block.conditionExpectedValue)}):")
                if (altEscaped.isNotBlank() && block.alternateBlockId !in indices)
                    sb.appendLine("        bot.send_message(chat_id, render_template(\"$altEscaped\", user_obj, uid))")
                sb.appendLine("        return $failure")
            }

            if (rawText.isNotBlank() || hasKeyboard)
                sb.appendLine("    bot.send_message(chat_id, render_template(${literal(rawText.ifBlank { block.title.ifBlank { "…" } })}, user_obj, uid)$replyMarkupArg)")
            sb.appendLine("    return $next")
            sb.appendLine("steps[$idx] = step_$idx")
            sb.appendLine()
        }

        sb.appendLine("""
if __name__ == "__main__":
    logging.info("=== Запуск ${project.name} (Telebot) ===")
    try:
        bot.get_me()
        bot.infinity_polling(timeout=20, long_polling_timeout=10)
    except (KeyboardInterrupt, SystemExit):
        logging.info("Бот остановлен пользователем.")
    except Exception:
        logging.error("Polling failed")
        raise
""".trimIndent())

        val rawRequirements = project.customFiles["requirements.txt"] ?: "pyTelegramBotAPI>=4.26.0\npython-dotenv\nrequests>=2.32.0\n"
        val requirements = sanitizeRequirements(rawRequirements)
        val extraTokenLines = botAccounts.drop(1).mapIndexed { i, acc ->
            val num = i + 2
            "BOT${num}_TOKEN=${acc.botToken.ifBlank { "YOUR_BOT${num}_TOKEN_HERE" }}"
        }.joinToString("\n")
        val primaryToken = botAccounts.firstOrNull()?.botToken?.ifBlank { null } ?: project.botToken
        val dotenv = if (hasBridgeBlock) {
            """
# Бот 1 (${botAccounts.firstOrNull()?.name ?: "Основной"})
BOT_TOKEN=${primaryToken.ifBlank { "YOUR_BOT_TOKEN_HERE" }}
BOT1_TOKEN=${primaryToken.ifBlank { "YOUR_BOT_TOKEN_HERE" }}

# Связанные боты (Multi-Bot Bridge)
${extraTokenLines.ifBlank { "BOT2_TOKEN=${bot2Token.ifBlank { "YOUR_BOT2_TOKEN_HERE" }}" }}
BRIDGE_TARGET_CHAT_ID=${bridgeChatId.ifBlank { "YOUR_CHAT_ID_HERE" }}

BOT_ID=${project.id}
BOT_NAME=${project.name}
""".trimIndent() + "\n"
        } else {
            """
BOT_TOKEN=${primaryToken.ifBlank { "YOUR_BOT_TOKEN_HERE" }}
BOT_ID=${project.id}
BOT_NAME=${project.name}
""".trimIndent() + "\n"
        }

        return mapOf(
            "main.py" to sb.toString(),
            "requirements.txt" to requirements,
            ".env" to dotenv
        )
    }

    /**
     * Автоматическая очистка requirements.txt для Android/Termux (Python 3.14 / aarch64-linux-android):
     * Исключает пакеты, требующие нативной компиляции через Rust (pydantic-core, maturin, cryptography),
     * предотвращая падение сборщика при отсутствии тулчейна Rust на мобильном устройстве.
     */
    fun sanitizeRequirements(rawRequirements: String): String {
        val unsafeRustPackages = listOf("pydantic", "pydantic-core", "maturin", "cryptography")
        val filteredLines = rawRequirements.lines().filterNot { line ->
            val trimmed = line.trim().lowercase()
            trimmed.isNotBlank() && unsafeRustPackages.any { pkg -> trimmed.startsWith(pkg) }
        }
        val result = filteredLines.joinToString("\n").trim()
        return if (result.isBlank()) {
            "pyTelegramBotAPI>=4.26.0\npython-dotenv\nrequests>=2.32.0\n"
        } else {
            result + "\n"
        }
    }
}
