import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RefundGuardTest {
    private RefundGuard guard;

    @BeforeEach
    void setUp() {
        guard = new RefundGuard(5_000);
        guard.recordPayment("pay_1", 20_000);
    }

    @Test
    void smallRefundIsApproved() {
        assertEquals(RefundGuard.Status.APPROVED, guard.request("k1", "pay_1", 5_000).status());
    }

    @Test
    void largeRefundWaitsForAPerson() {
        assertEquals(RefundGuard.Status.PENDING_APPROVAL, guard.request("k1", "pay_1", 5_001).status());
        assertEquals(RefundGuard.Status.APPROVED, guard.decide("k1", true).status());
        assertThrows(IllegalStateException.class, () -> guard.decide("k1", false));
    }

    @Test
    void retryReturnsTheSameRefund() {
        var first = guard.request("k1", "pay_1", 4_000);
        assertEquals(first, guard.request("k1", "pay_1", 4_000));
        assertThrows(IllegalStateException.class, () -> guard.request("k1", "pay_1", 4_001));
    }

    @Test
    void totalNeverExceedsThePayment() {
        guard.request("k1", "pay_1", 15_000);
        assertThrows(IllegalStateException.class, () -> guard.request("k2", "pay_1", 5_001));
        guard.decide("k1", false);
        assertDoesNotThrow(() -> guard.request("k2", "pay_1", 5_001));
    }

    @Test
    void badInputIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> guard.request("k1", "nope", 100));
        assertThrows(IllegalArgumentException.class, () -> guard.request("k1", "pay_1", 0));
    }
}
