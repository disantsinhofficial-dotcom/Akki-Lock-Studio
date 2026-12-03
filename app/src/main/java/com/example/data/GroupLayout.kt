package com.example.data

/**
 * Computes deterministic preview positions for children sharing a groupId.
 * Overlap groups retain authored coordinates; stack groups arrange members
 * from the first member's anchor using each member's size.
 */
object GroupLayout {
    fun stackPositions(layers: List<LayerModel>): Map<String, Pair<Float, Float>> {
        val result = LinkedHashMap<String, Pair<Float, Float>>()
        val groups = layers.filter { it.groupId.isNotBlank() }.groupBy { it.groupId }
        for ((_, members) in groups) {
            if (members.size < 2) continue
            val first = members.first()
            val orientation = first.groupOrientation.uppercase()
            if (orientation != "HORIZONTAL" && orientation != "VERTICAL") continue
            val horizontal = orientation == "HORIZONTAL"
            var cursorX = first.x
            var cursorY = first.y
            for (member in members) {
                result[member.id] = cursorX to cursorY
                if (horizontal) cursorX += member.width + first.groupSpacing.coerceAtLeast(0f)
                else cursorY += member.height + first.groupSpacing.coerceAtLeast(0f)
            }
        }
        return result
    }
    /**
     * Returns evenly spaced positions for the interior members of a selection.
     * The first and last members remain anchors. Locked interior members retain
     * their authored positions; callers can apply the returned positions.
     */
    fun distributePositions(layers: List<LayerModel>, horizontal: Boolean): Map<String, Pair<Float, Float>> {
        val targets = layers.sortedBy { if (horizontal) it.x else it.y }
        if (targets.size < 3) return emptyMap()
        val first = targets.first()
        val last = targets.last()
        val start = if (horizontal) first.x + first.width else first.y + first.height
        val end = if (horizontal) last.x else last.y
        val totalInterior = targets.drop(1).dropLast(1)
            .sumOf { (if (horizontal) it.width else it.height).toDouble() }.toFloat()
        val gap = (end - start - totalInterior) / (targets.size - 1)
        var cursor = start + gap
        val result = LinkedHashMap<String, Pair<Float, Float>>()
        targets.drop(1).dropLast(1).forEach { layer ->
            if (!layer.isLocked) {
                result[layer.id] = if (horizontal) cursor to layer.y else layer.x to cursor
            }
            cursor += (if (horizontal) layer.width else layer.height) + gap
        }
        return result
    }

}
