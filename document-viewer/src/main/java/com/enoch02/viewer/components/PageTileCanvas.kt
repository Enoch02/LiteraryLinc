package com.enoch02.viewer.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.enoch02.viewer.LLDocumentViewModel
import com.enoch02.viewer.PageTileFrame
import com.enoch02.viewer.PageTileRegion
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import me.saket.telephoto.ExperimentalTelephotoApi
import me.saket.telephoto.zoomable.Viewport
import me.saket.telephoto.zoomable.ZoomableContent
import me.saket.telephoto.zoomable.ZoomableContentLocation
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.spatial.CoordinateSpace
import me.saket.telephoto.zoomable.spatial.SpatialRect
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@OptIn(FlowPreview::class)
@Composable
internal fun PageTileCanvas(
    viewModel: LLDocumentViewModel,
    pageIndex: Int,
    zoomState: ZoomableState,
    modifier: Modifier = Modifier,
    onPageReady: (Boolean) -> Unit,
) {
    var baseFrame by remember(pageIndex) { mutableStateOf<PageTileFrame?>(null) }
    var detailFrame by remember(pageIndex) { mutableStateOf<PageTileFrame?>(null) }

    LaunchedEffect(viewModel, pageIndex) {
        val frame = viewModel.renderPageTiles(pageIndex, scale = 1)
        baseFrame = frame
        onPageReady(frame != null)
    }

    SideEffect {
        baseFrame?.pageSize?.let { pageSize ->
            zoomState.contentScale = ContentScale.Fit
            zoomState.contentAlignment = Alignment.Center
            zoomState.setContentLocation(
                ZoomableContentLocation.scaledInsideAndCenterAligned(
                    Size(pageSize.width.toFloat(), pageSize.height.toFloat())
                )
            )
        }
    }

    LaunchedEffect(viewModel, pageIndex, baseFrame, zoomState) {
        val frame = baseFrame ?: return@LaunchedEffect
        snapshotFlow { resolveTileRequest(zoomState, frame) }
            .distinctUntilChanged()
            .debounce(100.milliseconds)
            .collectLatest { request ->
                detailFrame = if (request == null || request.scale == 1) {
                    null
                } else {
                    viewModel.renderPageTiles(
                        index = pageIndex,
                        scale = request.scale,
                        visibleRegion = request.region,
                    )
                }
            }
    }

    Canvas(modifier = modifier) {
        val base = baseFrame ?: return@Canvas
        drawPageTiles(base, base.pageSize)
        detailFrame?.let { drawPageTiles(it, base.pageSize) }
    }
}

@OptIn(ExperimentalTelephotoApi::class)
private fun resolveTileRequest(
    zoomState: ZoomableState,
    frame: PageTileFrame,
): TileRequest? {
    val transformation = zoomState.contentTransformation
    if (!transformation.isSpecified) return null

    val coordinates = zoomState.coordinateSystem
    val contentBounds = with(coordinates) {
        coordinates.contentBounds(clipToViewport = false)
            .rectIn(CoordinateSpace.ZoomableContent)
    }
    val viewportInContent = with(coordinates) {
        SpatialRect(Rect(Offset.Zero, coordinates.viewportSize), CoordinateSpace.Viewport)
            .rectIn(CoordinateSpace.ZoomableContent)
    }
    val visibleBounds = viewportInContent.intersect(contentBounds)
    if (visibleBounds.isEmpty || contentBounds.isEmpty) return null

    val scaleX = frame.pageSize.width / contentBounds.width
    val scaleY = frame.pageSize.height / contentBounds.height
    val region = PageTileRegion(
        left = floor((visibleBounds.left - contentBounds.left) * scaleX)
            .toInt().coerceIn(0, frame.pageSize.width),
        top = floor((visibleBounds.top - contentBounds.top) * scaleY)
            .toInt().coerceIn(0, frame.pageSize.height),
        right = ceil((visibleBounds.right - contentBounds.left) * scaleX)
            .toInt().coerceIn(0, frame.pageSize.width),
        bottom = ceil((visibleBounds.bottom - contentBounds.top) * scaleY)
            .toInt().coerceIn(0, frame.pageSize.height),
    )
    val scale = ceil(transformation.scaleMetadata.userZoom).toInt().coerceIn(1, 3)
    return TileRequest(scale, region)
}

private fun DrawScope.drawPageTiles(frame: PageTileFrame, baseSize: com.enoch02.viewer.rendering.PagePixelSize) {
    val fitScale = min(size.width / baseSize.width, size.height / baseSize.height)
    if (fitScale <= 0f) return

    val pageWidth = baseSize.width * fitScale
    val pageHeight = baseSize.height * fitScale
    val pageLeft = (size.width - pageWidth) / 2f
    val pageTop = (size.height - pageHeight) / 2f
    val outputWidth = baseSize.width * frame.scale
    val outputHeight = baseSize.height * frame.scale

    frame.tiles.forEach { rendered ->
        val tile = rendered.tile
        drawImage(
            image = rendered.bitmap.asImageBitmap(),
            dstOffset = IntOffset(
                (pageLeft + tile.left.toFloat() / outputWidth * pageWidth).roundToInt(),
                (pageTop + tile.top.toFloat() / outputHeight * pageHeight).roundToInt(),
            ),
            dstSize = IntSize(
                (tile.width.toFloat() / outputWidth * pageWidth).roundToInt().coerceAtLeast(1),
                (tile.height.toFloat() / outputHeight * pageHeight).roundToInt().coerceAtLeast(1),
            ),
        )
    }
}

private data class TileRequest(
    val scale: Int,
    val region: PageTileRegion,
)
