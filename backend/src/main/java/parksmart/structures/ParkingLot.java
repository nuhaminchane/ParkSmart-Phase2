package parksmart.structures;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import parksmart.model.ParkingSpace;
import parksmart.model.SpaceType;
import parksmart.model.Vehicle;

/**
 * The physical parking lot, stored in a two-dimensional array.
 *
 * Layout (entrance is at R1C1; score = distance = row + col + 1, lower is better):
 *   ACCESSIBLE : R1C1..R1C4                  (4 spaces)
 *   VIP        : R1C5, R1C6, R2C1, R2C2      (4 spaces)
 *   EV_CHARGING: R5C1..R5C6                  (6 spaces, charger row at the back)
 *   STANDARD   : every other space           (36 spaces)
 * Total = 50.
 */
public class ParkingLot {
    public static final int ROWS = 5;
    public static final int COLS = 10;

    private static final Pattern ID_PATTERN = Pattern.compile("^R(\\d{1,2})C(\\d{1,2})$");

    private final ParkingSpace[][] parkingGrid = new ParkingSpace[ROWS][COLS];
    private int occupiedCount = 0;

    public ParkingLot() {
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                parkingGrid[r][c] = new ParkingSpace(r, c, typeFor(r, c), scoreFor(r, c));
            }
        }
    }

    /** Documented distribution of space categories. */
    public static SpaceType typeFor(int r, int c) {
        if (r == 0 && c <= 3) return SpaceType.ACCESSIBLE;
        if ((r == 0 && (c == 4 || c == 5)) || (r == 1 && (c == 0 || c == 1))) return SpaceType.VIP;
        if (r == 4 && c <= 5) return SpaceType.EV_CHARGING;
        return SpaceType.STANDARD;
    }

    /** Distance score: Manhattan distance from the entrance at R1C1, plus one. */
    public static int scoreFor(int r, int c) {
        return r + c + 1;
    }

    private void checkIndices(int r, int c) {
        if (r < 0 || r >= ROWS || c < 0 || c >= COLS) {
            throw new IllegalArgumentException("Invalid space position [" + r + "][" + c
                    + "]. Rows must be 0-" + (ROWS - 1) + " and columns 0-" + (COLS - 1) + ".");
        }
    }

    /** Direct array access: the address is computed from the indexes, so it is O(1). */
    public ParkingSpace getSpace(int r, int c) {
        checkIndices(r, c);
        return parkingGrid[r][c];
    }

    /** Looks a space up by its label such as "R3C7". */
    public ParkingSpace getSpaceById(String id) {
        Matcher m = ID_PATTERN.matcher(id == null ? "" : id.trim().toUpperCase());
        if (!m.matches()) {
            throw new IllegalArgumentException("Invalid space ID '" + id + "'. Expected a form like R3C7.");
        }
        return getSpace(Integer.parseInt(m.group(1)) - 1, Integer.parseInt(m.group(2)) - 1);
    }

    public boolean isAvailable(int r, int c) {
        return getSpace(r, c).isAvailable();
    }

    /** Puts a vehicle in a space; refuses if the space is taken (prevents duplicate assignment). */
    public void assign(int r, int c, Vehicle vehicle) {
        if (vehicle == null) throw new IllegalArgumentException("Vehicle must not be null.");
        ParkingSpace space = getSpace(r, c);
        if (!space.isAvailable()) {
            throw new IllegalStateException("Space " + space.getId() + " is already occupied by "
                    + space.getAssignedPlate() + ".");
        }
        space.setOccupant(vehicle);
        occupiedCount++;
    }

    /** Empties a space and returns the vehicle that was in it. */
    public Vehicle release(int r, int c) {
        ParkingSpace space = getSpace(r, c);
        if (space.isAvailable()) {
            throw new IllegalStateException("Space " + space.getId() + " is already empty.");
        }
        Vehicle leaving = space.getOccupant();
        space.setOccupant(null);
        occupiedCount--;
        return leaving;
    }

    public int totalSpaces() { return ROWS * COLS; }
    public int countOccupied() { return occupiedCount; }
    public int countAvailable() { return totalSpaces() - occupiedCount; }

    /** All spaces in row-major order (supporting list only; the grid array stays the source of truth). */
    public List<ParkingSpace> allSpaces() {
        List<ParkingSpace> list = new ArrayList<>(ROWS * COLS);
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                list.add(parkingGrid[r][c]);
            }
        }
        return list;
    }

    /** Result of a linear search: whether it was found, where, and how many spaces were inspected. */
    public record SearchResult(boolean found, ParkingSpace space, int inspected) { }

    /**
     * LINEAR SEARCH: walks the grid space by space (row by row) until a space holding the plate
     * is found. Worst case it inspects all N = 50 spaces, so it is O(N).
     */
    public SearchResult linearSearch(String licensePlate) {
        String wanted = Vehicle.normalizePlate(licensePlate);
        int inspected = 0;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                inspected++;
                ParkingSpace space = parkingGrid[r][c];
                if (!space.isAvailable() && space.getAssignedPlate().equals(wanted)) {
                    return new SearchResult(true, space, inspected);
                }
            }
        }
        return new SearchResult(false, null, inspected);
    }
}
