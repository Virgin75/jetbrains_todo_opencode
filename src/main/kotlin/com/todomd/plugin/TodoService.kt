package com.todomd.plugin

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Project-level service that manages reading/writing TODO.md at the project root.
 */
@Service(Service.Level.PROJECT)
class TodoService(private val project: Project) {

    private var listeners = mutableListOf<() -> Unit>()

    fun addChangeListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    private fun notifyListeners() {
        listeners.forEach { it() }
    }

    /**
     * Returns the path to TODO.md at the project base directory.
     */
    private fun getTodoFile(): File {
        val basePath = project.basePath ?: throw IllegalStateException("Project has no base path")
        return File(basePath, "TODO.md")
    }

    /**
     * Ensures TODO.md exists. Creates with default content if missing.
     */
    fun ensureFileExists(): File {
        val file = getTodoFile()
        if (!file.exists()) {
            file.writeText(TodoParser.defaultContent(), StandardCharsets.UTF_8)
            refreshVfs(file)
        }
        return file
    }

    /**
     * Reads and parses all tasks from TODO.md.
     */
    fun loadTasks(): MutableList<TodoItem> {
        val file = ensureFileExists()
        val content = file.readText(StandardCharsets.UTF_8)
        return TodoParser.parse(content)
    }

    /**
     * Serializes tasks and writes back to TODO.md.
     */
    fun saveTasks(items: List<TodoItem>) {
        val file = ensureFileExists()
        file.writeText(TodoParser.serialize(items), StandardCharsets.UTF_8)
        refreshVfs(file)
        notifyListeners()
    }

    private fun refreshVfs(file: File) {
        ApplicationManager.getApplication().invokeLater {
            LocalFileSystem.getInstance().refreshAndFindFileByIoFile(file)
        }
    }

    companion object {
        fun getInstance(project: Project): TodoService {
            return project.getService(TodoService::class.java)
        }
    }
}
