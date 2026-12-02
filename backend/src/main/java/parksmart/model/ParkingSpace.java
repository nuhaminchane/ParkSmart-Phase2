package parksmart.model;

/**
 * One cell of the 5 x 10 parking grid. row/col are 0-based array indexes;
 * the human-readable ID uses 1-based numbers (array [0][0] is "R1C1").
 */
public class ParkingSpace {
    private final int row;
    private final int col;
    private final SpaceType type;
    private final int priorityScore;   // distance score: LOWER = closer to the entrance = better
    private Vehicle occupant;          // null when available

    public ParkingSpace(int row, int col, SpaceType type, int priorityScore) {
        this.row = row;
        this.col = col;
        this.type = type;
        this.priorityScore = priorityScore;
    }

    public static String idFor(int row, int col) {
        return "R" + (row + 1) + "C" + (col + 1);
    }

    public String getId() { return idFor(row, col); }
    public int getRow() { return row; }
    public int getCol() { return col; }
    public SpaceType getType() { return type; }
    public int getPriorityScore() { return priorityScore; }
    public Vehicle getOccupant() { return occupant; }
    public boolean isAvailable() { return occupant == null; }
    public String getAssignedPlate() { return occupant == null ? null : occupant.getLicensePlate(); }

    /** Public only because ParkingLot lives in another package. Call ParkingLot.assign/release instead. */
    public void setOccupant(Vehicle occupant) { this.occupant = occupant; }
}
