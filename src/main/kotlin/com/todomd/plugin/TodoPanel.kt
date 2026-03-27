package com.todomd.plugin

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.*
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.Messages
import com.intellij.ui.CheckboxTree
import com.intellij.ui.CheckedTreeNode
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.components.JBScrollPane
import org.jetbrains.plugins.terminal.TerminalToolWindowManager
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.*
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath

/**
 * Sentinel object placed as userObject in the "+ Add sub-task" virtual nodes.
 */
private const val ADD_SUBTASK_SENTINEL = "__add_subtask__"

/**
 * Main panel displayed in the tool window.
 * Shows a checkbox tree of tasks and sub-tasks from TODO.md.
 */
class TodoPanel(private val project: Project) : JPanel(BorderLayout()) {

    private val service = TodoService.getInstance(project)
    private val root = CheckedTreeNode("TODO.md")
    private val treeModel = DefaultTreeModel(root)
    private val tree: CheckboxTree

    init {
        tree = object : CheckboxTree(TodoCellRenderer(), root) {
            override fun onNodeStateChanged(node: CheckedTreeNode) {
                handleCheckToggle(node)
            }
        }
        tree.isRootVisible = false
        tree.showsRootHandles = true

        // Handle clicks: context menu on right-click, add-subtask on sentinel click
        tree.addMouseListener(object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) {
                if (e.isPopupTrigger) {
                    showContextMenu(e)
                }
            }
            override fun mouseReleased(e: MouseEvent) {
                if (e.isPopupTrigger) {
                    showContextMenu(e)
                }
            }
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 1 && !e.isPopupTrigger) {
                    val path = tree.getPathForLocation(e.x, e.y) ?: return
                    val node = path.lastPathComponent as? DefaultMutableTreeNode ?: return
                    if (node.userObject == ADD_SUBTASK_SENTINEL) {
                        val parentNode = node.parent as? CheckedTreeNode ?: return
                        addSubTaskTo(parentNode)
                    }
                }
            }
        })

        // Toolbar with Add Task and Refresh
        val toolbar = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            val addTaskBtn = JButton("+ Task")
            addTaskBtn.addActionListener { addTask() }
            val refreshBtn = JButton("Refresh")
            refreshBtn.addActionListener { reload() }
            add(addTaskBtn)
            add(Box.createHorizontalGlue())
            add(refreshBtn)
        }

        add(toolbar, BorderLayout.NORTH)
        add(JBScrollPane(tree), BorderLayout.CENTER)

        reload()
    }

    // ---- Data class for dialog result ----

    private data class TaskInput(val text: String, val priority: Priority)

    // ---- Multiline input dialog with priority ----

    private fun showTaskInput(
        title: String,
        label: String,
        initialText: String = "",
        initialPriority: Priority = Priority.P3
    ): TaskInput? {
        val dialog = object : DialogWrapper(project, true) {
            val textArea = JTextArea(initialText, 6, 40).apply {
                lineWrap = true
                wrapStyleWord = true
            }
            val priorityCombo = JComboBox(Priority.values()).apply {
                selectedItem = initialPriority
            }

            init {
                this.title = title
                init()
            }

            override fun createCenterPanel(): JComponent {
                val panel = JPanel(BorderLayout(0, 8))

                val prioPanel = JPanel().apply {
                    layout = BoxLayout(this, BoxLayout.X_AXIS)
                    add(JLabel("Priority: "))
                    add(priorityCombo)
                    add(Box.createHorizontalGlue())
                }
                panel.add(prioPanel, BorderLayout.NORTH)

                val textPanel = JPanel(BorderLayout(0, 4))
                textPanel.add(JLabel(label), BorderLayout.NORTH)
                val scrollPane = JBScrollPane(textArea)
                scrollPane.preferredSize = Dimension(400, 150)
                textPanel.add(scrollPane, BorderLayout.CENTER)
                panel.add(textPanel, BorderLayout.CENTER)

                return panel
            }

            override fun getPreferredFocusedComponent(): JComponent = textArea

            fun getInput(): TaskInput? {
                val text = textArea.text.trim()
                if (text.isBlank()) return null
                return TaskInput(text, priorityCombo.selectedItem as Priority)
            }
        }

        return if (dialog.showAndGet()) dialog.getInput() else null
    }

    // ---- Data loading / saving ----

    private fun reload() {
        val items = service.loadTasks()
        root.removeAllChildren()
        for (item in items) {
            val node = CheckedTreeNode(item)
            node.isChecked = item.done
            for (child in item.children) {
                val childNode = CheckedTreeNode(child)
                childNode.isChecked = child.done
                node.add(childNode)
            }
            // Add the "+ Add sub-task" sentinel node (plain node, no checkbox)
            val addNode = DefaultMutableTreeNode(ADD_SUBTASK_SENTINEL)
            node.add(addNode)

            root.add(node)
        }
        treeModel.reload()
        tree.model = treeModel
        expandAll()
    }

    private fun saveAll() {
        val items = mutableListOf<TodoItem>()
        for (i in 0 until root.childCount) {
            val node = root.getChildAt(i) as CheckedTreeNode
            val item = node.userObject as TodoItem
            item.done = node.isChecked
            item.children.clear()
            for (j in 0 until node.childCount) {
                val childNode = node.getChildAt(j)
                // Skip sentinel nodes (DefaultMutableTreeNode, not CheckedTreeNode)
                if (childNode !is CheckedTreeNode) continue
                val childItem = childNode.userObject as? TodoItem ?: continue
                childItem.done = childNode.isChecked
                item.children.add(childItem)
            }
            items.add(item)
        }
        service.saveTasks(items)
    }

    private fun expandAll() {
        var row = 0
        while (row < tree.rowCount) {
            tree.expandRow(row)
            row++
        }
    }

    // ---- Checkbox toggle ----

    private fun handleCheckToggle(node: CheckedTreeNode) {
        val obj = node.userObject
        if (obj is TodoItem) {
            obj.done = node.isChecked
        }
        saveAll()
    }

    // ---- Add task / sub-task ----

    private fun addTask() {
        val input = showTaskInput("Add Task", "Task description:") ?: return
        val item = TodoItem(text = input.text, priority = input.priority)
        val node = CheckedTreeNode(item)
        node.isChecked = false
        // Add sentinel for the new task too
        val addNode = DefaultMutableTreeNode(ADD_SUBTASK_SENTINEL)
        node.add(addNode)
        root.add(node)
        treeModel.reload()
        expandAll()
        saveAll()
    }

    private fun addSubTaskTo(parentNode: CheckedTreeNode) {
        val input = showTaskInput("Add Sub-task", "Sub-task description:") ?: return
        val childItem = TodoItem(text = input.text, priority = input.priority, indent = 1)
        val childNode = CheckedTreeNode(childItem)
        childNode.isChecked = false
        // Insert before the sentinel (last child)
        val sentinelIndex = parentNode.childCount - 1
        if (sentinelIndex >= 0) {
            parentNode.insert(childNode, sentinelIndex)
        } else {
            parentNode.add(childNode)
        }
        treeModel.reload()
        expandAll()
        saveAll()
    }

    // ---- Context menu (IntelliJ ActionGroup for proper hover) ----

    private fun showContextMenu(e: MouseEvent) {
        val path: TreePath = tree.getPathForLocation(e.x, e.y) ?: return
        tree.selectionPath = path
        val node = path.lastPathComponent as? DefaultMutableTreeNode ?: return
        val obj = node.userObject

        // No context menu for sentinel nodes
        if (obj == ADD_SUBTASK_SENTINEL) return
        if (obj !is TodoItem) return
        // Need a CheckedTreeNode for tree operations
        val checkedNode = node as? CheckedTreeNode ?: return

        val group = DefaultActionGroup()

        // Edit
        group.add(object : AnAction("Edit", "Edit this task", AllIcons.Actions.Edit) {
            override fun actionPerformed(e: AnActionEvent) {
                val input = showTaskInput("Edit Task", "Edit task:", obj.text, obj.priority)
                    ?: return
                obj.text = input.text
                obj.priority = input.priority
                treeModel.nodeChanged(checkedNode)
                saveAll()
            }
        })

        // Delete
        group.add(object : AnAction("Delete", "Delete this task", AllIcons.Actions.GC) {
            override fun actionPerformed(e: AnActionEvent) {
                val confirm = Messages.showYesNoDialog(
                    project,
                    "Delete \"${obj.text.lines().first()}\"?",
                    "Delete Task",
                    Messages.getQuestionIcon()
                )
                if (confirm == Messages.YES) {
                    val parent = checkedNode.parent as? CheckedTreeNode ?: return
                    parent.remove(checkedNode)
                    treeModel.reload()
                    expandAll()
                    saveAll()
                }
            }
        })

        // Add sub-task (only for top-level tasks)
        if (checkedNode.parent == root) {
            group.addSeparator()
            group.add(object : AnAction("Add Sub-task", "Add a sub-task", AllIcons.General.Add) {
                override fun actionPerformed(e: AnActionEvent) {
                    addSubTaskTo(checkedNode)
                }
            })
        }

        // Plan with OpenCode
        group.addSeparator()
        group.add(object : AnAction("Plan with OpenCode", "Plan this task with OpenCode", AllIcons.Actions.Execute) {
            override fun actionPerformed(e: AnActionEvent) {
                planWithOpenCode(obj)
            }
        })

        // Show the popup using IntelliJ's action system (gives native hover highlighting)
        val popupMenu = ActionManager.getInstance().createActionPopupMenu("TodoTreePopup", group)
        popupMenu.component.show(tree, e.x, e.y)
    }

    // ---- OpenCode terminal integration ----

    private fun planWithOpenCode(item: TodoItem) {
        ApplicationManager.getApplication().invokeLater {
            val workingDir = project.basePath ?: return@invokeLater
            val terminalManager = TerminalToolWindowManager.getInstance(project)

            val description = buildString {
                append("[${item.priority.label}] ${item.text}")
                for (child in item.children) {
                    val status = if (child.done) "x" else " "
                    append("\n  - [$status] [${child.priority.label}] ${child.text}")
                }
            }

            // Escape for shell: replace newlines with literal \n for the typed message
            val singleLine = description.replace("\n", "\\n")
            val escaped = singleLine.replace("'", "'\\''")

            val tabName = "OpenCode: ${item.text.lines().first().take(30)}"

            try {
                @Suppress("DEPRECATION")
                val widget = terminalManager.createLocalShellWidget(workingDir, tabName, true)

                // Step 1: Launch opencode TUI
                ApplicationManager.getApplication().executeOnPooledThread {
                    Thread.sleep(500)
                    ApplicationManager.getApplication().invokeLater {
                        try {
                            widget.executeCommand("opencode")
                        } catch (_: java.io.IOException) {}
                    }
                    // Step 2: Wait for TUI to load, then type the /plan message
                    Thread.sleep(3000)
                    ApplicationManager.getApplication().invokeLater {
                        try {
                            widget.executeCommand("/plan ${escaped}")
                        } catch (_: java.io.IOException) {}
                    }
                }
            } catch (e: Exception) {
                Messages.showErrorDialog(
                    project,
                    "Failed to open terminal: ${e.message}",
                    "OpenCode Error"
                )
            }
        }
    }

    // ---- Cell renderer ----

    private class TodoCellRenderer : CheckboxTree.CheckboxTreeCellRenderer() {
        override fun customizeRenderer(
            tree: JTree?,
            value: Any?,
            selected: Boolean,
            expanded: Boolean,
            leaf: Boolean,
            row: Int,
            hasFocus: Boolean
        ) {
            val node = value as? DefaultMutableTreeNode ?: return
            val obj = node.userObject

            // Sentinel "+ Add sub-task" node
            if (obj == ADD_SUBTASK_SENTINEL) {
                textRenderer.setIcon(AllIcons.General.Add)
                textRenderer.append("Add sub-task...", SimpleTextAttributes.GRAYED_ATTRIBUTES)
                return
            }

            if (obj is TodoItem) {
                // Priority badge
                val badgeColor = when (obj.priority) {
                    Priority.P1 -> Color(0xE5, 0x39, 0x35)
                    Priority.P2 -> Color(0xFB, 0x8C, 0x00)
                    Priority.P3 -> Color(0x43, 0xA0, 0x47)
                }
                textRenderer.append(
                    " ${obj.priority.label} ",
                    SimpleTextAttributes(SimpleTextAttributes.STYLE_BOLD, badgeColor)
                )
                textRenderer.append(" ", SimpleTextAttributes.REGULAR_ATTRIBUTES)

                // Task text
                val firstLine = obj.text.lines().first()
                val hasMore = obj.text.lines().size > 1
                if (obj.done) {
                    textRenderer.append(
                        firstLine,
                        SimpleTextAttributes(
                            SimpleTextAttributes.STYLE_STRIKEOUT,
                            com.intellij.util.ui.UIUtil.getLabelDisabledForeground()
                        )
                    )
                } else {
                    textRenderer.append(firstLine, SimpleTextAttributes.REGULAR_ATTRIBUTES)
                }
                if (hasMore) {
                    textRenderer.append(" ...", SimpleTextAttributes.GRAYED_ATTRIBUTES)
                }
            } else {
                textRenderer.append(obj?.toString() ?: "", SimpleTextAttributes.REGULAR_ATTRIBUTES)
            }
        }
    }
}
