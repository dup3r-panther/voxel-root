package tir.am.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Movie
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay


@Composable
fun LoadingScreen(onDone: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(3000)
        onDone()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF241A11), Color(0xFF0C0906))
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        GifView(
            asset = "tiramisu.gif",
            modifier = Modifier.size(280.dp),
        )
    }
}

@Composable
private fun GifView(asset: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val movie = remember { loadMovie(context, asset) } ?: return
    AndroidView(
        modifier = modifier,
        factory = { ctx -> GifAnimView(ctx, movie) },
    )
}

private fun loadMovie(context: Context, asset: String): Movie? = try {
    context.assets.open(asset).use { Movie.decodeStream(it) }
} catch (_: Throwable) {
    null
}

private class GifAnimView(context: Context, private val movie: Movie) : View(context) {

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var start = 0L

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        if (start == 0L) start = now
        val dur = if (movie.duration() > 0) movie.duration() else 1000
        movie.setTime(((now - start) % dur).toInt())
        val scale = minOf(
            width / movie.width().toFloat(),
            height / movie.height().toFloat(),
        )
        canvas.save()
        canvas.translate(
            (width - movie.width() * scale) / 2f,
            (height - movie.height() * scale) / 2f,
        )
        canvas.scale(scale, scale)
        movie.draw(canvas, 0f, 0f, paint)
        canvas.restore()
        invalidate()
    }
}
