package elevator;

import elevator.model.Elevator;
import elevator.model.Passenger;
import elevator.stats.Statistics;

import java.util.List;

/**
 * Диспетчер принимает вызовы пассажиров и назначает подходящий лифт,
 * минимизируя оценку времени ожидания.
 */
public final class Dispatcher {

    private final List<Elevator> elevators;
    private final Statistics stats;
    private final Log log;
    private final SimulationClock clock;

    public Dispatcher(List<Elevator> elevators,
                      Statistics stats,
                      Log log,
                      SimulationClock clock) {
        this.elevators = elevators;
        this.stats = stats;
        this.log = log;
        this.clock = clock;
    }

    public synchronized void assign(Passenger passenger) {
        Elevator best = null;
        long bestEta = Long.MAX_VALUE;
        for (Elevator elevator : elevators) {
            long eta = elevator.estimatePickupTimeMs(passenger);
            if (best == null || eta < bestEta
                    || (eta == bestEta && elevator.getId() < best.getId())) {
                best = elevator;
                bestEta = eta;
            }
        }
        if (best == null) {
            throw new IllegalStateException("В доме нет лифтов");
        }

        passenger.markAssigned(best, clock.now());
        best.assignPassenger(passenger);
        stats.passengerAssigned(passenger, best);
        log.event("Диспетчер: вызов %s (этаж %d, %s, %d кг) назначен %s (оценка ожидания %.1f с)",
                passenger.getName(), passenger.getOriginFloor(),
                passenger.getDirection().getRussianName(), passenger.getWeightKg(),
                best.getName(), bestEta / 1000.0);
    }
}
