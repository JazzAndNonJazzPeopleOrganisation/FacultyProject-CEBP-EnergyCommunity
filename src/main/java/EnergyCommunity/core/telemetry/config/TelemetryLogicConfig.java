package EnergyCommunity.core.telemetry.config;

import EnergyCommunity.core.telemetry.client.HouseConfigurationProvider;
import EnergyCommunity.core.telemetry.client.impl.CachingHouseConfigurationProvider;
import EnergyCommunity.core.telemetry.client.impl.CoreHouseMapper;
import EnergyCommunity.core.telemetry.client.impl.HttpHouseConfigurationProvider;
import EnergyCommunity.core.telemetry.client.impl.JavaNetHttpTextTransport;
import EnergyCommunity.core.telemetry.optimization.BatteryScheduleExecutionService;
import EnergyCommunity.core.telemetry.optimization.BatteryScheduleLookup;
import EnergyCommunity.core.telemetry.optimization.impl.DefaultBatteryScheduleExecutionService;
import EnergyCommunity.core.telemetry.provider.EnergyTariffProvider;
import EnergyCommunity.core.telemetry.provider.SolarRadiationProvider;
import EnergyCommunity.core.telemetry.provider.impl.DiurnalSolarRadiationProvider;
import EnergyCommunity.core.telemetry.provider.impl.FallbackSolarRadiationProvider;
import EnergyCommunity.core.telemetry.provider.impl.OpenMeteoSolarRadiationProvider;
import EnergyCommunity.core.telemetry.provider.impl.TimeOfUseEnergyTariffProvider;
import EnergyCommunity.core.telemetry.repository.TelemetryProjectionRepository;
import EnergyCommunity.core.telemetry.repository.TelemetryTimeSeriesRepository;
import EnergyCommunity.core.telemetry.service.ForecastService;
import EnergyCommunity.core.telemetry.service.HouseStatusService;
import EnergyCommunity.core.telemetry.service.TelemetryAggregationService;
import EnergyCommunity.core.telemetry.service.impl.DefaultForecastService;
import EnergyCommunity.core.telemetry.service.impl.DefaultHouseStatusService;
import EnergyCommunity.core.telemetry.service.impl.DefaultTelemetryAggregationService;
import EnergyCommunity.core.telemetry.simulation.TelemetrySimulationService;
import EnergyCommunity.core.telemetry.simulation.impl.BatteryStateModel;
import EnergyCommunity.core.telemetry.simulation.impl.DefaultTelemetrySimulationService;
import EnergyCommunity.core.telemetry.simulation.impl.HouseholdLoadModel;
import EnergyCommunity.core.telemetry.simulation.impl.SimulationTickPublisher;
import EnergyCommunity.core.telemetry.simulation.impl.SolarOutputModel;
import EnergyCommunity.messageBroker.consumer.ProjectionUpdatingTelemetryEventConsumer;
import EnergyCommunity.messageBroker.consumer.TelemetryEventConsumer;
import EnergyCommunity.messageBroker.producer.TelemetryEventPublisher;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.time.Clock;
import java.time.Duration;

/**
 * Spring configuration wiring all Member 2 telemetry business logic, providers,
 * broker consumer, schedule execution engine, and simulation components under the
 * {@code telemetry} profile.
 */
@Configuration
@Profile("telemetry")
@EnableConfigurationProperties({
        TelemetryCoreClientProperties.class,
        TelemetryForecastProperties.class,
        TelemetrySimulationProperties.class,
        TelemetryWebProperties.class
})
public class TelemetryLogicConfig {

    @Bean
    @ConditionalOnMissingBean(Clock.class)
    public Clock telemetryClock() {
        return Clock.systemUTC();
    }

    @Bean
    public CoreHouseMapper coreHouseMapper() {
        return new CoreHouseMapper();
    }

    @Bean
    public CachingHouseConfigurationProvider houseConfigurationProvider(
            TelemetryCoreClientProperties properties,
            CoreHouseMapper mapper,
            Clock clock) {
        HttpHouseConfigurationProvider remote = new HttpHouseConfigurationProvider(
                new JavaNetHttpTextTransport(properties.getRequestTimeout()),
                mapper,
                properties.getBaseUrl(),
                properties.isDemoFallbackEnabled()
        );
        return new CachingHouseConfigurationProvider(remote, properties.getCacheTtl(), clock);
    }

