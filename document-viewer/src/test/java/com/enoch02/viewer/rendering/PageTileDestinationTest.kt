package com.enoch02.viewer.rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageTileDestinationTest {
    @Test
    fun `adjacent tiles meet without gaps when page is scaled down in landscape`() {
        val basePageSize = PagePixelSize(width = 1500, height = 2100)
        val tileSize = 512
        val viewportWidth = 2400f
        val viewportHeight = 1080f
        val fitScale = minOf(
            viewportWidth / basePageSize.width,
            viewportHeight / basePageSize.height,
        )
        val pageWidth = basePageSize.width * fitScale
        val pageHeight = basePageSize.height * fitScale
        val pageLeft = (viewportWidth - pageWidth) / 2f
        val pageTop = (viewportHeight - pageHeight) / 2f

        val destinations = PageTile.covering(basePageSize, tileSize).map { tile ->
            tile to computeTileDestination(
                tile = tile,
                basePageSize = basePageSize,
                frameScale = 1,
                pageLeft = pageLeft,
                pageTop = pageTop,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
            )
        }

        destinations.forEach { (_, dest) ->
            assertTrue(dest.width > 0 && dest.height > 0)
        }

        destinations.forEach { (tile, dest) ->
            val rightNeighbor = destinations.find { (other, _) ->
                other.left == tile.left + tile.width && other.top == tile.top
            }
            if (rightNeighbor != null) {
                assertEquals(dest.right, rightNeighbor.second.left)
            }

            val bottomNeighbor = destinations.find { (other, _) ->
                other.left == tile.left && other.top == tile.top + tile.height
            }
            if (bottomNeighbor != null) {
                assertEquals(dest.bottom, bottomNeighbor.second.top)
            }
        }
    }
}
