package com.nosih.core.learn.skills

import com.nosih.core.learn.knowledge.ScriptEntry

/**
 * 导入的技能要什么才跑得起来:导入时扫一遍脚本(shebang、Python import、requirements.txt、package.json、JS 的 require/import)
 * 和正文里提到的命令,生成这份技能自己的脚本清单(写在沙箱同步的那份里,原文不动)。
 * 依赖写成 `apk:<包>`、`py:<pip 名>=<import 名>`、`npm:<包>`;头一次跑脚本时由 [installScript] 补装。
 */
object SkillDeps {
    private const val PYTHON = "/usr/bin/python3"
    private const val NODE = "/usr/bin/node"
    private const val BASH = "/bin/bash"
    private const val SH = "/bin/sh"
    /** npm 包装在这里:技能目录往上找 node_modules 时会找到(CommonJS 和 ESM 都认)。 */
    const val NODE_PREFIX = "/opt/mika"

    /** 技能目录里的脚本 → 解释器;不是脚本为 null。 */
    fun interpreter(rel: String, bytes: ByteArray): String? {
        val ext = rel.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        val shebang = bytes.take(200).toByteArray().decodeToString().lineSequence().firstOrNull()?.takeIf { it.startsWith("#!") }.orEmpty()
        return when {
            ext == "py" -> PYTHON
            ext == "js" || ext == "mjs" || ext == "cjs" -> NODE
            ext == "bash" -> BASH
            ext == "sh" -> if ("bash" in shebang) BASH else SH
            shebang.isEmpty() -> null
            "python" in shebang -> PYTHON
            "node" in shebang -> NODE
            "bash" in shebang -> BASH
            shebang.endsWith("/sh") || shebang.endsWith(" sh") -> SH
            else -> null
        }
    }

    /** 导入技能的脚本清单:每个脚本一项,依赖是整份技能的(头一次跑哪个都先补齐)。 */
    fun manifest(markdown: String, files: Map<String, ByteArray>): List<ScriptEntry> {
        val scripts = files.filter { (rel, _) -> rel.split('/').none { it == "node_modules" || it == "__pycache__" } }
            .mapNotNull { (rel, bytes) -> interpreter(rel, bytes)?.let { rel to it } }
        if (scripts.isEmpty()) return emptyList()
        val needs = needs(markdown, files, scripts.map { it.second }.toSet())
        return scripts.sortedBy { it.first }.map { (rel, interp) ->
            ScriptEntry(file = rel, runnable = true, needs = needs, interpreter = interp)
        }
    }

    fun needs(markdown: String, files: Map<String, ByteArray>, interpreters: Set<String>): List<String> {
        val out = linkedSetOf<String>()
        if (BASH in interpreters) out += "apk:bash"
        val localPy = files.keys.flatMap { k -> k.split('/').let { parts -> listOf(parts.last().removeSuffix(".py")) + parts.dropLast(1) } }.toSet()
        for ((rel, bytes) in files) {
            val text by lazy { bytes.decodeToString() }
            val name = rel.substringAfterLast('/').lowercase()
            when {
                name == "requirements.txt" -> text.lines().map { it.substringBefore('#').trim() }
                    .filter { isValidPyRequirement(it) }.forEach { out += "py:$it" }
                name == "package.json" -> PKG_DEPS.findAll(text.substringAfter("\"dependencies\"", "").substringBefore('}'))
                    .map { it.groupValues[1] }.filter(::isValidNpmPackage).forEach { out += "npm:$it" }
                rel.endsWith(".py") -> PY_IMPORT.findAll(text).map { it.groupValues[1] }
                    .filter { it !in PY_STDLIB && it !in localPy && PY_IDENT.matches(it) }.forEach { m -> out += "py:${PIP_NAMES[m] ?: m}=$m" }
                rel.endsWith(".js") || rel.endsWith(".mjs") || rel.endsWith(".cjs") -> JS_IMPORT.findAll(text)
                    .map { it.groupValues[1].ifEmpty { it.groupValues[2] } }
                    .filter { !it.startsWith(".") && !it.startsWith("/") && !it.startsWith("node:") }
                    .map { if (it.startsWith("@")) it.split('/').take(2).joinToString("/") else it.substringBefore('/') }
                    .filter { it !in NODE_BUILTINS && isValidNpmPackage(it) }.forEach { out += "npm:$it" }
            }
            if (interpreter(rel, bytes) != null) commands(text, out) else if (rel.endsWith(".md")) commands(code(text), out)
        }
        commands(code(markdown), out)
        // 同一个 Python 库从 import 和 pip install / requirements.txt 两处都会进来(`py:x=x` 与 `py:x>=1.0`):
        // 只按真正的 `=importName` 挑选，避免把 >= / <= / ~= / != / == / === 误判成 `=importName`。
        val py = out.filter { it.startsWith("py:") }.groupBy { pipBase(it.removePrefix("py:")).lowercase() }
        val drop = py.values.flatMap { same ->
            val keep = same.firstOrNull { parsePyNeed(it.removePrefix("py:"))?.mod?.isNotEmpty() == true } ?: same.first()
            same - keep
        }.toSet()
        return out.filter { it !in drop }
    }

