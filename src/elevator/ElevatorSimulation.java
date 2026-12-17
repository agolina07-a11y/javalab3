package elevator;

import elevator.model.Direction;
import elevator.model.Elevator;
import elevator.model.Passenger;
import elevator.stats.Report;
import elevator.stats.Statistics;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Оркестратор симуляции: создаёт лифты, запускает их потоки и генератор
 * вызовов, ждёт обслуживания всех пассажиров и печатает итоговый отчёт.
 */
public final class ElevatorSimulation {

    private final SimulationConfig config;
    private final SimulationClock clock;
    private final Statistics stats = new Statistics();
    private final Log log;

    private final List<Elevator> elevators = new ArrayList<Elevator>();
    private final Dispatcher dispatcher;
    private final AtomicInteger passengerIds = new AtomicInteger();

    public ElevatorSimulation(SimulationConfig config) {
        this.config = config;
        this.clock = new SimulationClock(config.speed);
        this.log = new Log(clock, config.verbose);

        for (int i = 0; i < config.elevatorCapacities.size(); i++) {
            elevators.add(new Elevator(
                    i + 1,
                    config.elevatorCapacities.get(i),
                    config.floors,
                    config,
                    clock,
                    stats,
                    log));
        }
        this.dispatcher = new Dispatcher(elevators, stats, log, clock);
    }

    public void run() {
        log.header("МНОГОПОТОЧНАЯ СИМУЛЯЦИЯ ЛИФТОВ (ВАРИАНТ 1)");
        log.info("Этажей: %d; лифтов: %d; грузоподъёмность: %s кг",
                config.floors, elevators.size(), config.elevatorCapacities);
        log.info("Поток вызовов: каждые %.1f-%.1f с; вес пассажира: %d-%d кг",
                config.arrivalMinMs / 1000.0, config.arrivalMaxMs / 1000.0,
                config.passengerMinWeightKg, config.passengerMaxWeightKg);
        log.info("Длительность: %.1f мин; ускорение: %.0fx; движение между этажами: %.1f с; двери: %.1f с",
                config.simulationDurationMs / 60_000.0, config.speed,
                config.travelPerFloorMs / 1000.0, config.doorOpenTimeMs / 1000.0);

        for (Elevator elevator : elevators) {
            elevator.start();
        }

        Random random = new Random(config.seed);

        try {
            long nextArrival = clock.now()
                    + randomBetween(random, config.arrivalMinMs, config.arrivalMaxMs);

            while (nextArrival <= config.simulationDurationMs) {
                long now = clock.now();
                if (nextArrival > now) {
                    clock.sleep(nextArrival - now);
                }

                int origin = 1 + random.nextInt(config.floors);
                // Пассажир на этаже отправления нажимает кнопку вызова и направление.
                Direction callDirection;
                if (origin == 1) {
                    callDirection = Direction.UP;
                } else if (origin == config.floors) {
                    callDirection = Direction.DOWN;
                } else {
                    callDirection = random.nextBoolean() ? Direction.UP : Direction.DOWN;
                }
                // Целевой этаж пассажир выберет уже внутри кабины после посадки.
                int destination;
                if (callDirection == Direction.UP) {
                    destination = origin + 1 + random.nextInt(config.floors - origin);
                } else {
                    destination = 1 + random.nextInt(origin - 1);
                }
                int weight = randomBetweenInt(
                        random, config.passengerMinWeightKg, config.passengerMaxWeightKg);

                Passenger passenger = new Passenger(
                        passengerIds.incrementAndGet(),
                        origin,
                        callDirection,
                        destination,
                        weight,
                        clock.now());
                stats.passengerArrived(passenger);
                log.event("Вызов %s: этаж %d, направление %s, вес %d кг",
                        passenger.getName(), origin,
                        passenger.getDirection().getRussianName(), weight);
                dispatcher.assign(passenger);

                nextArrival += randomBetween(random, config.arrivalMinMs, config.arrivalMaxMs);
            }

            long remaining = config.simulationDurationMs - clock.now();
            if (remaining > 0) {
                clock.sleep(remaining);
            }

            log.info("Приём новых вызовов завершён. Ожидаем обслуживания всех пассажиров...");
            long drainRealMs = Math.max(
                    60_000L,
                    (long) (config.simulationDurationMs / config.speed * 2.0 + 30_000.0));
            if (!stats.awaitAllCompleted(drainRealMs)) {
                log.warn("Не все пассажиры обслужены за %.0f с реального времени; останавливаем лифты.",
                        drainRealMs / 1000.0);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Симуляция прервана пользователем.");
        } finally {
            for (Elevator elevator : elevators) {
                elevator.stop();
            }
            for (Elevator elevator : elevators) {
                try {
                    elevator.join();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }

        log.info("Симуляция завершена.");
        Report.print(config, elevators, stats, clock);
    }

    private static long randomBetween(Random random, long min, long max) {
        if (max <= min) {
            return min;
        }
        return min + (long) (random.nextDouble() * (max - min + 1));
    }

    private static int randomBetweenInt(Random random, int min, int max) {
        if (max <= min) {
            return min;
        }
        return min + random.nextInt(max - min + 1);
    }
}
