package Calendar;

import java.awt.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import javax.swing.*;

// Lets the user tick whole days or single events, used for both exporting and importing .ics files
public final class SelectionDialog {

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    public static final class Item {
        final LocalDateTime dateTime;
        final String title;
        final String detail; // shown after the title, may be null
        final Object source; // the Task or Ics.Event this item stands for
        boolean selected;

        public Item(LocalDateTime dateTime, String title, String detail, Object source, boolean selected) {
            this.dateTime = dateTime;
            this.title = title;
            this.detail = detail;
            this.source = source;
            this.selected = selected;
        }
    }

    // A one-click shortcut such as "Only this month"
    public static final class QuickPick {
        final String label;
        final Predicate<Item> filter;

        public QuickPick(String label, Predicate<Item> filter) {
            this.label = label;
            this.filter = filter;
        }
    }

    private final List<Item> items;
    private final List<DayGroup> groups = new ArrayList<>();
    private final JDialog dialog;
    private final JLabel countLabel = new JLabel();
    private final JButton actionButton;
    private final String verb;
    private boolean confirmed;

    // Returns the ticked items, or null if the user cancelled
    public static List<Object> show(JFrame owner, String windowTitle, String heading, String verb,
                                    List<Item> items, List<QuickPick> picks) {
        SelectionDialog selection = new SelectionDialog(owner, windowTitle, heading, verb, items, picks);
        selection.dialog.setVisible(true); // blocks until closed
        if (!selection.confirmed) return null;
        List<Object> chosen = new ArrayList<>();
        for (Item item : items) if (item.selected) chosen.add(item.source);
        return chosen;
    }

    private SelectionDialog(JFrame owner, String windowTitle, String heading, String verb,
                            List<Item> items, List<QuickPick> picks) {
        this.items = items;
        this.verb = verb;
        dialog = new JDialog(owner, windowTitle, true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(20, 20, 16, 20));
        content.setBackground(Theme.background());

        // ---- Heading and one-click shortcuts ----
        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setOpaque(false);
        JLabel title = Theme.paint(new JLabel(heading));
        title.setFont(Theme.font(Font.BOLD, 18));
        JLabel hint = new JLabel("Tick the days or events you want. Ticking a day ticks all of its events.");
        hint.setFont(Theme.font(Font.PLAIN, 13));
        hint.setForeground(Color.GRAY);
        JPanel quick = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        quick.setOpaque(false);
        quick.add(quickButton("Everything", item -> true));
        quick.add(quickButton("Nothing", item -> false));
        for (QuickPick pick : picks) quick.add(quickButton(pick.label, pick.filter));
        for (JComponent c : new JComponent[] {title, hint, quick}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        top.add(title);
        top.add(Box.createVerticalStrut(4));
        top.add(hint);
        top.add(Box.createVerticalStrut(12));
        top.add(quick);

        // ---- Days with their events ----
        JPanel list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBackground(Theme.background());
        Map<LocalDate, List<Item>> byDay = new LinkedHashMap<>();
        for (Item item : items) byDay.computeIfAbsent(item.dateTime.toLocalDate(), d -> new ArrayList<>()).add(item);
        byDay.forEach((day, dayItems) -> {
            DayGroup group = new DayGroup(day, dayItems);
            groups.add(group);
            list.add(group.panel);
        });
        JPanel holder = new JPanel(new BorderLayout());
        holder.setBackground(Theme.background());
        holder.add(list, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(holder);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.border()));
        scroll.getViewport().setBackground(Theme.background());
        scroll.getVerticalScrollBar().setUnitIncrement(16);

        // ---- Count and buttons ----
        Font buttonFont = Theme.font(Font.BOLD, 14);
        actionButton = Theme.button(verb, Theme.GREEN, Color.WHITE, buttonFont);
        actionButton.addActionListener(e -> {
            confirmed = true;
            dialog.dispose();
        });
        JButton cancel = Theme.button("Cancel", Theme.neutralButton(), Theme.text(), buttonFont);
        cancel.addActionListener(e -> dialog.dispose());
        countLabel.setFont(Theme.font(Font.PLAIN, 14));
        countLabel.setForeground(Theme.text());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        buttons.setOpaque(false);
        buttons.add(cancel);
        buttons.add(actionButton);
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        bottom.add(countLabel, BorderLayout.WEST);
        bottom.add(buttons, BorderLayout.EAST);

        content.add(top, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        content.add(bottom, BorderLayout.SOUTH);

        dialog.setContentPane(content);
        dialog.getRootPane().setDefaultButton(actionButton);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setSize(680, 580);
        dialog.setLocationRelativeTo(owner);
        updateCount();
    }

    private JButton quickButton(String label, Predicate<Item> filter) {
        JButton button = Theme.button(label, Theme.neutralButton(), Theme.text(), Theme.font(Font.PLAIN, 13));
        button.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        button.addActionListener(e -> {
            for (Item item : items) item.selected = filter.test(item);
            groups.forEach(DayGroup::sync);
            updateCount();
        });
        return button;
    }

    private void updateCount() {
        int selected = 0;
        for (Item item : items) if (item.selected) selected++;
        countLabel.setText(selected + " of " + items.size() + " event" + (items.size() == 1 ? "" : "s") + " selected");
        actionButton.setText(verb + " " + selected + " event" + (selected == 1 ? "" : "s"));
        actionButton.setEnabled(selected > 0);
        actionButton.setBackground(selected > 0 ? Theme.GREEN : Theme.neutralButton());
    }

    private static JCheckBox checkBox(String text, Font font) {
        JCheckBox box = new JCheckBox(text);
        box.setFont(font);
        box.setOpaque(false);
        box.setForeground(Theme.text());
        box.setFocusPainted(false);
        box.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return box;
    }

    // One day's checkbox and the checkboxes of its events
    private final class DayGroup {
        final LocalDate day;
        final List<Item> dayItems;
        final List<JCheckBox> boxes = new ArrayList<>();
        final JCheckBox dayBox;
        final JPanel panel = new JPanel();

        DayGroup(LocalDate day, List<Item> dayItems) {
            this.day = day;
            this.dayItems = dayItems;
            panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
            panel.setOpaque(false);
            panel.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));

            dayBox = checkBox("", Theme.font(Font.BOLD, 15));
            dayBox.addActionListener(e -> {
                for (Item item : dayItems) item.selected = dayBox.isSelected();
                sync();
                updateCount();
            });
            panel.add(dayBox);

            Font font = Theme.font(Font.PLAIN, 14);
            for (Item item : dayItems) {
                String text = item.dateTime.format(TIME_FORMAT) + "   " + item.title;
                if (item.detail != null && !item.detail.isEmpty()) text += "   (" + item.detail + ")";
                JCheckBox box = checkBox(text, font);
                box.setBorder(BorderFactory.createEmptyBorder(1, 26, 1, 0));
                box.addActionListener(e -> {
                    item.selected = box.isSelected();
                    sync();
                    updateCount();
                });
                boxes.add(box);
                panel.add(box);
            }
            sync();
        }

        // A day is ticked when all of its events are; its label shows how many are chosen
        void sync() {
            int selected = 0;
            for (int i = 0; i < dayItems.size(); i++) {
                boxes.get(i).setSelected(dayItems.get(i).selected);
                if (dayItems.get(i).selected) selected++;
            }
            dayBox.setSelected(selected == dayItems.size());
            dayBox.setText(day.format(DAY_FORMAT) + "   (" + selected + " of " + dayItems.size() + ")");
        }
    }
}
