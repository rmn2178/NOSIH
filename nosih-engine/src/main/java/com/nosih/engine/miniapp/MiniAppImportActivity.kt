package com.nosih.engine.miniapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import com.nosih.core.miniapp.AppOrigin
import com.nosih.core.miniapp.PackageException
import com.nosih.core.miniapp.PackageProblem
import com.nosih.engine.i18n.AppLanguage
import com.nosih.engine.miniapp.ui.MiniAppImportScreen
import com.nosih.engine.ui.theme.MikaTheme
import com.nosih.engine.ui.theme.animationsOff
import com.nosih.engine.ui.theme.appearanceDark
import com.nosih.engine.ui.theme.systemBarsFor

/**
 * 添加小应用（设计稿 §12.2）。三种来路：别的 App 用「打开方式」「分享」给的 `.mikaapp`（只收别的 App 的 content:// 地址，
 * 见 [MiniAppTransfer.acceptsUri]），列表页「导入」选的文件，以及应用内放下的包（对话里的附件、目录下载的，
 * 见 [MiniAppTransfer.handoff]）。都先在导入页给人看，点了添加才装。
 */
class MiniAppImportActivity : ComponentActivity() {
    private var handoffKey: String? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handoffKey = intent.getStringExtra(EXTRA_HANDOFF)
        val handed = handoffKey?.let(MiniAppTransfer::handed)
        val uri = if (handoffKey == null) incoming(intent) else null
        val origin = handed?.origin ?: AppOrigin.Imported
        val load: suspend () -> Result<ByteArray> = when {
            handed != null -> { -> Result.success(handed.bytes) }
            uri != null -> { -> MiniAppTransfer.readBytes(this, uri) }
            else -> { -> Result.failure(PackageException("nothing to import", PackageProblem.Empty)) }
        }
        setContent {
            val dark = appearanceDark()
            LaunchedEffect(dark) { systemBarsFor(dark) }
            MikaTheme(dark = dark, reduceMotion = animationsOff(this)) {
                MiniAppImportScreen(origin, load, onBack = ::finish) { id ->
                    MiniAppActivity.open(this, id)
                    finish()
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) handoffKey?.let(MiniAppTransfer::release)
        super.onDestroy()
    }

    /** 「打开方式」给的 data/clipData，或「分享」给的 EXTRA_STREAM/clipData；只收经 [MiniAppTransfer.acceptsUri] 校验的外部 content:// 地址。 */
    private fun incoming(intent: Intent): Uri? {
        val stream = if (intent.action == Intent.ACTION_SEND) {
            if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
        } else {
            null
        }
        val clipUri = intent.clipData?.let { clip ->
            (0 until clip.itemCount).firstNotNullOfOrNull { clip.getItemAt(it)?.uri }
        }
        val candidate = when (intent.action) {
            Intent.ACTION_SEND -> stream ?: clipUri ?: intent.data
            else -> intent.data ?: clipUri
        } ?: return null
        if (!MiniAppTransfer.acceptsUri(candidate.scheme, candidate.authority, packageName)) return null
        val hasGrant = (intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0 ||
            checkUriPermission(
                candidate,
                Process.myPid(),
                Process.myUid(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            ) == PackageManager.PERMISSION_GRANTED
        if (hasGrant) return candidate
        // Allow legitimately shared readable external content:// providers even when a share sheet omits FLAG_GRANT_READ_URI_PERMISSION,
        // while refusing URIs backed by our own persisted SAF permissions.
        val isPersisted = runCatching {
            contentResolver.persistedUriPermissions.any { it.uri == candidate }
        }.getOrDefault(false)
        return if (!isPersisted) candidate else null
    }

    companion object {
        private const val EXTRA_HANDOFF = "handoff"

        /** 打开导入页看应用内放下的包（[MiniAppTransfer.handoff] 给的钥匙）。 */
        fun openHanded(context: Context, key: String) {
            context.startActivity(Intent(context, MiniAppImportActivity::class.java).putExtra(EXTRA_HANDOFF, key))
        }

        /** 打开导入页看用户选的文件 [uri]（列表页「导入」）。 */
        fun openUri(context: Context, uri: Uri) {
            context.startActivity(
                Intent(context, MiniAppImportActivity::class.java).setAction(Intent.ACTION_VIEW).setData(uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        }
    }
}
