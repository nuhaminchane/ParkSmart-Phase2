package parksmart.model;

import java.time.LocalDateTime;
import java.util.Locale;

/** A vehicle that is parked or waiting. The same object is shared by the grid, hash table and queue. */
public class Vehicle {
    private final String licensePlate;          // always normalized
    private final VehicleCategory category;
    private final String eligibilityInfo;       // permit no. (ACCESSIBLE) / membership code (VIP) / null
    private VehicleStatus status;
    private LocalDateTime entryTime;            // set only when actually parked
    private String spaceId;                     // set only when parked
    private long waitingSequence;               // 0 when the vehicle never waited
    private LocalDateTime arrivalTime;          // when it first arrived at the lot

    public Vehicle(String licensePlate, VehicleCategory category, String eligibilityInfo) {
        this.licensePlate = normalizePlate(licensePlate);
        this.category = category;
        this.eligibilityInfo = eligibilityInfo;
    }

    /** Normalization rule used everywhere: trim whitespace and convert to upper case. */
    public static String normalizePlate(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    }

    public String getLicensePlate() { return licensePlate; }
    public VehicleCategory getCategory() { return category; }
    public String getEligibilityInfo() { return eligibilityInfo; }
    public VehicleStatus getStatus() { return status; }
    public void setStatus(VehicleStatus status) { this.status = status; }
    public LocalDateTime getEntryTime() { return entryTime; }
    public void setEntryTime(LocalDateTime entryTime) { this.entryTime = entryTime; }
    public String getSpaceId() { return spaceId; }
    public void setSpaceId(String spaceId) { this.spaceId = spaceId; }
    public long getWaitingSequence() { return waitingSequence; }
    public void setWaitingSequence(long waitingSequence) { this.waitingSequence = waitingSequence; }
    public LocalDateTime getArrivalTime() { return arrivalTime; }
    public void setArrivalTime(LocalDateTime arrivalTime) { this.arrivalTime = arrivalTime; }
}
