package elevator;

/**
 * Единые симулированные часы для всех потоков. Все длительности в программе
 * задаются в миллисекундах симулированного времени, а реальный sleep
 * пересчитывается через коэффициент ускорения.
 */
public final class SimulationClock {

    private final long startNanos;
    private final double speed;

    public SimulationClock(double speed) {
        if (speed <= 0) {
            throw new IllegalArgumentException("Скорость симуляции должна быть > 0");
        }
        this.speed = speed;
        this.startNanos = System.nanoTime();
    }

    public long now() {
        long realNanos = System.nanoTime() - startNanos;
        return (long) (realNanos / 1_000_000.0 * speed);
    }

    public void sleep(long simulatedMs) throws InterruptedException {
        if (simulatedMs <= 0) {
            return;
        }
        long realNanos = (long) (simulatedMs * 1_000_000.0 / speed);
        if (realNanos <= 0) {
            Thread.yield();
            return;
        }
        long millis = realNanos / 1_000_000L;
        int nanos = (int) (realNanos % 1_000_000L);
        Thread.sleep(millis, nanos);
    }

    public double getSpeed() {
        return speed;
    }
}
