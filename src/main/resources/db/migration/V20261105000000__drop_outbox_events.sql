-- Outbox removed together with Kafka; inter-service events will be reintroduced with RabbitMQ.
DROP TABLE IF EXISTS outbox_events;
