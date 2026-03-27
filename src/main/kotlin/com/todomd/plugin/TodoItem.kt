package com.todomd.plugin

/**
 * Priority levels for tasks.
 */
enum class Priority(val label: String) {
    P1("P1"),
    P2("P2"),
    P3("P3");

    companion object {
        fun fromString(s: String): Priority = when (s.uppercase()) {
            "P1" -> P1
            "P2" -> P2
            else -> P3
        }
    }
}

/**
 * Represents a single task (or sub-task) in the TODO.md file.
 */
data class TodoItem(
    var text: String,
    var done: Boolean = false,
    var priority: Priority = Priority.P3,
    val children: MutableList<TodoItem> = mutableListOf(),
    var indent: Int = 0 // 0 = top-level task, 1 = sub-task
)
