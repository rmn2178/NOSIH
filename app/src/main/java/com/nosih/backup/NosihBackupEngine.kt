/**
 * Passphrase-encrypted portable local backup and restore engine for NOSIH `.nosihbak` archives covering knowledge graph, skills, and preferences.
 */
package com.nosih.backup

import android.content.Context
import android.os.Build
import com.nosih.core.workspace.AtomicFiles
import com.nosih.kg.KgNode
import com.nosih.kg.KgNodeType
import com.nosih.kg.SqliteKnowledgeGraphStore
import com.nosih.privacy.EncryptedStorageCodec
import com.nosih.privacy.PrivacyGuardian
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class NosihBackupException(message: String, cause: Throwable? = null) : IOException(message, cause)

enum class BackupCategory(val wire: String) {
    KNOWLEDGE_GRAPH("knowledge_graph"),
    SKILLS("skills"),
    ROUTES("routes"),
    SCREEN_MAPS("screen_maps"),
    APP_KNOWLEDGE("app_knowledge"),
    PROACTIVE("proactive"),
    TRIGGERS("triggers"),
    PRIVACY_RULES("privacy_rules"),
    LORA_METADATA("lora_metadata"),
}

@Serializable
data class NosihBackupEntry(
    val path: String,
    val category: String,
    val sizeBytes: Long,
    val sha256: String,
)

@Serializable
data class NosihBackupManifest(
    val formatVersion: Int = FORMAT_VERSION,
    val createdAtMs: Long,
    val appVersion: String,
    val deviceLabel: String,
    val kdf: String = "PBKDF2WithHmacSHA256",
    val kdfIterations: Int = DEFAULT_KDF_ITERATIONS,
    val cipher: String = "AES-256-GCM",
    val categoryCounts: Map<String, Int> = emptyMap(),
    val entries: List<NosihBackupEntry> = emptyList(),
) {
    companion object {
        const val FORMAT_VERSION = 1
        const val DEFAULT_KDF_ITERATIONS = 210_000
    }
}

@Serializable
private data class ExportedKgNode(
    val canonicalKey: String = "",
    val label: String,
    val nodeType: String,
    val summary: String,
    val sourceTag: String,
    val strength: Float,
    val updatedAtMs: Long,
)

@Serializable
private data class ExportedKgEdge(
    val fromKey: String = "",
    val toKey: String = "",
    val fromLabel: String,
    val toLabel: String,
    val relation: String,
    val weight: Float,
    val updatedAtMs: Long,
)

@Serializable
private data class PortableEncryptedFileEnvelope(
    val version: Int = 1,
    val encryptedPayload: String,
)

@Serializable
private data class ExportedKnowledgeGraphSnapshot(
    val version: Int = 1,
    val exportedAtMs: Long,
    val nodes: List<ExportedKgNode> = emptyList(),
    val edges: List<ExportedKgEdge> = emptyList(),
)

@Serializable
private data class ExportedPrivacyRule(
    val packageName: String,
    val allowReadContext: Boolean,
    val allowUiControl: Boolean,
    val allowNightLearning: Boolean,
    val updatedAtMs: Long,
)

@Serializable
private data class ExportedPrivacyRulesSnapshot(
    val version: Int = 1,
    val exportedAtMs: Long,
    val rules: List<ExportedPrivacyRule> = emptyList(),
)

@Serializable
private data class ExportedLoraCheckpointMeta(
    val fileName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val sha256: String,
)

@Serializable
private data class ExportedLoraMetadataSnapshot(
    val version: Int = 1,
    val exportedAtMs: Long,
    val trajectoryCount: Int,
    val checkpoints: List<ExportedLoraCheckpointMeta> = emptyList(),
)

data class NosihBackupResult(
    val archiveFile: File,
    val manifest: NosihBackupManifest,
    val archiveSizeBytes: Long,
)

data class NosihBackupInspection(
    val valid: Boolean,
    val manifest: NosihBackupManifest?,
    val verifiedEntries: Int,
    val mismatchedEntries: List<String>,
    val missingEntries: List<String>,
    val errorMessage: String? = null,
)

data class NosihRestoreResult(
    val succeeded: Boolean,
    val manifest: NosihBackupManifest?,
    val filesRestored: Int,
    val kgNodesRestored: Int,
    val kgEdgesRestored: Int,
    val privacyRulesRestored: Int,
    val rolledBack: Boolean = false,
    val message: String,
)

/**
 * Passphrase-encrypted local portable backup & restore engine for NOSIH (`.nosihbak`).
 * Implements NOSIH's encrypted archive format with AES-256-GCM + PBKDF2WithHmacSHA256 encryption,
 * header AAD binding, per-entry SHA-256 manifest verification, dry-run inspection,
 * zip-slip/zip-bomb guards, and atomic swap with rollback — 100% local, never touching cloud storage.
 *
 * Covered datasets:
 * - Personal Knowledge Graph (SQLite JSON export)
 * - Learned skills (`SKILL.md`, `meta.json`, `learned_skills.json`)
 * - Taught routes (`nosih/learn/routes/`)
 * - Screen transition maps (`nosih/learn/screen_maps/`)
 * - App knowledge guides (`nosih/learn/app_knowledge/`)
 * - Proactive triage pools (`nosih/learn/proactive/`)
 * - Scheduled triggers (`nosih/triggers.enc.json`, `nosih/triggers/`, `nosih/schedules/`) & encrypted task checkpoints (`nosih/task_checkpoints.enc.json`)
 * - PrivacyGuardian app access rules
 * - LoRA adapter metadata & sanitized trajectories (`nosih/lora/agent_trajectories.jsonl`)
 */
