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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.enoch02.settings.PageScaleMode
import com.enoch02.viewer.LLDocumentViewModel
import com.enoch02.viewer.PageTileFrame
import com.enoch02.viewer.PageTileRegion
import com.enoch02.viewer.rendering.PagePlacement
import com.enoch02.viewer.rendering.computePagePlacement
import com.enoch02.viewer.rendering.computeTileDestination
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
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@OptIn(FlowPreview::class)
@Composable
internal fun PageTileCanvas(
    viewModel: LLDocumentViewModel,
    pageIndex: Int,
    zoomState: ZoomableState,
    modifier: Modifier = Modifier,
    scaleMode: PageScaleMode = PageScaleMode.FIT_SCREEN,
    onPageReady: (Boolean) -> Unit,
) {
    var baseFrame by remember(pageIndex) { mutableStateOf<PageTileFrame?>(null) }
    var detailFrame by remember(pageIndex) { mutableStateOf<PageTileFrame?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val placement = remember(baseFrame?.pageSize, canvasSize, scaleMode) {
        val pageSize = baseFrame?.pageSize ?: return@remember null
        computePagePlacement(
            pageWidth = pageSize.width,
            pageHeight = pageSize.height,
            viewportWidth = canvasSize.width.toFloat(),
            viewportHeight = canvasSize.height.toFloat(),
            scaleMode = scaleMode,
        )
    }
    val contentLocation = remember(placement) {
        placement?.let { PageContentLocation(it) }
    }
    val contentAlignment = remember(placement, canvasSize, scaleMode) {
        when {
            scaleMode == PageScaleMode.FIT_WIDTH &&
                    placement != null &&
                    placement.height < canvasSize.height -> Alignment.Center

            scaleMode == PageScaleMode.FIT_WIDTH -> Alignment.TopCenter
            else -> Alignment.Center
        }
    }

    LaunchedEffect(viewModel, pageIndex) {
        val frame = viewModel.renderPageTiles(pageIndex, scale = 1)
        baseFrame = frame
        onPageReady(frame != null)
    }

    SideEffect {
        val location = contentLocation ?: return@SideEffect
        zoomState.contentScale = ContentScale.None
        zoomState.contentAlignment = contentAlignment
        zoomState.setContentLocation(location)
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

    Canvas(
        modifier = modifier.onSizeChanged { canvasSize = it }
    ) {
        val base = baseFrame ?: return@Canvas
        val pagePlacement = placement ?: return@Canvas
        drawPageTiles(base, base.pageSize, pagePlacement)
        detailFrame?.let { drawPageTiles(it, base.pageSize, pagePlacement) }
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

private fun DrawScope.drawPageTiles(
    frame: PageTileFrame,
    baseSize: com.enoch02.viewer.rendering.PagePixelSize,
    placement: PagePlacement,
) {
    if (placement.width <= 0f || placement.height <= 0f) return

    frame.tiles.forEach { rendered ->
        val destination = computeTileDestination(
            tile = rendered.tile,
            basePageSize = baseSize,
            frameScale = frame.scale,
            pageLeft = placement.left,
            pageTop = placement.top,
            pageWidth = placement.width,
            pageHeight = placement.height,
        )
        drawImage(
            image = rendered.bitmap.asImageBitmap(),
            dstOffset = IntOffset(destination.left, destination.top),
            dstSize = IntSize(
                destination.width.coerceAtLeast(1),
                destination.height.coerceAtLeast(1),
            ),
        )
    }
}

private data class TileRequest(
    val scale: Int,
    val region: PageTileRegion,
)

private class PageContentLocation(
    placement: PagePlacement,
) : ZoomableContentLocation {
    // Tile destinations are snapped to whole pixels. Keep Telephoto's base transform on
    // the same pixel grid, otherwise a fractional translation reintroduces tile seams.
    private val bounds = Rect(
        left = placement.left.roundToInt().toFloat(),
        top = placement.top.roundToInt().toFloat(),
        right = (placement.left + placement.width).roundToInt().toFloat(),
        bottom = (placement.top + placement.height).roundToInt().toFloat(),
    )

    @Suppress("OVERRIDE_DEPRECATION")
    override fun size(layoutSize: Size): Size = bounds.size

    override fun location(layoutSize: Size, direction: LayoutDirection): Rect = bounds
}
