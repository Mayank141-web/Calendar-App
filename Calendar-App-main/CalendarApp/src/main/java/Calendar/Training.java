package Calendar;

import java.awt.Dialog;
import java.awt.Window;
import java.time.LocalDate;
import java.util.List;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

// Build-time only (-Dmycalendar.training=true, with a throwaway user.home): opens each screen once and quits.
// The release build records which Java classes this loads and stores them in a startup cache bundled with the app.
final class Training {

    private Training() {}

    static void run(App app) {
        // Safety net so a stuck build can't hang forever
        Thread watchdog = new Thread(() -> {
            try {
                Thread.sleep(60_000);
            } catch (InterruptedException ignored) {}
            Runtime.getRuntime().halt(1);
        });
        watchdog.setDaemon(true);
        watchdog.start();

        // Closes each window shortly after it opens, so the steps below carry on
        new Timer(400, e -> {
            for (Window window : Window.getWindows()) {
                if (window instanceof Dialog && window.isShowing()) window.dispose();
            }
        }).start();

        SwingUtilities.invokeLater(() -> {
            LocalDate day = app.getSelectedDay();
            app.toggleDarkMode();
            app.toggleDarkMode();
            app.selectDay(day.plusMonths(1));
            app.selectDay(day);
            new TaskEditor(new Task(day), app);
            Task task = new Task(day);
            task.setTitle("Training");
            task.setDescription("");
            SelectionDialog.show(app.getFrame(), "Export to .ics", "Training", "Export",
                    List.of(new SelectionDialog.Item(task.getDateTime(), task.getTitle(), null, task, true)), List.of());
            Ics.read(Ics.write(List.of(task)));
            WhatsNew.load();
            JOptionPane.showMessageDialog(app.getFrame(), "Training");
            System.exit(0);
        });
    }
}
