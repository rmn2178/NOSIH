package com.nosih.engine.cap.phone.a11y

import android.graphics.Bitmap
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityWindowInfo
import com.nosih.core.screen.uistate.ScreenSnapshot
import com.nosih.core.screen.uistate.VisibleTextLine
import com.nosih.core.screen.uistate.normalize
import com.nosih.core.screen.user.CapturedScreen
import com.nosih.core.screen.user.UserScreen
import com.nosih.core.screen.user.UserScreenText
import com.nosih.engine.media.BitmapImageOps
import com.nosih.engine.nosih.NosihAgentBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 主屏上下文采集器:截下用户此刻在主屏上看着的那一屏,连同前台 App 归属和屏上的字
 * (见 [UserScreenText]:先读无障碍树,文字稀疏时再异步调用 [PhoneOcr] 认字)。
 *
 * 隐私与内存策略:
 * - 屏上有防截屏窗口(系统返回 [ScreenAccessibility.MainShot.Secure],或抽样判全黑而屏上有 App 窗口)时
 *   不留画面,只记录前台包名并标记 `blocked = true`。
 * - 前台是 NOSIH 自己时立刻回收位图并返回 [Result.Self]。
 * - 编码前直接对原始 [Bitmap] 判黑,再按 [resolveMaxLongEdge] 等比缩放至 768px(本机 LLM 常驻)或 1080px(通用),
 *   并在 `finally` 中回收临时与原始位图,避免 2K/3K 全屏位图与 VLM 视觉 token 膨胀。
 * - NOSIH 自己的浮层要不要先藏起来由调用方定(见 [OverlayWindow.hiddenWhile]);读树时浮层、输入法本来就不算。
 */
internal object MainScreenCapture {
    private const val TAG = "NosihScreenCapture"
    private const val JPEG_QUALITY = 85
    /** 云端/通用场景保守长边上限,避免 2K/3K 全分辨率截图占满内存与视觉 token。 */
    internal const val MAX_LONG_EDGE_DEFAULT = 1080
    /** 本机 LLM/VLM 常驻内存时的保守长边上限,兼顾可读性与 VLM token / RAM 预算。 */
    internal const val MAX_LONG_EDGE_LOCAL_VLM = 768
    /** 认字最多等这么久:超时就只用树里的字。 */
    private const val OCR_WAIT_MS = 4_000L

    sealed interface Result {
        class Captured(val shot: CapturedScreen) : Result
        /** 前台是 NOSIH 自己:不截。 */
        data object Self : Result
        data object Unavailable : Result
    }

    internal fun resolveMaxLongEdge(localLlmResident: Boolean = NosihAgentBridge.isLocalLlmResident()): Int =
        if (localLlmResident) MAX_LONG_EDGE_LOCAL_VLM else MAX_LONG_EDGE_DEFAULT

