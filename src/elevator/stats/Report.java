package elevator.stats;

import elevator.SimulationClock;
import elevator.SimulationConfig;
import elevator.model.Direction;
import elevator.model.Elevator;
import elevator.model.Passenger;

import java.util.List;
import java.util.Locale;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;

/** Формирование итогового отчёта по завершении симуляции. */
public final class Report {

    private Report() {
    }

    public static void print(SimulationConfig config,
                             List<Elevator> elevators,
                             Statistics stats,
                             SimulationClock clock) {
        long now = Math.max(1L, clock.now());

        List<Passenger> arrived = stats.getArrivedPassengers();
        List<Passenger> completed = stats.getCompletedPassengers();

        double avgWait = averageMs(completed, Passenger::getWaitMs);
        double maxWait = maxMs(completed, Passenger::getWaitMs);
        double avgRide = averageMs(completed, Passenger::getRideMs);
        double maxRide = maxMs(completed, Passenger::getRideMs);
        double avgTotal = averageMs(completed, Passenger::getTotalMs);
        double maxTotal = maxMs(completed, Passenger::getTotalMs);
        double avgWeight = arrived.stream().mapToInt(Passenger::getWeightKg).average().orElse(0.0);

        long upCalls = arrived.stream()
                .filter(passenger -> passenger.getDirection() == Direction.UP)
                .count();
        long downCalls = arrived.stream()
                .filter(passenger -> passenger.getDirection() == Direction.DOWN)
                .count();

        long totalBusy = elevators.stream().mapToLong(Elevator::getBusyMs).sum();
        double avgUtilization = elevators.isEmpty()
                ? 0.0
                : 100.0 * totalBusy / (elevators.size() * (double) now);

        String capacities = config.elevatorCapacities.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(", "));

        System.out.println();
        System.out.println("======================================================================");
        System.out.println("  ИТОГОВЫЙ ОТЧЁТ");
        System.out.println("======================================================================");
        System.out.printf(Locale.US, "Симулированное время: %.1f с (%.1f мин)%n",
                now / 1000.0, now / 60_000.0);
        System.out.printf(Locale.US, "Окно приёма вызовов: %.1f мин%n",
                config.simulationDurationMs / 60_000.0);
        System.out.printf(Locale.US,
                "Параметры: этажей %d, лифтов %d (грузоподъёмность: %s кг), вызовы каждые %.1f-%.1f с, вес %d-%d кг%n",
                config.floors, elevators.size(), capacities,
                config.arrivalMinMs / 1000.0, config.arrivalMaxMs / 1000.0,
                config.passengerMinWeightKg, config.passengerMaxWeightKg);

        System.out.println();
        System.out.println("Вызовы пассажиров:");
        System.out.printf(Locale.US, "  Всего вызовов:                 %d (вверх: %d, вниз: %d)%n",
                arrived.size(), upCalls, downCalls);
        System.out.printf(Locale.US, "  Назначено лифтам:              %d%n", stats.getAssignedCount());
        System.out.printf(Locale.US, "  Доставлено пассажиров:         %d%n", stats.getCompletedCount());
        System.out.printf(Locale.US, "  Осталось в системе:            %d%n", stats.getUnfinishedCount());
        System.out.printf(Locale.US, "  Отказов по весу при посадке:   %d%n", stats.getWeightDenials());
        System.out.printf(Locale.US, "  Среднее ожидание лифта:        %.1f с%n", avgWait / 1000.0);
        System.out.printf(Locale.US, "  Макс. ожидание лифта:          %.1f с%n", maxWait / 1000.0);
        System.out.printf(Locale.US, "  Средняя поездка в кабине:      %.1f с%n", avgRide / 1000.0);
        System.out.printf(Locale.US, "  Макс. поездка в кабине:        %.1f с%n", maxRide / 1000.0);
        System.out.printf(Locale.US, "  Среднее полное время:          %.1f с%n", avgTotal / 1000.0);
        System.out.printf(Locale.US, "  Макс. полное время:            %.1f с%n", maxTotal / 1000.0);
        System.out.printf(Locale.US, "  Средний вес пассажира:         %.1f кг%n", avgWeight);

        System.out.println();
        System.out.println("Лифты:");
        for (Elevator elevator : elevators) {
            System.out.printf(Locale.US,
                    "  %-11s (%d кг): пассажиров %3d, остановок %3d, этажей %4d, макс. загрузка %3d/%d кг, проверок веса %3d, загрузка %5.1f%%%n",
                    elevator.getName(),
                    elevator.getCapacityKg(),
                    elevator.getPassengersServed(),
                    elevator.getStops(),
                    elevator.getFloorsTraveled(),
                    elevator.getMaxLoadKg(),
                    elevator.getCapacityKg(),
                    elevator.getOverloadChecks(),
                    100.0 * elevator.getBusyMs() / now);
        }
        System.out.printf(Locale.US, "  Средняя загрузка лифтов: %.1f%%%n", avgUtilization);
        System.out.println("======================================================================");
    }

    private static double averageMs(List<Passenger> passengers,
                                    ToLongFunction<Passenger> getter) {
        return passengers.stream()
                .mapToLong(getter)
                .filter(value -> value >= 0)
                .average()
                .orElse(0.0);
    }

    private static double maxMs(List<Passenger> passengers,
                                ToLongFunction<Passenger> getter) {
        return passengers.stream()
                .mapToLong(getter)
                .filter(value -> value >= 0)
                .max()
                .orElse(0L);
    }
}
