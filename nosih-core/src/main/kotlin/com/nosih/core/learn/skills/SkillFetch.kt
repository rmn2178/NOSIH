package com.nosih.core.learn.skills

import com.nosih.core.net.PublicAddressPolicy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * 把各种来源都变成一棵文件树([SkillTree]),交给 [SkillDiscovery]:
 * GitHub(`owner/repo`、`owner/repo@tag`、`github.com/o/r`、`/tree/<ref>/<路径>`、`/blob/<ref>/<路径>`、raw 链接)
 * 先问一次 API 拿 commit,再从 codeload 一次下整个仓库的 zip;任意 https 链接按内容认 zip(含 Claude 导出的 `.skill`)、tar.gz、单个 md;
 * 本地选的文件和粘贴的全文直接成树。网络走调用方给的 [http](带上 NOSIH 的网络代理设置)。
 */
class SkillFetch(
    private val http: OkHttpClient,
    private val allowLoopbackForTest: Boolean = false,
) {
    private val safeDns = PublicAddressPolicy.guardedDns(http.dns, allowLoopback = allowLoopbackForTest)
    private val safeHttp: OkHttpClient = http.newBuilder()
        .dns(safeDns)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    data class Fetched(val tree: Map<String, ByteArray>, val focus: String, val origin: SkillOrigin)

    data class GitHubRef(val owner: String, val repo: String, val ref: String?, val path: String)

    /** [source] 是链接或 `owner/repo`;认不出抛 [IllegalArgumentException],下载失败抛 [IOException]。 */
    fun fetch(source: String, now: Long, kind: String? = null): Fetched {
        val s = source.trim()
        github(s)?.let { return fetchGitHub(it, now, kind) }
        require(s.startsWith("https://") || s.startsWith("http://")) { "unsupported source" }
        val bytes = download(s, MAX_DOWNLOAD)
        val name = s.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/')
        return fromBytes(name, bytes, now, kind ?: SkillOrigin.KIND_URL, url = s)
    }

    /** 本地文件、分享来的文件、对话附件:按内容认 zip、tar.gz,否则当一份 Markdown。 */
    fun fromBytes(name: String, bytes: ByteArray, now: Long, kind: String, url: String? = null): Fetched {
        val tree = unpack(bytes) ?: mapOf((name.takeIf { it.endsWith(".md", true) || it.endsWith(".mdc", true) } ?: ImportCandidate.SKILL_FILE) to bytes)
        return Fetched(tree, "", SkillOrigin(kind = kind, url = url ?: name, importedAt = now))
    }

    /** 粘贴的全文。 */
    fun fromText(text: String, now: Long, kind: String = SkillOrigin.KIND_PASTE): Fetched =
        Fetched(mapOf(ImportCandidate.SKILL_FILE to text.toByteArray(Charsets.UTF_8)), "", SkillOrigin(kind = kind, importedAt = now))

    /** 一个本地文件夹:相对路径 → 内容。 */
    fun fromFolder(name: String, files: Map<String, ByteArray>, now: Long): Fetched =
        Fetched(files.filterKeys(SkillTree::safe), "", SkillOrigin(kind = SkillOrigin.KIND_FOLDER, url = name, importedAt = now))

    /** 上游此刻的 commit(查更新用);不是 GitHub 来源或问不到为 null。 */
    fun latestCommit(origin: SkillOrigin): String? {
        val g = origin.url?.let(::github) ?: return null
        val ref = origin.ref?.also { if (!isValidRef(it)) return null }
        return runCatching { commitOf(g.owner, g.repo, ref ?: defaultBranch(g.owner, g.repo)) }.getOrNull()
    }

    private fun fetchGitHub(g: GitHubRef, now: Long, kind: String?): Fetched {
        require(isValidOwner(g.owner) && isValidRepo(g.repo) && (g.ref == null || isValidRef(g.ref))) { "invalid GitHub reference" }
        val ref = g.ref ?: runCatching { defaultBranch(g.owner, g.repo) }.getOrNull()?.takeIf(::isValidRef)
        val commit = runCatching { commitOf(g.owner, g.repo, ref ?: "HEAD") }.getOrNull()
        val targetRef = commit ?: ref ?: "HEAD"
        require(isValidRef(targetRef)) { "invalid GitHub ref" }
        val zipUrl = HttpUrl.Builder()
            .scheme("https")
            .host("codeload.github.com")
            .addPathSegment(g.owner)
            .addPathSegment(g.repo)
            .addPathSegment("zip")
            .apply { targetRef.split('/').forEach(::addPathSegment) }
            .build()
            .toString()
        val zip = download(zipUrl, MAX_DOWNLOAD)
        val tree = unpack(zip) ?: throw IOException("not a zip archive")
        val root = stripRoot(tree)
        // raw / blob 指到 SKILL.md 时取它所在的目录(连同附件),指到别的文件就是那一份
        val focus = g.path.trim('/').let { p -> if (p.substringAfterLast('/').equals(ImportCandidate.SKILL_FILE, true)) p.substringBeforeLast('/', "") else p }
        val originUrl = HttpUrl.Builder()
            .scheme("https")
            .host("github.com")
            .addPathSegment(g.owner)
            .addPathSegment(g.repo)
            .build()
            .toString()
        return Fetched(root, focus, SkillOrigin(
            kind = kind ?: SkillOrigin.KIND_GITHUB, url = originUrl, ref = ref, commit = commit, importedAt = now,
        ))
    }

    private fun defaultBranch(owner: String, repo: String): String {
        require(isValidOwner(owner) && isValidRepo(repo)) { "invalid GitHub repository" }
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("api.github.com")
            .addPathSegment("repos")
            .addPathSegment(owner)
            .addPathSegment(repo)
            .build()
            .toString()
        val doc = Json.parseToJsonElement(get(url, "application/vnd.github+json", 256 * 1024).decodeToString()) as JsonObject
        val branch = (doc["default_branch"] as? JsonPrimitive)?.contentOrNull ?: throw IOException("no default branch")
        if (!isValidRef(branch)) throw IOException("invalid default branch")
        return branch
    }

    private fun commitOf(owner: String, repo: String, ref: String): String {
        require(isValidOwner(owner) && isValidRepo(repo) && isValidRef(ref)) { "invalid GitHub commit reference" }
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("api.github.com")
            .addPathSegment("repos")
            .addPathSegment(owner)
            .addPathSegment(repo)
            .addPathSegment("commits")
            .apply { ref.split('/').forEach(::addPathSegment) }
            .build()
            .toString()
        return get(url, "application/vnd.github.sha", 1024).decodeToString().trim()
            .takeIf { SHA.matches(it) } ?: throw IOException("no commit")
    }

    private fun download(url: String, limit: Long): ByteArray = get(url, null, limit)

    private fun get(url: String, accept: String?, limit: Long): ByteArray {
        var current = url.trim().toHttpUrlOrNull() ?: throw IOException("invalid URL")
        PublicAddressPolicy.refusal(current.toString(), allowLoopback = allowLoopbackForTest)?.let {
            throw IOException(it)
        }
        for (hop in 0..MAX_REDIRECTS) {
            PublicAddressPolicy.preValidateIfProxied(safeHttp, current, safeDns)
            val req = Request.Builder().url(current).header("User-Agent", "NOSIH")
                .apply { accept?.let { header("Accept", it) } }.build()
            safeHttp.newCall(req).execute().use { r ->
                if (r.code in REDIRECT_CODES) {
                    val location = r.header("Location") ?: throw IOException("HTTP ${r.code}")
                    val next = current.resolve(location) ?: throw IOException("invalid redirect URL")
                    PublicAddressPolicy.refusal(next.toString(), allowLoopback = allowLoopbackForTest)?.let {
                        throw IOException(it)
                    }
                    if (hop == MAX_REDIRECTS) throw IOException("too many redirects")
                    current = next
                } else {
                    if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                    val src = r.body?.source() ?: throw IOException("empty response")
                    if (src.request(limit + 1)) throw IOException("too large")
                    return src.readByteArray()
                }
            }
        }
        throw IOException("too many redirects")
    }

    companion object {
        const val MAX_DOWNLOAD = 64L shl 20
        /** 解开后整棵树的上限(一个仓库可能有几百份技能,每份另有 [SkillTree.MAX_BYTES])。 */
        const val MAX_UNPACKED = 200L shl 20
        const val MAX_ENTRIES = 20_000
        private const val MAX_REDIRECTS = 10
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private val SHA = Regex("[0-9a-f]{40}")
        private val OWNER_RE = Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?$")
        private val REPO_RE = Regex("^[A-Za-z0-9._-]{1,100}$")
        private val REF_SEG_RE = Regex("^[A-Za-z0-9._+-]+$")
        private val OWNER_REPO = Regex("([A-Za-z0-9][A-Za-z0-9-]{0,38})/([A-Za-z0-9_.-]{1,100}?)(?:\\.git)?(?:@(\\S+))?")
        private val SKIP = setOf("node_modules", ".git", "__pycache__", ".venv", "venv")

        internal fun isValidOwner(owner: String): Boolean = OWNER_RE.matches(owner)

        internal fun isValidRepo(repo: String): Boolean =
            REPO_RE.matches(repo) && repo != "." && repo != ".."

        internal fun isValidRef(ref: String): Boolean {
            if (ref.isEmpty() || ref.length > 255) return false
            val segments = ref.split('/')
            return segments.all { seg -> seg.isNotEmpty() && seg != "." && seg != ".." && REF_SEG_RE.matches(seg) }
        }

        private fun validatedRef(owner: String, repo: String, ref: String?, path: String): GitHubRef? {
            if (!isValidOwner(owner) || !isValidRepo(repo)) return null
            if (ref != null && !isValidRef(ref)) return null
            return GitHubRef(owner, repo, ref, path)
        }

        /**
         * 认 GitHub 来源;不是为 null。打包下载(`/archive/<ref>.zip`、`/archive/refs/tags/<标签>.tar.gz`)按仓库认,带上那个 ref;
         * 带 http(s):// 的发布附件(`/releases/download/<标签>/<文件>`、`/releases/latest/download/<文件>`)为 null,按普通链接下载。
         */
        fun github(source: String): GitHubRef? {
            val s = source.trim().removeSuffix("/")
            OWNER_REPO.matchEntire(s)?.let { m ->
                return validatedRef(m.groupValues[1], m.groupValues[2], m.groupValues[3].ifEmpty { null }, "")
            }
            val u = s.removePrefix("https://").removePrefix("http://").removePrefix("www.")
            val parts = u.substringBefore('?').substringBefore('#').split('/')
            return when (parts.firstOrNull()) {
                "github.com" -> {
                    if (parts.size < 3) return null
                    val owner = parts[1]
                    val repo = parts[2].removeSuffix(".git")
                    val mode = parts.getOrNull(3)
                    val link = s.startsWith("https://") || s.startsWith("http://")
                    val sub = parts.drop(4)
                    if (mode == "tree" || mode == "blob") validatedRef(owner, repo, parts.getOrNull(4), parts.drop(5).joinToString("/"))
                    else if (mode == "archive") validatedRef(owner, repo, sub.drop(if (sub.firstOrNull() == "refs") 2 else 0).joinToString("/")
                        .removeSuffix(".zip").removeSuffix(".tar.gz").ifEmpty { null }, "")
                    else if (link && mode == "releases" && (sub.firstOrNull() == "download" || sub.take(2) == listOf("latest", "download"))) null
                    else validatedRef(owner, repo, null, "")
                }
                "raw.githubusercontent.com" -> if (parts.size < 5) null
                    else validatedRef(parts[1], parts[2], parts[3].takeIf { it != "refs" } ?: parts.getOrNull(5), parts.drop(if (parts[3] == "refs") 6 else 4).joinToString("/"))
                else -> null
            }
        }

        /** zip 或 tar.gz 解成树;都不是为 null。只取普通文件,跳过 node_modules、.git,路径不安全的丢掉。 */
        fun unpack(bytes: ByteArray): Map<String, ByteArray>? = when {
            bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() -> unzip(bytes)
            bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte() -> GzipCompressorInputStream(ByteArrayInputStream(bytes)).use(::untar)
            else -> null
        }

        private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
            val out = LinkedHashMap<String, ByteArray>()
            var total = 0L
            ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.isDirectory) continue
                    val name = e.name.replace('\\', '/').removePrefix("./")
                    if (!SkillTree.safe(name) || name.split('/').any { it in SKIP } || name.startsWith("__MACOSX/")) continue
                    val data = readLimited(z, MAX_UNPACKED - total)
                    total += data.size
                    out[name] = data
                    if (out.size > MAX_ENTRIES) throw IOException("too many files")
                }
            }
            return out
        }

        private fun untar(input: InputStream): Map<String, ByteArray> {
            val out = LinkedHashMap<String, ByteArray>()
            var total = 0L
            TarArchiveInputStream(input).use { t ->
                while (true) {
                    val e = t.nextEntry ?: break
                    if (!e.isFile) continue
                    val name = e.name.removePrefix("./")
                    if (!SkillTree.safe(name) || name.split('/').any { it in SKIP }) continue
                    val data = readLimited(t, MAX_UNPACKED - total)
                    total += data.size
                    out[name] = data
                    if (out.size > MAX_ENTRIES) throw IOException("too many files")
                }
            }
            return out
        }

        private fun readLimited(input: InputStream, left: Long): ByteArray {
            val buf = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            var n = 0L
            while (true) {
                val r = input.read(chunk)
                if (r < 0) break
                n += r
                if (n > left) throw IOException("archive too large")
                buf.write(chunk, 0, r)
            }
            return buf.toByteArray()
        }

        /** GitHub zip 外面套的一层 `repo-<sha>/` 去掉。 */
        fun stripRoot(tree: Map<String, ByteArray>): Map<String, ByteArray> {
            val first = tree.keys.firstOrNull()?.substringBefore('/', "") ?: return tree
            if (first.isEmpty() || tree.keys.any { !it.startsWith("$first/") }) return tree
            return tree.mapKeys { it.key.removePrefix("$first/") }
        }
    }
}