    /** Markdown 里的代码:围栏代码块和行内反引号(正文里顺口提到的程序名不算要装)。 */
    private fun code(md: String): String = buildString {
        var fence = false
        for (line in md.lines()) {
            if (line.trimStart().startsWith("```")) { fence = !fence; continue }
            if (fence) appendLine(line) else INLINE_CODE.findAll(line).forEach { appendLine(it.groupValues[1]) }
        }
    }

    private fun pipBase(spec: String) = spec.split('<', '>', '=', '!', '~', ';', '[', ' ', '\t').first().trim()

    private fun commands(text: String, out: MutableSet<String>) {
        for ((word, pkg) in COMMANDS) if (Regex("(?<![\\w/.-])" + Regex.escape(word) + "(?![\\w-])").containsMatchIn(text)) out += pkg
        PIP_INSTALL.findAll(text).flatMap { args(it.groupValues[1], PIP_VALUE_OPTIONS) }
            .filter { it.isNotEmpty() && !it.startsWith("-") && it.first().isLetter() && isValidPyRequirement(it) }.forEach { out += "py:$it" }
        NPM_INSTALL.findAll(text).flatMap { args(it.groupValues[1], NPM_VALUE_OPTIONS) }
            .filter { it.isNotEmpty() && !it.startsWith("-") && (it.first().isLetter() || it.startsWith("@")) && isValidNpmPackage(it) }.forEach { out += "npm:$it" }
    }

    /** 装包命令的参数:到 `#` 注释为止;[valueOptions] 里的选项连同后面的参数(文件名、地址)一起跳过。 */
    private fun args(text: String, valueOptions: Set<String>): List<String> {
        val out = mutableListOf<String>()
        var skip = false
        for (t in text.split(Regex("\\s+"))) {
            if (t.startsWith("#")) break
            if (skip) skip = false else if (t in valueOptions) skip = true else out += t
        }
        return out
    }

    /** 严格校验 requirements.txt / pip 包声明:允许操作符周围的水平空白与 `4.2.*` 通配符版本,拒绝引号、shell 元字符、任意多词及单个 `=` 后缀。 */
    internal fun isValidPyRequirement(spec: String): Boolean {
        if (spec.isEmpty() || spec.startsWith("-")) return false
        return PY_SPEC.matches(spec)
    }

    private fun isValidApkPackage(pkg: String): Boolean = APK_PKG.matches(pkg)

    private fun isValidNpmPackage(pkg: String): Boolean {
        if (!PKG_TOKEN.matches(pkg) || !NPM_PKG.matches(pkg)) return false
        val base = npmModuleDir(pkg)
        return base.split('/').none { it.isEmpty() || it == "." || it == ".." }
    }

    private fun npmModuleDir(pkg: String): String =
        if (pkg.startsWith("@")) "@" + pkg.substring(1).substringBefore('@') else pkg.substringBefore('@')

    private data class PyInstall(val base: String, val mod: String, val pip: String)

