package parksmart.service;

import java.time.Duration;

/** Fee rule: every STARTED hour is billed. Fee = billable hours x hourly rate. */
public class BillingService {
    private final long hourlyRate;

    public BillingService(long hourlyRate) {
        if (hourlyRate < 0) throw new IllegalArgumentException("Hourly rate must not be negative.");
        this.hourlyRate = hourlyRate;
    }

    public long getHourlyRate() { return hourlyRate; }

    /** 0 for a zero/negative duration, otherwise at least 1; partial hours are rounded up. */
    public long calculateBillableHours(Duration parked) {
        if (parked.isNegative() || parked.isZero()) return 0;
        long seconds = parked.getSeconds() + (parked.getNano() > 0 ? 1 : 0);   // round sub-second up
        return (seconds + 3599) / 3600;                                          // integer ceiling division
    }

    public long calculateFee(Duration parked) {
        return calculateBillableHours(parked) * hourlyRate;
    }

    /** Display text only; never used for calculations. */
    public static String formatDuration(Duration d) {
        long total = Math.max(0, d.getSeconds());
        return (total / 3600) + " h " + ((total % 3600) / 60) + " min " + (total % 60) + " s";
    }
}