    @Bean
    public SolarRadiationProvider solarRadiationProvider(TelemetryForecastProperties properties) {
        DiurnalSolarRadiationProvider diurnal = new DiurnalSolarRadiationProvider(properties.getPeakIrradianceWm2());
        OpenMeteoSolarRadiationProvider openMeteo = new OpenMeteoSolarRadiationProvider(
                new JavaNetHttpTextTransport(properties.getRequestTimeout()),
                properties.getOpenMeteoBaseUrl()
        );
        return new FallbackSolarRadiationProvider(openMeteo, diurnal, properties.isOpenMeteoEnabled());
    }

    @Bean
    public EnergyTariffProvider energyTariffProvider(TelemetryForecastProperties properties, Clock clock) {
        return new TimeOfUseEnergyTariffProvider(properties, clock);
    }

    @Bean
    public DefaultBatteryScheduleExecutionService batteryScheduleExecutionService(Clock clock) {
        return new DefaultBatteryScheduleExecutionService(Duration.ofHours(2), clock);
    }

    @Bean
    public ForecastService forecastService(
            SolarRadiationProvider solarProvider,
            EnergyTariffProvider tariffProvider,
            TelemetryProjectionRepository projectionRepository,
            HouseConfigurationProvider configProvider,
            TelemetryForecastProperties properties,
            Clock clock) {
        return new DefaultForecastService(
                solarProvider,
                tariffProvider,
                projectionRepository,
                configProvider,
                properties,
                clock
        );
    }

    @Bean
    public HouseStatusService houseStatusService(
            TelemetryProjectionRepository projectionRepository,
            HouseConfigurationProvider configProvider,
            TelemetryEventPublisher eventPublisher,
            BatteryScheduleExecutionService scheduleExecutionService,
            Clock clock) {
        return new DefaultHouseStatusService(
                projectionRepository,
                configProvider,
                eventPublisher,
                scheduleExecutionService,
                clock
        );
    }

    @Bean
    public TelemetryAggregationService telemetryAggregationService(
            TelemetryTimeSeriesRepository timeSeriesRepository,
            TelemetryProjectionRepository projectionRepository,
            HouseConfigurationProvider configProvider,
            Clock clock) {
        return new DefaultTelemetryAggregationService(
                timeSeriesRepository,
                projectionRepository,
                configProvider,
                clock
        );
    }

    @Bean
    public TelemetryEventConsumer telemetryEventConsumer(
            TelemetryProjectionRepository projectionRepository,
            TelemetryTimeSeriesRepository timeSeriesRepository,
            HouseConfigurationProvider configProvider,
            BatteryScheduleExecutionService scheduleExecutionService,
            Clock clock) {
        return new ProjectionUpdatingTelemetryEventConsumer(
                projectionRepository,
                timeSeriesRepository,
                configProvider,
                scheduleExecutionService,
                clock
        );
    }

    @Bean
    public HouseholdLoadModel householdLoadModel() {
        return new HouseholdLoadModel();
    }

    @Bean
    public SolarOutputModel solarOutputModel(SolarRadiationProvider solarRadiationProvider) {
        return new SolarOutputModel(solarRadiationProvider);
    }

    @Bean
    public BatteryStateModel batteryStateModel() {
        return new BatteryStateModel();
    }

    @Bean
    public SimulationTickPublisher simulationTickPublisher(TelemetryEventPublisher eventPublisher) {
        return new SimulationTickPublisher(eventPublisher);
    }

    @Bean
    public TelemetrySimulationService telemetrySimulationService(
            HouseConfigurationProvider configProvider,
            TelemetryProjectionRepository projectionRepository,
            BatteryScheduleExecutionService scheduleExecutionService,
            BatteryScheduleLookup scheduleLookup,
            EnergyTariffProvider tariffProvider,
            HouseholdLoadModel loadModel,
            SolarOutputModel solarModel,
            BatteryStateModel batteryModel,
            SimulationTickPublisher tickPublisher,
            TelemetrySimulationProperties properties,
            Clock clock) {
        return new DefaultTelemetrySimulationService(
                configProvider,
                projectionRepository,
                scheduleExecutionService,
                scheduleLookup,
                tariffProvider,
                loadModel,
                solarModel,
                batteryModel,
                tickPublisher,
                properties,
                clock
        );
    }
}
