package com.todomd.plugin

/**
 * Parses TODO.md content into TodoItem trees and serializes back.
 *
 * Format with priority:
 * ```
 * # TODO
 *
 * - [ ] [P1] Urgent task
 *       with more detail
 *   - [x] [P2] Sub-task done
 *   - [ ] Sub-task (defaults to P3)
 * - [x] [P3] Task two (done)
 * ```
 */
object TodoParser {

    private val TASK_REGEX = Regex("""^(\s*)- \[([ xX])]\s+(.+)$""")
    private val PRIORITY_REGEX = Regex("""^\[(P[123])]\s+(.+)$""")

    fun parse(content: String): MutableList<TodoItem> {
        val items = mutableListOf<TodoItem>()
        var currentParent: TodoItem? = null
        var lastItem: TodoItem? = null

        for (line in content.lines()) {
            val match = TASK_REGEX.matchEntire(line)
            if (match != null) {
                val indent = match.groupValues[1].length
                val done = match.groupValues[2].lowercase() == "x"
                var text = match.groupValues[3].trim()

                // Extract priority tag if present
                var priority = Priority.P3
                val prioMatch = PRIORITY_REGEX.matchEntire(text)
                if (prioMatch != null) {
                    priority = Priority.fromString(prioMatch.groupValues[1])
                    text = prioMatch.groupValues[2]
                }

                val item = TodoItem(
                    text = text,
                    done = done,
                    priority = priority,
                    indent = if (indent >= 2) 1 else 0
                )

                if (indent >= 2 && currentParent != null) {
                    currentParent.children.add(item)
                } else {
                    items.add(item)
                    currentParent = item
                }
                lastItem = item
            } else if (lastItem != null && line.isNotBlank()) {
                // Continuation line: append to the last item's text
                val trimmed = line.trim()
                if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                    lastItem.text = lastItem.text + "\n" + trimmed
                }
            }
        }
        return items
    }

    fun serialize(items: List<TodoItem>): String {
        val sb = StringBuilder()
        sb.appendLine("# TODO")
        sb.appendLine()
        for (item in items) {
            val check = if (item.done) "x" else " "
            val prio = "[${item.priority.label}] "
            val lines = item.text.lines()
            sb.appendLine("- [$check] $prio${lines.first()}")
            for (continuation in lines.drop(1)) {
                sb.appendLine("      $continuation")
            }
            for (child in item.children) {
                val childCheck = if (child.done) "x" else " "
                val childPrio = "[${child.priority.label}] "
                val childLines = child.text.lines()
                sb.appendLine("  - [$childCheck] $childPrio${childLines.first()}")
                for (continuation in childLines.drop(1)) {
                    sb.appendLine("        $continuation")
                }
            }
        }
        return sb.toString()
    }

    fun defaultContent(): String {
        return serialize(
            listOf(
                TodoItem(text = "My first task", done = false, priority = Priority.P3)
            )
        )
    }
}
