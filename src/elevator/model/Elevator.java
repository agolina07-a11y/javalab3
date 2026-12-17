package elevator.model;

import elevator.Log;
import elevator.SimulationClock;
import elevator.SimulationConfig;
import elevator.stats.Statistics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Лифт — отдельный поток. Обслуживает назначенные ему вызовы по алгоритму
 * LOOK (движение в текущем направлении с остановками по попутным вызовам,
 * затем разворот) с контролем суммарного веса пассажиров в кабине.
 */
public final class Elevator implements Runnable {

    private enum Action {
        STOP_CURRENT,
        MOVE_UP,
        MOVE_DOWN,
        WAIT
    }

    private final int id;
    private final String name;
    private final int capacityKg;
    private final int floors;
    private final SimulationConfig config;
    private final SimulationClock clock;
    private final Statistics stats;
    private final Log log;

    /** Пассажиры, находящиеся в кабине. */
    private final List<Passenger> onboard = new ArrayList<Passenger>();
    /** Назначенные лифту вызовы, пассажиры которых ещё не сели в кабину. */
    private final List<Passenger> waiting = new ArrayList<Passenger>();

    private volatile int currentFloor = 1;
    private volatile Direction direction = Direction.IDLE;
    private int currentLoadKg = 0;

    private volatile boolean running = true;
    private Thread thread;

    private final AtomicLong passengersServed = new AtomicLong();
    private final AtomicLong stops = new AtomicLong();
    private final AtomicLong floorsTraveled = new AtomicLong();
    private final AtomicLong busyMs = new AtomicLong();
    private final AtomicLong maxLoadKg = new AtomicLong();
    private final AtomicLong overloadChecks = new AtomicLong();

    public Elevator(int id,
                    int capacityKg,
                    int floors,
                    SimulationConfig config,
                    SimulationClock clock,
                    Statistics stats,
                    Log log) {
        this.id = id;
        this.name = "Elevator-" + id;
        this.capacityKg = capacityKg;
        this.floors = floors;
        this.config = config;
        this.clock = clock;
        this.stats = stats;
        this.log = log;
    }

    public void start() {
        thread = new Thread(this, name);
        thread.setDaemon(false);
        thread.start();
    }

