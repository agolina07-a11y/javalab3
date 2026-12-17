package elevator;

import java.util.Locale;

/** Потокобезопасный вывод событий и служебных сообщений. */
public final class Log {

    private final SimulationClock clock;
    private final boolean verbose;

    public Log(SimulationClock clock, boolean verbose) {
        this.clock = clock;
        this.verbose = verbose;
    }

    public boolean isVerbose() {
        return verbose;
    }

    public void event(String format, Object... args) {
        if (!verbose) {
            return;
        }
        String message = String.format(Locale.US, format, args);
        synchronized (System.out) {
            System.out.printf(Locale.US, "[%8.1f c] %-12s %s%n",
                    clock.now() / 1000.0, Thread.currentThread().getName(), message);
        }
    }

    public void info(String format, Object... args) {
        String message = String.format(Locale.US, format, args);
        synchronized (System.out) {
            System.out.printf(Locale.US, "[%8.1f c] %-12s %s%n",
                    clock.now() / 1000.0, "INFO", message);
        }
    }

    public void warn(String format, Object... args) {
        String message = String.format(Locale.US, format, args);
        synchronized (System.out) {
            System.out.printf(Locale.US, "[%8.1f c] %-12s %s%n",
                    clock.now() / 1000.0, "WARN", message);
        }
    }

    public void header(String title) {
        synchronized (System.out) {
            System.out.println();
            System.out.println("======================================================================");
            System.out.println("  " + title);
            System.out.println("======================================================================");
        }
    }
}
