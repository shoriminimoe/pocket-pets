package com.pocketpets.app.ui.sprite

/**
 * One named animation on a sprite sheet: which row to use, how many steps,
 * how fast to advance them, and whether the animation loops.
 *
 * [cells] maps each step to a column on the sheet. By default the steps simply
 * walk along the row; passing an explicit list lets a short row of drawings
 * play as a longer performance (breathe, breathe, blink, ...).
 *
 * Validates against the parent [SpriteSheet]'s grid so a mistyped row or
 * column fails at construction time rather than rendering garbage.
 */
data class SpriteAnimation(
    val sheet: SpriteSheet,
    val row: Int,
    val frameCount: Int,
    val frameMs: Long = 150L,
    val loop: Boolean = true,
    val cells: List<Int> = List(frameCount.coerceAtLeast(0)) { it },
) {
    constructor(sheet: SpriteSheet, row: Int, cells: List<Int>, frameMs: Long) :
        this(sheet, row, cells.size, frameMs, loop = true, cells = cells)

    init {
        require(row >= 0) { "row must be non-negative: $row" }
        require(row < sheet.rows) {
            "row $row is out of bounds for sheet with ${sheet.rows} rows"
        }
        require(frameCount > 0) { "frameCount must be positive: $frameCount" }
        require(cells.size == frameCount) {
            "cells has ${cells.size} entries but frameCount is $frameCount"
        }
        require(cells.all { it in 0 until sheet.cols }) {
            "cells $cells exceed sheet's ${sheet.cols} columns"
        }
        require(frameMs > 0) { "frameMs must be positive: $frameMs" }
    }
}