    /** 校验 `py:` 项:允许纯 [isValidPyRequirement],或内部 import 生成的 `<validPyReq>=<validPyIdent>`。 */
    private fun parsePyNeed(raw: String): PyInstall? {
        if (isValidPyRequirement(raw)) {
            val base = pipBase(raw)
            if (!PY_NAME.matches(base)) return null
            return PyInstall(base = base, mod = "", pip = raw)
        }
        val eq = raw.lastIndexOf('=')
        if (eq <= 0 || eq >= raw.lastIndex) return null
        val pip = raw.substring(0, eq)
        val mod = raw.substring(eq + 1)
        if (!isValidPyRequirement(pip) || !PY_IDENT.matches(mod)) return null
        val base = pipBase(pip)
        if (!PY_NAME.matches(base)) return null
        return PyInstall(base = base, mod = mod, pip = pip)
    }

    /**
     * 补装依赖的 shell 脚本:已经有的跳过;包索引只下一次,系统程序和 Alpine 预编译的 `py3-*`(musl 上不用现场编译)一次 `apk add` 装齐,
     * 仓库里没有的 Python 库再 pip,pip 要编译时先装编译工具再试一次;npm 包装到 [NODE_PREFIX]。缺的最后列在 `MISSING:` 一行,退出码 3。
     */
    fun installScript(needs: List<String>): String {
        fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"
        val apk = needs.filter { it.startsWith("apk:") }.map { it.removePrefix("apk:") }.filter(::isValidApkPackage)
        val py = needs.filter { it.startsWith("py:") }.mapNotNull { parsePyNeed(it.removePrefix("py:")) }
        val npm = needs.filter { it.startsWith("npm:") }.map { it.removePrefix("npm:") }.filter(::isValidNpmPackage)
        return buildString {
            appendLine("fail=''")
            appendLine("set --")
            appendLine("export PIP_DISABLE_PIP_VERSION_CHECK=1 PIP_BREAK_SYSTEM_PACKAGES=1")
            // 包索引只下一次(之后 apk 都用本地缓存的索引);缺的系统包和找得到的 py3-* 一次 apk add 装齐
            if (apk.isNotEmpty() || py.isNotEmpty()) appendLine("apk update -q >/dev/null 2>&1")
            if (apk.isNotEmpty()) {
                appendLine("for p in ${apk.joinToString(" ", transform = ::q)}; do apk info -e \"\$p\" >/dev/null 2>&1 || set -- \"\$@\" \"\$p\"; done")
            }
            if (py.isNotEmpty()) {
                appendLine("has() { if [ -n \"\$2\" ]; then python3 -c \"import importlib, sys; importlib.import_module(sys.argv[1])\" \"\$2\" >/dev/null 2>&1; else python3 -m pip show -q \"\$1\" >/dev/null 2>&1; fi; }")
                for (item in py) {
                    val low = item.base.lowercase().replace('_', '-').replace('.', '-')
                    val candidates = buildList {
                        add("py3-$low")
                        add("py3-${low.removePrefix("python-")}")
                        if (item.mod.isNotEmpty()) add("py3-${item.mod}")
                    }.distinct().filter(::isValidApkPackage)
                    if (candidates.isNotEmpty()) {
                        appendLine("if ! has ${q(item.base)} ${q(item.mod)}; then")
                        appendLine("  for a in ${candidates.joinToString(" ", transform = ::q)}; do apk search -e \"\$a\" 2>/dev/null | grep -Fq \"\$a-\" && { set -- \"\$@\" \"\$a\"; break; }; done")
                        appendLine("fi")
                    }
                }
            }
            appendLine("if [ \"\$#\" -gt 0 ]; then")
            appendLine("  echo \"installing \$*\"")
            appendLine("  apk add -q \"\$@\" >/dev/null 2>&1 || for p in \"\$@\"; do apk add -q \"\$p\" >/dev/null 2>&1 || case \"\$p\" in py3-*) ;; *) fail=\"\$fail apk:\$p\";; esac; done")
            appendLine("fi")
            if (py.isNotEmpty()) {
                appendLine("install_py() {")
                appendLine("  has \"\$1\" \"\$2\" && return 0")
                appendLine("  echo \"installing \$1\"")
                appendLine("  python3 -m pip install -q \"\$3\" >/dev/null 2>&1 && return 0")
                appendLine("  apk add -q build-base python3-dev musl-dev linux-headers libffi-dev >/dev/null 2>&1")
                appendLine("  python3 -m pip install -q \"\$3\" >/dev/null 2>&1 || fail=\"\$fail py:\$1\"")
                appendLine("}")
                for (item in py) {
                    appendLine("install_py ${q(item.base)} ${q(item.mod)} ${q(item.pip)}")
                }
            }
            if (npm.isNotEmpty()) {
                appendLine("mkdir -p $NODE_PREFIX")
                for (pkg in npm) {
                    val dir = npmModuleDir(pkg)
                    appendLine("if [ ! -d ${q("$NODE_PREFIX/node_modules/$dir")} ]; then")
                    appendLine("  echo \"installing \"${q(pkg)}; npm install --prefix $NODE_PREFIX --no-audit --no-fund --silent ${q(pkg)} >/dev/null 2>&1 || fail=\"\$fail npm:${pkg}\"")
                    appendLine("fi")
                }
            }
            appendLine("[ -z \"\$fail\" ] || { echo \"MISSING:\$fail\"; exit 3; }")
        }
    }

