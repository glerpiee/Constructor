package com.bot.telegram.constructor.generator

import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.validator.ProjectSecurityValidator

object LaunchFiles {
    fun entryPoint(files: Map<String,String>, language: BotLanguage): String {
        val preferred = if (language==BotLanguage.PYTHON) listOf("main.py","bot.py","app.py","run.py","index.py") else listOf("main.cpp","main.cc","main.cxx","main.c")
        val extensions = if (language==BotLanguage.CPP) setOf("cpp","cc","cxx","c") else setOf("py")
        return preferred.firstOrNull { it in files } ?: files.keys.firstOrNull { key ->
            key.substringAfterLast('.').lowercase() in extensions && !key.endsWith("__init__.py")
        } ?: language.defaultFileName
    }

    fun quoted(value: String) = "'" + value.replace("'", "'\"'\"'") + "'"
    fun script(language: BotLanguage, entry: String, telegramCpp: Boolean): String {
        require(ProjectSecurityValidator.isProjectPath(entry))
        val argument = quoted("./$entry")
        val launch = if (language==BotLanguage.PYTHON) """
python=python3
if [ -s requirements.txt ]; then
    if [ ! -x .venv/bin/python ]; then python3 -m venv .venv; fi
    python=.venv/bin/python
    if ! cmp -s requirements.txt .venv/constructor-requirements.txt; then
        if [ -n "§{CONSTRUCTOR_WHEELS:-}" ] && "§python" -m pip install --no-index --find-links "§CONSTRUCTOR_WHEELS" -r requirements.txt; then
            printf '%s\n' 'Dependencies installed from the bundled packages'
        else
            "§python" -m pip install --prefer-binary -r requirements.txt
        fi
        cp requirements.txt .venv/constructor-requirements.txt
    fi
fi
exec "§python" -u $argument "§@"
""" else """
if command -v clang++ >/dev/null; then compiler=clang++; else compiler=c++; fi
"§compiler" -std=c++20 -O2 $argument -o bot_bin @LINK@
exec ./bot_bin "§@"
""".replace("@LINK@",if (telegramCpp) "-lcurl" else "")
        return ("""#!/usr/bin/env bash
set -eu
cd "§(dirname "§0")"
export PROJECT_DIR="§PWD"
umask 077
if [ -f .env ]; then
    while IFS= read -r line || [ -n "§line" ]; do
        [[ "§line" =~ ^[a-zA-Z_][a-zA-Z0-9_]*= ]] || continue
        name=§{line%%=*}
        value=§{line#*=}
        case "§name" in PATH|HOME|LD_*|DYLD_*|BASH_ENV|ENV|PYTHONHOME|PYTHONPATH|SHELLOPTS|CDPATH|IFS) continue ;; esac
        if [[ "§value" == \"*\" || "§value" == \'*\' ]]; then value=§{value:1:§{#value}-2}; fi
        export "§name=§value"
    done < .env
fi
""" + launch).replace('§', '$')
    }

    fun environment(project: BotProject, existing: String): String {
        val accounts = project.resolvedBotAccounts()
        val token = project.botToken.ifBlank { accounts.firstOrNull()?.botToken.orEmpty() }
        val kept = existing.lines().filterNot { it.startsWith("PROJECT_DIR=") }.toMutableList()
        if (token.isNotBlank() || kept.none { it.startsWith("BOT_TOKEN=") }) {
            kept.removeAll { it.startsWith("BOT_TOKEN=") }
            kept.add(0, "BOT_TOKEN=" + token.substringBefore('\n').substringBefore('\r').ifBlank { "YOUR_BOT_TOKEN_HERE" })
        }
        return kept.joinToString("\n").trimEnd()+"\n"
    }
}
