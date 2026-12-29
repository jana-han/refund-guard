import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Guards refunds: a repeated request never creates a second refund, the total never
 * exceeds the payment, and large refunds wait for a person. It never moves money.
 */
public class RefundGuard {
    public enum Status { APPROVED, PENDING_APPROVAL, REJECTED }

    public record Refund(String key, String paymentId, long amountMinor, Status status) {}

    private final long autoApproveLimitMinor;
    private final Map<String, Long> payments = new HashMap<>();
    private final Map<String, Refund> refunds = new HashMap<>();

    public RefundGuard(long autoApproveLimitMinor) {
        if (autoApproveLimitMinor < 0) throw new IllegalArgumentException("limit must not be negative");
        this.autoApproveLimitMinor = autoApproveLimitMinor;
    }

    public synchronized void recordPayment(String paymentId, long amountMinor) {
        if (amountMinor <= 0) throw new IllegalArgumentException("amount must be positive");
        if (payments.putIfAbsent(paymentId, amountMinor) != null) {
            throw new IllegalStateException("payment already recorded: " + paymentId);
        }
    }

    /** Amounts are in minor units, such as fils or cents. */
    public synchronized Refund request(String idempotencyKey, String paymentId, long amountMinor) {
        Objects.requireNonNull(idempotencyKey);
        Refund existing = refunds.get(idempotencyKey);
        if (existing != null) {
            if (!existing.paymentId().equals(paymentId) || existing.amountMinor() != amountMinor) {
                throw new IllegalStateException("idempotency key reused with different details");
            }
            return existing;
        }
        if (amountMinor <= 0) throw new IllegalArgumentException("amount must be positive");
        Long paid = payments.get(paymentId);
        if (paid == null) throw new IllegalArgumentException("unknown payment: " + paymentId);
        if (amountMinor > paid - committed(paymentId)) {
            throw new IllegalStateException("refunds would exceed the payment");
        }
        Status status = amountMinor <= autoApproveLimitMinor ? Status.APPROVED : Status.PENDING_APPROVAL;
        Refund refund = new Refund(idempotencyKey, paymentId, amountMinor, status);
        refunds.put(idempotencyKey, refund);
        return refund;
    }

    /** A person approves or rejects a pending refund. A decision is final. */
    public synchronized Refund decide(String idempotencyKey, boolean approve) {
        Refund refund = refunds.get(idempotencyKey);
        if (refund == null) throw new IllegalArgumentException("unknown refund: " + idempotencyKey);
        if (refund.status() != Status.PENDING_APPROVAL) {
            throw new IllegalStateException("refund is not pending");
        }
        Refund decided = new Refund(refund.key(), refund.paymentId(), refund.amountMinor(),
                approve ? Status.APPROVED : Status.REJECTED);
        refunds.put(idempotencyKey, decided);
        return decided;
    }

    /** Approved and pending refunds both count, so pending ones cannot be oversubscribed. */
    private long committed(String paymentId) {
        return refunds.values().stream()
                .filter(r -> r.paymentId().equals(paymentId) && r.status() != Status.REJECTED)
                .mapToLong(Refund::amountMinor)
                .sum();
    }
}
