package com.nosih.engine.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nosih.engine.R
import com.nosih.engine.settings.FeatureFlags
import com.nosih.engine.ui.theme.LogoImage
import com.nosih.engine.ui.theme.MetallicSilver
import com.nosih.engine.ui.theme.MikaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** NOSIH 标志:圆角方块里的图标画，大尺寸徽章带金属银到冰青渐变描边。用户换过 logo 就画用户的图。 */
@Composable
fun MikaLogo(
    size: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = size * 0.28f,
    rimmed: Boolean = size >= 40.dp,
) {
    val shape = RoundedCornerShape(corner)
    val c = MikaTheme.colors
    val rimMod = if (rimmed) {
        val rimBrush = Brush.linearGradient(
            listOf(MetallicSilver, c.accent),
        )
        Modifier.border(1.5.dp, rimBrush, shape)
    } else {
        Modifier
    }
    Image(
        rememberMikaLogoPainter(), contentDescription = null,
        modifier.size(size).clip(shape).then(rimMod),
        contentScale = ContentScale.Crop,
    )
}

/** 此刻的 logo:用户在设置里换过就是那张图,否则是原 logo。换图或恢复默认时当场跟着变。关于页不用它,始终原 logo。 */
@Composable
fun rememberMikaLogoPainter(): Painter {
    val context = LocalContext.current
    val flags = remember(context) { FeatureFlags.get(context) }
    val version by remember(flags) { flags.logoVersionChanges() }.collectAsState(flags.logoVersion())
    val image by produceState(LogoImage.cachedFor(version), version) {
        value = withContext(Dispatchers.IO) { LogoImage.load(context, version) }
    }
    val fallback = painterResource(R.drawable.mika_launcher_art)
    val custom = image ?: return fallback
    return remember(custom) { BitmapPainter(custom) }
}
