package eus.christian.myapplication.feature.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors

@Composable
fun ExerciseThumbnail(
    imageAsset: String,
    modifier: Modifier = Modifier.size(56.dp),
) {
    val colors = LocalExtendedColors.current
    val placeholder = remember(colors) { ColorPainter(colors.mutedFill) }
    val model = remember(imageAsset) { "file:///android_asset/$imageAsset" }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.mutedFill),
        contentAlignment = Alignment.Center,
    ) {
        if (imageAsset.isNotEmpty()) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = placeholder,
                error = placeholder,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text("H", color = colors.textTertiary)
        }
    }
}
