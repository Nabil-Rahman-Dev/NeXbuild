package com.example.engine

enum class DiffLineType { CONTEXT, ADDED, REMOVED }

data class DiffLine(
    val type: DiffLineType,
    val oldLineNumber: Int?,
    val newLineNumber: Int?,
    val text: String
)

/**
 * Computes a clean line-by-line diff (LCS-based) for reviewing AI edits before approval.
 */
object DiffEngine {
    fun computeDiff(oldContent: String, newContent: String, maxLines: Int = 250): List<DiffLine> {
        val a = oldContent.lines()
        val b = newContent.lines()

        // Guard against very large files by falling back to compact prefix/suffix diff
        if (a.size > maxLines || b.size > maxLines) {
            val out = mutableListOf<DiffLine>()
            var lineIdx = 0
            val minSize = minOf(a.size, b.size)
            while (lineIdx < minSize) {
                if (a[lineIdx] == b[lineIdx]) {
                    out.add(DiffLine(DiffLineType.CONTEXT, lineIdx + 1, lineIdx + 1, a[lineIdx]))
                } else {
                    out.add(DiffLine(DiffLineType.REMOVED, lineIdx + 1, null, a[lineIdx]))
                    out.add(DiffLine(DiffLineType.ADDED, null, lineIdx + 1, b[lineIdx]))
                }
                lineIdx++
            }
            for (i in lineIdx until a.size) out.add(DiffLine(DiffLineType.REMOVED, i + 1, null, a[i]))
            for (i in lineIdx until b.size) out.add(DiffLine(DiffLineType.ADDED, null, i + 1, b[i]))
            return out
        }

        val m = a.size
        val n = b.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }

        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                a[i] == b[j] -> {
                    result.add(DiffLine(DiffLineType.CONTEXT, i + 1, j + 1, a[i]))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    result.add(DiffLine(DiffLineType.REMOVED, i + 1, null, a[i]))
                    i++
                }
                else -> {
                    result.add(DiffLine(DiffLineType.ADDED, null, j + 1, b[j]))
                    j++
                }
            }
        }
        while (i < m) {
            result.add(DiffLine(DiffLineType.REMOVED, i + 1, null, a[i]))
            i++
        }
        while (j < n) {
            result.add(DiffLine(DiffLineType.ADDED, null, j + 1, b[j]))
            j++
        }
        return result
    }
}
