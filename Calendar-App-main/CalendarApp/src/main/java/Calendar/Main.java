package Calendar;

import javax.swing.*;
import java.awt.*;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public class Main {
    public static void main(String[] args) {
        // Must be set before any AWT class loads
        System.setProperty("java.net.useSystemProxies", "true"); // update check works behind proxies
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("mac")) {
            System.setProperty("apple.awt.application.name", "MyCalendar");
        } else if (!os.contains("win")) {
            // Linux/BSD: smooth fonts even when the desktop doesn't advertise its settings
            System.setProperty("awt.useSystemAAFontSettings", "on");
            System.setProperty("swing.aatext", "true");
        }

        // Start reading the calendar file now, in parallel with the window system starting up
        CompletableFuture<TaskManager> data = CompletableFuture.supplyAsync(
                () -> TaskManager.loadData(TaskManager.findFile()));

        SwingUtilities.invokeLater(() -> {
            String version = Updater.currentVersion();
            JFrame frame = new JFrame(version != null ? "MyCalendar " + version : "MyCalendar");
            frame.setSize(1100, 620);
            frame.setMinimumSize(new Dimension(900, 500));
            frame.setLocationRelativeTo(null);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

            URL icon = Main.class.getResource("/icon.png");
            if (icon != null) frame.setIconImage(new ImageIcon(icon).getImage());

            if (data.isDone()) {
                start(frame, loaded(data)); // usually the case: the first thing drawn is the calendar
                return;
            }
            // Loading screen, while a first launch searches for the calendar file
            JLabel loadingLabel = new JLabel("Searching for calendar data...", JLabel.CENTER);
            loadingLabel.setFont(Theme.font(Font.PLAIN, 16));
            loadingLabel.setForeground(Color.GRAY);
            frame.getContentPane().add(loadingLabel);
            frame.setVisible(true);
            data.whenComplete((result, error) -> SwingUtilities.invokeLater(() -> start(frame, loaded(data))));
        });
    }

    private static TaskManager loaded(CompletableFuture<TaskManager> data) {
        try {
            return data.join();
        } catch (RuntimeException e) {
            e.printStackTrace();
            return new TaskManager();
        }
    }

    private static void start(JFrame frame, TaskManager taskManager) {
        App app = new App(frame, taskManager);
        frame.setVisible(true);
        // Writes any change that's still on its way to disk (including the Light/Dark mode) when the app closes
        Runtime.getRuntime().addShutdownHook(new Thread(TaskManager::flush));
        if (Boolean.getBoolean("mycalendar.training")) {
            Training.run(app);
            return;
        }
        SwingUtilities.invokeLater(() -> {
            WhatsNew.showIfUpdated(app);
            Updater.checkInBackground(frame);
        });
    }
}