class NosihBackupEngine(
    private val filesDir: File,
    private val knowledgeGraphStore: SqliteKnowledgeGraphStore? = null,
    private val privacyGuardian: PrivacyGuardian? = null,
    private val appVersion: String = "2.0.0-nosih",
    private val deviceLabel: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android" },
    private val kdfIterations: Int = NosihBackupManifest.DEFAULT_KDF_ITERATIONS,
    private val clock: () -> Long = System::currentTimeMillis,
    private val storageCodec: EncryptedStorageCodec? = null,
) {
    constructor(
        context: Context,
        knowledgeGraphStore: SqliteKnowledgeGraphStore? = null,
        privacyGuardian: PrivacyGuardian? = null,
        appVersion: String = "2.0.0-nosih",
        storageCodec: EncryptedStorageCodec = EncryptedStorageCodec(),
    ) : this(
        filesDir = context.filesDir,
        knowledgeGraphStore = knowledgeGraphStore,
        privacyGuardian = privacyGuardian,
        appVersion = appVersion,
        storageCodec = storageCodec,
    )

    private val nosihRoot: File get() = File(filesDir, "nosih")
    private val backupsDir: File get() = File(nosihRoot, "backups")
    private val random = SecureRandom()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    /**
     * Creates an encrypted local `.nosihbak` archive protected by [passphrase] (PBKDF2WithHmacSHA256 + AES-256-GCM).
     */
    fun createBackup(
        passphrase: CharArray,
        destinationFile: File = defaultBackupFile(),
        includeLoraCheckpointBinaries: Boolean = false,
    ): NosihBackupResult {
        validatePassphrase(passphrase)
        val now = clock()
        val stagedEntries = LinkedHashMap<String, Pair<BackupCategory, ByteArray>>()

        // 1. Export Personal Knowledge Graph snapshot
        exportKnowledgeGraphSnapshot(now)?.let { bytes ->
            stagedEntries[KG_EXPORT_ENTRY] = BackupCategory.KNOWLEDGE_GRAPH to bytes
        }

        // 2. Export PrivacyGuardian rules snapshot
        exportPrivacyRulesSnapshot(now)?.let { bytes ->
            stagedEntries[PRIVACY_RULES_ENTRY] = BackupCategory.PRIVACY_RULES to bytes
        }

        // 3. Collect local NOSIH files by category (decrypting hardware-bound Keystore ciphertexts into portable plaintext)
        collectDirectory(File(nosihRoot, "learn/skills"), "files/nosih/learn/skills", BackupCategory.SKILLS, stagedEntries, unwrapHardwareEncryption = true)
        collectSingleFile(File(nosihRoot, "learned_skills.json"), "files/nosih/learned_skills.json", BackupCategory.SKILLS, stagedEntries)
        collectDirectory(File(nosihRoot, "learn/routes"), "files/nosih/learn/routes", BackupCategory.ROUTES, stagedEntries, unwrapHardwareEncryption = true)
        collectHardwareEncryptedFile(File(nosihRoot, "learn/teach_session.json"), "files/nosih/learn/teach_session.json", BackupCategory.ROUTES, stagedEntries)
        collectDirectory(File(nosihRoot, "learn/screen_maps"), "files/nosih/learn/screen_maps", BackupCategory.SCREEN_MAPS, stagedEntries, unwrapHardwareEncryption = true)
        collectDirectory(File(nosihRoot, "learn/app_knowledge"), "files/nosih/learn/app_knowledge", BackupCategory.APP_KNOWLEDGE, stagedEntries, unwrapHardwareEncryption = true)
        collectDirectory(File(nosihRoot, "learn/proactive"), "files/nosih/learn/proactive", BackupCategory.PROACTIVE, stagedEntries, unwrapHardwareEncryption = true)
        collectHardwareEncryptedFile(File(nosihRoot, "triggers.enc.json"), "files/nosih/triggers.enc.json", BackupCategory.TRIGGERS, stagedEntries)
        collectHardwareEncryptedFile(File(nosihRoot, "task_checkpoints.enc.json"), "files/nosih/task_checkpoints.enc.json", BackupCategory.TRIGGERS, stagedEntries)
        collectDirectory(File(nosihRoot, "triggers"), "files/nosih/triggers", BackupCategory.TRIGGERS, stagedEntries)
        collectDirectory(File(nosihRoot, "schedules"), "files/nosih/schedules", BackupCategory.TRIGGERS, stagedEntries)
        collectSingleFile(File(nosihRoot, "privacy_rules.json"), "files/nosih/privacy_rules.json", BackupCategory.PRIVACY_RULES, stagedEntries)

        // 4. LoRA adapter metadata & sanitized trajectories
        val loraDir = File(nosihRoot, "lora")
        exportLoraMetadataSnapshot(loraDir, now)?.let { bytes ->
            stagedEntries[LORA_META_ENTRY] = BackupCategory.LORA_METADATA to bytes
        }
        collectSingleFile(
            File(loraDir, "agent_trajectories.jsonl"),
            "files/nosih/lora/agent_trajectories.jsonl",
            BackupCategory.LORA_METADATA,
            stagedEntries,
        )
        if (includeLoraCheckpointBinaries && loraDir.isDirectory) {
            loraDir.listFiles { f -> f.isFile && f.name.endsWith(".nsl1") }?.forEach { ckpt ->
                collectSingleFile(ckpt, "files/nosih/lora/${ckpt.name}", BackupCategory.LORA_METADATA, stagedEntries)
            }
        }

        // 5. Build manifest with SHA-256 checksums for every payload entry
        val manifestEntries = ArrayList<NosihBackupEntry>(stagedEntries.size)
        val countsByCategory = LinkedHashMap<String, Int>()
        for ((path, pair) in stagedEntries) {
            val (category, bytes) = pair
            manifestEntries += NosihBackupEntry(
                path = path,
                category = category.wire,
                sizeBytes = bytes.size.toLong(),
                sha256 = sha256Hex(bytes),
            )
            countsByCategory[category.wire] = (countsByCategory[category.wire] ?: 0) + 1
        }

        val manifest = NosihBackupManifest(
            formatVersion = NosihBackupManifest.FORMAT_VERSION,
            createdAtMs = now,
            appVersion = appVersion,
            deviceLabel = deviceLabel,
            kdfIterations = kdfIterations,
            categoryCounts = countsByCategory,
            entries = manifestEntries,
        )
        val manifestBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)

        // 6. Pack into in-memory ZIP and encrypt with PBKDF2WithHmacSHA256 + AES-256-GCM
        val plainZipBytes = packZip(manifestBytes, stagedEntries)
        val encryptedArchive = encryptEnvelope(plainZipBytes, passphrase, kdfIterations)

        destinationFile.parentFile?.mkdirs()
        AtomicFiles.write(
            target = destinationFile,
            bytes = encryptedArchive,
            durable = true,
            move = AtomicFiles.Move.AtomicThenRename,
            fallback = AtomicFiles.Fallback.WriteDirect,
        )

        return NosihBackupResult(
            archiveFile = destinationFile,
            manifest = manifest,
            archiveSizeBytes = destinationFile.length(),
        )
    }

    /**
     * Performs a read-only dry-run decryption and SHA-256 integrity audit of a `.nosihbak` file
     * without modifying any files or database tables on disk.
     */
    fun inspectBackup(backupFile: File, passphrase: CharArray): NosihBackupInspection {
        if (!backupFile.isFile) {
            return NosihBackupInspection(
                valid = false,
                manifest = null,
                verifiedEntries = 0,
                mismatchedEntries = emptyList(),
                missingEntries = emptyList(),
                errorMessage = "Backup file not found: ${backupFile.name}",
            )
        }
        return try {
            validatePassphrase(passphrase)
            val plainZip = decryptEnvelope(backupFile.readBytes(), passphrase)
            val extracted = unpackZipSafely(plainZip)
            val manifestBytes = extracted[MANIFEST_ENTRY]
                ?: return NosihBackupInspection(
                    valid = false,
                    manifest = null,
                    verifiedEntries = 0,
                    mismatchedEntries = emptyList(),
                    missingEntries = listOf(MANIFEST_ENTRY),
                    errorMessage = "Archive is missing manifest.json.",
                )
            val manifest = json.decodeFromString(
                NosihBackupManifest.serializer(),
                manifestBytes.toString(Charsets.UTF_8),
            )
            verifyManifestEntries(manifest, extracted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Error) {
            throw e
        } catch (e: Throwable) {
            NosihBackupInspection(
                valid = false,
                manifest = null,
                verifiedEntries = 0,
                mismatchedEntries = emptyList(),
                missingEntries = emptyList(),
                errorMessage = e.message ?: "Failed to decrypt or inspect backup archive.",
            )
        }
    }

    /**
     * Atomically restores a verified `.nosihbak` archive to local storage.
     * Verifies GCM authenticity + all SHA-256 entry digests first, stages restored files,
     * swaps into place with rollback protection, and re-hydrates PKG + PrivacyGuardian snapshots.
     */
    fun restoreBackup(backupFile: File, passphrase: CharArray): NosihRestoreResult {
        if (!backupFile.isFile) {
            return NosihRestoreResult(
                succeeded = false,
                manifest = null,
                filesRestored = 0,
                kgNodesRestored = 0,
                kgEdgesRestored = 0,
                privacyRulesRestored = 0,
                message = "Backup file does not exist.",
            )
        }
        val plainZip: ByteArray
        val extracted: Map<String, ByteArray>
        val manifest: NosihBackupManifest
        try {
            validatePassphrase(passphrase)
            plainZip = decryptEnvelope(backupFile.readBytes(), passphrase)
            extracted = unpackZipSafely(plainZip)
            val manifestBytes = extracted[MANIFEST_ENTRY]
                ?: throw NosihBackupException("Backup archive missing manifest.json.")
            manifest = json.decodeFromString(
                NosihBackupManifest.serializer(),
                manifestBytes.toString(Charsets.UTF_8),
            )
            val check = verifyManifestEntries(manifest, extracted)
            if (!check.valid) {
                return NosihRestoreResult(
                    succeeded = false,
                    manifest = manifest,
                    filesRestored = 0,
                    kgNodesRestored = 0,
                    kgEdgesRestored = 0,
                    privacyRulesRestored = 0,
                    message = check.errorMessage ?: "Manifest SHA-256 verification failed.",
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Error) {
            throw e
        } catch (e: Throwable) {
            return NosihRestoreResult(
                succeeded = false,
                manifest = null,
                filesRestored = 0,
                kgNodesRestored = 0,
                kgEdgesRestored = 0,
                privacyRulesRestored = 0,
                message = e.message ?: "Wrong passphrase or corrupted .nosihbak archive.",
            )
        }

        val rollbackDir = File(nosihRoot, ".restore_rollback_${clock()}")
        val swappedTargets = ArrayList<Pair<File, File?>>()
        var filesRestored = 0

        try {
            rollbackDir.mkdirs()
            val canonicalFilesRoot = filesDir.canonicalFile

            for (entry in manifest.entries) {
                if (!entry.path.startsWith("files/")) continue
                val relativePath = entry.path.removePrefix("files/")
                if (!isSafeRelativePath(relativePath)) {
                    throw NosihBackupException("Unsafe restore path rejected: ${entry.path}")
                }
                val destination = File(canonicalFilesRoot, relativePath).canonicalFile
                if (!destination.path.startsWith(canonicalFilesRoot.path + File.separator)) {
                    throw NosihBackupException("Path traversal attempt rejected: ${entry.path}")
                }
                val rawBytes = extracted[entry.path]
                    ?: throw NosihBackupException("Missing verified payload: ${entry.path}")
                val bytes = when {
                    entry.path in ENVELOPE_ENCRYPTED_ENTRY_PATHS -> rewrapHardwareEncryptedEnvelopeBytes(rawBytes)
                    isRawEncryptedLearnEntryPath(entry.path) -> rewrapRawHardwareEncryptedBytes(rawBytes)
                    else -> rawBytes
                }

                val backupCopy = if (destination.isFile) {
                    val saved = File(rollbackDir, relativePath)
                    saved.parentFile?.mkdirs()
                    destination.copyTo(saved, overwrite = true)
                    saved
                } else {
                    null
                }
                swappedTargets += destination to backupCopy

                destination.parentFile?.mkdirs()
                AtomicFiles.write(
                    target = destination,
                    bytes = bytes,
                    durable = true,
                    move = AtomicFiles.Move.AtomicThenRename,
                    fallback = AtomicFiles.Fallback.WriteDirect,
                )
                filesRestored += 1
            }

            val (kgResult, privacyRules) = runInSharedDbTransaction {
                val kgRestored = restoreKnowledgeGraphSnapshot(extracted[KG_EXPORT_ENTRY])
                val rulesRestored = restorePrivacyRulesSnapshot(extracted[PRIVACY_RULES_ENTRY])
                kgRestored to rulesRestored
            }
            val (kgNodes, kgEdges) = kgResult
            rollbackDir.deleteRecursively()

            return NosihRestoreResult(
                succeeded = true,
                manifest = manifest,
                filesRestored = filesRestored,
                kgNodesRestored = kgNodes,
                kgEdgesRestored = kgEdges,
                privacyRulesRestored = privacyRules,
                rolledBack = false,
                message = "Restored $filesRestored files, $kgNodes KG nodes, and $privacyRules privacy rules locally.",
            )
        } catch (e: Throwable) {
            // Atomic rollback of any touched files
            for ((destination, previousCopy) in swappedTargets.asReversed()) {
                runCatching {
                    if (previousCopy != null && previousCopy.isFile) {
                        destination.parentFile?.mkdirs()
                        previousCopy.copyTo(destination, overwrite = true)
                    } else if (destination.exists()) {
                        destination.delete()
                    }
                }
            }
            rollbackDir.deleteRecursively()
            if (e is CancellationException || e is Error) throw e
            return NosihRestoreResult(
                succeeded = false,
                manifest = manifest,
                filesRestored = 0,
                kgNodesRestored = 0,
                kgEdgesRestored = 0,
                privacyRulesRestored = 0,
                rolledBack = true,
                message = "Restore aborted and rolled back cleanly: ${e.message ?: "unknown error"}",
            )
        }
    }

    fun listLocalBackups(): List<File> {
        if (!backupsDir.isDirectory) return emptyList()
        return backupsDir.listFiles { f -> f.isFile && f.name.endsWith(BACKUP_EXT) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun defaultBackupFile(nowMs: Long = clock()): File {
        backupsDir.mkdirs()
        return File(backupsDir, "nosih_backup_$nowMs$BACKUP_EXT")
    }

    private fun exportKnowledgeGraphSnapshot(nowMs: Long): ByteArray? {
        val kg = knowledgeGraphStore ?: return null
        val nodes = ArrayList<KgNode>()
        var offset = 0
        while (true) {
            val page = kg.listNodesPage(limit = KG_EXPORT_PAGE_SIZE, offset = offset)
            if (page.isEmpty()) break
            nodes += page
            if (page.size < KG_EXPORT_PAGE_SIZE) break
            offset += page.size
        }
        val exportedNodes = nodes.map { node ->
            ExportedKgNode(
                canonicalKey = node.canonicalKey.ifBlank {
                    SqliteKnowledgeGraphStore.canonicalKey(node.label, node.nodeType)
                },
                label = node.label,
                nodeType = node.nodeType.name,
                summary = node.summary,
                sourceTag = node.sourceTag,
                strength = node.strength,
                updatedAtMs = node.updatedAt,
            )
        }
        val edgeKeys = HashSet<String>()
        val exportedEdges = ArrayList<ExportedKgEdge>()
        var edgeOffset = 0
        while (true) {
            val edgePage = kg.listEdgesPage(limit = KG_EXPORT_PAGE_SIZE, offset = edgeOffset)
            if (edgePage.isEmpty()) break
            for (edgeView in edgePage) {
                val relation = edgeView.edge.relation
                val fromKey = SqliteKnowledgeGraphStore.canonicalKey(edgeView.fromLabel, edgeView.fromType)
                val toKey = SqliteKnowledgeGraphStore.canonicalKey(edgeView.toLabel, edgeView.toType)
                val key = "$fromKey|$relation|$toKey"
                if (edgeKeys.add(key)) {
                    exportedEdges += ExportedKgEdge(
                        fromKey = fromKey,
                        toKey = toKey,
                        fromLabel = edgeView.fromLabel,
                        toLabel = edgeView.toLabel,
                        relation = relation,
                        weight = edgeView.edge.weight,
                        updatedAtMs = edgeView.edge.updatedAt,
                    )
                }
            }
            if (edgePage.size < KG_EXPORT_PAGE_SIZE) break
            edgeOffset += edgePage.size
        }
        val snapshot = ExportedKnowledgeGraphSnapshot(
            exportedAtMs = nowMs,
            nodes = exportedNodes,
            edges = exportedEdges,
        )
        return json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)
    }

    private fun restoreKnowledgeGraphSnapshot(bytes: ByteArray?): Pair<Int, Int> {
        val kg = knowledgeGraphStore ?: return 0 to 0
        if (bytes == null) return 0 to 0
        val snapshot = json.decodeFromString(
            ExportedKnowledgeGraphSnapshot.serializer(),
            bytes.toString(Charsets.UTF_8),
        )
        return kg.runInTransaction {
            val idByCanonicalKey = HashMap<String, Long>()
            val idByLabel = HashMap<String, Long>()
            var nodeCount = 0
            for (node in snapshot.nodes) {
                val type = runCatching { KgNodeType.valueOf(node.nodeType) }.getOrDefault(KgNodeType.TOPIC)
                val key = node.canonicalKey.ifBlank {
                    SqliteKnowledgeGraphStore.canonicalKey(node.label, type)
                }
                val id = kg.restoreNodeSnapshot(
                    canonicalKey = key,
                    label = node.label,
                    nodeType = type,
                    summary = node.summary,
                    sourceTag = node.sourceTag,
                    strength = node.strength,
                    updatedAtMs = node.updatedAtMs,
                )
                idByCanonicalKey[key] = id
                idByLabel[node.label] = id
                nodeCount += 1
            }
            var edgeCount = 0
            for (edge in snapshot.edges) {
                val fromId = edge.fromKey.takeIf { it.isNotBlank() }?.let { idByCanonicalKey[it] }
                    ?: idByLabel[edge.fromLabel]
                    ?: continue
                val toId = edge.toKey.takeIf { it.isNotBlank() }?.let { idByCanonicalKey[it] }
                    ?: idByLabel[edge.toLabel]
                    ?: continue
                kg.restoreEdgeSnapshot(
                    fromNodeId = fromId,
                    toNodeId = toId,
                    relation = edge.relation,
                    weight = edge.weight,
                    updatedAtMs = edge.updatedAtMs,
                )
                edgeCount += 1
            }
            nodeCount to edgeCount
        }
    }

    private fun exportPrivacyRulesSnapshot(nowMs: Long): ByteArray? {
        val guardian = privacyGuardian ?: return null
        val rules = guardian.listAppRules().map { r ->
            ExportedPrivacyRule(
                packageName = r.packageName,
                allowReadContext = r.allowReadContext,
                allowUiControl = r.allowUiControl,
                allowNightLearning = r.allowNightLearning,
                updatedAtMs = r.updatedAt,
            )
        }
        val snapshot = ExportedPrivacyRulesSnapshot(exportedAtMs = nowMs, rules = rules)
        return json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)
    }

    private fun restorePrivacyRulesSnapshot(bytes: ByteArray?): Int {
        val guardian = privacyGuardian ?: return 0
        if (bytes == null) return 0
        val snapshot = json.decodeFromString(
            ExportedPrivacyRulesSnapshot.serializer(),
            bytes.toString(Charsets.UTF_8),
        )
        return guardian.runInTransaction {
            var restored = 0
            for (rule in snapshot.rules) {
                guardian.setAppRule(
                    packageName = rule.packageName,
                    allowReadContext = rule.allowReadContext,
                    allowUiControl = rule.allowUiControl,
                    allowNightLearning = rule.allowNightLearning,
                    nowMs = rule.updatedAtMs,
                )
                restored += 1
            }
            restored
        }
    }

    /**
     * Executes KG and PrivacyGuardian snapshot restores inside a single outer SQLite transaction
     * so any failure in PrivacyGuardian rolls back KG changes cleanly too.
     */
    private fun <T> runInSharedDbTransaction(block: () -> T): T {
        val kg = knowledgeGraphStore
        val guardian = privacyGuardian
        return when {
            kg != null && guardian != null -> kg.runInTransaction { guardian.runInTransaction(block) }
            kg != null -> kg.runInTransaction(block)
            guardian != null -> guardian.runInTransaction(block)
            else -> block()
        }
    }

    /**
     * Unwraps AndroidKeyStore-bound encrypted payloads (both `{"encryptedPayload":"enc:..."}`
     * JSON envelopes and raw `"enc:..."` strings used by `files/nosih/learn/` stores) into
     * portable plaintext before packing into the passphrase-encrypted `.nosihbak` archive.
     */
    private fun maybeUnwrapHardwareEncryptedBytes(rawBytes: ByteArray): ByteArray {
        val codec = storageCodec ?: return rawBytes
        val rawText = rawBytes.toString(Charsets.UTF_8).trim()
        if (rawText.isEmpty()) return rawBytes
        val portableText = if (rawText.startsWith("{") && "\"encryptedPayload\"" in rawText) {
            val env = runCatching {
                json.decodeFromString(PortableEncryptedFileEnvelope.serializer(), rawText)
            }.getOrNull()
            env?.let { codec.decryptFieldOrNull(it.encryptedPayload) } ?: return rawBytes
        } else if (codec.isEncrypted(rawText)) {
            codec.decryptFieldOrNull(rawText) ?: return rawBytes
        } else {
            return rawBytes
        }
        return portableText.toByteArray(Charsets.UTF_8)
    }

    private fun collectHardwareEncryptedFile(
        file: File,
        archivePath: String,
        category: BackupCategory,
        out: MutableMap<String, Pair<BackupCategory, ByteArray>>,
    ) {
        if (!file.isFile || file.length() > MAX_SINGLE_ENTRY_BYTES) return
        out[archivePath] = category to maybeUnwrapHardwareEncryptedBytes(file.readBytes())
    }

    /**
     * Extracts portable plaintext from a backup payload, preserving backward compatibility
     * with legacy archives that stored hardware-encrypted envelopes or raw `"enc:..."` strings.
     * Returns `null` when a legacy device-bound ciphertext cannot be decrypted on this device
     * (so callers keep the raw bytes intact instead of double-encrypting).
     */
    private fun extractPortablePlaintextForRewrap(bytes: ByteArray, codec: EncryptedStorageCodec): String? {
        val text = bytes.toString(Charsets.UTF_8).trim()
        if (text.isEmpty()) return null
        return if (text.startsWith("{") && "\"encryptedPayload\"" in text) {
            val env = runCatching {
                json.decodeFromString(PortableEncryptedFileEnvelope.serializer(), text)
            }.getOrNull() ?: return null
            codec.decryptFieldOrNull(env.encryptedPayload)
        } else if (codec.isEncrypted(text)) {
            codec.decryptFieldOrNull(text)
        } else {
            text
        }
    }

    /**
     * Re-encrypts portable raw JSON from `.nosihbak` into a `PortableEncryptedFileEnvelope`
     * (`triggers.enc.json`, `task_checkpoints.enc.json`) with this device's [EncryptedStorageCodec].
     */
    private fun rewrapHardwareEncryptedEnvelopeBytes(bytes: ByteArray): ByteArray {
        val codec = storageCodec ?: return bytes
        val plaintext = extractPortablePlaintextForRewrap(bytes, codec) ?: return bytes
        val reencrypted = runCatching { codec.encryptField(plaintext) }.getOrNull() ?: return bytes
        return json.encodeToString(
            PortableEncryptedFileEnvelope.serializer(),
            PortableEncryptedFileEnvelope(encryptedPayload = reencrypted),
        ).toByteArray(Charsets.UTF_8)
    }

    /**
     * Re-encrypts portable plaintext from `.nosihbak` into the raw `"enc:..."` format used by
     * `files/nosih/learn/` stores (`NosihRouteStore`, `NosihScreenMapStore`,
     * `NosihAppKnowledgeStore`, `NosihProactiveTriageStore`, `NosihTeachFiles`, `NosihPersonalSkillStore`).
     */
    private fun rewrapRawHardwareEncryptedBytes(bytes: ByteArray): ByteArray {
        val codec = storageCodec ?: return bytes
        val plaintext = extractPortablePlaintextForRewrap(bytes, codec) ?: return bytes
        return runCatching { codec.encryptField(plaintext).toByteArray(Charsets.UTF_8) }
            .getOrElse { bytes }
    }

    private fun isRawEncryptedLearnEntryPath(path: String): Boolean = when {
        path.startsWith("files/nosih/learn/routes/") && path.endsWith(".route.json") -> true
        path.startsWith("files/nosih/learn/screen_maps/") && path.endsWith(".screenmap.json") -> true
        path == "files/nosih/learn/app_knowledge/app_knowledge_index.json" -> true
        path.startsWith("files/nosih/learn/proactive/") && path.endsWith(".enc.json") -> true
        path == "files/nosih/learn/teach_session.json" -> true
        path.startsWith("files/nosih/learn/skills/") &&
            path.endsWith("/meta.json") &&
            !path.contains("/revisions/") -> true
        else -> false
    }

    private fun exportLoraMetadataSnapshot(loraDir: File, nowMs: Long): ByteArray? {
        if (!loraDir.isDirectory) return null
        val trajFile = File(loraDir, "agent_trajectories.jsonl")
        val trajCount = if (trajFile.isFile) {
            runCatching { trajFile.useLines { s -> s.count { it.isNotBlank() } } }.getOrDefault(0)
        } else {
            0
        }
        val checkpoints = loraDir.listFiles { f -> f.isFile && (f.name.endsWith(".nsl1") || f.name.endsWith(".meta")) }
            ?.map { f ->
                ExportedLoraCheckpointMeta(
                    fileName = f.name,
                    sizeBytes = f.length(),
                    lastModifiedMs = f.lastModified(),
                    sha256 = sha256Hex(f),
                )
            }
            ?.sortedBy { it.fileName }
            ?: emptyList()
        val snapshot = ExportedLoraMetadataSnapshot(
            exportedAtMs = nowMs,
            trajectoryCount = trajCount,
            checkpoints = checkpoints,
        )
        return json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)
    }

    private fun collectDirectory(
        dir: File,
        archivePrefix: String,
        category: BackupCategory,
        out: MutableMap<String, Pair<BackupCategory, ByteArray>>,
        unwrapHardwareEncryption: Boolean = false,
    ) {
        if (!dir.isDirectory) return
        dir.walkTopDown()
            .filter { it.isFile && !it.name.endsWith(".tmp") }
            .sortedBy { it.path }
            .forEach { file ->
                val rel = file.relativeTo(dir).path.replace('\\', '/')
                if (isSafeRelativePath(rel) && file.length() <= MAX_SINGLE_ENTRY_BYTES) {
                    val raw = file.readBytes()
                    val payload = if (unwrapHardwareEncryption) maybeUnwrapHardwareEncryptedBytes(raw) else raw
                    out["$archivePrefix/$rel"] = category to payload
                }
            }
    }

    private fun collectSingleFile(
        file: File,
        archivePath: String,
        category: BackupCategory,
        out: MutableMap<String, Pair<BackupCategory, ByteArray>>,
    ) {
        if (!file.isFile || file.length() > MAX_SINGLE_ENTRY_BYTES) return
        out[archivePath] = category to file.readBytes()
    }

    private fun packZip(
        manifestBytes: ByteArray,
        entries: Map<String, Pair<BackupCategory, ByteArray>>,
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zos.write(manifestBytes)
            zos.closeEntry()

            for ((path, pair) in entries) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(pair.second)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun unpackZipSafely(zipBytes: ByteArray): Map<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L
        var entryCount = 0

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount += 1
                if (entryCount > MAX_ARCHIVE_ENTRIES) {
                    throw NosihBackupException("Backup archive exceeds maximum safe entry count.")
                }
                val name = entry.name
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                if (!isSafeRelativePath(name)) {
                    throw NosihBackupException("Rejected unsafe archive entry path: $name")
                }
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                while (true) {
                    val n = zis.read(chunk)
                    if (n <= 0) break
                    totalBytes += n
                    if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                        throw NosihBackupException("Backup archive exceeds maximum safe uncompressed size.")
                    }
                    buffer.write(chunk, 0, n)
                }
                out[name] = buffer.toByteArray()
                zis.closeEntry()
            }
        }
        return out
    }

    private fun verifyManifestEntries(
        manifest: NosihBackupManifest,
        extracted: Map<String, ByteArray>,
    ): NosihBackupInspection {
        if (manifest.formatVersion != NosihBackupManifest.FORMAT_VERSION) {
            return NosihBackupInspection(
                valid = false,
                manifest = manifest,
                verifiedEntries = 0,
                mismatchedEntries = emptyList(),
                missingEntries = emptyList(),
                errorMessage = "Unsupported backup format version: ${manifest.formatVersion}",
            )
        }
        var verified = 0
        val mismatched = ArrayList<String>()
        val missing = ArrayList<String>()
        for (entry in manifest.entries) {
            val payload = extracted[entry.path]
            if (payload == null) {
                missing += entry.path
                continue
            }
            val actualHash = sha256Hex(payload)
            if (!actualHash.equals(entry.sha256, ignoreCase = true) || payload.size.toLong() != entry.sizeBytes) {
                mismatched += entry.path
            } else {
                verified += 1
            }
        }
        val valid = mismatched.isEmpty() && missing.isEmpty()
        return NosihBackupInspection(
            valid = valid,
            manifest = manifest,
            verifiedEntries = verified,
            mismatchedEntries = mismatched,
            missingEntries = missing,
            errorMessage = if (valid) null else "Checksum mismatch (${mismatched.size}) or missing entries (${missing.size}).",
        )
    }

    private fun encryptEnvelope(plainBytes: ByteArray, passphrase: CharArray, iterations: Int): ByteArray {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(GCM_IV_BYTES).also { random.nextBytes(it) }
        val header = buildHeader(ENVELOPE_VERSION, iterations, salt, iv)
        val key = deriveAes256Key(passphrase, salt, iterations)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(header)
        val cipherText = cipher.doFinal(plainBytes)

        val out = ByteArray(header.size + cipherText.size)
        System.arraycopy(header, 0, out, 0, header.size)
        System.arraycopy(cipherText, 0, out, header.size, cipherText.size)
        return out
    }

    private fun decryptEnvelope(envelopeBytes: ByteArray, passphrase: CharArray): ByteArray {
        val minSize = HEADER_BYTES + (GCM_TAG_BITS / 8)
        if (envelopeBytes.size < minSize) {
            throw NosihBackupException("File is too small to be a valid .nosihbak archive.")
        }
        val magic = envelopeBytes.copyOfRange(0, MAGIC_BYTES.size)
        if (!magic.contentEquals(MAGIC_BYTES)) {
            throw NosihBackupException("Invalid .nosihbak header magic.")
        }
        val version = envelopeBytes[MAGIC_BYTES.size].toInt() and 0xFF
        if (version != ENVELOPE_VERSION) {
            throw NosihBackupException("Unsupported .nosihbak envelope version: $version")
        }
        val iterations = ByteBuffer.wrap(envelopeBytes, MAGIC_BYTES.size + 1, 4).int
        if (iterations !in MIN_KDF_ITERATIONS..MAX_KDF_ITERATIONS) {
            throw NosihBackupException("Rejected out-of-bounds KDF iteration count: $iterations")
        }
        val saltStart = MAGIC_BYTES.size + 5
        val ivStart = saltStart + SALT_BYTES
        val salt = envelopeBytes.copyOfRange(saltStart, ivStart)
        val iv = envelopeBytes.copyOfRange(ivStart, HEADER_BYTES)
        val header = envelopeBytes.copyOfRange(0, HEADER_BYTES)
        val cipherText = envelopeBytes.copyOfRange(HEADER_BYTES, envelopeBytes.size)

        val key = deriveAes256Key(passphrase, salt, iterations)
        return try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(header)
            cipher.doFinal(cipherText)
        } catch (e: GeneralSecurityException) {
            throw NosihBackupException("Decryption failed: incorrect passphrase or tampered archive.", e)
        }
    }

    private fun buildHeader(version: Int, iterations: Int, salt: ByteArray, iv: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(HEADER_BYTES)
        buf.put(MAGIC_BYTES)
        buf.put(version.toByte())
        buf.putInt(iterations)
        buf.put(salt)
        buf.put(iv)
        return buf.array()
    }

    private fun deriveAes256Key(passphrase: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase, salt, iterations, AES_KEY_BITS)
        var keyBytes: ByteArray? = null
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            keyBytes = factory.generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            keyBytes?.fill(0)
            spec.clearPassword()
        }
    }

    private fun validatePassphrase(passphrase: CharArray) {
        if (passphrase.size < MIN_PASSPHRASE_LENGTH) {
            throw NosihBackupException("Passphrase must be at least $MIN_PASSPHRASE_LENGTH characters.")
        }
    }

    private fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.startsWith("\\") || path.contains('\u0000')) {
            return false
        }
        val segments = path.split('/', '\\')
        return segments.none { it == ".." || it == "." || it.isBlank() }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(8192)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val BACKUP_EXT = ".nosihbak"
        private val MAGIC_BYTES = "NSBK0001".toByteArray(Charsets.US_ASCII)
        private const val ENVELOPE_VERSION = 1
        private const val SALT_BYTES = 16
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val AES_KEY_BITS = 256
        private const val HEADER_BYTES = 8 + 1 + 4 + SALT_BYTES + GCM_IV_BYTES
        private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val MIN_KDF_ITERATIONS = 50_000
        private const val MAX_KDF_ITERATIONS = 1_000_000
        private const val MIN_PASSPHRASE_LENGTH = 8
        private const val MAX_SINGLE_ENTRY_BYTES = 24L * 1024L * 1024L
        private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 128L * 1024L * 1024L
        private const val MAX_ARCHIVE_ENTRIES = 4_000

        private const val MANIFEST_ENTRY = "manifest.json"
        private const val KG_EXPORT_ENTRY = "kg/knowledge_graph_export.json"
        private const val PRIVACY_RULES_ENTRY = "privacy/app_access_rules.json"
        private const val LORA_META_ENTRY = "lora/lora_metadata.json"
        private const val KG_EXPORT_PAGE_SIZE = 500
        private val ENVELOPE_ENCRYPTED_ENTRY_PATHS = setOf(
            "files/nosih/triggers.enc.json",
            "files/nosih/task_checkpoints.enc.json",
        )
    }
}
