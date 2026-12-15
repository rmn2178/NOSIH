package com.nosih.vision

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.nosih.kg.KgNodeType
import com.nosih.kg.SqliteKnowledgeGraphStore
import com.nosih.memory.MemorySecrets
import com.nosih.privacy.PrivacyGuardian
import com.nosih.sensor.SensorIntelligenceEngine
import com.nosih.sensor.SensorKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.lang.reflect.Proxy
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

/** Document category inferred locally from OCR or extracted screenshot text. */
enum class DocumentCategory(val displayName: String) {
    INVOICE_OR_BILL("Invoice / Bill"),
    TICKET_OR_BOOKING("Ticket / Booking"),
    SCHEDULE_OR_INVITE("Schedule / Invite"),
    ACADEMIC_OR_WORK("Academic / Work"),
    RECEIPT("Receipt"),
    MEDICAL_NOTE("Medical Note"),
    GENERAL_NOTE("General Document"),
}

/** Priority level derived from proximity to the reference date and commitment phrasing. */
enum class DeadlineUrgency {
    HIGH,
    MEDIUM,
    LOW,
}

/** Authorized camera capture request returned by [CameraDocumentIntelligenceEngine.buildSelfieCaptureIntent]. */
data class SelfieCaptureRequest(
    val taskId: String,
    val intent: Intent,
    val outputFile: File,
    val outputUri: Uri,
    val frontCamera: Boolean,
    val userPrompt: String,
    val requestedAtMs: Long,
)

/** Local completion record for an authorized selfie or photo capture task. */
data class CapturedPhotoTaskRecord(
    val taskId: String,
    val userPrompt: String,
    val frontCamera: Boolean,
    val savedFilePath: String,
    val sizeBytes: Long,
    val capturedAtMs: Long,
    val completed: Boolean,
    val memoryNodeId: Long?,
    val summary: String,
)

/** Raw text extraction result from an on-device OCR backend. */
data class OcrExtractionResult(
    val succeeded: Boolean,
    val text: String,
    val engineName: String,
    val errorMessage: String? = null,
)

/** Structured monetary amount extracted from a bill, invoice, or receipt. */
data class ExtractedAmount(
    val currency: String,
    val amountValue: Double,
    val rawText: String,
    val contextLabel: String,
)

/** Structured deadline or commitment extracted locally from document/screenshot text. */
data class ExtractedDeadline(
    val title: String,
    val rawDateText: String,
    val resolvedIsoDate: String,
    val resolvedTimeText: String?,
    val urgency: DeadlineUrgency,
    val sourceSnippet: String,
    val suggestedTriggerEpochMs: Long,
)

/** Ready-to-confirm reminder proposal (always requires explicit user confirmation before scheduling). */
data class ReminderProposal(
    val proposalId: String,
    val title: String,
    val notes: String,
    val dueIsoDate: String,
    val dueTimeText: String?,
    val triggerAtEpochMs: Long,
    val urgency: DeadlineUrgency,
    val requiresUserConfirmation: Boolean = true,
)

/** Receipt returned after writing scrubbed document intelligence into the encrypted Personal Knowledge Graph. */
data class DocumentPersistenceReceipt(
    val documentNodeId: Long?,
    val commitmentNodeIds: List<Long>,
    val edgesCreated: Int,
    val skippedForPrivacyCount: Int,
    val persistedAtMs: Long,
)

/** End-to-end result of NOSIH's on-device Document / Screenshot OCR-to-Memory-to-Reminder pipeline. */
data class DocumentIntelligenceResult(
    val documentId: String,
    val sourceLabel: String,
    val category: DocumentCategory,
    val title: String,
    val sanitizedText: String,
    val piiScrubbedCount: Int,
    val redactedReasons: List<String>,
    val deadlines: List<ExtractedDeadline>,
    val amounts: List<ExtractedAmount>,
    val actionItems: List<String>,
    val reminderProposals: List<ReminderProposal>,
    val persistenceReceipt: DocumentPersistenceReceipt? = null,
    val ocrEngine: String = "raw_text",
    val analyzedAtMs: Long = System.currentTimeMillis(),
    val ocrErrorMessage: String? = null,
    val visionSummary: String? = null,
) {
    fun toSummaryText(): String = buildString {
        appendLine("${category.displayName}: $title")
        if (deadlines.isNotEmpty()) {
            appendLine("Deadlines:")
            deadlines.take(4).forEach { d ->
                val timePart = d.resolvedTimeText?.let { " at $it" }.orEmpty()
                appendLine("• ${d.title} — ${d.resolvedIsoDate}$timePart [${d.urgency.name}]")
            }
        }
        if (amounts.isNotEmpty()) {
            appendLine("Amounts: ${amounts.take(3).joinToString(", ") { "${it.rawText} (${it.contextLabel})" }}")
        }
        if (actionItems.isNotEmpty()) {
            appendLine("Action Items:")
            actionItems.take(4).forEach { appendLine("• $it") }
        }
        if (reminderProposals.isNotEmpty()) {
            appendLine("Proposed Reminders (awaiting confirmation): ${reminderProposals.size}")
        }
        if (piiScrubbedCount > 0) {
            appendLine("Privacy Guardian scrubbed $piiScrubbedCount sensitive line(s) locally.")
        }
    }.trim()
}

/** Pluggable on-device OCR extractor (defaults to ML Kit via reflection so `:app` needs no extra compile dep). */
fun interface OnDeviceOcrBackend {
    suspend fun recognizeText(bitmap: Bitmap): OcrExtractionResult
}

/** Optional pluggable Role 2 on-device Vision/VLM backend for visual Q&A beyond OCR text extraction. */
fun interface OnDeviceVisionVlmBackend {
    suspend fun describeImage(bitmap: Bitmap, prompt: String): String?
}

/**
 * Reflection-backed bridge to on-device ML Kit Text Recognition (`com.google.mlkit:text-recognition`),
 * which is packaged into the NOSIH APK runtime classpath. Fails gracefully in JVM unit tests.
 */
