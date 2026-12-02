package parksmart;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import parksmart.service.BillingService;

class BillingServiceTest {
    private final BillingService billing = new BillingService(100);

    @Test
    void roundsEveryStartedHourUp() {
        assertEquals(100, billing.calculateFee(Duration.ofMinutes(20)));
        assertEquals(100, billing.calculateFee(Duration.ofMinutes(60)));
        assertEquals(200, billing.calculateFee(Duration.ofMinutes(90)));
        assertEquals(300, billing.calculateFee(Duration.ofMinutes(125)));
        assertEquals(200, billing.calculateFee(Duration.ofSeconds(3601)));
        assertEquals(100, billing.calculateFee(Duration.ofSeconds(1)));
    }

    @Test
    void zeroDurationCostsNothing() {
        assertEquals(0, billing.calculateFee(Duration.ZERO));
        assertEquals(0, billing.calculateBillableHours(Duration.ofSeconds(-5)));
    }

    @Test
    void rateIsConfigurable() {
        assertEquals(750, new BillingService(250).calculateFee(Duration.ofMinutes(125)));
    }
}
