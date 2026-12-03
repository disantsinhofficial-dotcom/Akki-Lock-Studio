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
            val horizontal = first.groupOrientation.equals("HORIZONTAL", ignoreCase = true)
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
}