class MlKitReflectiveOcrBackend : OnDeviceOcrBackend {
    override suspend fun recognizeText(bitmap: Bitmap): OcrExtractionResult = withContext(Dispatchers.Default) {
        try {
            val inputImageCls = Class.forName("com.google.mlkit.vision.common.InputImage")
            val fromBitmap = inputImageCls.getMethod("fromBitmap", Bitmap::class.java, Int::class.javaPrimitiveType)
            val inputImage = fromBitmap.invoke(null, bitmap, 0)
                ?: return@withContext OcrExtractionResult(false, "", ENGINE_NAME, "InputImage creation returned null")

            val optionsCls = Class.forName("com.google.mlkit.vision.text.latin.TextRecognizerOptions")
            val defaultOptions = optionsCls.getField("DEFAULT_OPTIONS").get(null)
            val optionsInterface = Class.forName("com.google.mlkit.vision.text.TextRecognizerOptionsInterface")
            val recognitionCls = Class.forName("com.google.mlkit.vision.text.TextRecognition")
            val getClient = recognitionCls.getMethod("getClient", optionsInterface)
            val recognizer = getClient.invoke(null, defaultOptions)
                ?: return@withContext OcrExtractionResult(false, "", ENGINE_NAME, "ML Kit TextRecognizer unavailable")

            val extracted = try {
                val processMethod = recognizer.javaClass.getMethod("process", inputImageCls)
                val task = processMethod.invoke(recognizer, inputImage)
                    ?: return@withContext OcrExtractionResult(false, "", ENGINE_NAME, "ML Kit process task null")
                awaitGmsTaskText(task)
            } finally {
                runCatching { recognizer.javaClass.getMethod("close").invoke(recognizer) }
            }
            if (extracted != null) {
                OcrExtractionResult(true, extracted.trim(), ENGINE_NAME)
            } else {
                OcrExtractionResult(false, "", ENGINE_NAME, "On-device ML Kit OCR returned no text")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ClassNotFoundException) {
            OcrExtractionResult(false, "", ENGINE_NAME, "On-device ML Kit runtime classes not present")
        } catch (e: Throwable) {
            val root = e.cause ?: e
            OcrExtractionResult(false, "", ENGINE_NAME, root.message ?: root.javaClass.simpleName)
        }
    }

    private suspend fun awaitGmsTaskText(task: Any): String? = withTimeoutOrNull(GMS_OCR_TIMEOUT_MS) {
        suspendCancellableCoroutine { cont ->
        try {
            val loader = task.javaClass.classLoader ?: javaClass.classLoader
            val successCls = Class.forName("com.google.android.gms.tasks.OnSuccessListener", false, loader)
            val failureCls = Class.forName("com.google.android.gms.tasks.OnFailureListener", false, loader)
            val canceledCls = runCatching {
                Class.forName("com.google.android.gms.tasks.OnCanceledListener", false, loader)
            }.getOrNull()

            val successProxy = Proxy.newProxyInstance(loader, arrayOf(successCls)) { proxy, method, args ->
                when (method.name) {
                    "equals" -> return@newProxyInstance proxy === args?.firstOrNull()
                    "hashCode" -> return@newProxyInstance System.identityHashCode(proxy)
                    "toString" -> return@newProxyInstance "MlKitOnSuccessProxy@${Integer.toHexString(System.identityHashCode(proxy))}"
                    "onSuccess" -> {
                        val textObj = args?.firstOrNull()
                        val fullText = runCatching {
                            textObj?.javaClass?.getMethod("getText")?.invoke(textObj) as? String
                        }.getOrNull().orEmpty()
                        if (cont.isActive) cont.resume(fullText)
                    }
                }
                null
            }
            val failureProxy = Proxy.newProxyInstance(loader, arrayOf(failureCls)) { proxy, method, args ->
                when (method.name) {
                    "equals" -> return@newProxyInstance proxy === args?.firstOrNull()
                    "hashCode" -> return@newProxyInstance System.identityHashCode(proxy)
                    "toString" -> return@newProxyInstance "MlKitOnFailureProxy@${Integer.toHexString(System.identityHashCode(proxy))}"
                    "onFailure" -> {
                        if (cont.isActive) cont.resume(null)
                    }
                }
                null
            }

            task.javaClass.getMethod("addOnSuccessListener", successCls).invoke(task, successProxy)
            task.javaClass.getMethod("addOnFailureListener", failureCls).invoke(task, failureProxy)
            if (canceledCls != null) {
                val canceledProxy = Proxy.newProxyInstance(loader, arrayOf(canceledCls)) { proxy, method, args ->
                    when (method.name) {
                        "equals" -> return@newProxyInstance proxy === args?.firstOrNull()
                        "hashCode" -> return@newProxyInstance System.identityHashCode(proxy)
                        "toString" -> return@newProxyInstance "MlKitOnCanceledProxy@${Integer.toHexString(System.identityHashCode(proxy))}"
                        "onCanceled" -> {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                    null
                }
                runCatching {
                    task.javaClass.getMethod("addOnCanceledListener", canceledCls).invoke(task, canceledProxy)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            if (cont.isActive) cont.resume(null)
        }
        }
    }

    companion object {
        const val ENGINE_NAME = "MLKit-OnDevice-OCR"
        private const val GMS_OCR_TIMEOUT_MS = 15_000L
    }
}

/**
 * NOSIH Camera & Document Intelligence Engine (Feature 1 & Feature 3).
 *
 * Implements both on-device camera workflows strictly under user authorization:
 * 1. **Authorized Selfie / Photo Capture** ([buildSelfieCaptureIntent], [recordCapturedPhotoTask]):
 *    builds standard `MediaStore.ACTION_IMAGE_CAPTURE` intents backed by `${packageName}.attachments`
 *    FileProvider URIs, saves captures locally, marks the task complete, and optionally records an
 *    encrypted PKG memory entry.
 * 2. **Document / Screenshot OCR-to-Memory-to-Reminder Pipeline** ([analyzeDocumentText],
 *    [extractDocumentIntelligence], [extractDeadlinesAndCommitments], [persistToPersonalMemory],
 *    [analyzeDocumentBitmap], [analyzeDocumentUri]):
 *    runs on-device OCR or accepts extracted text, deterministically extracts dates, deadlines,
 *    amounts, and action items, scrubs sensitive PII via [PrivacyGuardian.sanitizeForTraining],
 *    persists encrypted nodes into [SqliteKnowledgeGraphStore], and emits ready-to-confirm
 *    [ReminderProposal]s.
 */
class CameraDocumentIntelligenceEngine(
    context: Context,
    private val kgStore: SqliteKnowledgeGraphStore,
    private val privacyGuardian: PrivacyGuardian,
    private val sensorEngine: SensorIntelligenceEngine? = null,
    private val ocrBackend: OnDeviceOcrBackend = MlKitReflectiveOcrBackend(),
    private val visionVlmBackend: OnDeviceVisionVlmBackend? = null,
) {
    private val app = context.applicationContext ?: context

    private val _recentPhotoTasks = MutableStateFlow<List<CapturedPhotoTaskRecord>>(emptyList())
    val recentPhotoTasks: StateFlow<List<CapturedPhotoTaskRecord>> = _recentPhotoTasks.asStateFlow()

    private val _recentDocumentResults = MutableStateFlow<List<DocumentIntelligenceResult>>(emptyList())
    val recentDocumentResults: StateFlow<List<DocumentIntelligenceResult>> = _recentDocumentResults.asStateFlow()

    /**
     * Enforces NOSIH hardware-sensor kill-switch and per-sensor [SensorKind.CAMERA] authorization
     * whenever [sensorEngine] is attached (preserving backward compatibility when `sensorEngine == null`).
     */
    private fun enforceCameraSensorAuthorization(requireCameraSensor: Boolean = true) {
        val sensors = sensorEngine ?: return
        if (sensors.allSensorsPaused.value) {
            throw IllegalStateException("NOSIH sensor kill-switch is active; resume hardware access before launching camera.")
        }
        if (requireCameraSensor && !sensors.canActivateSensor(SensorKind.CAMERA)) {
            throw SecurityException(
                "NOSIH Privacy Boundary: camera sensor is not authorized or unavailable; enable Camera access in NOSIH Privacy settings.",
            )
        }
    }

    private fun isCameraCaptureSource(sourceLabel: String): Boolean {
        val normalized = sourceLabel.trim().lowercase(Locale.US)
        return normalized.contains("camera") || normalized.contains("capture")
    }

    /**
     * Workflow 1a: Builds an authorized standard `MediaStore.ACTION_IMAGE_CAPTURE` intent
     * targeting `${packageName}.attachments` FileProvider under `cache/camera/`.
     * Refuses to create a capture request if [userAuthorized] is false, sensors are globally paused,
     * or per-sensor [SensorKind.CAMERA] authorization is denied.
     */
    fun buildSelfieCaptureIntent(
        userPrompt: String = "Take a selfie",
        frontCamera: Boolean = true,
        userAuthorized: Boolean = true,
    ): SelfieCaptureRequest {
        if (!userAuthorized) {
            throw SecurityException("NOSIH Privacy Boundary: camera capture requires explicit user authorization.")
        }
        enforceCameraSensorAuthorization(requireCameraSensor = true)
        val nowMs = System.currentTimeMillis()
        val taskId = "photo_${UUID.randomUUID().toString().take(8)}"
        val cacheCameraDir = File(app.cacheDir, "camera").apply { mkdirs() }
        val prefix = if (frontCamera) "nosih-selfie" else "nosih-photo"
        val targetFile = File(cacheCameraDir, "$prefix-$nowMs-$taskId.jpg")
        val authority = "${app.packageName}.attachments"
        val contentUri = FileProvider.getUriForFile(app, authority, targetFile)

        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, contentUri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (frontCamera) {
                putExtra("android.intent.extras.CAMERA_FACING", 1)
                putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
                putExtra("camerafacing", "front")
                putExtra("previous_mode", "front")
            } else {
                putExtra("android.intent.extras.CAMERA_FACING", 0)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", false)
            }
        }

        return SelfieCaptureRequest(
            taskId = taskId,
            intent = intent,
            outputFile = targetFile,
            outputUri = contentUri,
            frontCamera = frontCamera,
            userPrompt = userPrompt.trim().ifEmpty { if (frontCamera) "Take a selfie" else "Capture photo" },
            requestedAtMs = nowMs,
        )
    }

    /**
     * Workflow 1b: Finalizes a completed user-authorized selfie/photo capture, persists it locally
     * inside app-private storage (`files/nosih/captures/`), marks the task complete, and optionally
     * writes an encrypted PKG event node when allowed by [PrivacyGuardian].
     */
    suspend fun recordCapturedPhotoTask(
        request: SelfieCaptureRequest,
        persistToPkg: Boolean = true,
        note: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): CapturedPhotoTaskRecord = recordCapturedPhotoTask(
        capturedFile = request.outputFile,
        taskId = request.taskId,
        userPrompt = request.userPrompt,
        frontCamera = request.frontCamera,
        persistToPkg = persistToPkg,
        note = note,
        nowMs = nowMs,
    )

    /** Overload accepting a local file directly after an activity result callback. */
    suspend fun recordCapturedPhotoTask(
        capturedFile: File,
        taskId: String = "photo_${UUID.randomUUID().toString().take(8)}",
        userPrompt: String = "Authorized photo capture",
        frontCamera: Boolean = true,
        persistToPkg: Boolean = true,
        note: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): CapturedPhotoTaskRecord = withContext(Dispatchers.IO) {
        enforceCameraSensorAuthorization(requireCameraSensor = true)
        if (!capturedFile.exists() || capturedFile.length() <= 0L) {
            return@withContext CapturedPhotoTaskRecord(
                taskId = taskId,
                userPrompt = userPrompt,
                frontCamera = frontCamera,
                savedFilePath = capturedFile.absolutePath,
                sizeBytes = 0L,
                capturedAtMs = nowMs,
                completed = false,
                memoryNodeId = null,
                summary = "Photo capture was cancelled or produced an empty file.",
            )
        }

        val capturesDir = File(app.filesDir, "nosih/captures").apply { mkdirs() }
        val finalFile = if (capturedFile.parentFile?.canonicalPath == capturesDir.canonicalPath) {
            capturedFile
        } else {
            val dest = File(capturesDir, capturedFile.name)
            capturedFile.copyTo(dest, overwrite = true)
            if (capturedFile.canonicalPath.startsWith(app.cacheDir.canonicalPath)) {
                runCatching { capturedFile.delete() }
            }
            dest
        }

        val modeLabel = if (frontCamera) "Selfie" else "Photo"
        val rawSummary = buildString {
            append("$modeLabel captured locally (${finalFile.name})")
            if (!note.isNullOrBlank()) append(" — ${note.trim()}")
        }
        val safeSummary = PrivacyGuardian.sanitizeForTraining(rawSummary)
            ?: "$modeLabel captured locally by user authorization"

        var memoryNodeId: Long? = null
        if (persistToPkg && privacyGuardian.isAllowedForNightLearning(app.packageName)) {
            runCatching {
                val userNodeId = kgStore.upsertNode("User", KgNodeType.PERSON, sourceTag = "camera_capture", nowMs = nowMs)
                val label = "$modeLabel Capture (${LocalDate.now()})"
                val eventNodeId = kgStore.upsertNode(
                    label = label,
                    nodeType = KgNodeType.EVENT,
                    summary = safeSummary,
                    sourceTag = "camera_capture",
                    nowMs = nowMs,
                )
                kgStore.upsertEdge(
                    fromNodeId = userNodeId,
                    toNodeId = eventNodeId,
                    relation = "captured_photo",
                    nowMs = nowMs,
                )
                memoryNodeId = eventNodeId
            }
        }

        val record = CapturedPhotoTaskRecord(
            taskId = taskId,
            userPrompt = userPrompt,
            frontCamera = frontCamera,
            savedFilePath = finalFile.absolutePath,
            sizeBytes = finalFile.length(),
            capturedAtMs = nowMs,
            completed = true,
            memoryNodeId = memoryNodeId,
            summary = safeSummary,
        )
        _recentPhotoTasks.value = (listOf(record) + _recentPhotoTasks.value).take(MAX_RECENT_HISTORY)
        record
    }

    /** Runs on-device OCR on [bitmap] with an active visible indicator banner on [sensorEngine]. */
    suspend fun extractTextFromBitmap(bitmap: Bitmap): OcrExtractionResult {
        val sensors = sensorEngine
        val token = sensors?.acquireActiveIndicator("On-Device Document OCR", isSensor = false)
        return try {
            ocrBackend.recognizeText(bitmap)
        } finally {
            if (token != null) sensors.releaseActiveIndicator(token)
        }
    }

    /** Workflow 2 (Bitmap entry): Runs on-device OCR on [bitmap] and executes the full document pipeline. */
    suspend fun analyzeDocumentBitmap(
        bitmap: Bitmap,
        sourceLabel: String = "camera_document",
        autoPersistToMemory: Boolean = true,
        referenceDate: LocalDate = LocalDate.now(),
    ): DocumentIntelligenceResult = withContext(Dispatchers.IO) {
        enforceCameraSensorAuthorization(requireCameraSensor = isCameraCaptureSource(sourceLabel))
        val ocr = extractTextFromBitmap(bitmap)
        analyzeDocumentText(
            rawText = ocr.text,
            sourceLabel = sourceLabel,
            autoPersistToMemory = autoPersistToMemory,
            referenceDate = referenceDate,
        ).copy(
            ocrEngine = ocr.engineName,
            ocrErrorMessage = if (ocr.succeeded) null else ocr.errorMessage,
        )
    }

    /**
     * Combined Role 2 (Vision VLM) + Role 3 (OCR) analysis for screenshots and camera captures.
     * Runs on-device OCR first for deterministic text/deadline/amount extraction and optionally
     * invokes [visionVlmBackend] for visual context Q&A without forcing the Main LLM to do OCR.
     */
    suspend fun analyzeScreenshotWithVision(
        bitmap: Bitmap,
        visionPrompt: String = "Describe the key visual elements and any actionable context in this image.",
        sourceLabel: String = "screenshot",
        autoPersistToMemory: Boolean = true,
        referenceDate: LocalDate = LocalDate.now(),
    ): DocumentIntelligenceResult = withContext(Dispatchers.IO) {
        val base = analyzeDocumentBitmap(
            bitmap = bitmap,
            sourceLabel = sourceLabel,
            autoPersistToMemory = autoPersistToMemory,
            referenceDate = referenceDate,
        )
        val vlmSummary = visionVlmBackend?.let { backend ->
            try {
                backend.describeImage(bitmap, visionPrompt)?.trim()?.takeIf { it.isNotEmpty() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        if (vlmSummary != null) base.copy(visionSummary = vlmSummary) else base
    }

    /** Workflow 2 (Uri entry): Decodes [uri] with safe downsampling on IO dispatcher, runs on-device OCR, and analyzes/persists. */
    suspend fun analyzeDocumentUri(
        uri: Uri,
        sourceLabel: String = "document_image",
        autoPersistToMemory: Boolean = true,
        referenceDate: LocalDate = LocalDate.now(),
    ): DocumentIntelligenceResult = withContext(Dispatchers.IO) {
        enforceCameraSensorAuthorization(requireCameraSensor = isCameraCaptureSource(sourceLabel))
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width
            val srcH = info.size.height
            val maxEdge = maxOf(srcW, srcH)
            if (maxEdge > MAX_OCR_IMAGE_DIMENSION && srcW > 0 && srcH > 0) {
                val scale = MAX_OCR_IMAGE_DIMENSION.toFloat() / maxEdge.toFloat()
                val targetW = (srcW * scale).toInt().coerceAtLeast(1)
                val targetH = (srcH * scale).toInt().coerceAtLeast(1)
                decoder.setTargetSize(targetW, targetH)
            }
        }
        try {
            analyzeDocumentBitmap(
                bitmap = bitmap,
                sourceLabel = sourceLabel,
                autoPersistToMemory = autoPersistToMemory,
                referenceDate = referenceDate,
            )
        } finally {
            runCatching { bitmap.recycle() }
        }
    }

    /**
     * Workflow 2 (Text entry): End-to-end Document/Screenshot OCR-to-Memory-to-Reminder pipeline.
     * Extracts dates, deadlines, amounts, and action items locally, scrubs PII via [PrivacyGuardian],
     * optionally writes encrypted nodes into [SqliteKnowledgeGraphStore], and returns ready-to-confirm
     * reminder proposals.
     */
    fun analyzeDocumentText(
        rawText: String,
        sourceLabel: String = "document",
        autoPersistToMemory: Boolean = true,
        referenceDate: LocalDate = LocalDate.now(),
    ): DocumentIntelligenceResult {
        val extracted = extractDocumentIntelligence(
            rawText = rawText,
            sourceLabel = sourceLabel,
            referenceDate = referenceDate,
        )
        val finalResult = if (autoPersistToMemory && extracted.sanitizedText.isNotBlank()) {
            val receipt = persistToPersonalMemory(extracted)
            extracted.copy(persistenceReceipt = receipt)
        } else {
            extracted
        }
        _recentDocumentResults.value = (listOf(finalResult) + _recentDocumentResults.value).take(MAX_RECENT_HISTORY)
        return finalResult
    }

    /** Instance delegate for pure local extraction (usable directly or via companion). */
    fun extractDocumentIntelligence(
        rawText: String,
        sourceLabel: String = "document",
        referenceDate: LocalDate = LocalDate.now(),
    ): DocumentIntelligenceResult = Companion.extractDocumentIntelligence(rawText, sourceLabel, referenceDate)

    /** Instance delegate for pure local deadline/commitment extraction. */
    fun extractDeadlinesAndCommitments(
        rawText: String,
        referenceDate: LocalDate = LocalDate.now(),
    ): List<ExtractedDeadline> = Companion.extractDeadlinesAndCommitments(rawText, referenceDate)

    /**
     * Writes privacy-scrubbed document summary, deadlines, and action items as encrypted nodes
     * and edges inside [SqliteKnowledgeGraphStore]. Every persisted text passes [PrivacyGuardian.sanitizeForTraining].
     */
    fun persistToPersonalMemory(
        result: DocumentIntelligenceResult,
        nowMs: Long = System.currentTimeMillis(),
    ): DocumentPersistenceReceipt {
        var skipped = 0
        var edgesCreated = 0
        val commitmentIds = mutableListOf<Long>()

        val safeDocSummary = PrivacyGuardian.sanitizeForTraining(
            buildString {
                append("${result.category.displayName}: ${result.title}")
                if (result.amounts.isNotEmpty()) {
                    append(" | Amounts: ${result.amounts.take(2).joinToString(", ") { it.rawText }}")
                }
                if (result.deadlines.isNotEmpty()) {
                    append(" | Next due: ${result.deadlines.first().resolvedIsoDate}")
                }
            },
        )

        if (safeDocSummary == null) {
            return DocumentPersistenceReceipt(
                documentNodeId = null,
                commitmentNodeIds = emptyList(),
                edgesCreated = 0,
                skippedForPrivacyCount = 1 + result.deadlines.size,
                persistedAtMs = nowMs,
            )
        }

        val userNodeId = kgStore.upsertNode(
            label = "User",
            nodeType = KgNodeType.PERSON,
            sourceTag = SOURCE_TAG_OCR,
            nowMs = nowMs,
        )

        val docNodeType = when (result.category) {
            DocumentCategory.SCHEDULE_OR_INVITE, DocumentCategory.TICKET_OR_BOOKING -> KgNodeType.EVENT
            DocumentCategory.ACADEMIC_OR_WORK -> KgNodeType.PROJECT
            else -> KgNodeType.TOPIC
        }
        val docNodeId = kgStore.upsertNode(
            label = result.title.take(100),
            nodeType = docNodeType,
            summary = safeDocSummary,
            sourceTag = SOURCE_TAG_OCR,
            nowMs = nowMs,
        )
        kgStore.upsertEdge(
            fromNodeId = userNodeId,
            toNodeId = docNodeId,
            relation = "scanned_document",
            nowMs = nowMs,
        )
        edgesCreated++

        for (deadline in result.deadlines) {
            val candidateSummary = buildString {
                append(deadline.title)
                append(" (due ${deadline.resolvedIsoDate}")
                if (!deadline.resolvedTimeText.isNullOrBlank()) append(" ${deadline.resolvedTimeText}")
                append(")")
            }
            val scrubbed = PrivacyGuardian.sanitizeForTraining(candidateSummary)
            if (scrubbed == null) {
                skipped++
                continue
            }
            val commitId = kgStore.upsertNode(
                label = "${deadline.title.take(72)} [${deadline.resolvedIsoDate}]",
                nodeType = KgNodeType.COMMITMENT,
                summary = scrubbed,
                sourceTag = SOURCE_TAG_OCR,
                strengthBoost = 0.4f,
                nowMs = nowMs,
            )
            commitmentIds += commitId
            kgStore.upsertEdge(userNodeId, commitId, "committed_to", weightBoost = 0.45f, nowMs = nowMs)
            kgStore.upsertEdge(docNodeId, commitId, "has_deadline", weightBoost = 0.4f, nowMs = nowMs)
            edgesCreated += 2
        }

        for (action in result.actionItems.take(3)) {
            if (result.deadlines.any { it.title.equals(action, ignoreCase = true) }) continue
            val scrubbed = PrivacyGuardian.sanitizeForTraining(action)
            if (scrubbed == null) {
                skipped++
                continue
            }
            val actionId = kgStore.upsertNode(
                label = scrubbed.take(80),
                nodeType = KgNodeType.COMMITMENT,
                summary = scrubbed,
                sourceTag = SOURCE_TAG_OCR,
                nowMs = nowMs,
            )
            commitmentIds += actionId
            kgStore.upsertEdge(userNodeId, actionId, "action_item", nowMs = nowMs)
            kgStore.upsertEdge(docNodeId, actionId, "requires_action", nowMs = nowMs)
            edgesCreated += 2
        }

        return DocumentPersistenceReceipt(
            documentNodeId = docNodeId,
            commitmentNodeIds = commitmentIds,
            edgesCreated = edgesCreated,
            skippedForPrivacyCount = skipped,
            persistedAtMs = nowMs,
        )
    }

    /** Clears in-memory recent capture/document lists (called during FullWipe if desired). */
    fun clearRecentHistory() {
        _recentPhotoTasks.value = emptyList()
        _recentDocumentResults.value = emptyList()
    }

    companion object {
        private const val SOURCE_TAG_OCR = "camera_ocr"
        private const val MAX_RECENT_HISTORY = 20
        private const val MAX_OCR_IMAGE_DIMENSION = 2048

        private val ISO_DATE_REGEX = Regex("""\b(20\d{2})-(0?[1-9]|1[0-2])-(0?[1-9]|[12]\d|3[01])\b""")
        private val DMY_DATE_REGEX = Regex("""\b(0?[1-9]|[12]\d|3[01])[/\-](0?[1-9]|1[0-2])[/\-](20\d{2}|\d{2})\b""")
        private val DAY_MONTH_YEAR_REGEX = Regex(
            """(?i)\b(0?[1-9]|[12]\d|3[01])(?:st|nd|rd|th)?\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?:,?\s+(20\d{2}))?\b""",
        )
        private val MONTH_DAY_YEAR_REGEX = Regex(
            """(?i)\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\s+(0?[1-9]|[12]\d|3[01])(?:st|nd|rd|th)?(?:,?\s+(20\d{2}))?\b""",
        )
        private val RELATIVE_IN_DAYS_REGEX = Regex("""(?i)\b(?:in|within)\s+(\d{1,2})\s+days?\b""")
        private val RELATIVE_WEEKDAY_REGEX = Regex(
            """(?i)\b(this|next)\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b""",
        )
        private val TIME_REGEX = Regex(
            """(?i)\b((?:0?[1-9]|1[0-2])(?::[0-5]\d)?\s*(?:am|pm)|(?:[01]?\d|2[0-3]):[0-5]\d)\b""",
        )
        private val AMOUNT_REGEX = Regex(
            """(?i)(₹|Rs\.?|INR|USD|\$|€|EUR|£|GBP)\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)""",
        )

        private val ACTION_VERBS = Regex(
            """(?i)\b(pay|submit|renew|complete|confirm|attend|call|email|upload|bring|book|send|reply|register|collect|check[- ]?in|file|schedule|review|sign|deliver|pick\s*up)\b""",
        )
        private val DEADLINE_HINTS = Regex(
            """(?i)\b(due|deadline|last\s+date|expires?|expiry|before|by|payable|submission|exam|interview|appointment|flight|train|boarding|meeting|bill|invoice|emi|rent|fee|reminder|follow[- ]?up)\b""",
        )

        /**
         * Pure JVM-testable extraction of structured document intelligence with line-level PII scrubbing.
         */
        fun extractDocumentIntelligence(
            rawText: String,
            sourceLabel: String = "document",
            referenceDate: LocalDate = LocalDate.now(),
        ): DocumentIntelligenceResult {
            val lines = rawText
                .replace("\r\n", "\n")
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            var piiScrubbed = 0
            val redactedReasons = linkedSetOf<String>()
            val safeLines = mutableListOf<String>()

            for (line in lines) {
                val refusal = MemorySecrets.refusal(line)
                if (refusal != null) {
                    piiScrubbed++
                    redactedReasons += refusal
                    continue
                }
                if (line.length >= 8 && PrivacyGuardian.sanitizeForTraining(line) == null) {
                    piiScrubbed++
                    redactedReasons += "Scrubbed by PrivacyGuardian.sanitizeForTraining"
                    continue
                }
                safeLines += line
            }

            val sanitizedText = safeLines.joinToString("\n")
            val category = classifyCategory(sanitizedText)
            val title = inferDocumentTitle(safeLines, category, sourceLabel)
            val deadlines = extractDeadlinesAndCommitments(sanitizedText, referenceDate)
            val amounts = extractAmounts(safeLines)
            val actionItems = extractActionItems(safeLines)

            val proposals = deadlines.mapIndexed { idx, deadline ->
                val notes = buildString {
                    append("Extracted locally from $sourceLabel (${category.displayName}). ")
                    if (amounts.isNotEmpty()) {
                        append("Amount: ${amounts.first().rawText}. ")
                    }
                    append("Source: ${deadline.sourceSnippet.take(120)}")
                }
                ReminderProposal(
                    proposalId = "rem_${UUID.randomUUID().toString().take(8)}_$idx",
                    title = deadline.title,
                    notes = notes.trim(),
                    dueIsoDate = deadline.resolvedIsoDate,
                    dueTimeText = deadline.resolvedTimeText,
                    triggerAtEpochMs = deadline.suggestedTriggerEpochMs,
                    urgency = deadline.urgency,
                    requiresUserConfirmation = true,
                )
            }

            return DocumentIntelligenceResult(
                documentId = "doc_${UUID.randomUUID().toString().take(8)}",
                sourceLabel = sourceLabel,
                category = category,
                title = title,
                sanitizedText = sanitizedText,
                piiScrubbedCount = piiScrubbed,
                redactedReasons = redactedReasons.toList(),
                deadlines = deadlines,
                amounts = amounts,
                actionItems = actionItems,
                reminderProposals = proposals,
                persistenceReceipt = null,
                ocrEngine = "raw_text",
                analyzedAtMs = System.currentTimeMillis(),
            )
        }

        /**
         * Pure JVM-testable deterministic deadline & commitment extractor supporting ISO dates,
         * DD/MM/YYYY, natural month names, and relative phrases ("tomorrow", "in 3 days", "next Friday").
         */
        fun extractDeadlinesAndCommitments(
            rawText: String,
            referenceDate: LocalDate = LocalDate.now(),
        ): List<ExtractedDeadline> {
            val lines = rawText
                .replace("\r\n", "\n")
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotEmpty() && MemorySecrets.isSafeForTraining(it) }

            val found = mutableListOf<ExtractedDeadline>()
            val seenKeys = hashSetOf<String>()

            for (line in lines) {
                val matchedDates = parseDatesInLine(line, referenceDate)
                if (matchedDates.isEmpty()) continue

                val timeText = TIME_REGEX.find(line)?.groupValues?.get(1)?.trim()
                val title = deriveDeadlineTitle(line, matchedDates.first().first)
                val hasHint = DEADLINE_HINTS.containsMatchIn(line) || ACTION_VERBS.containsMatchIn(line)

                for ((rawDateStr, date) in matchedDates) {
                    val iso = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
                    val dedupeKey = "$iso::${title.lowercase(Locale.US)}"
                    if (!seenKeys.add(dedupeKey)) continue

                    val daysUntil = date.toEpochDay() - referenceDate.toEpochDay()
                    val urgency = when {
                        daysUntil <= 2L -> DeadlineUrgency.HIGH
                        daysUntil <= 7L || hasHint -> DeadlineUrgency.MEDIUM
                        else -> DeadlineUrgency.LOW
                    }
                    found += ExtractedDeadline(
                        title = title,
                        rawDateText = rawDateStr,
                        resolvedIsoDate = iso,
                        resolvedTimeText = timeText,
                        urgency = urgency,
                        sourceSnippet = line.take(180),
                        suggestedTriggerEpochMs = computeSuggestedTriggerEpochMs(date, timeText),
                    )
                }
            }

            return found.sortedBy { it.resolvedIsoDate }
        }

        private fun parseDatesInLine(line: String, ref: LocalDate): List<Pair<String, LocalDate>> {
            val matches = mutableListOf<Pair<String, LocalDate>>()
            val usedRanges = mutableListOf<IntRange>()

            fun overlaps(range: IntRange): Boolean =
                usedRanges.any { it.first <= range.last && range.first <= it.last }

            for (m in ISO_DATE_REGEX.findAll(line)) {
                if (overlaps(m.range)) continue
                val date = runCatching {
                    LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
                }.getOrNull() ?: continue
                usedRanges += m.range
                matches += m.value to date
            }

            for (m in DMY_DATE_REGEX.findAll(line)) {
                if (overlaps(m.range)) continue
                val day = m.groupValues[1].toInt()
                val month = m.groupValues[2].toInt()
                val yearRaw = m.groupValues[3].toInt()
                val year = if (yearRaw < 100) 2000 + yearRaw else yearRaw
                val date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: continue
                usedRanges += m.range
                matches += m.value to date
            }

            for (m in DAY_MONTH_YEAR_REGEX.findAll(line)) {
                if (overlaps(m.range)) continue
                val day = m.groupValues[1].toInt()
                val month = parseMonth(m.groupValues[2]) ?: continue
                val year = m.groupValues[3].toIntOrNull() ?: inferYear(month, day, ref)
                val date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: continue
                usedRanges += m.range
                matches += m.value to date
            }

            for (m in MONTH_DAY_YEAR_REGEX.findAll(line)) {
                if (overlaps(m.range)) continue
                val month = parseMonth(m.groupValues[1]) ?: continue
                val day = m.groupValues[2].toInt()
                val year = m.groupValues[3].toIntOrNull() ?: inferYear(month, day, ref)
                val date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: continue
                usedRanges += m.range
                matches += m.value to date
            }

            if (matches.isEmpty()) {
                val lower = line.lowercase(Locale.US)
                when {
                    lower.contains("day after tomorrow") -> matches += "day after tomorrow" to ref.plusDays(2)
                    Regex("""\btomorrow\b""").containsMatchIn(lower) -> matches += "tomorrow" to ref.plusDays(1)
                    Regex("""\btoday\b""").containsMatchIn(lower) &&
                        (DEADLINE_HINTS.containsMatchIn(line) || ACTION_VERBS.containsMatchIn(line)) ->
                        matches += "today" to ref
                    Regex("""\bnext week\b""").containsMatchIn(lower) -> matches += "next week" to ref.plusWeeks(1)
                }

                RELATIVE_IN_DAYS_REGEX.find(line)?.let { m ->
                    val delta = m.groupValues[1].toLongOrNull()
                    if (delta != null && delta in 1L..90L) {
                        matches += m.value to ref.plusDays(delta)
                    }
                }

                RELATIVE_WEEKDAY_REGEX.find(line)?.let { m ->
                    val qualifier = m.groupValues[1].lowercase(Locale.US)
                    val dow = parseDayOfWeek(m.groupValues[2])
                    if (dow != null) {
                        val nextOccurrence = ref.with(TemporalAdjusters.next(dow))
                        val resolved = if (qualifier == "next" && nextOccurrence.toEpochDay() - ref.toEpochDay() <= 3L) {
                            nextOccurrence.plusWeeks(1)
                        } else {
                            nextOccurrence
                        }
                        matches += m.value to resolved
                    }
                }
            }

            return matches
        }

        private fun parseMonth(token: String): Month? = when (token.lowercase(Locale.US).take(3)) {
            "jan" -> Month.JANUARY
            "feb" -> Month.FEBRUARY
            "mar" -> Month.MARCH
            "apr" -> Month.APRIL
            "may" -> Month.MAY
            "jun" -> Month.JUNE
            "jul" -> Month.JULY
            "aug" -> Month.AUGUST
            "sep" -> Month.SEPTEMBER
            "oct" -> Month.OCTOBER
            "nov" -> Month.NOVEMBER
            "dec" -> Month.DECEMBER
            else -> null
        }

        private fun parseDayOfWeek(token: String): DayOfWeek? = when (token.lowercase(Locale.US)) {
            "monday" -> DayOfWeek.MONDAY
            "tuesday" -> DayOfWeek.TUESDAY
            "wednesday" -> DayOfWeek.WEDNESDAY
            "thursday" -> DayOfWeek.THURSDAY
            "friday" -> DayOfWeek.FRIDAY
            "saturday" -> DayOfWeek.SATURDAY
            "sunday" -> DayOfWeek.SUNDAY
            else -> null
        }

        private fun inferYear(month: Month, day: Int, ref: LocalDate): Int {
            val candidate = runCatching { LocalDate.of(ref.year, month, day) }.getOrNull() ?: return ref.year
            return if (candidate.isBefore(ref.minusDays(30))) ref.year + 1 else ref.year
        }

        private fun deriveDeadlineTitle(line: String, rawDate: String): String {
            val cleaned = line
                .replace(rawDate, "")
                .replace(Regex("""(?i)\b(?:due\s+date|last\s+date|due\s+on|due\s+by|on|by)\s*[:\-]?\s*$"""), "")
                .replace(Regex("""^[\-\*•\d.)\s]+"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim(' ', ':', '-', '|', ',')
            return if (cleaned.length >= 4) {
                cleaned.take(96)
            } else {
                line.replace(Regex("""^[\-\*•\d.)\s]+"""), "").trim().take(96).ifEmpty { "Document Deadline" }
            }
        }

        private fun computeSuggestedTriggerEpochMs(date: LocalDate, timeText: String?): Long {
            val zone = ZoneId.systemDefault()
            val parsedTime = parseLocalTime(timeText)
            val targetDateTime = if (parsedTime != null) {
                // Remind 1 hour before scheduled clock time (clamped to same day 06:00 minimum)
                val reminderTime = if (parsedTime.hour >= 7) parsedTime.minusHours(1) else parsedTime
                LocalDateTime.of(date, reminderTime)
            } else {
                // Default morning reminder at 09:00 local time
                LocalDateTime.of(date, LocalTime.of(9, 0))
            }
            return targetDateTime.atZone(zone).toInstant().toEpochMilli()
        }

        private fun parseLocalTime(raw: String?): LocalTime? {
            if (raw.isNullOrBlank()) return null
            val clean = raw.trim().lowercase(Locale.US)
            val amPm = Regex("""^(\d{1,2})(?::(\d{2}))?\s*(am|pm)$""").find(clean)
            if (amPm != null) {
                var hour = amPm.groupValues[1].toIntOrNull() ?: return null
                val minute = amPm.groupValues[2].toIntOrNull() ?: 0
                val meridiem = amPm.groupValues[3]
                if (meridiem == "pm" && hour < 12) hour += 12
                if (meridiem == "am" && hour == 12) hour = 0
                return runCatching { LocalTime.of(hour, minute) }.getOrNull()
            }
            val h24 = Regex("""^(\d{1,2}):(\d{2})$""").find(clean)
            if (h24 != null) {
                val hour = h24.groupValues[1].toIntOrNull() ?: return null
                val minute = h24.groupValues[2].toIntOrNull() ?: return null
                return runCatching { LocalTime.of(hour, minute) }.getOrNull()
            }
            return null
        }

        private fun extractAmounts(lines: List<String>): List<ExtractedAmount> {
            val out = mutableListOf<ExtractedAmount>()
            val seen = hashSetOf<String>()
            for (line in lines) {
                for (m in AMOUNT_REGEX.findAll(line)) {
                    val currency = when (m.groupValues[1].uppercase(Locale.US).trimEnd('.')) {
                        "₹", "RS", "INR" -> "INR"
                        "\$", "USD" -> "USD"
                        "€", "EUR" -> "EUR"
                        "£", "GBP" -> "GBP"
                        else -> m.groupValues[1].uppercase(Locale.US)
                    }
                    val numeric = m.groupValues[2].replace(",", "").toDoubleOrNull() ?: continue
                    val key = "$currency:$numeric"
                    if (!seen.add(key)) continue
                    val contextLabel = line
                        .replace(m.value, "")
                        .replace(Regex("""[:\-\|]+"""), " ")
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                        .take(48)
                        .ifEmpty { "Amount" }
                    out += ExtractedAmount(
                        currency = currency,
                        amountValue = numeric,
                        rawText = m.value.trim(),
                        contextLabel = contextLabel,
                    )
                }
            }
            return out.take(6)
        }

        private fun extractActionItems(lines: List<String>): List<String> {
            val actions = linkedSetOf<String>()
            for (line in lines) {
                val stripped = line.replace(Regex("""^[\-\*•\[\]xX\s\d.)]+"""), "").trim()
                if (stripped.length < 6) continue
                val isBullet = Regex("""^(?:[\-\*•]|\[\s?\]|\d+[.)])\s+""").containsMatchIn(line)
                if (ACTION_VERBS.containsMatchIn(stripped) || (isBullet && stripped.length >= 10)) {
                    actions += stripped.take(120)
                }
            }
            return actions.take(8).toList()
        }

        private fun classifyCategory(text: String): DocumentCategory {
            val lower = text.lowercase(Locale.US)
            return when {
                Regex("""\b(invoice|electricity|broadband|utility|bill\s+due|total\s+payable|emi|amount\s+due|statement)\b""").containsMatchIn(lower) ->
                    DocumentCategory.INVOICE_OR_BILL
                Regex("""\b(pnr|boarding|flight|train|airline|irctc|check[- ]?in|booking\s+ref|ticket)\b""").containsMatchIn(lower) ->
                    DocumentCategory.TICKET_OR_BOOKING
                Regex("""\b(prescription|dosage|mg|tablet|doctor|clinic|hospital|diagnosis|lab\s+report)\b""").containsMatchIn(lower) ->
                    DocumentCategory.MEDICAL_NOTE
                Regex("""\b(meeting|invite|agenda|conference|webinar|calendar|rsvp|zoom|google\s+meet)\b""").containsMatchIn(lower) ->
                    DocumentCategory.SCHEDULE_OR_INVITE
                Regex("""\b(assignment|exam|submission|semester|syllabus|project|sprint|milestone|university|college)\b""").containsMatchIn(lower) ->
                    DocumentCategory.ACADEMIC_OR_WORK
                Regex("""\b(receipt|paid|subtotal|gst|tax\s+invoice|order\s+#)\b""").containsMatchIn(lower) ->
                    DocumentCategory.RECEIPT
                else -> DocumentCategory.GENERAL_NOTE
            }
        }

        private fun inferDocumentTitle(
            safeLines: List<String>,
            category: DocumentCategory,
            sourceLabel: String,
        ): String {
            val firstMeaningful = safeLines.firstOrNull { line ->
                line.length in 4..90 && !line.all { !it.isLetter() }
            }
            return firstMeaningful?.take(80)
                ?: "${category.displayName} (${sourceLabel.replace('_', ' ')})"
        }
    }
}
