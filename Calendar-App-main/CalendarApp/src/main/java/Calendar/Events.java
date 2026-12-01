package Calendar;

import java.awt.*;
import java.time.LocalDate;
import java.util.List;
import javax.swing.*;

public class Events extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final Font TASK_FONT = Theme.font(Font.PLAIN, 16);
    private static final Font ICON_FONT = Theme.font(Font.BOLD, 16);

    public Events(App app) {
        LocalDate currentDate = app.getSelectedDay();
        TaskManager taskManager = app.getTaskManager();

        setLayout(new BorderLayout());
        setBackground(Theme.background());

        // ---- Header: title and Add Task, with a toolbar row underneath ----
        JLabel titleLabel = Theme.paint(new JLabel("Tasks for " + currentDate));
        titleLabel.setFont(Theme.font(Font.BOLD, 20));

        JPanel leftPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        leftPanel.setOpaque(false);
        leftPanel.add(titleLabel);

        // Add Task button (green)
        JButton addButton = Theme.button("+ Add Task", Theme.GREEN, Color.WHITE, Theme.font(Font.BOLD, 14));
        addButton.addActionListener(e -> new TaskEditor(new Task(currentDate), app));

        JPanel rightPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 5));
        rightPanel.setOpaque(false);
        rightPanel.add(addButton);

        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);
        titleRow.add(leftPanel, BorderLayout.WEST);
        titleRow.add(rightPanel, BorderLayout.EAST);

        Font toolFont = Theme.font(Font.BOLD, 13);

        // Import / Export .ics files (Google Calendar, Apple Calendar, Outlook...)
        JButton importButton = Theme.button("Import .ics", Theme.neutralButton(), Theme.text(), toolFont);
        importButton.setToolTipText("Add events from a calendar file. Tip: you can also drag a .ics file onto this window.");
        importButton.addActionListener(e -> IcsTransfer.importTasks(app));
        JButton exportButton = Theme.button("Export .ics", Theme.neutralButton(), Theme.text(), toolFont);
        exportButton.setToolTipText("Save some or all of your tasks as a calendar file");
        exportButton.addActionListener(e -> IcsTransfer.exportTasks(app));

        // Light / Dark mode toggle
        JButton themeButton = Theme.button(Theme.isDark() ? "Light Mode" : "Dark Mode",
                Theme.neutralButton(), Theme.text(), toolFont);
        themeButton.setToolTipText("Switch between Light Mode and Dark Mode");
        themeButton.addActionListener(e -> app.toggleDarkMode());

        JPanel fileTools = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        fileTools.setOpaque(false);
        fileTools.add(importButton);
        fileTools.add(exportButton);
        JPanel viewTools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        viewTools.setOpaque(false);
        viewTools.add(themeButton);

        JPanel toolRow = new JPanel(new BorderLayout());
        toolRow.setOpaque(false);
        toolRow.add(fileTools, BorderLayout.WEST);
        toolRow.add(viewTools, BorderLayout.EAST);

        JPanel headerPanel = new JPanel(new BorderLayout(0, 6));
        headerPanel.setOpaque(false);
        headerPanel.setBorder(BorderFactory.createEmptyBorder(10, 5, 10, 5));
        headerPanel.add(titleRow, BorderLayout.NORTH);
        headerPanel.add(toolRow, BorderLayout.SOUTH);

        // ---- Tasks list ----
        JPanel tasksPanel = new JPanel();
        tasksPanel.setLayout(new BoxLayout(tasksPanel, BoxLayout.Y_AXIS));
        tasksPanel.setBackground(Theme.background());

        List<Task> tasks = taskManager.getTasksForDate(currentDate);
        if (tasks.isEmpty()) {
            JLabel emptyLabel = new JLabel("No tasks for this date.");
            emptyLabel.setFont(TASK_FONT);
            emptyLabel.setForeground(Theme.TEAL);
            emptyLabel.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
            tasksPanel.add(emptyLabel);
        } else {
            String editIcon = Theme.glyph(ICON_FONT, "✎", "Edit");
            String deleteIcon = Theme.glyph(ICON_FONT, "×", "X");
            for (Task task : tasks) {
                tasksPanel.add(taskRow(task, app, editIcon, deleteIcon));
            }
        }

        // Keep rows at the top instead of stretching to fill the panel
        JPanel listHolder = new JPanel(new BorderLayout());
        listHolder.setBackground(Theme.background());
        listHolder.add(tasksPanel, BorderLayout.NORTH);

        JScrollPane scrollPane = new JScrollPane(listHolder);
        scrollPane.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.border()));
        scrollPane.getViewport().setBackground(Theme.background());
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);

        add(headerPanel, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
    }

    private static JPanel taskRow(Task task, App app, String editIcon, String deleteIcon) {
        JPanel row = new JPanel(new BorderLayout());
        row.setBackground(Theme.background());
        row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.border()),
                BorderFactory.createEmptyBorder(4, 10, 4, 4)));

        JLabel taskLabel = new JLabel(task.toString());
        taskLabel.setFont(TASK_FONT);
        taskLabel.setForeground(Theme.TEAL);
        if (task.getDescription() != null && !task.getDescription().isEmpty()) {
            taskLabel.setToolTipText(task.getDescription());
        }

        JButton editButton = Theme.button(editIcon, null, Theme.GREEN, ICON_FONT);
        editButton.setToolTipText("Edit task");
        editButton.addActionListener(e -> new TaskEditor(task, app));

        JButton deleteButton = Theme.button(deleteIcon, null, Theme.GREEN, ICON_FONT);
        deleteButton.setToolTipText("Delete task");
        deleteButton.addActionListener(e -> {
            app.getTaskManager().removeTask(task);
            app.refresh(); // also updates the calendar highlight
        });

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttonPanel.setOpaque(false);
        buttonPanel.add(editButton);
        buttonPanel.add(deleteButton);

        row.add(taskLabel, BorderLayout.CENTER);
        row.add(buttonPanel, BorderLayout.EAST);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        return row;
    }
}
