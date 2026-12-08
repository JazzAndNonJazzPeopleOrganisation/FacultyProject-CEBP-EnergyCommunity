package EnergyCommunity.messageBroker.topology;

/**
 * Defines the hierarchical topic routing keys and queue suffixes used by the
 * RabbitMQ {@code TopicExchange} for event-driven telemetry distribution.
 * <p>
 * Topic-based routing decouples event producers from consumer topologies:
 * producers publish to semantic keys (e.g. {@code energy.telemetry.meter.42}),
 * while independent microservices bind durable queues using wildcard patterns
 * (e.g. {@code energy.telemetry.meter.*} or {@code energy.telemetry.#}).
 */
public enum BrokerTopicRoute {

    METER_READING("energy.telemetry.meter", "meter.queue", true),
    SOLAR_GENERATION("energy.telemetry.solar", "solar.queue", true),
    BATTERY_TELEMETRY("energy.telemetry.battery", "battery.queue", true),
    DYNAMIC_PRICE("energy.market.price", "price.queue", false),
    EV_PROXIMITY("energy.ev.proximity", "ev.proximity.queue", true),
    PROPOSAL_ACCEPTED("energy.proposal.accepted", "proposal.accepted.queue", true);

    private final String baseTopic;
    private final String queueSuffix;
    private final boolean houseScoped;

    BrokerTopicRoute(String baseTopic, String queueSuffix, boolean houseScoped) {
        this.baseTopic = baseTopic;
        this.queueSuffix = queueSuffix;
        this.houseScoped = houseScoped;
    }

    public String baseTopic() {
        return baseTopic;
    }

    public String queueSuffix() {
        return queueSuffix;
    }

    public boolean isHouseScoped() {
        return houseScoped;
    }

    public String bindingPattern() {
        return houseScoped ? baseTopic + ".*" : baseTopic;
    }

    public String routingKey() {
        return houseScoped ? baseTopic + ".global" : baseTopic;
    }

    public String routingKeyForHouse(Long houseId) {
        if (!houseScoped) {
            return baseTopic;
        }
        String suffix = (houseId != null) ? String.valueOf(houseId) : "unknown";
        return baseTopic + "." + suffix;
    }

    public String queueName(String queuePrefix) {
        String normalizedPrefix = (queuePrefix == null || queuePrefix.isBlank())
                ? "telemetry"
                : queuePrefix.trim();
        return normalizedPrefix + "." + queueSuffix;
    }
}
