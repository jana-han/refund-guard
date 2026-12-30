# refund-guard

A small Java example of three rules for refunds:

1. A retried request with the same idempotency key never creates a second refund.
2. Approved and pending refunds together never exceed the payment.
3. Refunds above a limit wait for a person to approve them.

It holds data in memory and never moves money. It is an example, not a production service.

## Run the tests

Needs Java 17 or later and Maven.

```
mvn test
```

## License

MIT. See [LICENSE](LICENSE).
