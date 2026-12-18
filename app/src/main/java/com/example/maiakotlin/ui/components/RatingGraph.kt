// Path: app/src/main/java/com/example/maiakotlin/ui/components/RatingGraph.kt
package com.example.maiakotlin.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.maiakotlin.rating.RatingPoint

@Composable
fun RatingGraph(
    points: List<RatingPoint>,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
    ) {
        drawLine(
            color = gridColor,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx()
        )
        if (points.size < 2) {
            drawCircle(
                color = lineColor,
                radius = 4.dp.toPx(),
                center = Offset(size.width / 2f, size.height / 2f)
            )
            return@Canvas
        }

        val minRating = (points.minOf { it.rating } - 25.0)
        val maxRating = (points.maxOf { it.rating } + 25.0)
        val span = (maxRating - minRating).coerceAtLeast(50.0)

        val path = Path()
        points.forEachIndexed { index, pt ->
            val x = (index.toFloat() / (points.size - 1)) * size.width
            val normY = ((pt.rating - minRating) / span).toFloat()
            val y = size.height - (normY * size.height)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(color = lineColor, radius = 3.dp.toPx(), center = Offset(x, y))
        }

        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}