    @Override
    public void run() {
        log.event("%s запущен: этаж %d, грузоподъёмность %d кг", name, currentFloor, capacityKg);
        try {
            while (running) {
                Action action = decideNextAction();
                if (!running) {
                    break;
                }
                switch (action) {
                    case STOP_CURRENT:
                        serviceCurrentFloor();
                        break;
                    case MOVE_UP:
                        moveOneFloor(Direction.UP);
                        break;
                    case MOVE_DOWN:
                        moveOneFloor(Direction.DOWN);
                        break;
                    case WAIT:
                        waitForWork();
                        break;
                    default:
                        break;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        log.event("%s остановлен на этаже %d", name, currentFloor);
    }

    /** Назначает лифту новый вызов. */
    public synchronized void assignPassenger(Passenger passenger) {
        if (!running) {
            return;
        }
        waiting.add(passenger);
        notifyAll();
    }

    /**
     * Оценка времени (в симулированных мс) до момента, когда лифт сможет
     * забрать пассажира. Используется диспетчером для выбора лучшего лифта.
     */
    public synchronized long estimatePickupTimeMs(Passenger passenger) {
        long travel = config.travelPerFloorMs;
        long door = config.doorOpenTimeMs;
        int origin = passenger.getOriginFloor();

        if (!hasAnyWorkLocked()) {
            return Math.abs(currentFloor - origin) * travel + door;
        }

        int top = currentFloor;
        int bottom = currentFloor;
        for (Passenger p : onboard) {
            top = Math.max(top, p.getDestinationFloor());
            bottom = Math.min(bottom, p.getDestinationFloor());
        }
        for (Passenger p : waiting) {
            top = Math.max(top, p.getOriginFloor());
            bottom = Math.min(bottom, p.getOriginFloor());
        }

        long eta;
        if (direction == Direction.UP) {
            if (origin >= currentFloor) {
                if (passenger.getDirection() == Direction.UP) {
                    int stopsBetween = countStopsBetween(currentFloor, origin, Direction.UP) + 1;
                    eta = (origin - currentFloor) * travel + stopsBetween * door;
                } else {
                    int turn = Math.max(top, origin);
                    int stops = countStopsBetween(currentFloor, turn, Direction.UP)
                            + countStopsBetween(origin, turn, Direction.DOWN) + 2;
                    eta = (turn - currentFloor + turn - origin) * travel + stops * door;
                }
            } else {
                int turn = Math.max(top, currentFloor);
                int stops = countStopsBetween(currentFloor, turn, Direction.UP)
                        + countStopsBetween(origin, turn, Direction.DOWN) + 2;
                eta = (turn - currentFloor + turn - origin) * travel + stops * door;
            }
        } else if (direction == Direction.DOWN) {
            if (origin <= currentFloor) {
                if (passenger.getDirection() == Direction.DOWN) {
                    int stopsBetween = countStopsBetween(origin, currentFloor, Direction.DOWN) + 1;
                    eta = (currentFloor - origin) * travel + stopsBetween * door;
                } else {
                    int turn = Math.min(bottom, origin);
                    int stops = countStopsBetween(turn, currentFloor, Direction.DOWN)
                            + countStopsBetween(turn, origin, Direction.UP) + 2;
                    eta = (currentFloor - turn + origin - turn) * travel + stops * door;
                }
            } else {
                int turn = Math.min(bottom, currentFloor);
                int stops = countStopsBetween(turn, currentFloor, Direction.DOWN)
                        + countStopsBetween(turn, origin, Direction.UP) + 2;
                eta = (currentFloor - turn + origin - turn) * travel + stops * door;
            }
        } else {
            eta = Math.abs(currentFloor - origin) * travel + door;
        }

        // Штраф, если пассажир не поместится в текущую загрузку.
        if (currentLoadKg + passenger.getWeightKg() > capacityKg) {
            eta += travel * Math.max(2, Math.abs(currentFloor - origin) + 2);
        }
        // Небольшой штраф за количество уже назначенных вызовов.
        eta += (long) waiting.size() * door / 2;
        return Math.max(0L, eta);
    }

    private int countStopsBetween(int from, int to, Direction dir) {
        int count = 0;
        if (dir == Direction.UP) {
            if (to <= from) {
                return 0;
            }
            for (Passenger p : onboard) {
                if (p.getDestinationFloor() > from && p.getDestinationFloor() <= to) {
                    count++;
                }
            }
            for (Passenger p : waiting) {
                if (p.getDirection() == Direction.UP
                        && p.getOriginFloor() > from && p.getOriginFloor() <= to) {
                    count++;
                }
            }
        } else if (dir == Direction.DOWN) {
            if (to >= from) {
                return 0;
            }
            for (Passenger p : onboard) {
                if (p.getDestinationFloor() < from && p.getDestinationFloor() >= to) {
                    count++;
                }
            }
            for (Passenger p : waiting) {
                if (p.getDirection() == Direction.DOWN
                        && p.getOriginFloor() < from && p.getOriginFloor() >= to) {
                    count++;
                }
            }
        }
        return count;
    }

    private synchronized Action decideNextAction() {
        while (true) {
            if (shouldStopAtLocked(currentFloor)) {
                return Action.STOP_CURRENT;
            }

            if (hasWorkAtCurrentFloorLocked()) {
                if (direction == Direction.IDLE) {
                    Direction callDirection = directionOfCallAtCurrentLocked();
                    if (callDirection != null && callDirection != Direction.IDLE) {
                        direction = callDirection;
                        continue;
                    }
                }
                if (direction != Direction.IDLE
                        && !hasAheadWorkLocked(direction)
                        && !hasAnyPendingAheadLocked(direction)
                        && hasCallAtCurrentLocked(direction.opposite())) {
                    direction = direction.opposite();
                    continue;
                }
            }

            if (!hasAnyWorkLocked()) {
                direction = Direction.IDLE;
                return Action.WAIT;
            }

            if (direction == Direction.IDLE) {
                Direction chosen = chooseDirectionLocked();
                if (chosen == Direction.IDLE) {
                    return Action.WAIT;
                }
                direction = chosen;
                continue;
            }

            if (direction == Direction.UP) {
                if (hasAheadWorkLocked(Direction.UP) || hasAnyPendingAboveLocked()) {
                    return Action.MOVE_UP;
                }
                direction = Direction.DOWN;
                continue;
            }

            if (direction == Direction.DOWN) {
                if (hasAheadWorkLocked(Direction.DOWN) || hasAnyPendingBelowLocked()) {
                    return Action.MOVE_DOWN;
                }
                direction = Direction.UP;
                continue;
            }
        }
    }

    private void moveOneFloor(Direction moveDirection) throws InterruptedException {
        synchronized (this) {
            if ((moveDirection == Direction.UP && currentFloor >= floors)
                    || (moveDirection == Direction.DOWN && currentFloor <= 1)) {
                direction = moveDirection.opposite();
                return;
            }
        }

        long start = clock.now();
        clock.sleep(config.travelPerFloorMs);
        long elapsed = Math.max(0, clock.now() - start);
        busyMs.addAndGet(elapsed);

        int newFloor;
        synchronized (this) {
            if (moveDirection == Direction.UP) {
                if (currentFloor < floors) {
                    currentFloor++;
                } else {
                    direction = Direction.DOWN;
                    return;
                }
            } else if (moveDirection == Direction.DOWN) {
                if (currentFloor > 1) {
                    currentFloor--;
                } else {
                    direction = Direction.UP;
                    return;
                }
            } else {
                return;
            }
            newFloor = currentFloor;
            floorsTraveled.incrementAndGet();
        }
        log.event("%s движется %s: этаж %d",
                name, moveDirection == Direction.UP ? "вверх" : "вниз", newFloor);
    }

    private synchronized void serviceCurrentFloor() throws InterruptedException {
        long start = clock.now();
        stops.incrementAndGet();

        log.event("%s открывает двери на этаже %d (направление: %s, загрузка %d/%d кг)",
                name, currentFloor, direction.getRussianName(), currentLoadKg, capacityKg);

        // 1. Выход пассажиров, чей целевой этаж совпал с текущим.
        Iterator<Passenger> iterator = onboard.iterator();
        while (iterator.hasNext()) {
            Passenger passenger = iterator.next();
            if (passenger.getDestinationFloor() == currentFloor) {
                iterator.remove();
                currentLoadKg -= passenger.getWeightKg();
                long now = clock.now();
                passenger.markDropped(now);
                passengersServed.incrementAndGet();
                stats.passengerDropped(passenger, this);
                log.event("%s: пассажир %s вышел на этаже %d (в кабине осталось %d кг)",
                        name, passenger.getName(), currentFloor, currentLoadKg);
            }
        }

        // 2. При необходимости меняем направление до посадки пассажиров.
        if (direction == Direction.UP
                && !hasAheadWorkLocked(Direction.UP)
                && !hasCallAtCurrentLocked(Direction.UP)
                && !hasAnyPendingAheadLocked(Direction.UP)
                && (hasAnyPendingAtOrBelowLocked() || hasOnboardDestBelowLocked())) {
            direction = Direction.DOWN;
            log.event("%s меняет направление на ВНИЗ на этаже %d", name, currentFloor);
        } else if (direction == Direction.DOWN
                && !hasAheadWorkLocked(Direction.DOWN)
                && !hasCallAtCurrentLocked(Direction.DOWN)
                && !hasAnyPendingAheadLocked(Direction.DOWN)
                && (hasAnyPendingAtOrAboveLocked() || hasOnboardDestAboveLocked())) {
            direction = Direction.UP;
            log.event("%s меняет направление на ВВЕРХ на этаже %d", name, currentFloor);
        }

        if (direction == Direction.IDLE) {
            Direction callDirection = directionOfCallAtCurrentLocked();
            if (callDirection != null) {
                direction = callDirection;
            }
        }

        // 3. Посадка пассажиров попутного направления с контролем веса.
        if (direction != Direction.IDLE) {
            List<Passenger> candidates = new ArrayList<Passenger>();
            for (Passenger passenger : waiting) {
                if (passenger.getOriginFloor() == currentFloor
                        && passenger.getDirection() == direction) {
                    candidates.add(passenger);
                }
            }
            candidates.sort(Comparator.comparingLong(Passenger::getArrivalAt)
                    .thenComparingInt(Passenger::getId));

            for (Passenger passenger : candidates) {
                if (currentLoadKg + passenger.getWeightKg() <= capacityKg) {
                    waiting.remove(passenger);
                    currentLoadKg += passenger.getWeightKg();
                    long now = clock.now();
                    // В кабине пассажир выбирает целевой этаж.
                    passenger.markBoarded(now);
                    onboard.add(passenger);
                    maxLoadKg.accumulateAndGet(currentLoadKg, Math::max);
                    stats.passengerBoarded(passenger, this);
                    log.event("%s: пассажир %s вошёл на этаже %d, выбрал этаж %d (%s), загрузка %d/%d кг",
                            name, passenger.getName(), currentFloor,
                            passenger.getDestinationFloor(),
                            passenger.getDirection().getRussianName(),
                            currentLoadKg, capacityKg);
                } else {
                    stats.boardingDeniedByWeight(passenger, this);
                    log.event("%s: пассажир %s (%.0f кг) не помещается — %d/%d кг, остаётся ждать",
                            name, passenger.getName(), (double) passenger.getWeightKg(),
                            currentLoadKg, capacityKg);
                }
            }
        }

        // 4. Обязательный контроль суммарного веса перед закрытием дверей.
        checkWeightBeforeClosingDoors();

        clock.sleep(config.doorOpenTimeMs);
        busyMs.addAndGet(Math.max(0, clock.now() - start));
        log.event("%s закрывает двери на этаже %d (направление: %s, вес %d/%d кг)",
                name, currentFloor, direction.getRussianName(), currentLoadKg, capacityKg);
    }

    private void checkWeightBeforeClosingDoors() {
        overloadChecks.incrementAndGet();
        if (currentLoadKg > capacityKg) {
            throw new IllegalStateException("Перегруз лифта " + name + ": "
                    + currentLoadKg + " кг > " + capacityKg + " кг");
        }
        log.event("%s: контроль веса перед закрытием дверей — %d/%d кг, норма",
                name, currentLoadKg, capacityKg);
    }

    private void waitForWork() {
        synchronized (this) {
            try {
                if (running) {
                    wait(100);
                }
            } catch (InterruptedException e) {
                if (!running) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private boolean shouldStopAtLocked(int floor) {
        for (Passenger passenger : onboard) {
            if (passenger.getDestinationFloor() == floor) {
                return true;
            }
        }
        if (direction == Direction.IDLE) {
            return false;
        }
        for (Passenger passenger : waiting) {
            if (passenger.getOriginFloor() == floor
                    && passenger.getDirection() == direction
                    && currentLoadKg + passenger.getWeightKg() <= capacityKg) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyWorkLocked() {
        return !onboard.isEmpty() || !waiting.isEmpty();
    }

    private boolean hasWorkAtCurrentFloorLocked() {
        for (Passenger passenger : onboard) {
            if (passenger.getDestinationFloor() == currentFloor) {
                return true;
            }
        }
        for (Passenger passenger : waiting) {
            if (passenger.getOriginFloor() == currentFloor) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAheadWorkLocked(Direction dir) {
        if (dir == Direction.UP) {
            for (Passenger passenger : onboard) {
                if (passenger.getDestinationFloor() > currentFloor) {
                    return true;
                }
            }
            for (Passenger passenger : waiting) {
                if (passenger.getDirection() == Direction.UP
                        && passenger.getOriginFloor() > currentFloor) {
                    return true;
                }
            }
        } else if (dir == Direction.DOWN) {
            for (Passenger passenger : onboard) {
                if (passenger.getDestinationFloor() < currentFloor) {
                    return true;
                }
            }
            for (Passenger passenger : waiting) {
                if (passenger.getDirection() == Direction.DOWN
                        && passenger.getOriginFloor() < currentFloor) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasAnyPendingAheadLocked(Direction dir) {
        if (dir == Direction.UP) {
            for (Passenger passenger : waiting) {
                if (passenger.getOriginFloor() > currentFloor) {
                    return true;
                }
            }
        } else if (dir == Direction.DOWN) {
            for (Passenger passenger : waiting) {
                if (passenger.getOriginFloor() < currentFloor) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasAnyPendingAboveLocked() {
        for (Passenger passenger : waiting) {
            if (passenger.getOriginFloor() > currentFloor) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyPendingBelowLocked() {
        for (Passenger passenger : waiting) {
            if (passenger.getOriginFloor() < currentFloor) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyPendingAtOrBelowLocked() {
        for (Passenger passenger : waiting) {
            if (passenger.getOriginFloor() <= currentFloor) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyPendingAtOrAboveLocked() {
        for (Passenger passenger : waiting) {
            if (passenger.getOriginFloor() >= currentFloor) {
                return true;
            }
        }
        return false;
    }

    private boolean hasOnboardDestBelowLocked() {
        for (Passenger passenger : onboard) {
            if (passenger.getDestinationFloor() < currentFloor) {
                return true;
            }
        }
        return false;
    }

    private boolean hasOnboardDestAboveLocked() {
        for (Passenger passenger : onboard) {
            if (passenger.getDestinationFloor() > currentFloor) {
                return true;
            }
        }
        return false;
    }

    private boolean hasCallAtCurrentLocked(Direction dir) {
        for (Passenger passenger : waiting) {
            if (passenger.getOriginFloor() == currentFloor && passenger.getDirection() == dir) {
                return true;
            }
        }
        return false;
    }

    private Direction directionOfCallAtCurrentLocked() {
        for (Passenger passenger : waiting) {
            if (passenger.getOriginFloor() == currentFloor) {
                return passenger.getDirection();
            }
        }
        return null;
    }

    private Direction chooseDirectionLocked() {
        for (Passenger passenger : onboard) {
            if (passenger.getDestinationFloor() > currentFloor) {
                return Direction.UP;
            }
        }
        for (Passenger passenger : waiting) {
            if (passenger.getOriginFloor() > currentFloor) {
                return Direction.UP;
            }
        }
        for (Passenger passenger : onboard) {
            if (passenger.getDestinationFloor() < currentFloor) {
                return Direction.DOWN;
            }
        }
        for (Passenger passenger : waiting) {
            if (passenger.getOriginFloor() < currentFloor) {
                return Direction.DOWN;
            }
        }
        Direction callDirection = directionOfCallAtCurrentLocked();
        return callDirection != null ? callDirection : Direction.IDLE;
    }

    public synchronized void stop() {
        running = false;
        notifyAll();
        if (thread != null) {
            thread.interrupt();
        }
    }

    public void join() throws InterruptedException {
        if (thread != null) {
            thread.join(5000);
        }
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getCapacityKg() {
        return capacityKg;
    }

    public synchronized int getCurrentFloor() {
        return currentFloor;
    }

    public synchronized Direction getDirection() {
        return direction;
    }

    public synchronized int getCurrentLoadKg() {
        return currentLoadKg;
    }

    public synchronized int getWaitingCount() {
        return waiting.size();
    }

    public synchronized int getOnboardCount() {
        return onboard.size();
    }

    public long getPassengersServed() {
        return passengersServed.get();
    }

    public long getStops() {
        return stops.get();
    }

    public long getFloorsTraveled() {
        return floorsTraveled.get();
    }

    public long getBusyMs() {
        return busyMs.get();
    }

    public long getMaxLoadKg() {
        return maxLoadKg.get();
    }

    public long getOverloadChecks() {
        return overloadChecks.get();
    }

    @Override
    public String toString() {
        return name + "(" + capacityKg + " кг)";
    }
}
