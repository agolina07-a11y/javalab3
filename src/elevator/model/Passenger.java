package elevator.model;

/** Заявка пассажира: вызов лифта на этаже отправления и целевой этаж. */
public final class Passenger {

    public enum State {
        WAITING, ASSIGNED, ONBOARD, DONE
    }

    private final int id;
    private final int originFloor;
    /** Этаж, который пассажир выберет в кабине после посадки. */
    private final int plannedDestinationFloor;
    private final int weightKg;
    private final long arrivalAt;
    private final Direction direction;

    private volatile int cabinDestinationFloor = -1;
    private volatile Elevator assignedElevator;
    private volatile long assignedAt = -1;
    private volatile long boardedAt = -1;
    private volatile long droppedAt = -1;
    private volatile State state = State.WAITING;

    public Passenger(int id,
                     int originFloor,
                     Direction direction,
                     int destinationFloor,
                     int weightKg,
                     long arrivalAt) {
        if (originFloor == destinationFloor) {
            throw new IllegalArgumentException("Этаж отправления и назначения не могут совпадать");
        }
        if (direction != Direction.UP && direction != Direction.DOWN) {
            throw new IllegalArgumentException("Направление вызова должно быть ВВЕРХ или ВНИЗ");
        }
        if (direction == Direction.UP && destinationFloor < originFloor) {
            throw new IllegalArgumentException("При вызове ВВЕРХ целевой этаж должен быть выше");
        }
        if (direction == Direction.DOWN && destinationFloor > originFloor) {
            throw new IllegalArgumentException("При вызове ВНИЗ целевой этаж должен быть ниже");
        }
        if (weightKg <= 0) {
            throw new IllegalArgumentException("Вес пассажира должен быть > 0");
        }
        this.id = id;
        this.originFloor = originFloor;
        this.plannedDestinationFloor = destinationFloor;
        this.weightKg = weightKg;
        this.arrivalAt = arrivalAt;
        this.direction = direction;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return "P" + id;
    }

    public int getOriginFloor() {
        return originFloor;
    }

    /**
     * Этаж, выбранный пассажиром в кабине. До посадки возвращает -1:
     * на этаже отправления пассажир задаёт только вызов и направление.
     */
    public int getDestinationFloor() {
        return cabinDestinationFloor;
    }

    public int getWeightKg() {
        return weightKg;
    }

    public long getArrivalAt() {
        return arrivalAt;
    }

    public Direction getDirection() {
        return direction;
    }

    public Elevator getAssignedElevator() {
        return assignedElevator;
    }

    public long getAssignedAt() {
        return assignedAt;
    }

    public long getBoardedAt() {
        return boardedAt;
    }

    public long getDroppedAt() {
        return droppedAt;
    }

    public State getState() {
        return state;
    }

    public void markAssigned(Elevator elevator, long now) {
        this.assignedElevator = elevator;
        this.assignedAt = now;
        this.state = State.ASSIGNED;
    }

    public void markBoarded(long now) {
        this.cabinDestinationFloor = plannedDestinationFloor;
        this.boardedAt = now;
        this.state = State.ONBOARD;
    }

    public void markDropped(long now) {
        this.droppedAt = now;
        this.state = State.DONE;
    }

    /** Ожидание лифта: от появления вызова до посадки в кабину. */
    public long getWaitMs() {
        return boardedAt >= 0 ? Math.max(0, boardedAt - arrivalAt) : -1;
    }

    /** Время поездки в кабине. */
    public long getRideMs() {
        return droppedAt >= 0 && boardedAt >= 0
                ? Math.max(0, droppedAt - boardedAt)
                : -1;
    }

    /** Полное время от вызова до выхода из лифта. */
    public long getTotalMs() {
        return droppedAt >= 0 ? Math.max(0, droppedAt - arrivalAt) : -1;
    }

    @Override
    public String toString() {
        return getName() + "(этаж " + originFloor
                + ", " + direction.getRussianName()
                + ", " + weightKg + " кг)";
    }
}