    /** 给人看的依赖名(预览页):`apk:libreoffice` → `libreoffice`,`py:python-docx=docx` → `python-docx`。 */
    fun display(need: String): String = need.substringAfter(':').let { if (need.startsWith("py:")) pipBase(it) else it }

    private val PY_IMPORT = Regex("(?m)^[ \\t]*(?:from[ \\t]+|import[ \\t]+)([A-Za-z_]\\w*)")
    private val INLINE_CODE = Regex("`([^`]+)`")
    private val JS_IMPORT = Regex("(?:require\\(\\s*['\"]([^'\"]+)['\"]\\s*\\)|(?:^|\\s)(?:import|export)\\s[^'\"]*?from\\s*['\"]([^'\"]+)['\"])")
    private val PKG_DEPS = Regex("\"(@?[a-z0-9][\\w./-]*)\"\\s*:")
    private val PIP_INSTALL = Regex("pip3?[ \\t]+install[ \\t]+([^\\n`&|;]+)")
    /** pip install 里后面跟一个参数的选项。 */
    private val PIP_VALUE_OPTIONS = setOf(
        "-r", "--requirement", "-c", "--constraint", "-e", "--editable", "-i", "--index-url", "--extra-index-url",
        "-f", "--find-links", "-t", "--target", "--prefix", "--root", "--trusted-host",
        "--root-user-action", "--upgrade-strategy", "--progress-bar", "--only-binary", "--no-binary", "--platform", "--implementation",
        "--abi", "--src", "--cache-dir", "--log", "--report", "--exists-action", "-C", "--config-settings", "--global-option",
    )
    /** npm install 里后面跟一个参数的选项。 */
    private val NPM_VALUE_OPTIONS = setOf("--prefix", "-w", "--workspace", "--omit", "--loglevel", "--tag", "--registry")
    private val NPM_INSTALL = Regex("npm[ \\t]+(?:install|i)[ \\t]+(?:-g[ \\t]+)?([^\\n`&|;]+)")

    private val COMMANDS = listOf(
        "soffice" to "apk:libreoffice", "libreoffice" to "apk:libreoffice", "pandoc" to "apk:pandoc", "ffmpeg" to "apk:ffmpeg",
        "ffprobe" to "apk:ffmpeg", "tesseract" to "apk:tesseract-ocr", "qpdf" to "apk:qpdf", "magick" to "apk:imagemagick",
        "chromium" to "apk:chromium", "sqlite3" to "apk:sqlite", "wkhtmltopdf" to "apk:wkhtmltopdf",
        "ghostscript" to "apk:ghostscript", "yt-dlp" to "apk:yt-dlp", "exiftool" to "apk:exiftool", "rsvg-convert" to "apk:rsvg-convert",
        "markitdown" to "py:markitdown", "bash" to "apk:bash",
    )

    private val PIP_NAMES = mapOf(
        "PIL" to "pillow", "cv2" to "opencv-python-headless", "yaml" to "pyyaml", "docx" to "python-docx", "pptx" to "python-pptx",
        "bs4" to "beautifulsoup4", "sklearn" to "scikit-learn", "fitz" to "pymupdf", "dateutil" to "python-dateutil",
        "Crypto" to "pycryptodome", "dotenv" to "python-dotenv", "magic" to "python-magic", "pdfplumber" to "pdfplumber",
        "pypdf" to "pypdf", "PyPDF2" to "PyPDF2", "fpdf" to "fpdf2", "markdown" to "markdown", "jwt" to "pyjwt", "attr" to "attrs",
        "google" to "google-api-python-client", "skimage" to "scikit-image", "serial" to "pyserial", "usb" to "pyusb",
    )

