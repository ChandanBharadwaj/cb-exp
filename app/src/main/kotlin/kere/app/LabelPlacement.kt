package kere.app

/** A label's box in pixels. */
data class LabelBox(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right get() = left + width
    val bottom get() = top + height

    fun crosses(other: LabelBox, gap: Float) =
        left < other.right && other.left < right && top < other.bottom + gap && other.top < bottom + gap
}

/** Keeps labels inside the screen's sides, then moves the lower of any two that meet further down. */
fun separateLabels(boxes: List<LabelBox>, screenWidth: Float, margin: Float, gap: Float): List<LabelBox> {
    val inside = boxes.map { box ->
        val furthest = maxOf(margin, screenWidth - margin - box.width)
        box.copy(left = box.left.coerceIn(margin, furthest))
    }
    val placed = arrayOfNulls<LabelBox>(boxes.size)
    for (index in inside.indices.sortedBy { inside[it].top }) {
        var box = inside[index]
        while (true) {
            val blocker = placed.filterNotNull().firstOrNull { box.crosses(it, gap) } ?: break
            box = box.copy(top = blocker.bottom + gap)
        }
        placed[index] = box
    }
    return placed.map { it!! }
}
