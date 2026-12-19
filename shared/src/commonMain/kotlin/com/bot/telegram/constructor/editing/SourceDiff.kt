package com.bot.telegram.constructor.editing

object SourceDiff {
    private fun splitLinesPreserveContent(text: String): List<String> =
        if (text.isEmpty()) emptyList() else text.split("\n")

    fun buildUnifiedDiff(filePath: String, oldText: String, newText: String): String {
        val a = splitLinesPreserveContent(oldText)
        val b = splitLinesPreserveContent(newText)
        val sb = StringBuilder()
        sb.appendLine("--- a/$filePath")
        sb.appendLine("+++ b/$filePath")
        val maxLen = maxOf(a.size, b.size)
        var firstDiff = -1
        var lastDiff = -1
        for (i in 0 until maxLen) {
            if (a.getOrNull(i) != b.getOrNull(i)) {
                if (firstDiff == -1) firstDiff = i
                lastDiff = i
            }
        }
        if (firstDiff == -1) return sb.toString()
        val ctxStart = (firstDiff - 2).coerceAtLeast(0)
        val ctxEndA = (lastDiff + 2).coerceAtMost(a.size - 1)
        val ctxEndB = (lastDiff + 2).coerceAtMost(b.size - 1)
        sb.appendLine("@@ -${ctxStart + 1},${(ctxEndA - ctxStart + 1).coerceAtLeast(0)} +${ctxStart + 1},${(ctxEndB - ctxStart + 1).coerceAtLeast(0)} @@")
        for (i in ctxStart..maxOf(ctxEndA, ctxEndB)) {
            val la = a.getOrNull(i)
            val lb = b.getOrNull(i)
            when {
                la == lb && la != null -> sb.appendLine(" $la")
                else -> {
                    if (la != null && i <= ctxEndA) sb.appendLine("-$la")
                    if (lb != null && i <= ctxEndB) sb.appendLine("+$lb")
                }
            }
        }
        return sb.toString()
    }

}
