package elevator.model;

/** Направление движения лифта / вызова пассажира. */
public enum Direction {
    UP("вверх"),
    DOWN("вниз"),
    IDLE("ожидание");

    private final String russianName;

    Direction(String russianName) {
        this.russianName = russianName;
    }

    public String getRussianName() {
        return russianName;
    }

    public Direction opposite() {
        if (this == UP) {
            return DOWN;
        }
        if (this == DOWN) {
            return UP;
        }
        return IDLE;
    }
}
