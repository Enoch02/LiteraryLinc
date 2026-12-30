package com.enoch02.viewer.rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageTileDestinationTest {
    @Test
    fun `adjacent tiles overlap without gaps when page is scaled down in landscape`() {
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
                assertTrue(dest.right >= rightNeighbor.second.left)
            }

            val bottomNeighbor = destinations.find { (other, _) ->
                other.left == tile.left && other.top == tile.top + tile.height
            }
            if (bottomNeighbor != null) {
                assertTrue(dest.bottom >= bottomNeighbor.second.top)
            }
        }
    }

    @Test
    fun `adjacent tiles overlap by bleed when page is scaled up`() {
        val basePageSize = PagePixelSize(width = 1500, height = 2100)
        val viewportWidth = 2400f
        val viewportHeight = 4200f // fit scale is 1.6
        val fitScale = minOf(
            viewportWidth / basePageSize.width,
            viewportHeight / basePageSize.height,
        )
        val pageWidth = basePageSize.width * fitScale
        val pageHeight = basePageSize.height * fitScale

        val destinations = PageTile.covering(basePageSize, 512).associate { tile ->
            tile to computeTileDestination(
                tile = tile,
                basePageSize = basePageSize,
                frameScale = 1,
                pageLeft = 0f,
                pageTop = 0f,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
            )
        }

        val tile = PageTile(left = 0, top = 0, width = 512, height = 512)
        val rightNeighbor = PageTile(left = 512, top = 0, width = 512, height = 512)
        val dest = destinations.getValue(tile)
        val neighborDest = destinations.getValue(rightNeighbor)

        assertTrue(dest.right > neighborDest.left)
        assertEquals(0, dest.left)
        assertEquals(pageHeight.toInt(), destinations.values.maxOf { it.bottom })
        assertEquals(pageWidth.toInt(), destinations.values.maxOf { it.right })
    }

    @Test
    fun `render bounds add bleed into neighbors and clamp to page edges`() {
        val pageSize = PagePixelSize(width = 1500, height = 2100)

        val corner = PageTile(left = 0, top = 0, width = 512, height = 512).renderBounds(pageSize)
        assertEquals(PageTileRenderBounds(left = 0, top = 0, right = 513, bottom = 513), corner)

        val interior = PageTile(left = 512, top = 512, width = 512, height = 512).renderBounds(pageSize)
        assertEquals(PageTileRenderBounds(left = 511, top = 511, right = 1025, bottom = 1025), interior)

        val bottomRight = PageTile(left = 1024, top = 1536, width = 476, height = 564).renderBounds(pageSize)
        assertEquals(PageTileRenderBounds(left = 1023, top = 1535, right = 1500, bottom = 2100), bottomRight)
    }
}
