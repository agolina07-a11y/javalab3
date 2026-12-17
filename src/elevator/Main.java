package elevator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

/** Точка входа: настройка параметров и запуск симуляции лифтов. */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        SimulationConfig config;
        if (args.length > 0 && ("--demo".equals(args[0]) || "-d".equals(args[0]))) {
            config = SimulationConfig.defaults();
        } else {
            config = readConfig(new Scanner(System.in));
        }
        if (config == null) {
            return;
        }
        new ElevatorSimulation(config).run();
    }

    private static SimulationConfig readConfig(Scanner scanner) {
        System.out.println("=== Настройка многопоточной симуляции лифтов (вариант 1) ===");
        System.out.println("Нажмите Enter, чтобы оставить значение по умолчанию.");
        System.out.println();

        int floors = askInt(scanner, "Количество этажей в доме", 10);
        int elevatorCount = askInt(scanner, "Количество лифтов", 3);
        if (floors < 2) {
            floors = 2;
        }
        if (elevatorCount < 1) {
            elevatorCount = 1;
        }

        List<Integer> capacities = askCapacities(scanner, elevatorCount, 600);

        double durationMin = askDouble(scanner, "Длительность симуляции, минут", 12.0);
        double arrivalMinSec = askDouble(scanner, "Мин. интервал между вызовами, секунд", 10.0);
        double arrivalMaxSec = askDouble(scanner, "Макс. интервал между вызовами, секунд", 30.0);
        int minWeight = askInt(scanner, "Минимальный вес пассажира, кг", 50);
        int maxWeight = askInt(scanner, "Максимальный вес пассажира, кг", 100);

        double travelSec = askDouble(scanner, "Время движения лифта между соседними этажами, секунд", 2.0);
        double doorOpenSec = askDouble(scanner, "Время открытых дверей на остановке, секунд", 4.0);

        double speed = askDouble(scanner, "Ускорение симуляции (раз быстрее реального времени)", 200.0);
        long seed = askLong(scanner, "Зерно генератора случайных чисел", 42L);
        boolean verbose = askBoolean(scanner, "Подробный лог событий (да/нет)", true);

        if (minWeight < 1) {
            minWeight = 1;
        }
        if (maxWeight < minWeight) {
            maxWeight = minWeight;
        }
        int minCapacity = Collections.min(capacities);
        if (minWeight > minCapacity) {
            System.out.printf("Минимальная грузоподъёмность лифта (%d кг) меньше веса пассажира.%n",
                    minCapacity);
            System.out.printf("Вес пассажиров уменьшен до %d кг.%n", minCapacity);
            minWeight = minCapacity;
        }
        if (maxWeight > minCapacity) {
            System.out.printf("Максимальный вес пассажира уменьшен до %d кг "
                    + "(грузоподъёмность наименьшего лифта).%n", minCapacity);
            maxWeight = minCapacity;
        }
        if (maxWeight < minWeight) {
            maxWeight = minWeight;
        }

        try {
            return SimulationConfig.builder()
                    .floors(floors)
                    .elevatorCapacities(capacities)
                    .simulationDurationMs(minutesToMs(durationMin))
                    .arrivalMinMs(secondsToMs(arrivalMinSec))
                    .arrivalMaxMs(secondsToMs(arrivalMaxSec))
                    .passengerMinWeightKg(minWeight)
                    .passengerMaxWeightKg(maxWeight)
                    .travelPerFloorMs(secondsToMs(travelSec))
                    .doorOpenTimeMs(secondsToMs(doorOpenSec))
                    .speed(speed)
                    .seed(seed)
                    .verbose(verbose)
                    .build();
        } catch (IllegalArgumentException e) {
            System.err.println("Ошибка в параметрах: " + e.getMessage());
            return null;
        }
    }

    private static List<Integer> askCapacities(Scanner scanner, int elevatorCount, int defaultCapacity) {
        while (true) {
            String value = ask(scanner,
                    "Грузоподъёмность каждого лифта, кг (одно число для всех или через запятую)",
                    String.valueOf(defaultCapacity));
            String[] parts = value.split("[,;\\s]+");
            List<Integer> result = new ArrayList<Integer>();
            boolean valid = true;
            for (String part : parts) {
                if (part.trim().isEmpty()) {
                    continue;
                }
                try {
                    int capacity = Integer.parseInt(part.trim());
                    if (capacity <= 0) {
                        valid = false;
                        break;
                    }
                    result.add(capacity);
                } catch (NumberFormatException e) {
                    valid = false;
                    break;
                }
            }
            if (!valid || result.isEmpty()) {
                System.out.println("  Введите положительные целые числа.");
                continue;
            }
            if (result.size() == 1) {
                int common = result.get(0);
                result.clear();
                for (int i = 0; i < elevatorCount; i++) {
                    result.add(common);
                }
            }
            if (result.size() != elevatorCount) {
                System.out.printf("  Нужно указать %d значений (по числу лифтов).%n", elevatorCount);
                continue;
            }
            return result;
        }
    }

    private static String ask(Scanner scanner, String label, String defaultValue) {
        System.out.printf("%s [%s]: ", label, defaultValue);
        System.out.flush();
        if (!scanner.hasNextLine()) {
            System.out.println();
            return defaultValue;
        }
        String line = scanner.nextLine().trim();
        return line.isEmpty() ? defaultValue : line;
    }

    private static int askInt(Scanner scanner, String label, int defaultValue) {
        while (true) {
            String value = ask(scanner, label, String.valueOf(defaultValue));
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException e) {
                System.out.println("  Нужно ввести целое число.");
            }
        }
    }

    private static long askLong(Scanner scanner, String label, long defaultValue) {
        while (true) {
            String value = ask(scanner, label, String.valueOf(defaultValue));
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException e) {
                System.out.println("  Нужно ввести целое число.");
            }
        }
    }

    private static double askDouble(Scanner scanner, String label, double defaultValue) {
        while (true) {
            String value = ask(scanner, label, String.valueOf(defaultValue));
            try {
                return Double.parseDouble(value.replace(',', '.'));
            } catch (NumberFormatException e) {
                System.out.println("  Нужно ввести число (например, 12 или 12.5).");
            }
        }
    }

    private static boolean askBoolean(Scanner scanner, String label, boolean defaultValue) {
        while (true) {
            String value = ask(scanner, label, defaultValue ? "да" : "нет")
                    .toLowerCase(Locale.ROOT);
            if (value.startsWith("д") || value.startsWith("y") || "1".equals(value)
                    || "true".equals(value)) {
                return true;
            }
            if (value.startsWith("н") || value.startsWith("n") || "0".equals(value)
                    || "false".equals(value)) {
                return false;
            }
            System.out.println("  Ответьте «да» или «нет».");
        }
    }

    private static long secondsToMs(double seconds) {
        return Math.round(seconds * 1000.0);
    }

    private static long minutesToMs(double minutes) {
        return Math.round(minutes * 60_000.0);
    }
}
