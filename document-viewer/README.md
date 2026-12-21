# Document viewer rendering

## Overview

MuPDF still rasterizes each page. The viewer stores those pixels in bitmap tiles instead of one large zoomed bitmap.

The viewer draws a fit-to-page tile set first. It then draws sharper tiles for the visible region during zoom and pan. This keeps the page readable while detail tiles load.

## Render flow

1. `LLDocumentViewModel` loads MuPDF pages and creates a `MuPdfPageTileRenderer` when a page needs tiles.
2. The renderer creates one MuPDF display list for the page. It uses `AndroidDrawDevice` to draw requested page regions into bitmaps.
3. `PageTile.covering` divides the scaled page into tiles. Tiles are 512 pixels wide and high, except at page edges.
4. The view model returns all scale-1 tiles for the initial page. It returns only tiles that intersect a requested visible region at higher scales.
5. `PageTileCanvas` draws the scale-1 tiles as the base image. It draws higher-resolution tiles over the base image when they become available.

The view model renders tiles on `Dispatchers.IO`. It checks coroutine cancellation between tile renders. The Compose view debounces viewport changes by 100 milliseconds and cancels outdated tile requests.

## Zoom and tile coordinates

The page uses `ZoomableState` with a maximum user zoom of 3×. The viewer currently requests integer tile scales from 1× to 3×. It requests the next whole scale above the current user zoom.

The view maps the visible viewport into page coordinates. It converts that region to scale-1 pixels, then requests matching tiles at the selected scale. Tile positions stay in page coordinates, so the base and detail tiles share one transform.

Search highlights and document links sit inside the same zoomable page container. They follow the page during zoom and pan.

## Memory and lifecycle

Each tile uses a bitmap no larger than 512 by 512 pixels, except smaller edge tiles. `PageTileBitmapCache` uses an LRU cache measured in bitmap bytes. Its default capacity is one-sixteenth of the VM heap, bounded between 8 MiB and 32 MiB.

Evicted bitmaps are not recycled. A visible Compose frame may still hold a reference to one. The garbage collector can reclaim the bitmap after all references are gone.

The view model creates one renderer for each page it renders. It closes each display list and clears the tile cache when it replaces a document or is cleared.

## Current limits

- The viewer supports tile scales from 1× to 3×.
- The current maximum user zoom is 3×.
- The viewer renders page content as bitmaps. It does not provide vector output.
- Search-result highlighting uses MuPDF search quads. Text selection and saved user highlights are not implemented yet.

## Main files

- `src/main/java/com/enoch02/viewer/rendering/MuPdfPageTileRenderer.kt` renders and caches tiles.
- `src/main/java/com/enoch02/viewer/LLDocumentViewModel.kt` requests tiles and manages renderer lifecycles.
- `src/main/java/com/enoch02/viewer/components/PageTileCanvas.kt` maps the viewport to page coordinates and draws tiles.
- `src/main/java/com/enoch02/viewer/components/DocumentView.kt` sets up page zoom and overlays.
