package elevator.stats;

import elevator.model.Direction;
import elevator.model.Elevator;
import elevator.model.Passenger;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Потокобезопасный сбор статистики симуляции лифтов. */
public final class Statistics {

    private final Queue<Passenger> arrived = new ConcurrentLinkedQueue<Passenger>();
    private final Queue<Passenger> completed = new ConcurrentLinkedQueue<Passenger>();

    private final AtomicLong callsUp = new AtomicLong();
    private final AtomicLong callsDown = new AtomicLong();
    private final AtomicLong assignedCount = new AtomicLong();
    private final AtomicLong boardedCount = new AtomicLong();
    private final AtomicLong weightDenials = new AtomicLong();
    private final AtomicLong droppedCount = new AtomicLong();

    private final AtomicInteger unfinished = new AtomicInteger();
    private final Object completionMonitor = new Object();

    public void passengerArrived(Passenger passenger) {
        arrived.add(passenger);
        unfinished.incrementAndGet();
        if (passenger.getDirection() == Direction.UP) {
            callsUp.incrementAndGet();
        } else if (passenger.getDirection() == Direction.DOWN) {
            callsDown.incrementAndGet();
        }
    }

    public void passengerAssigned(Passenger passenger, Elevator elevator) {
        assignedCount.incrementAndGet();
    }

    public void passengerBoarded(Passenger passenger, Elevator elevator) {
        boardedCount.incrementAndGet();
    }

    public void boardingDeniedByWeight(Passenger passenger, Elevator elevator) {
        weightDenials.incrementAndGet();
    }

    public void passengerDropped(Passenger passenger, Elevator elevator) {
        completed.add(passenger);
        droppedCount.incrementAndGet();
        synchronized (completionMonitor) {
            if (unfinished.decrementAndGet() == 0) {
                completionMonitor.notifyAll();
            }
        }
    }

    /**
     * Ждёт, пока все принятые вызовы будут обслужены.
     *
     * @return true, если все пассажиры доставлены до истечения таймаута
     */
    public boolean awaitAllCompleted(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        synchronized (completionMonitor) {
            while (unfinished.get() > 0) {
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0) {
                    return false;
                }
                completionMonitor.wait(Math.min(remaining, 200L));
            }
            return true;
        }
    }

    public List<Passenger> getArrivedPassengers() {
        return new ArrayList<Passenger>(arrived);
    }

    public List<Passenger> getCompletedPassengers() {
        return new ArrayList<Passenger>(completed);
    }

    public long getArrivedCount() {
        return arrived.size();
    }

    public long getCompletedCount() {
        return completed.size();
    }

    public long getUnfinishedCount() {
        return unfinished.get();
    }

    public long getCallsUp() {
        return callsUp.get();
    }

    public long getCallsDown() {
        return callsDown.get();
    }

    public long getAssignedCount() {
        return assignedCount.get();
    }

    public long getBoardedCount() {
        return boardedCount.get();
    }

    public long getWeightDenials() {
        return weightDenials.get();
    }

    public long getDroppedCount() {
        return droppedCount.get();
    }
}
