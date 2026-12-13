package com.nosih.phone

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.nosih.files.ImageDownscaler
import com.nosih.sensor.AndroidIntegrationBoundary
import com.nosih.sensor.IntegrationTier
import com.nosih.sensor.SensorIntelligenceEngine
import com.nosih.sensor.SensorKind
import com.nosih.vision.CameraDocumentIntelligenceEngine
import com.nosih.vision.CapturedPhotoTaskRecord
import com.nosih.vision.DocumentIntelligenceResult
import com.nosih.vision.SelfieCaptureRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.UUID

/**
 * Authorized Level 1 APK camera capture request for a document photograph, paired with a
 * FileProvider destination URI and safe cleanup metadata.
 */
data class DocumentCaptureRequest(
    val taskId: String,
    val intent: Intent,
    val outputFile: File,
    val outputUri: Uri,
    val sourceLabel: String,
    val requestedAtMs: Long,
)

/**
 * End-to-end outcome of NOSIH Feature 1 Document Capture Intelligence:
 * capture -> local on-device OCR -> structured date/deadline/key-info extraction ->
 * encrypted personal memory update -> ready-to-confirm reminder offers -> local task record.
 */
data class DocumentCaptureWorkflowOutcome(
    val taskId: String,
    val savedImagePath: String,
    val intelligence: DocumentIntelligenceResult,
    val reminderOfferCount: Int,
    val integrationTier: IntegrationTier,
)

/**
 * NOSIH Feature 1 — Universal Camera Intelligence Bridge (Level 1 Android APK compliant).
 *
 * Connects [SensorIntelligenceEngine] privacy/authorization controls (`SensorKind.CAMERA`,
 * global sensor pause kill-switch, and live visible hardware indicator banner) with
 * [CameraDocumentIntelligenceEngine] for both required camera workflows:
 *
 * 1. **Selfie Capture Workflow**:
 *    Explicitly authorized camera interface (`ACTION_IMAGE_CAPTURE` with front-camera preview)
 *    -> user captures selfie -> saved locally in app-private storage -> task history & optional
 *    encrypted personal memory update.
 * 2. **Document Capture Workflow**:
 *    Explicitly authorized rear-camera document capture -> memory-safe downscaled decode ->
 *    local on-device OCR -> extract dates, deadlines, amounts & key info -> structured memory ->
 *    reminder offers -> encrypted storage.
 *
 * Strictly enforces Level 1 Android boundaries: never opens the camera silently in the background.
 */
