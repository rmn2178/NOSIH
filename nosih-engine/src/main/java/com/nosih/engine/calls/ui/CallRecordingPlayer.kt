package com.nosih.engine.calls.ui

import android.media.MediaPlayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nosih.engine.R
import com.nosih.engine.ui.components.ButtonKind
import com.nosih.engine.ui.components.ButtonSize
import com.nosih.engine.ui.components.MikaButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 通话记录里的录音操作(#820);由设置页从 [com.nosih.engine.calls.CallRecordings] 接上。 */
internal class CallRecordingAccess(
    val exists: (String) -> Boolean,
    /** 解密成缓存目录里的临时 WAV;播完删。 */
    val open: (String, File) -> File?,
    val delete: suspend (String) -> Unit,
)

/** 播放 / 停止、删除录音。播放时先解密到缓存目录,停下或离开页面就删掉临时文件。 */
@Composable
internal fun CallRecordingPlayer(id: String, access: CallRecordingAccess) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var present by remember(id) { mutableStateOf(access.exists(id)) }
    var player by remember(id) { mutableStateOf<MediaPlayer?>(null) }
    var loading by remember(id) { mutableStateOf(false) }
    var deleted by remember(id) { mutableStateOf(false) }
    var disposed by remember(id) { mutableStateOf(false) }
    var activeFile by remember(id) { mutableStateOf<File?>(null) }
    fun stop() {
        val active = player
        player = null
        if (active != null) {
            runCatching { active.stop() }
            runCatching { active.release() }
        }
        val toDelete = activeFile
        activeFile = null
        if (toDelete != null) {
            CoroutineScope(Dispatchers.IO).launch { runCatching { toDelete.delete() } }
        }
    }
    DisposableEffect(id) {
        disposed = false
        onDispose {
            disposed = true
            stop()
        }
    }
    if (!present) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        MikaButton(
            text = stringResource(if (player != null) R.string.calls_recording_stop else R.string.calls_recording_play),
            onClick = {
                if (player != null) stop()
                else if (!loading && !deleted) scope.launch {
                    loading = true
                    var temp: File? = null
                    var opened: File? = null
                    var handedOff = false
                    try {
                        temp = withContext(Dispatchers.IO) {
                            runCatching { File.createTempFile("call-play-", ".wav", context.cacheDir) }.getOrNull()
                        }
                        val tempFile = temp ?: return@launch
                        opened = withContext(Dispatchers.IO) { runCatching { access.open(id, tempFile) }.getOrNull() }
                        if (disposed || deleted) return@launch
                        val playable = opened
                        if (playable == null) {
                            present = withContext(Dispatchers.IO) { access.exists(id) }
                            return@launch
                        }
                        val prepared = withContext(Dispatchers.IO) {
                            val mp = MediaPlayer()
                            runCatching {
                                mp.setDataSource(playable.path)
                                mp.prepare()
                                mp
                            }.getOrElse {
                                runCatching { mp.release() }
                                null
                            }
                        }
                        if (prepared == null) return@launch
                        if (disposed || deleted) {
                            runCatching { prepared.release() }
                            return@launch
                        }
                        val started = runCatching {
                            prepared.setOnCompletionListener { stop() }
                            prepared.setOnErrorListener { _, _, _ -> stop(); true }
                            prepared.start()
                            prepared
                        }.getOrElse {
                            runCatching { prepared.release() }
                            null
                        }
                        if (started != null && !disposed && !deleted) {
                            player = started
                            activeFile = playable
                            handedOff = true
                        } else if (started != null) {
                            runCatching { started.stop() }
                            runCatching { started.release() }
                        }
                    } finally {
                        loading = false
                        if (!handedOff) {
                            withContext(NonCancellable + Dispatchers.IO) {
                                temp?.delete()
                                if (opened != null && opened != temp) opened.delete()
                            }
                        }
                    }
                }
            },
            enabled = !loading && !deleted,
            kind = ButtonKind.Tonal,
            size = ButtonSize.Small,
            modifier = Modifier.weight(1f).testTag("call-record-recording-play"),
        )
        MikaButton(
            text = stringResource(R.string.calls_recording_delete),
            onClick = {
                if (loading || deleted) return@MikaButton
                deleted = true
                stop()
                scope.launch {
                    withContext(Dispatchers.IO) { access.delete(id) }
                    present = false
                }
            },
            enabled = !loading && !deleted,
            kind = ButtonKind.Text,
            size = ButtonSize.Small,
            modifier = Modifier.weight(1f).testTag("call-record-recording-delete"),
        )
    }
}