    private val NODE_BUILTINS = setOf(
        "fs", "path", "os", "url", "util", "child_process", "crypto", "http", "https", "stream", "events", "zlib", "buffer",
        "readline", "assert", "net", "tls", "dns", "querystring", "string_decoder", "timers", "worker_threads", "process", "module", "vm",
    )

    /** 装包命令里的一个包名(可带版本、extras);带括号、引号的是代码,不是包名。 */
    private val PKG_TOKEN = Regex("[@A-Za-z0-9][\\w.@/\\[\\],=<>~!-]*")
    private val PY_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*$")
    private val PY_IDENT = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
    /**
     * 严格 PEP-508/440 子集:允许包名、extras、多条件版本比较(==, ===, >=, <=, ~=, !=, >, <)、操作符周围水平空白及 `4.2.*` 通配符版本；
     * 拒绝引号、shell 元字符、任意多词及单个 `=` 后缀。
     */
    private val PY_SPEC = Regex(
        "^[A-Za-z0-9][A-Za-z0-9._-]*(?:\\[[A-Za-z0-9._,-]+\\])?" +
            "(?:[ \\t]*(?:===|==|>=|<=|~=|!=|>|<)[ \\t]*[A-Za-z0-9][A-Za-z0-9._+-]*(?:\\.\\*)?" +
            "(?:[ \\t]*,[ \\t]*(?:===|==|>=|<=|~=|!=|>|<)[ \\t]*[A-Za-z0-9][A-Za-z0-9._+-]*(?:\\.\\*)?)*)?$",
    )
    private val APK_PKG = Regex("^[A-Za-z0-9][A-Za-z0-9._+-]*$")
    private val NPM_PKG = Regex("^(?:@[A-Za-z0-9._-]+/)?[A-Za-z0-9][A-Za-z0-9._-]*(?:@[A-Za-z0-9._^~>=<+-]+)?$")
    private val PY_STDLIB = setOf(
        "posixpath", "ntpath", "genericpath", "sre_compile", "sre_parse", "sre_constants", "_thread", "__main__",
        "__future__", "abc", "argparse", "array", "ast", "asyncio", "base64", "binascii", "bisect", "builtins", "bz2", "calendar", "cgi",
        "cmath", "codecs", "collections", "colorsys", "concurrent", "configparser", "contextlib", "copy", "csv", "ctypes", "dataclasses",
        "datetime", "decimal", "difflib", "dis", "email", "enum", "errno", "fcntl", "filecmp", "fileinput", "fnmatch", "fractions",
        "functools", "gc", "getopt", "getpass", "gettext", "glob", "gzip", "hashlib", "heapq", "hmac", "html", "http", "imaplib",
        "importlib", "inspect", "io", "ipaddress", "itertools", "json", "keyword", "locale", "logging", "lzma", "mailbox", "math",
        "mimetypes", "mmap", "multiprocessing", "numbers", "operator", "optparse", "os", "pathlib", "pickle", "pkgutil", "platform",
        "plistlib", "pprint", "profile", "pty", "queue", "random", "re", "reprlib", "resource", "sched", "secrets", "select", "selectors",
        "shelve", "shlex", "shutil", "signal", "site", "smtplib", "socket", "socketserver", "sqlite3", "ssl", "stat", "statistics",
        "string", "struct", "subprocess", "sys", "sysconfig", "tarfile", "tempfile", "termios", "textwrap", "threading", "time",
        "timeit", "token", "tokenize", "traceback", "tracemalloc", "tty", "types", "typing", "unicodedata", "unittest", "urllib",
        "uuid", "venv", "warnings", "wave", "weakref", "webbrowser", "xml", "xmlrpc", "zipfile", "zipimport", "zlib", "zoneinfo",
        "typing_extensions", "pip", "setuptools", "pkg_resources", "distutils", "this", "doctest", "graphlib", "tomllib", "curses",
    )
}
