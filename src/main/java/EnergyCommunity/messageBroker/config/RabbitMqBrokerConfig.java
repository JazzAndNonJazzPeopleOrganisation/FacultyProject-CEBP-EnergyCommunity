package EnergyCommunity.messageBroker.config;

import EnergyCommunity.messageBroker.connection.MessageBrokerConnection;
import EnergyCommunity.messageBroker.connection.RabbitMqMessageBrokerConnection;
import EnergyCommunity.messageBroker.consumer.TelemetryEventConsumer;
import EnergyCommunity.messageBroker.producer.InMemoryTelemetryEventBus;
import EnergyCommunity.messageBroker.producer.RabbitMqTelemetryEventPublisher;
import EnergyCommunity.messageBroker.producer.TelemetryEventPublisher;
import EnergyCommunity.messageBroker.topology.BrokerTopicRoute;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;

import java.util.ArrayList;
import java.util.List;

/**
 * Spring AMQP configuration for the RabbitMQ topic-based event streaming topology.
 * Active only under the {@code telemetry} profile so Member 1's Core service remains unaffected.
 */
@Configuration
@Profile("telemetry")
@EnableRabbit
@EnableConfigurationProperties(BrokerProperties.class)
public class RabbitMqBrokerConfig {

    @Bean
    public ConnectionFactory rabbitConnectionFactory(BrokerProperties properties) {
        CachingConnectionFactory factory = new CachingConnectionFactory(properties.getHost(), properties.getPort());
        factory.setUsername(properties.getUsername());
        factory.setPassword(properties.getPassword());
        factory.setVirtualHost(properties.getVirtualHost());
        return factory;
    }

    @Bean
    public MessageConverter brokerJacksonMessageConverter() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return new Jackson2JsonMessageConverter(mapper);
    }

    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        RabbitAdmin admin = new RabbitAdmin(connectionFactory);
        admin.setIgnoreDeclarationExceptions(true);
        return admin;
    }

    @Bean
    public TopicExchange energyCommunityTopicExchange(BrokerProperties properties) {
        return new TopicExchange(properties.getExchangeName(), true, false);
    }

    @Bean
    public Declarables telemetryTopicQueuesAndBindings(TopicExchange exchange, BrokerProperties properties) {
        List<Declarable> declarables = new ArrayList<>();
        for (BrokerTopicRoute route : BrokerTopicRoute.values()) {
            Queue queue = QueueBuilder.durable(properties.queueNameFor(route)).build();
            Binding binding = BindingBuilder.bind(queue).to(exchange).with(route.bindingPattern());
            declarables.add(queue);
            declarables.add(binding);
        }
        return new Declarables(declarables);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter converter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(converter);
        return template;
    }

    @Bean(name = "rabbitListenerContainerFactory")
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            MessageConverter converter,
            BrokerProperties properties) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(converter);
        factory.setMissingQueuesFatal(false);
        factory.setRecoveryInterval(properties.getRecoveryIntervalMs());
        factory.setAutoStartup(properties.isListenerAutoStartup());
        return factory;
    }

    @Bean
    public InMemoryTelemetryEventBus inMemoryTelemetryEventBus(
            ObjectProvider<TelemetryEventConsumer> consumersProvider) {
        InMemoryTelemetryEventBus bus = new InMemoryTelemetryEventBus();
        consumersProvider.orderedStream().forEach(bus::registerConsumer);
        return bus;
    }

    @Bean
    public MessageBrokerConnection messageBrokerConnection(
            ConnectionFactory connectionFactory,
            BrokerProperties properties) {
        RabbitMqMessageBrokerConnection connection = new RabbitMqMessageBrokerConnection(
                connectionFactory,
                properties.isInMemoryFallbackEnabled()
        );
        connection.connect();
        return connection;
    }

    @Bean
    @Primary
    public TelemetryEventPublisher telemetryEventPublisher(
            RabbitTemplate rabbitTemplate,
            BrokerProperties properties,
            InMemoryTelemetryEventBus fallbackBus) {
        return new RabbitMqTelemetryEventPublisher(
                rabbitTemplate,
                properties.getExchangeName(),
                fallbackBus,
                properties.isInMemoryFallbackEnabled()
        );
    }
}
