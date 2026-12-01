package Calendar;

import java.awt.Desktop;
import java.awt.FileDialog;
import java.awt.datatransfer.DataFlavor;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.prefs.Preferences;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.filechooser.FileNameExtensionFilter;

// The Export and Import buttons: pick what to move, then save or read a .ics file
public final class IcsTransfer {

    private static final String DIR_PREF = "ics_folder";
    private static final boolean MAC = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("d MMMM yyyy");
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy");

    private IcsTransfer() {}

    // ---- Export ----

    public static void exportTasks(App app) {
        JFrame frame = app.getFrame();
        List<Task> tasks = app.getTaskManager().getAllTasksSorted();
        if (tasks.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "There are no tasks to export yet.", "Export", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        List<SelectionDialog.Item> items = new ArrayList<>();
        for (Task task : tasks) {
            items.add(new SelectionDialog.Item(task.getDateTime(), task.getTitle(), task.getDescription(), task, true));
        }
        LocalDate day = app.getSelectedDay();
        YearMonth month = YearMonth.from(day);
        List<SelectionDialog.QuickPick> picks = new ArrayList<>();
        if (app.getTaskManager().hasTasksForDate(day)) {
            picks.add(new SelectionDialog.QuickPick("Only " + day.format(DAY_FORMAT),
                    item -> item.dateTime.toLocalDate().equals(day)));
        }
        picks.add(new SelectionDialog.QuickPick("Only " + month.format(MONTH_FORMAT),
                item -> YearMonth.from(item.dateTime).equals(month)));

        List<Object> chosen = SelectionDialog.show(frame, "Export to .ics", "Choose what to export", "Export", items, picks);
        if (chosen == null) return;

        File file = chooseFile(frame, true, suggestedName(chosen));
        if (file == null) return;

        List<Task> selected = new ArrayList<>();
        for (Object o : chosen) selected.add((Task) o);
        try {
            Files.write(file.toPath(), Ics.write(selected).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            JOptionPane.showMessageDialog(frame, "Couldn't save the file:\n" + e.getMessage(), "Export failed", JOptionPane.ERROR_MESSAGE);
            return;
        }
        app.getTaskManager().saveData(); // keeps the UIDs given to newly exported tasks

        String message = "Exported " + plural(selected.size()) + " to " + file.getName() + ".\n"
                + "You can open this file in Google Calendar, Apple Calendar, Outlook or another copy of MyCalendar.";
        Object[] options = {"OK", "Show file"};
        int choice = JOptionPane.showOptionDialog(frame, message, "Export complete", JOptionPane.DEFAULT_OPTION,
                JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
        if (choice == 1) showInFolder(file);
    }

    private static String suggestedName(List<Object> chosen) {
        LocalDate first = ((Task) chosen.get(0)).getDate();
        boolean oneDay = chosen.stream().allMatch(o -> ((Task) o).getDate().equals(first));
        return oneDay ? "MyCalendar " + first + ".ics" : "MyCalendar.ics";
    }

    // ---- Import ----

    public static void importTasks(App app) {
        File file = chooseFile(app.getFrame(), false, null);
        if (file != null) importFile(app, file);
    }

    // Also used when a .ics file is dropped onto the window
    public static void importFile(App app, File file) {
        JFrame frame = app.getFrame();
        List<Ics.Event> events;
        try {
            events = Ics.read(readText(file));
        } catch (IOException e) {
            JOptionPane.showMessageDialog(frame, "Couldn't read " + file.getName() + ":\n" + e.getMessage(),
                    "Import failed", JOptionPane.ERROR_MESSAGE);
            return;
        } catch (IllegalArgumentException e) {
            JOptionPane.showMessageDialog(frame, file.getName() + ": " + e.getMessage(),
                    "Import failed", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (events.isEmpty()) {
            JOptionPane.showMessageDialog(frame, file.getName() + " doesn't contain any events.", "Import", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        events.sort((a, b) -> a.start.compareTo(b.start));

        // Events already in the calendar (same ID, or same title and time) start unticked
        Set<String> uids = new HashSet<>();
        Set<String> keys = new HashSet<>();
        for (Task task : app.getTaskManager().getAllTasksSorted()) {
            if (task.getUid() != null) uids.add(task.getUid());
            keys.add(task.getTitle() + "|" + task.getDateTime());
        }
        List<SelectionDialog.Item> items = new ArrayList<>();
        int duplicates = 0;
        for (Ics.Event event : events) {
            boolean duplicate = (event.uid != null && uids.contains(event.uid)) || keys.contains(event.title + "|" + event.start);
            if (duplicate) duplicates++;
            String detail = duplicate ? "already in your calendar" : event.note;
            items.add(new SelectionDialog.Item(event.start, event.title, detail, event, !duplicate));
        }
        List<SelectionDialog.QuickPick> picks = new ArrayList<>();
        if (duplicates > 0) {
            picks.add(new SelectionDialog.QuickPick("Only new events", item -> !"already in your calendar".equals(item.detail)));
        }

        String heading = "Choose what to import from " + file.getName();
        List<Object> chosen = SelectionDialog.show(frame, "Import from .ics", heading, "Import", items, picks);
        if (chosen == null) return;

        List<Task> tasks = new ArrayList<>();
        for (Object o : chosen) {
            Ics.Event event = (Ics.Event) o;
            Task task = new Task(event.start.toLocalDate());
            task.setTitle(event.title);
            task.setDescription(event.description);
            task.setDateTime(event.start);
            task.setUid(event.uid);
            tasks.add(task);
        }
        app.getTaskManager().addTasks(tasks);
        app.selectDay(tasks.get(0).getDate()); // jump to the first imported day so the user sees them
        JOptionPane.showMessageDialog(frame, "Imported " + plural(tasks.size()) + ". Days with tasks are highlighted in teal.",
                "Import complete", JOptionPane.INFORMATION_MESSAGE);
    }

    // Calendar apps write UTF-8, but older files may use Latin-1
    private static String readText(File file) throws IOException {
        byte[] bytes = Files.readAllBytes(file.toPath());
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            text = new String(bytes, StandardCharsets.ISO_8859_1);
        }
        return text.startsWith("﻿") ? text.substring(1) : text;
    }

    // Dropping a .ics file anywhere on the window starts an import
    public static void installDropTarget(App app) {
        app.getFrame().setTransferHandler(new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport support) {
                return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor) || support.isDataFlavorSupported(URI_LIST);
            }

            @Override
            public boolean importData(TransferSupport support) {
                File file = droppedFile(support);
                if (file == null) return false;
                SwingUtilities.invokeLater(() -> {
                    if (file.getName().toLowerCase(Locale.ROOT).endsWith(".ics")) importFile(app, file);
                    else JOptionPane.showMessageDialog(app.getFrame(), "Drop a calendar file ending in .ics to import it.");
                });
                return true;
            }
        });
    }

    // Linux file managers send a list of file:// URIs instead of a file list
    private static final DataFlavor URI_LIST = uriListFlavor();

    private static DataFlavor uriListFlavor() {
        try {
            return new DataFlavor("text/uri-list;class=java.lang.String");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static File droppedFile(TransferHandler.TransferSupport support) {
        try {
            if (support.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                List<?> files = (List<?>) support.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                return files.isEmpty() ? null : (File) files.get(0);
            }
            String uris = (String) support.getTransferable().getTransferData(URI_LIST);
            for (String line : uris.split("\\R")) {
                if (line.startsWith("file:")) return new File(URI.create(line.trim()));
            }
        } catch (Exception e) {
            System.err.println("Couldn't read the dropped file: " + e.getMessage());
        }
        return null;
    }

    // ---- Files ----

    private static File chooseFile(JFrame frame, boolean save, String suggestedName) {
        Preferences prefs = Preferences.userNodeForPackage(IcsTransfer.class);
        File folder = startFolder(prefs.get(DIR_PREF, null), save);
        File file;
        if (MAC) {
            // The native macOS dialog (it asks about replacing files itself)
            FileDialog dialog = new FileDialog(frame, save ? "Export to .ics" : "Import a .ics file",
                    save ? FileDialog.SAVE : FileDialog.LOAD);
            dialog.setDirectory(folder.getPath());
            if (save) dialog.setFile(suggestedName);
            else dialog.setFilenameFilter((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".ics"));
            dialog.setVisible(true);
            if (dialog.getFile() == null) return null;
            file = new File(dialog.getDirectory(), dialog.getFile());
        } else {
            JFileChooser chooser = new JFileChooser(folder);
            chooser.setDialogTitle(save ? "Export to .ics" : "Import a .ics file");
            chooser.setFileFilter(new FileNameExtensionFilter("Calendar files (*.ics)", "ics"));
            if (save) chooser.setSelectedFile(new File(folder, suggestedName));
            int result = save ? chooser.showSaveDialog(frame) : chooser.showOpenDialog(frame);
            if (result != JFileChooser.APPROVE_OPTION) return null;
            file = chooser.getSelectedFile();
        }

        if (save) {
            if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".ics")) file = new File(file.getPath() + ".ics");
            if (!MAC && file.exists()) {
                int replace = JOptionPane.showConfirmDialog(frame, file.getName() + " already exists. Replace it?",
                        "Export", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (replace != JOptionPane.YES_OPTION) return null;
            }
        }
        if (file.getParentFile() != null) prefs.put(DIR_PREF, file.getParent());
        return file;
    }

    // Last folder used, else Documents for exports / Downloads for imports, else the home folder
    private static File startFolder(String remembered, boolean save) {
        if (remembered != null && new File(remembered).isDirectory()) return new File(remembered);
        File home = new File(System.getProperty("user.home"));
        File preferred = new File(home, save ? "Documents" : "Downloads");
        return preferred.isDirectory() ? preferred : home;
    }

    private static void showInFolder(File file) {
        try {
            Desktop desktop = Desktop.getDesktop();
            if (desktop.isSupported(Desktop.Action.BROWSE_FILE_DIR)) desktop.browseFileDirectory(file);
            else desktop.open(file.getParentFile());
        } catch (IOException | RuntimeException e) {
            JOptionPane.showMessageDialog(null, "The file is saved at:\n" + file.getPath());
        }
    }

    private static String plural(int count) {
        return count + (count == 1 ? " event" : " events");
    }
}
