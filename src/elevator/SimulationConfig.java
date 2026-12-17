package elevator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Все параметры симуляции лифтов. */
public final class SimulationConfig {

    public final int floors;
    public final List<Integer> elevatorCapacities;

    public final long simulationDurationMs;
    public final long arrivalMinMs;
    public final long arrivalMaxMs;

    public final int passengerMinWeightKg;
    public final int passengerMaxWeightKg;

    public final long travelPerFloorMs;
    public final long doorOpenTimeMs;

    public final double speed;
    public final long seed;
    public final boolean verbose;

    private SimulationConfig(Builder b) {
        require(b.floors >= 2, "Количество этажей должно быть не меньше 2");
        require(b.elevatorCapacities != null && !b.elevatorCapacities.isEmpty(),
                "Должен быть хотя бы один лифт");
        for (Integer capacity : b.elevatorCapacities) {
            require(capacity != null && capacity > 0,
                    "Грузоподъёмность каждого лифта должна быть > 0");
        }
        require(b.simulationDurationMs > 0, "Длительность симуляции должна быть > 0");
        require(b.arrivalMinMs >= 0, "Минимальный интервал вызовов не может быть отрицательным");
        require(b.arrivalMaxMs >= b.arrivalMinMs,
                "Максимальный интервал вызовов меньше минимального");
        require(b.passengerMinWeightKg > 0, "Минимальный вес пассажира должен быть > 0");
        require(b.passengerMaxWeightKg >= b.passengerMinWeightKg,
                "Максимальный вес пассажира меньше минимального");
        int minCapacity = Collections.min(b.elevatorCapacities);
        require(b.passengerMaxWeightKg <= minCapacity,
                "Максимальный вес пассажира (" + b.passengerMaxWeightKg
                        + " кг) превышает грузоподъёмность лифта (" + minCapacity + " кг)");
        require(b.travelPerFloorMs > 0, "Время движения между этажами должно быть > 0");
        require(b.doorOpenTimeMs >= 0, "Время открытых дверей не может быть отрицательным");
        require(b.speed > 0, "Коэффициент ускорения должен быть > 0");

        this.floors = b.floors;
        this.elevatorCapacities = Collections.unmodifiableList(
                new ArrayList<Integer>(b.elevatorCapacities));
        this.simulationDurationMs = b.simulationDurationMs;
        this.arrivalMinMs = b.arrivalMinMs;
        this.arrivalMaxMs = b.arrivalMaxMs;
        this.passengerMinWeightKg = b.passengerMinWeightKg;
        this.passengerMaxWeightKg = b.passengerMaxWeightKg;
        this.travelPerFloorMs = b.travelPerFloorMs;
        this.doorOpenTimeMs = b.doorOpenTimeMs;
        this.speed = b.speed;
        this.seed = b.seed;
        this.verbose = b.verbose;
    }

    public static SimulationConfig defaults() {
        return builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    public static final class Builder {
        private int floors = 10;
        private List<Integer> elevatorCapacities = new ArrayList<Integer>(
                java.util.Arrays.asList(600, 600, 600));
        private long simulationDurationMs = 12 * 60_000L;
        private long arrivalMinMs = 10_000L;
        private long arrivalMaxMs = 30_000L;
        private int passengerMinWeightKg = 50;
        private int passengerMaxWeightKg = 100;
        private long travelPerFloorMs = 2_000L;
        private long doorOpenTimeMs = 4_000L;
        private double speed = 200.0;
        private long seed = 42L;
        private boolean verbose = true;

        public Builder floors(int value) {
            this.floors = value;
            return this;
        }

        public Builder elevatorCapacities(List<Integer> values) {
            this.elevatorCapacities = values == null
                    ? null
                    : new ArrayList<Integer>(values);
            return this;
        }

        public Builder simulationDurationMs(long value) {
            this.simulationDurationMs = value;
            return this;
        }

        public Builder arrivalMinMs(long value) {
            this.arrivalMinMs = value;
            return this;
        }

        public Builder arrivalMaxMs(long value) {
            this.arrivalMaxMs = value;
            return this;
        }

        public Builder passengerMinWeightKg(int value) {
            this.passengerMinWeightKg = value;
            return this;
        }

        public Builder passengerMaxWeightKg(int value) {
            this.passengerMaxWeightKg = value;
            return this;
        }

        public Builder travelPerFloorMs(long value) {
            this.travelPerFloorMs = value;
            return this;
        }

        public Builder doorOpenTimeMs(long value) {
            this.doorOpenTimeMs = value;
            return this;
        }

        public Builder speed(double value) {
            this.speed = value;
            return this;
        }

        public Builder seed(long value) {
            this.seed = value;
            return this;
        }

        public Builder verbose(boolean value) {
            this.verbose = value;
            return this;
        }

        public SimulationConfig build() {
            return new SimulationConfig(this);
        }
    }
}
