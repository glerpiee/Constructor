package com.bot.telegram.constructor.generator

import com.bot.telegram.constructor.generator.templates.BotTemplate
import com.bot.telegram.constructor.generator.templates.cpp_project.CppProjectTemplate
import com.bot.telegram.constructor.generator.templates.python_bot.PythonBotTemplate
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.validator.ProjectSecurityValidator

object CodeGenerator {
    fun getTemplateForProject(project: BotProject): BotTemplate = when(project.language) {
        BotLanguage.CPP -> CppProjectTemplate
        BotLanguage.PYTHON -> PythonBotTemplate
    }
    /** Projects keep the source supplied by the author. Deployment gets its own isolated launcher. */
    fun getSourceFiles(project: BotProject): Map<String, String> =
        if (project.hasCustomCode && project.customFiles.isNotEmpty()) project.customFiles
        else getAllProjectFiles(project)

    fun getAllProjectFiles(project: BotProject): Map<String,String> {
        val custom = project.hasCustomCode && project.customFiles.isNotEmpty()
        val files = when {
            custom -> project.customFiles.toMutableMap()
            project.templateId == GraphProgram.TEMPLATE && GraphProgram.supports(project) -> GraphProgram.files(project).toMutableMap()
            else -> getTemplateForProject(project).generateFiles(project).toMutableMap()
        }
        if (!custom) project.customFiles.forEach { (path,text) ->
            if (path != "deploy_vps.sh" && path !in files) files[path]=text
        }
        project.blocks.forEach { block ->
            block.attachments.forEach { item ->
                if (item.payload != null && item.relativePath.startsWith("media/")) {
                    files[item.relativePath] = "data:base64," + item.payload
                }
            }
        }
        val entry = LaunchFiles.entryPoint(files,project.language)
        files[".env"] = LaunchFiles.environment(project,project.customFiles[".env"] ?: files[".env"].orEmpty())
        val launcher = LaunchFiles.script(project.language,entry,"telegram.hpp" in files && "graph.json" in files)
        for (path in listOf("start.sh", "run_termux.sh")) {
            val original = files.put(path, launcher)
            if (original != null && original != launcher) {
                var dest = "original/$path"
                var suffix = 1
                while (dest in files && files[dest] != original) dest = "original/${suffix++}-$path"
                files[dest] = original
            }
        }
        val check = ProjectSecurityValidator.validateProjectFiles(files)
        require(check.isAllowed) { check.errorMessage.orEmpty() }
        return files
    }
    fun getFileContent(project: BotProject,fileName: String): String = getAllProjectFiles(project)[fileName].orEmpty()
    fun getAvailableTemplates(): List<BotTemplate> = listOf(PythonBotTemplate,CppProjectTemplate)
}