class CameraWorkflowBridge(
    context: Context,
    private val cameraEngine: CameraDocumentIntelligenceEngine,
    private val sensorEngine: SensorIntelligenceEngine,
) {
    private val app = context.applicationContext

    /**
     * Step 1a (Selfie): Verifies explicit camera authorization & non-paused sensor state, then
     * constructs a standard Android `ACTION_IMAGE_CAPTURE` intent configured for front-camera
     * preview and capture.
     *
     * @throws SecurityException if global sensor pause is active or [SensorKind.CAMERA] is unauthorized.
     */
    fun prepareSelfieCapture(
        userPrompt: String = "Take a selfie",
        frontCamera: Boolean = true,
        explicitUserTrigger: Boolean = true,
    ): SelfieCaptureRequest {
        enforceCameraBoundary(explicitUserTrigger)
        return cameraEngine.buildSelfieCaptureIntent(
            userPrompt = userPrompt,
            frontCamera = frontCamera,
            userAuthorized = true,
        )
    }

    /**
     * Step 1b (Selfie): Finalizes a completed user-authorized selfie capture under a visible
     * active camera indicator, persists the image locally, updates task history, and optionally
     * writes an encrypted personal memory event.
     */
    suspend fun completeSelfieCapture(
        request: SelfieCaptureRequest,
        updateMemory: Boolean = true,
        note: String? = null,
    ): CapturedPhotoTaskRecord = sensorEngine.withAuthorizedSensorIndicator(
        kind = SensorKind.CAMERA,
        label = if (request.frontCamera) "Selfie Capture" else "Photo Capture",
        requireDirectCameraPermission = false,
    ) {
        cameraEngine.recordCapturedPhotoTask(
            request = request,
            persistToPkg = updateMemory,
            note = note,
        )
    }

    /**
     * Step 2a (Document): Verifies explicit camera authorization & non-paused sensor state, then
     * builds a rear-camera `ACTION_IMAGE_CAPTURE` intent targeting `${packageName}.attachments`
     * FileProvider for local document photography.
     *
     * @throws SecurityException if global sensor pause is active or [SensorKind.CAMERA] is unauthorized.
     */
    fun prepareDocumentCapture(
        sourceLabel: String = "camera_document",
        explicitUserTrigger: Boolean = true,
    ): DocumentCaptureRequest {
        enforceCameraBoundary(explicitUserTrigger)
        val nowMs = System.currentTimeMillis()
        val taskId = "doccap_${UUID.randomUUID().toString().take(8)}"
        val cacheCameraDir = File(app.cacheDir, "camera").apply { mkdirs() }
        val targetFile = File(cacheCameraDir, "nosih-doc-$nowMs-$taskId.jpg")
        val authority = "${app.packageName}.attachments"
        val contentUri = FileProvider.getUriForFile(app, authority, targetFile)

        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, contentUri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra("android.intent.extras.CAMERA_FACING", 0)
            putExtra("android.intent.extra.USE_FRONT_CAMERA", false)
        }
        return DocumentCaptureRequest(
            taskId = taskId,
            intent = intent,
            outputFile = targetFile,
            outputUri = contentUri,
            sourceLabel = sourceLabel.trim().ifEmpty { "camera_document" },
            requestedAtMs = nowMs,
        )
    }

    /**
     * Step 2b (Document): Decodes the captured document image safely (downscaled to avoid OOM on
     * high-megapixel sensors), executes on-device OCR under a visible indicator, extracts dates,
     * deadlines, amounts, and key info, stores structured memory & encrypted document state, and
     * returns ready-to-confirm reminder offers.
     */
    suspend fun completeDocumentCapture(
        request: DocumentCaptureRequest,
        autoPersistToMemory: Boolean = true,
        referenceDate: LocalDate = LocalDate.now(),
    ): DocumentCaptureWorkflowOutcome = sensorEngine.withAuthorizedSensorIndicator(
        kind = SensorKind.CAMERA,
        label = "Document Capture & Local OCR",
        requireDirectCameraPermission = false,
    ) {
        withContext(Dispatchers.IO) {
            if (!request.outputFile.exists() || request.outputFile.length() <= 0L) {
                throw IllegalStateException("Document capture was cancelled or produced an empty image.")
            }

            // Move captured image into app-private storage so cache eviction does not lose it.
            val docsDir = File(app.filesDir, "nosih/documents").apply { mkdirs() }
            val savedFile = File(docsDir, request.outputFile.name)
            request.outputFile.copyTo(savedFile, overwrite = true)
            if (request.outputFile.canonicalPath.startsWith(app.cacheDir.canonicalPath)) {
                runCatching { request.outputFile.delete() }
            }

            val bitmap = decodeBoundedBitmap(savedFile)
            val intelligence = try {
                cameraEngine.analyzeDocumentBitmap(
                    bitmap = bitmap,
                    sourceLabel = request.sourceLabel,
                    autoPersistToMemory = autoPersistToMemory,
                    referenceDate = referenceDate,
                )
            } finally {
                if (!bitmap.isRecycled) runCatching { bitmap.recycle() }
            }

            DocumentCaptureWorkflowOutcome(
                taskId = request.taskId,
                savedImagePath = savedFile.absolutePath,
                intelligence = intelligence,
                reminderOfferCount = intelligence.reminderProposals.size,
                integrationTier = AndroidIntegrationBoundary.activeTier(app),
            )
        }
    }

    /**
     * Analyzes an already-selected local document image [uri] (e.g., from Share Intent or Gallery)
     * with OOM-safe downscaling and local OCR -> memory -> reminder extraction.
     */
    suspend fun analyzeSharedDocumentUri(
        uri: Uri,
        sourceLabel: String = "shared_document",
        autoPersistToMemory: Boolean = true,
        referenceDate: LocalDate = LocalDate.now(),
    ): DocumentIntelligenceResult = withContext(Dispatchers.IO) {
        val token = sensorEngine.acquireActiveIndicator("On-Device Document OCR", isSensor = false)
        try {
            val bitmap = decodeBoundedUri(uri)
            try {
                cameraEngine.analyzeDocumentBitmap(
                    bitmap = bitmap,
                    sourceLabel = sourceLabel,
                    autoPersistToMemory = autoPersistToMemory,
                    referenceDate = referenceDate,
                )
            } finally {
                if (!bitmap.isRecycled) runCatching { bitmap.recycle() }
            }
        } finally {
            sensorEngine.releaseActiveIndicator(token)
        }
    }

    private fun enforceCameraBoundary(explicitUserTrigger: Boolean) {
        if (!explicitUserTrigger) {
            throw SecurityException("NOSIH never silently activates the camera without an explicit user request.")
        }
        if (sensorEngine.allSensorsPaused.value) {
            throw SecurityException("NOSIH global sensor kill-switch is active; resume sensors before camera capture.")
        }
        if (!sensorEngine.isSensorAuthorized(SensorKind.CAMERA)) {
            throw SecurityException("Camera access is not authorized in NOSIH Sensor Privacy settings.")
        }
        if (!sensorEngine.hasCameraHardware()) {
            throw IllegalStateException("No camera hardware available on this device.")
        }
    }

    private fun decodeBoundedBitmap(file: File): Bitmap {
        val source = ImageDecoder.createSource(file)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val (w, h) = ImageDownscaler.targetSize(info.size.width, info.size.height, MAX_OCR_EDGE)
            decoder.setTargetSize(w, h)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    private fun decodeBoundedUri(uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(app.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val (w, h) = ImageDownscaler.targetSize(info.size.width, info.size.height, MAX_OCR_EDGE)
            decoder.setTargetSize(w, h)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    companion object {
        /** High enough for sharp OCR text lines while preventing OOM on 50MP–200MP camera captures. */
        const val MAX_OCR_EDGE = 2048
    }
}
