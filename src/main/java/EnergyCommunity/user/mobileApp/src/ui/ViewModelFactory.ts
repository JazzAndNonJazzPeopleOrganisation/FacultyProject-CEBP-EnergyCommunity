import { AppContainer } from '../di/AppContainer';
import {
  AcceptProposalUseCase,
  GetForecastUseCase,
  GetHouseConfigUseCase,
  GetHouseMetricsUseCase,
  GetHouseStatusUseCase,
  LoginUseCase,
  LogoutUseCase,
  ManageHouseHardwareUseCase,
  NotifyProximityUseCase,
  ObserveCurrentUserUseCase,
  ObservePendingProposalsUseCase,
  RejectProposalUseCase,
} from '../domain/usecase/UseCases';
import {
  GeofenceManager,
  LocationProvider,
  ProximityDetector,
} from '../geolocation/Geolocation';

export interface LoginDependencies {
  login: LoginUseCase;
  logout: LogoutUseCase;
  observeUser: ObserveCurrentUserUseCase;
}

export interface HomeDependencies {
  getStatus: GetHouseStatusUseCase;
  getConfig: GetHouseConfigUseCase;
  getMetrics: GetHouseMetricsUseCase;
  observeProposals: ObservePendingProposalsUseCase;
  accept: AcceptProposalUseCase;
  reject: RejectProposalUseCase;
  notifyProximity: NotifyProximityUseCase;
  locationProvider: LocationProvider;
  proximityDetector: ProximityDetector;
  geofenceManager: GeofenceManager;
}

export interface ForecastDependencies {
  getConfig: GetHouseConfigUseCase;
  getForecast: GetForecastUseCase;
}

export interface ProposalsDependencies {
  observeProposals: ObservePendingProposalsUseCase;
  accept: AcceptProposalUseCase;
  reject: RejectProposalUseCase;
}

export interface SettingsDependencies {
  getConfig: GetHouseConfigUseCase;
  manageHardware: ManageHouseHardwareUseCase;
  logout: LogoutUseCase;
}

export class ViewModelFactory {
  constructor(private readonly c: AppContainer) {}

  createLoginDependencies(): LoginDependencies {
    return {
      login: new LoginUseCase(this.c.authRepository),
      logout: new LogoutUseCase(this.c.authRepository),
      observeUser: new ObserveCurrentUserUseCase(this.c.authRepository),
    };
  }

  createHomeDependencies(): HomeDependencies {
    return {
      getStatus: new GetHouseStatusUseCase(this.c.houseRepository),
      getConfig: new GetHouseConfigUseCase(this.c.houseRepository),
      getMetrics: new GetHouseMetricsUseCase(this.c.houseRepository),
      observeProposals: new ObservePendingProposalsUseCase(this.c.proposalRepository),
      accept: new AcceptProposalUseCase(this.c.proposalRepository),
      reject: new RejectProposalUseCase(this.c.proposalRepository),
      notifyProximity: new NotifyProximityUseCase(this.c.proximityRepository),
      locationProvider: this.c.locationProvider,
      proximityDetector: this.c.proximityDetector,
      geofenceManager: this.c.geofenceManager,
    };
  }

  createForecastDependencies(): ForecastDependencies {
    return {
      getConfig: new GetHouseConfigUseCase(this.c.houseRepository),
      getForecast: new GetForecastUseCase(this.c.forecastRepository),
    };
  }

  createProposalsDependencies(): ProposalsDependencies {
    return {
      observeProposals: new ObservePendingProposalsUseCase(this.c.proposalRepository),
      accept: new AcceptProposalUseCase(this.c.proposalRepository),
      reject: new RejectProposalUseCase(this.c.proposalRepository),
    };
  }

  createSettingsDependencies(): SettingsDependencies {
    return {
      getConfig: new GetHouseConfigUseCase(this.c.houseRepository),
      manageHardware: new ManageHouseHardwareUseCase(this.c.houseRepository),
      logout: new LogoutUseCase(this.c.authRepository),
    };
  }
}