    /** 按保守长边等比缩放并编码 JPEG;派生位图立即回收,不留额外的整屏位图占用。 */
    private fun encodeScaledJpeg(bmp: Bitmap, maxLongEdge: Int = resolveMaxLongEdge()): ByteArray {
        val longEdge = max(bmp.width, bmp.height)
        val scaled = if (maxLongEdge > 0 && longEdge > maxLongEdge) {
            val factor = maxLongEdge.toDouble() / longEdge
            val targetW = max(1, (bmp.width * factor).roundToInt())
            val targetH = max(1, (bmp.height * factor).roundToInt())
            Bitmap.createScaledBitmap(bmp, targetW, targetH, true)
        } else {
            bmp
        }
        return try {
            ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }.toByteArray()
        } finally {
            if (scaled !== bmp) scaled.recycle()
        }
    }

    /**
     * 只查看窗口根的归属,不遍历文本。[strict](「应用访问」里禁用了 App)时有认不出归属的窗口就拒绝分享;
     * 没禁用任何 App 时认不出的窗口(游戏、过场、弹窗)不碍事,只带认得出的。
     */
    fun sourcePackages(service: ScreenAccessibility, strict: Boolean): Set<String>? {
        val windows = service.windowsOn(Display.DEFAULT_DISPLAY).filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        if (windows.isEmpty()) return null
        val packages = windows.map { it.root?.packageName?.toString() }
        if (strict && packages.any { it.isNullOrBlank() }) return null
        return packages.filterNot { it.isNullOrBlank() }.filterNotNull().toSet()
    }

    /** 截图(调用方已把浮层藏好)。读树要在截图的同一时刻:截完马上读。 */
    suspend fun shoot(service: ScreenAccessibility): Pair<ScreenAccessibility.MainShot, ScreenRead?> {
        val shot = service.takeMainScreenshot()
        val read = runCatching { readTree(service) }.getOrNull()
        return shot to read
    }

    /** 只读树、不截图:画面由别处给(默认数字助理拿到的截图),再交给 [build]。 */
    fun read(service: ScreenAccessibility): ScreenRead? = runCatching { readTree(service) }.getOrNull()

    /** 截下的画面和树整理成一屏(在后台:编码、认字);[topInset]/[bottomInset] 是状态栏、导航条占掉的像素。 */
    suspend fun build(
        service: ScreenAccessibility, shot: ScreenAccessibility.MainShot, read: ScreenRead?,
        topInset: Int, bottomInset: Int, appLabel: (String) -> String,
    ): Result = withContext(Dispatchers.Default) {
        val pkg = read?.topPackage
        if (pkg == service.packageName) {
            (shot as? ScreenAccessibility.MainShot.Ok)?.bitmap?.recycle()
            return@withContext Result.Self
        }
        val now = System.currentTimeMillis()
        val label = pkg?.let(appLabel)
        val app = service.application as? com.nosih.engine.NosihEngineApp
        val allVisiblePkgs = buildList {
            if (!pkg.isNullOrBlank()) add(pkg)
            read?.windows?.forEach { w -> w.packageName?.takeIf { it.isNotBlank() }?.let(::add) }
        }
        val blockedPkg = allVisiblePkgs.firstOrNull { candidate ->
            app?.appAccess?.current()?.denial(candidate) != null ||
                NosihAgentBridge.checkAppAutomationAllowed(candidate, "read_screen") != null
        }
        if (blockedPkg != null) {
            (shot as? ScreenAccessibility.MainShot.Ok)?.bitmap?.recycle()
            return@withContext Result.Captured(
                CapturedScreen(null, UserScreen("", now, blockedPkg, appLabel(blockedPkg), blocked = true)),
            )
        }
        when (shot) {
            is ScreenAccessibility.MainShot.Failed -> {
                Log.w(TAG, "screenshot failed: ${shot.code}")
                Result.Unavailable
            }
            ScreenAccessibility.MainShot.Secure -> Result.Captured(CapturedScreen(null, UserScreen("", now, pkg, label, blocked = true)))
            is ScreenAccessibility.MainShot.Ok -> {
                val bmp = shot.bitmap
                try {
                    // 安卓 12 以前防截屏的窗口截出来是黑的:直接对位图抽样判黑,省去冗余的 JPEG 编解码和整屏二次分配
                    if (read?.anyAppWindow != false && BitmapImageOps.isMostlyBlack(bmp)) {
                        return@withContext Result.Captured(CapturedScreen(null, UserScreen("", now, pkg, label, blocked = true)))
                    }
                    val jpeg = encodeScaledJpeg(bmp)
                    val snap = read?.let { snapshotOf(it, bmp.width, bmp.height) }
                    val ocr = if (snap != null && UserScreenText.needsOcr(snap)) recognize(bmp) else null
                    val (lines, fromOcr) = snap?.let {
                        UserScreenText.lines(it, ocr, top = normalize(topInset, bmp.height), bottom = normalize(bmp.height - bottomInset, bmp.height))
                    } ?: (emptyList<com.nosih.core.screen.user.ScreenLine>() to false)
                    Result.Captured(CapturedScreen(jpeg, UserScreen("", now, pkg, label, lines = lines, fromOcr = fromOcr)))
                } finally {
                    bmp.recycle()
                }
            }
        }
    }

    /** 主屏上属于 App 的窗口(状态栏、导航栏、输入法、浮层不算)读成元素。 */
    private fun readTree(service: ScreenAccessibility): ScreenRead {
        val windows = service.windowsOn(Display.DEFAULT_DISPLAY).filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val m = service.resources.displayMetrics
        val size = runCatching { service.overlays().area() }.getOrNull()
        return ScreenReader.read(windows, size?.width ?: m.widthPixels, size?.height ?: m.heightPixels)
    }

    private fun snapshotOf(r: ScreenRead, width: Int, height: Int) = ScreenSnapshot(
        snapshotId = "user-screen", packageName = r.topPackage, elements = r.entries.map { it.element },
        width = width, height = height, hasWindow = r.anyAppWindow, windows = r.windows,
    )

    internal fun snapshot(read: ScreenRead, width: Int, height: Int) = snapshotOf(read, width, height)

    private suspend fun recognize(bmp: Bitmap): List<VisibleTextLine>? {
        val copy = bmp.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        return try {
            withTimeoutOrNull(OCR_WAIT_MS) { PhoneOcr.read(copy) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "text recognition failed", e)
            null
        }
    }
}
