package parksmart.model;

import java.time.LocalDateTime;

/** One row of the ParkingSessions table. Active sessions have no exit time / fee yet. */
public record ParkingSession(
        long sessionId,
        String licensePlate,
        String category,
        String spaceId,
        LocalDateTime entryTime,
        LocalDateTime exitTime,
        Long durationSeconds,
        long hourlyRate,
        Long totalFee,
        String status) {
}
