package com.bot.telegram.constructor

import com.bot.telegram.constructor.generator.CodeGenerator
import com.bot.telegram.constructor.model.BotProject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class ExampleUnitTest {

    @Test
    fun testDefaultBotProjectCreation() {
        val project = BotProject.createDefault("TestBot", "123456:ABC-DEF")
        assertEquals("TestBot", project.name)
        assertEquals("123456:ABC-DEF", project.botToken)
        assertTrue(project.blocks.isEmpty())
    }

    @Test
    fun testCodeGeneratorAllFiles() {
        val project = BotProject.createDefault("ShopBot", "111222:TEST_TOKEN", templateId = "telegram_advanced")
        val files = CodeGenerator.getAllProjectFiles(project)

        assertTrue(files.containsKey("main.py"))
        assertTrue(files.containsKey("handlers/routers.py"))
        assertTrue(files.containsKey("requirements.txt"))
        assertTrue(files.containsKey(".env"))
        assertTrue(files.containsKey("start.sh"))
        assertTrue(files.containsKey("run_termux.sh"))

        val env = files[".env"]!!
        assertTrue(env.contains("111222:TEST_TOKEN"))

        val mainPy = files["main.py"]!!
        assertTrue(mainPy.contains("os.getenv(\"BOT_TOKEN\")"))
        assertTrue(mainPy.contains("dp.include_router(router)"))
        assertTrue(mainPy.contains("DefaultBotProperties"))
        assertTrue(mainPy.contains("ParseMode.HTML"))

        val handlersPy = files["handlers/routers.py"]!!
        assertTrue(handlersPy.contains("router = Router()"))

        val requirements = files["requirements.txt"]!!
        assertTrue(requirements.contains("aiogram>=3.0"))
        assertTrue(requirements.contains("python-dotenv"))

        val termuxScript = files["start.sh"]!!
        assertTrue(termuxScript.contains("pip install"))
        assertTrue(termuxScript.contains("main.py"))
        assertTrue(termuxScript.startsWith("#!/usr/bin/env bash"))
        assertFalse(termuxScript.contains("/data/data/com.termux"))
    }

    @Test
    fun testCustomCodeOverride() {
        val project = BotProject.createDefault("CustomBot", "")
        val customMain = "# Custom Python code\nprint('Hello custom world!')"

        val projectWithCustom = project.copy(
            hasCustomCode = true,
            customFiles = mapOf("main.py" to customMain)
        )

        val retrievedMain = CodeGenerator.getFileContent(projectWithCustom, "main.py")
        assertEquals(customMain, retrievedMain)
    }

    @Test
    fun testPythonSyntaxCorrectness() {
        val advancedProj = BotProject.createDefault("AdvBot", "sample_test_token", templateId = "telegram_advanced")
        val advancedFiles = CodeGenerator.getAllProjectFiles(advancedProj)
        val advMain = advancedFiles["main.py"]!!

        assertTrue(advMain.contains("token.startswith(\"sample_\")"))
        assertFalse(advMain.contains("token.startsWith"))
        assertFalse(advMain.contains(".length"))
        assertFalse(advMain.contains("=== true"))
        assertFalse(advMain.contains("=== false"))

        val basicProj = BotProject.createDefault("BasicBot", "sample_basic_token", templateId = "telegram_basic")
        val basicFiles = CodeGenerator.getAllProjectFiles(basicProj)
        val basicMain = basicFiles["main.py"]!!

        assertTrue(basicMain.contains("token.startswith(\"sample_\")"))
        assertFalse(basicMain.contains("token.startsWith"))
        assertTrue(basicMain.contains("telebot.TeleBot"))
    }

    @Test
    fun testIsolatedProjectPath() {
        val proj = BotProject.createDefault("IsolatedBot", "token123")
        val termuxPath = com.bot.telegram.constructor.runtime.BotProjectPaths.getTermuxProjectPath(proj.id)
        assertEquals("/data/data/com.termux/files/projects/${proj.id}", termuxPath)

        val files = CodeGenerator.getAllProjectFiles(proj)
        val env = files[".env"]!!
        assertFalse(env.contains(termuxPath))
        assertTrue(files.getValue("start.sh").contains("cd \"$(dirname \"$0\")\""))
    }

    @Test
    fun testRobotIconOptionAvailable() {
        val robotOption = com.bot.telegram.constructor.util.AppIconManager.options.find { it.key == "robot" }
        assertNotNull(robotOption)
        assertEquals("Робот", robotOption!!.nameRu)
        assertEquals("com.bot.telegram.constructor.MainActivityRobot", robotOption.aliasName)
    }

    @Test
    fun testCppProjectGeneration() {
        val project = BotProject.createDefault("CppBot", "test_token", language = com.bot.telegram.constructor.model.BotLanguage.CPP)
        val files = CodeGenerator.getAllProjectFiles(project)

        assertTrue(files.containsKey("main.cpp"))
        assertTrue(files.containsKey("Makefile"))
        assertTrue(files.containsKey("start.sh"))
        assertTrue(files.containsKey(".env"))

        val mainCpp = files["main.cpp"]!!
        assertTrue(mainCpp.contains("#include <iostream>"))
        assertTrue(mainCpp.contains("int main(int argc, char** argv)"))
        assertTrue(mainCpp.contains("--callback"))
        assertTrue(files.keys.containsAll(listOf("graph.json", "telegram.hpp", "vendor/json.hpp", "vendor/LICENSE.txt")))

        val makefile = files["Makefile"]!!
        assertTrue(makefile.contains("$(CXX)"))
        assertTrue(makefile.contains("-lcurl"))
        assertTrue(makefile.contains("-std=c++20"))
    }

    @Test
    fun testProjectSecurityValidator() {
        val validPythonFiles = mapOf(
            "main.py" to "print('hello')",
            "requirements.txt" to "aiogram",
            "start.sh" to "#!/bin/bash"
        )
        assertTrue(com.bot.telegram.constructor.validator.ProjectSecurityValidator.validateProjectFiles(validPythonFiles).isAllowed)

        val validCppFiles = mapOf(
            "main.cpp" to "int main() {}",
            "helper.h" to "#pragma once",
            "Makefile" to "all: bot"
        )
        assertTrue(com.bot.telegram.constructor.validator.ProjectSecurityValidator.validateProjectFiles(validCppFiles).isAllowed)

        val invalidJsFiles = mapOf(
            "index.js" to "console.log('bad')",
            "package.json" to "{}"
        )
        val jsCheck = com.bot.telegram.constructor.validator.ProjectSecurityValidator.validateProjectFiles(invalidJsFiles)
        assertFalse(jsCheck.isAllowed)

        val invalidPhpFiles = mapOf("bot.php" to "<?php echo 1;")
        assertFalse(com.bot.telegram.constructor.validator.ProjectSecurityValidator.validateProjectFiles(invalidPhpFiles).isAllowed)
    }

    @Test
    fun testSanitizeRequirementsAndIsolatedVenv() {
        val unsafeReqs = "aiogram>=3.0\npydantic>=2.10.0\npydantic-core==2.50.4\nmaturin\npython-dotenv\ncryptography\n"
        val sanitized = com.bot.telegram.constructor.generator.templates.python_bot.PythonBotTemplate.sanitizeRequirements(unsafeReqs)
        assertTrue(sanitized.contains("aiogram>=3.0"))
        assertTrue(sanitized.contains("python-dotenv"))
        assertFalse(sanitized.contains("pydantic"))
        assertFalse(sanitized.contains("pydantic-core"))
        assertFalse(sanitized.contains("maturin"))
        assertFalse(sanitized.contains("cryptography"))

        val proj = BotProject.createDefault("IsolatedTestBot", "token123")
        val files = CodeGenerator.getAllProjectFiles(proj)
        val startSh = files["start.sh"]!!

        // Должен быть python3 -m venv .venv БЕЗ --system-site-packages
        assertTrue(startSh.contains("python3 -m venv .venv"))
        assertFalse(startSh.contains("--system-site-packages"))

        // Должны присутствовать безопасные флаги pip
        assertTrue(startSh.contains("--prefer-binary"))
        assertTrue(startSh.contains("-m pip install"))

        // Тестируем проект с customFiles (как rfrvfv со старыми требованиями)
        val customProj = proj.copy(
            hasCustomCode = true,
            customFiles = mapOf(
                "main.py" to "print('hello')",
                "requirements.txt" to "aiogram>=3.0\npydantic>=2.10.0\npython-dotenv\n",
                "start.sh" to "python3 -m venv --system-site-packages .venv\npip install -r requirements.txt || python -m pip install -r requirements.txt"
            )
        )
        val customFiles = CodeGenerator.getAllProjectFiles(customProj)
        // Preserve explicit requirements for imported desktop and VPS projects.
        assertEquals(customProj.customFiles["requirements.txt"], customFiles["requirements.txt"])
        assertEquals(customProj.customFiles["start.sh"], customFiles["original/start.sh"])
        assertEquals(customProj.customFiles, CodeGenerator.getSourceFiles(customProj))
        assertFalse(customFiles["start.sh"]!!.contains("--system-site-packages"))
        assertTrue(customFiles.getValue("start.sh").contains("python3 -m venv .venv"))
    }
}
