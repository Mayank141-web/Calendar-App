package Calendar;

import java.awt.*;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

// After an update, tells the user what changed and what it means for them.
// The notes live in whats-new.txt inside the app, so this works offline. Every release must add a section
// for its version (the release build checks), so this keeps working for 2.3 onwards.
public final class WhatsNew {

    // Versions before 2.3 didn't record which version last ran
    private static final String FIRST_TRACKED = "2.2";

    private WhatsNew() {}

    // Shows the window if this version is newer than the one that ran last. Blocks until it's closed.
    public static void showIfUpdated(App app) {
        String current = Updater.currentVersion();
        if (current == null) return; // running from an IDE
        TaskManager taskManager = app.getTaskManager();
        String last = taskManager.getLastSeenVersion();
        if (current.equals(last)) return;
        taskManager.setLastSeenVersion(current);

        // No record: either a brand-new install (no calendar file yet) or an update from 2.2 or earlier
        String from = last != null ? last : (taskManager.wasLoadedFromFile() ? FIRST_TRACKED : null);
        if (from == null || Updater.compare(current, from) <= 0) return;

        List<Section> sections = new ArrayList<>();
        for (Section section : load()) {
            if (Updater.compare(section.version, from) > 0 && Updater.compare(section.version, current) <= 0) {
                sections.add(section);
            }
        }
        if (!sections.isEmpty()) show(app.getFrame(), current, sections);
    }

    static final class Section {
        final String version;
        final List<String[]> changes = new ArrayList<>(); // {what changed, how it affects you}

        Section(String version) {
            this.version = version;
        }
    }

    // whats-new.txt: "= <version>" starts a section (newest first), "- What changed | How it affects you" adds a change
    static List<Section> load() {
        List<Section> sections = new ArrayList<>();
        try (InputStream in = WhatsNew.class.getResourceAsStream("/whats-new.txt")) {
            if (in == null) return sections;
            Section current = null;
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                line = line.trim();
                if (line.startsWith("= ")) {
                    current = new Section(line.substring(2).trim());
                    sections.add(current);
                } else if (line.startsWith("- ") && current != null) {
                    String[] parts = line.substring(2).split("\\|", 2);
                    current.changes.add(new String[] {parts[0].trim(), parts.length > 1 ? parts[1].trim() : ""});
                }
            }
        } catch (IOException e) {
            System.err.println("Couldn't read the update notes: " + e.getMessage());
        }
        return sections;
    }

    private static void show(JFrame owner, String version, List<Section> sections) {
        JDialog dialog = new JDialog(owner, "What's new in MyCalendar " + version, true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(0, 14));
        content.setBorder(BorderFactory.createEmptyBorder(22, 24, 18, 24));
        content.setBackground(Theme.background());

        JLabel title = Theme.paint(new JLabel("MyCalendar has been updated to " + version));
        title.setFont(Theme.font(Font.BOLD, 20));
        JLabel subtitle = new JLabel("Here's what changed, and what it means for you. Your calendar is just as you left it.");
        subtitle.setFont(Theme.font(Font.PLAIN, 13));
        subtitle.setForeground(Color.GRAY);
        JPanel top = new JPanel(new GridLayout(2, 1, 0, 4));
        top.setOpaque(false);
        top.add(title);
        top.add(subtitle);

        JPanel list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBackground(Theme.background());
        for (Section section : sections) {
            if (sections.size() > 1) {
                JLabel heading = new JLabel("Version " + section.version);
                heading.setFont(Theme.font(Font.BOLD, 15));
                heading.setForeground(Theme.GREEN);
                heading.setBorder(BorderFactory.createEmptyBorder(8, 0, 4, 0));
                list.add(heading);
            }
            for (String[] change : section.changes) list.add(changeRow(change[0], change[1]));
        }
        JPanel holder = new JPanel(new BorderLayout());
        holder.setBackground(Theme.background());
        holder.add(list, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(holder);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(Theme.background());
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);

        JButton ok = Theme.button("Got it", Theme.GREEN, Color.WHITE, Theme.font(Font.BOLD, 14));
        ok.addActionListener(e -> dialog.dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        buttons.setOpaque(false);
        buttons.add(ok);

        content.add(top, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.getRootPane().setDefaultButton(ok);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setSize(620, Math.min(560, 190 + sections.stream().mapToInt(s -> s.changes.size()).sum() * 78));
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    // A change in bold, with how it affects the user underneath (Swing scales CSS px by about 1.33)
    private static JComponent changeRow(String what, String effect) {
        String text = "<html><div style='width:380px'><b>" + escape(what) + "</b>"
                + (effect.isEmpty() ? "" : "<br><span style='color:" + hex(Theme.text(), 0.7) + "'>" + escape(effect) + "</span>")
                + "</div></html>";
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.PLAIN, 14));
        label.setForeground(Theme.text());
        label.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 3, 0, 0, Theme.TEAL),
                BorderFactory.createEmptyBorder(4, 10, 4, 0)));
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(4, 0, 6, 0));
        row.add(label, BorderLayout.CENTER);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        return row;
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // The text colour blended toward the background, for the secondary line
    private static String hex(Color c, double strength) {
        Color bg = Theme.background();
        int r = (int) (c.getRed() * strength + bg.getRed() * (1 - strength));
        int g = (int) (c.getGreen() * strength + bg.getGreen() * (1 - strength));
        int b = (int) (c.getBlue() * strength + bg.getBlue() * (1 - strength));
        return String.format("#%02x%02x%02x", r, g, b);
    }
}
