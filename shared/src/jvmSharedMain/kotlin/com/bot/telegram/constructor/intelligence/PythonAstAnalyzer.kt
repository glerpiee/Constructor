package com.bot.telegram.constructor.intelligence

import com.bot.telegram.constructor.upm.*
import com.google.gson.JsonParser
import java.io.File

/**
 * Статический анализатор Python на базе stdlib `ast` без импорта и исполнения кода.
 */
class PythonAstAnalyzer(
    private val pythonExecutable: String = resolvePythonExecutable()
) : LanguageAnalyzer {
    override val languageId: String = "python"

    override fun supportsFile(relativePath: String): Boolean =
        relativePath.lowercase().endsWith(".py")

    override fun analyzeProject(rootDir: File, relativeFiles: List<String>): LanguageAnalysisResult {
        val pyScript = """
import ast, hashlib, json, os, sys

root = sys.argv[1]
rel_files = json.loads(sys.stdin.read())
stdlib = getattr(sys, "stdlib_module_names", set())

mod_by_rel = {}
rel_by_mod = {}
for rel in rel_files:
    no_ext = rel[:-3] if rel.endswith(".py") else rel
    parts = no_ext.split("/")
    if parts[-1] == "__init__":
        parts = parts[:-1]
    mod_name = ".".join(parts) if parts else "__root__"
    mod_by_rel[rel] = mod_name
    rel_by_mod[mod_name] = rel

files_out = []
symbols_out = []
edges_out = []
unresolved_out = []
ext_deps = set()
entry_points = []
import_adj = {}
diagnostics = []

def resolve_relative(cur_rel, level, mod):
    pkg_parts = cur_rel.split("/")[:-1]
    up = max(0, level - 1)
    if up > len(pkg_parts):
        return None
    base = pkg_parts[:len(pkg_parts) - up]
    if mod:
        base = base + mod.split(".")
    return ".".join(base)

edge_counter = 0
def next_edge_id():
    global edge_counter
    edge_counter += 1
    return f"e_{edge_counter}"

for rel in rel_files:
    full = os.path.join(root, rel)
    raw_bytes = open(full, "rb").read()
    sha = hashlib.sha256(raw_bytes).hexdigest()
    mtime = int(os.path.getmtime(full) * 1000)
    try:
        src = raw_bytes.decode("utf-8")
    except UnicodeDecodeError:
        src = raw_bytes.decode("latin-1")
    lines_cnt = src.count("\n") + 1
    mod_name = mod_by_rel[rel]
    mod_sym_id = f"{rel}::__module__"
    import_adj.setdefault(mod_name, set())

    try:
        tree = ast.parse(src, filename=rel)
    except SyntaxError as exc:
        files_out.append({
            "relativePath": rel, "language": "python", "sha256": sha,
            "lineCount": lines_cnt, "lastModifiedMs": mtime,
            "status": "SYNTAX_ERROR", "errorMessage": f"Line {exc.lineno}: {exc.msg}"
        })
        diagnostics.append(f"SyntaxError in {rel}:{exc.lineno}: {exc.msg}")
        continue

    files_out.append({
        "relativePath": rel, "language": "python", "sha256": sha,
        "lineCount": lines_cnt, "lastModifiedMs": mtime,
        "status": "RESOLVED", "errorMessage": None
    })
    symbols_out.append({
        "id": mod_sym_id, "kind": "module", "name": mod_name, "qualname": mod_name,
        "language": "python", "signature": "", "docstring": ast.get_docstring(tree) or "",
        "bases": [], "decorators": [],
        "sourceRef": {"filePath": rel, "startLine": 1, "endLine": lines_cnt},
        "confidence": "PROVEN", "status": "RESOLVED", "metadata": {}
    })

    # Check if __name__ == "__main__"
    for node in tree.body:
        if isinstance(node, ast.If):
            test_s = ast.unparse(node.test)
            if "__name__" in test_s and "__main__" in test_s:
                entry_points.append(rel)

    # Walk imports
    for node in ast.walk(tree):
        if isinstance(node, ast.Import):
            for a in node.names:
                target = a.name
                top = target.split(".")[0]
                if target in rel_by_mod or top in rel_by_mod:
                    resolved = target if target in rel_by_mod else top
                    import_adj[mod_name].add(resolved)
                    edges_out.append({
                        "id": next_edge_id(), "sourceId": mod_sym_id,
                        "targetId": f"{rel_by_mod[resolved]}::__module__", "kind": "imports",
                        "confidence": "PROVEN", "evidence": f"L{node.lineno}: import {target}",
                        "sourceRef": {"filePath": rel, "startLine": node.lineno, "endLine": node.lineno}
                    })
                else:
                    if top not in stdlib:
                        ext_deps.add(top)
                    edges_out.append({
                        "id": next_edge_id(), "sourceId": mod_sym_id,
                        "targetId": f"external::{target}", "kind": "imports",
                        "confidence": "PROVEN", "evidence": f"L{node.lineno}: import {target}",
                        "sourceRef": {"filePath": rel, "startLine": node.lineno, "endLine": node.lineno}
                    })
        elif isinstance(node, ast.ImportFrom):
            if node.level > 0:
                kind = "relative_imports"
                if node.module:
                    targets = [resolve_relative(rel, node.level, node.module)]
                else:
                    targets = [resolve_relative(rel, node.level, a.name) for a in node.names]
            else:
                kind = "imports"
                targets = [node.module or ""]

            for target in targets:
                if target and target in rel_by_mod:
                    import_adj[mod_name].add(target)
                    edges_out.append({
                        "id": next_edge_id(), "sourceId": mod_sym_id,
                        "targetId": f"{rel_by_mod[target]}::__module__", "kind": kind,
                        "confidence": "PROVEN", "evidence": f"L{node.lineno}: from {'.'*node.level}{node.module or ''} import ...",
                        "sourceRef": {"filePath": rel, "startLine": node.lineno, "endLine": node.lineno}
                    })
                elif target:
                    top = target.split(".")[0]
                    if node.level == 0 and top not in stdlib:
                        ext_deps.add(top)
                    edges_out.append({
                        "id": next_edge_id(), "sourceId": mod_sym_id,
                        "targetId": f"external::{target}", "kind": kind,
                        "confidence": "INFERRED" if node.level > 0 else "PROVEN",
                        "evidence": f"L{node.lineno}: from {'.'*node.level}{node.module or ''} import ...",
                        "sourceRef": {"filePath": rel, "startLine": node.lineno, "endLine": node.lineno}
                    })

    def inspect_fn(fn_node, prefix=""):
        qual = f"{prefix}.{fn_node.name}" if prefix else fn_node.name
        sym_id = f"{rel}::{qual}"
        decs = [ast.unparse(d) for d in fn_node.decorator_list]
        decs_low = " ".join(decs).lower()
        is_handler = any(k in decs_low for k in ("message", "callback_query", "command", "handler"))
        is_route = any(k in decs_low for k in ("route", ".get(", ".post(", "router."))
        kind = "handler" if is_handler else ("route" if is_route else ("method" if prefix else ("async_function" if isinstance(fn_node, ast.AsyncFunctionDef) else "function")))
        args_sig = ", ".join(a.arg + (f": {ast.unparse(a.annotation)}" if a.annotation else "") for a in fn_node.args.args)
        ret_sig = f" -> {ast.unparse(fn_node.returns)}" if fn_node.returns else ""
        symbols_out.append({
            "id": sym_id, "kind": kind, "name": fn_node.name, "qualname": qual,
            "language": "python", "signature": f"({args_sig}){ret_sig}",
            "docstring": ast.get_docstring(fn_node) or "",
            "bases": [], "decorators": decs,
            "sourceRef": {"filePath": rel, "startLine": fn_node.lineno, "endLine": getattr(fn_node, "end_lineno", fn_node.lineno)},
            "confidence": "PROVEN", "status": "RESOLVED", "metadata": {}
        })
        for sub in ast.walk(fn_node):
            if isinstance(sub, ast.Call):
                call_name = ast.unparse(sub.func)
                low_c = call_name.lower()
                if low_c in ("getattr", "setattr", "eval", "exec", "__import__", "importlib.import_module"):
                    unresolved_out.append({
                        "id": f"{sym_id}::dyn_{sub.lineno}", "kind": "dynamic", "name": call_name,
                        "qualname": f"{qual}.{call_name}", "language": "python", "signature": ast.unparse(sub),
                        "docstring": "", "bases": [], "decorators": [],
                        "sourceRef": {"filePath": rel, "startLine": sub.lineno, "endLine": getattr(sub, "end_lineno", sub.lineno)},
                        "confidence": "DYNAMIC_UNKNOWN", "status": "UNRESOLVED", "metadata": {}
                    })
                elif any(db_k in low_c for db_k in ("sqlite3.connect", ".execute", "get_connection", "init_db")):
                    edges_out.append({
                        "id": next_edge_id(), "sourceId": sym_id, "targetId": f"db::{call_name}",
                        "kind": "reads_db", "confidence": "PROVEN", "evidence": f"L{sub.lineno}: {call_name}",
                        "sourceRef": {"filePath": rel, "startLine": sub.lineno, "endLine": sub.lineno}
                    })
                elif any(api_k in low_c for api_k in ("send_message", "send_photo", "requests.", "aiohttp.", "httpx.")):
                    edges_out.append({
                        "id": next_edge_id(), "sourceId": sym_id, "targetId": f"api::{call_name}",
                        "kind": "calls_api", "confidence": "PROVEN", "evidence": f"L{sub.lineno}: {call_name}",
                        "sourceRef": {"filePath": rel, "startLine": sub.lineno, "endLine": sub.lineno}
                    })
                elif "include_router" in low_c:
                    edges_out.append({
                        "id": next_edge_id(), "sourceId": sym_id, "targetId": f"route::{call_name}",
                        "kind": "registers_route", "confidence": "PROVEN", "evidence": f"L{sub.lineno}: {call_name}",
                        "sourceRef": {"filePath": rel, "startLine": sub.lineno, "endLine": sub.lineno}
                    })
                else:
                    edges_out.append({
                        "id": next_edge_id(), "sourceId": sym_id, "targetId": f"call::{call_name}",
                        "kind": "calls", "confidence": "INFERRED", "evidence": f"L{sub.lineno}: {call_name}",
                        "sourceRef": {"filePath": rel, "startLine": sub.lineno, "endLine": sub.lineno}
                    })

    for node in tree.body:
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            inspect_fn(node)
        elif isinstance(node, ast.ClassDef):
            bases = [ast.unparse(b) for b in node.bases]
            symbols_out.append({
                "id": f"{rel}::{node.name}", "kind": "class", "name": node.name, "qualname": node.name,
                "language": "python", "signature": f"({', '.join(bases)})" if bases else "",
                "docstring": ast.get_docstring(node) or "", "bases": bases,
                "decorators": [ast.unparse(d) for d in node.decorator_list],
                "sourceRef": {"filePath": rel, "startLine": node.lineno, "endLine": getattr(node, "end_lineno", node.lineno)},
                "confidence": "PROVEN", "status": "RESOLVED", "metadata": {}
            })
            for item in node.body:
                if isinstance(item, (ast.FunctionDef, ast.AsyncFunctionDef)):
                    inspect_fn(item, prefix=node.name)

# Detect circular imports
cycles = []
visiting = set()
visited = set()
def dfs(m, path):
    visiting.add(m)
    for nxt in sorted(import_adj.get(m, ())):
        if nxt in visiting:
            idx = path.index(nxt) if nxt in path else 0
            cyc = path[idx:] + [nxt]
            if cyc not in cycles:
                cycles.append(cyc)
        elif nxt not in visited:
            dfs(nxt, path + [nxt])
    visiting.remove(m)
    visited.add(m)

for m in sorted(import_adj.keys()):
    if m not in visited:
        dfs(m, [m])

# Check missing dependencies against requirements.txt if present
req_path = os.path.join(root, "requirements.txt")
declared_reqs = set()
if os.path.isfile(req_path):
    for ln in open(req_path, encoding="utf-8", errors="ignore"):
        ln = ln.strip().split("#")[0].strip()
        if ln:
            pkg = ln.split(">=")[0].split("==")[0].split("<")[0].split("[")[0].strip().lower().replace("-", "_")
            declared_reqs.add(pkg)

missing_deps = []
if declared_reqs:
    alias_map = {"dotenv": "python_dotenv", "pil": "pillow", "cv2": "opencv_python", "yaml": "pyyaml"}
    for d in sorted(ext_deps):
        norm = alias_map.get(d.lower(), d.lower())
        if norm not in declared_reqs and d.lower() not in declared_reqs:
            missing_deps.append(d)

proj_type = "python_telegram_bot" if any(d in ext_deps for d in ("aiogram", "telebot", "telegram", "pyrogram")) else "python_project"

print(json.dumps({
    "files": files_out,
    "symbols": symbols_out,
    "edges": edges_out,
    "unresolved": unresolved_out,
    "dependencies": sorted(ext_deps),
    "missingDependencies": missing_deps,
    "entryPoints": entry_points,
    "cycles": cycles,
    "diagnostics": diagnostics,
    "projectType": proj_type
}, ensure_ascii=False))
""".trimIndent()

        val gson = com.google.gson.Gson()
        val pb = ProcessBuilder(pythonExecutable, "-c", pyScript, rootDir.absolutePath)
        pb.redirectErrorStream(false)
        val proc = pb.start()
        proc.outputStream.bufferedWriter(Charsets.UTF_8).use { w ->
            w.write(gson.toJson(relativeFiles))
        }
        val stdout = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
        val stderr = proc.errorStream.bufferedReader(Charsets.UTF_8).readText()
        val code = proc.waitFor()
        if (code != 0 || stdout.isBlank()) {
            return LanguageAnalysisResult(
                languageId = languageId,
                diagnostics = listOf("PythonAstAnalyzer error (exit=$code): $stderr")
            )
        }

        val obj = JsonParser.parseString(stdout).asJsonObject
        val files = gson.fromJson(obj.get("files"), Array<UpmFileRecord>::class.java).toList()
        val symbols = gson.fromJson(obj.get("symbols"), Array<UpmSymbol>::class.java).toList()
        val edges = gson.fromJson(obj.get("edges"), Array<UpmEdge>::class.java).toList()
        val unresolved = gson.fromJson(obj.get("unresolved"), Array<UpmSymbol>::class.java).toList()
        val deps = gson.fromJson(obj.get("dependencies"), Array<String>::class.java).toList()
        val missingDeps = gson.fromJson(obj.get("missingDependencies"), Array<String>::class.java).toList()
        val entryPoints = gson.fromJson(obj.get("entryPoints"), Array<String>::class.java).toList()
        val cycles = obj.getAsJsonArray("cycles").map { arr -> arr.asJsonArray.map { it.asString } }
        val diagnostics = gson.fromJson(obj.get("diagnostics"), Array<String>::class.java).toList()
        val projType = obj.get("projectType")?.asString

        return LanguageAnalysisResult(
            languageId = languageId,
            files = files,
            symbols = symbols,
            edges = edges,
            unresolvedConstructs = unresolved,
            dependencies = deps,
            missingDependencies = missingDeps,
            entryPoints = entryPoints,
            circularDependencies = cycles,
            diagnostics = diagnostics,
            detectedProjectType = projType
        )
    }

    companion object {
        fun resolvePythonExecutable(): String {
            val candidates = listOf("/usr/bin/python3", "/opt/homebrew/bin/python3", "python3", "python")
            return candidates.firstOrNull { path ->
                path == "python3" || path == "python" || File(path).canExecute()
            } ?: "python3"
        }
    }
}
