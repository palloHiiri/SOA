SLOW_TEST_ORDER = {
    "test_payments_session_attempts_cancellation_and_idempotency": 0,
    "test_nats_invalid_messages_are_terminally_rejected": 1,
    "test_nats_booking_request_rejects_unknown_ticket": 2,
    "test_nats_inbox_retries_transient_processing_error": 3,
    "test_nats_booking_confirmation_refund_and_duplicate_delivery": 4,
    "test_nats_booking_cancellation_tombstone_and_stale_order": 5,
    "test_nats_business_failures_and_multi_ticket_atomicity": 6,
    "test_orders_purchase_saga_success_refund_and_expiry_compensation": 7,
}


def pytest_collection_modifyitems(items):
    items.sort(
        key=lambda item: (
            item.originalname in SLOW_TEST_ORDER,
            SLOW_TEST_ORDER.get(item.originalname, -1),
        )
    )
