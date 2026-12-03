import { AppContainer } from '../../di/AppContainer';
import {
  AggregatedMetrics,
  BatteryActionType,
  BatteryProposal,
  BatteryStatus,
  BatteryUnit,
  Forecast,
  ForecastPoint,
  GeoPoint,
  HouseConfig,
  HouseStatus,
  PanelOrientation,
  ProposalStatus,
  ProximityEvent,
  Result,
  SolarPanelUnit,
  User,
  UserRole,
} from '../../domain/model/Models';
import {
  AdminRepository,
  AuthRepository,
  ForecastRepository,
  HouseRepository,
  Observable,
  ProposalRepository,
  ProximityRepository,
  Unsubscribe,
} from '../../domain/repository/Repositories';
import {
  DeviceLocationProvider,
  HaversineProximityDetector,
  InMemoryGeofenceManager,
} from '../../geolocation/impl/DeviceGeolocation';

const FAKE_DELAY_MS = 200;
const fakeHome: GeoPoint = { latitude: 45.7489, longitude: 21.2087 }; // Timisoara

const fakeUser: User = {
  id: '1',
  name: 'Ion Popescu',
  email: 'user@test.com',
  phone: '+40722123456',
  role: UserRole.USER,
  houseId: '1',
};

const fakeAdmin: User = {
  id: '0',
  name: 'Admin Comunitate',
  email: 'admin@test.com',
  phone: '+40744000111',
  role: UserRole.ADMIN,
  houseId: null,
};

const initialBatteries: BatteryUnit[] = [
  {
    id: 1,
    model: 'Tesla Powerwall 3',
    capacityKwh: 13.5,
    currentChargePercentage: 75,
    maxPowerKw: 5.0,
    status: BatteryStatus.IDLE,
  },
];

const initialSolarPanels: SolarPanelUnit[] = [
  {
    id: 1,
    model: 'SunPower Maxeon 6',
    maxCapacityKw: 6.5,
    efficiency: 22.8,
    orientation: PanelOrientation.SOUTH,
  },
];

const fakeHouse: HouseConfig = {
  houseId: '1',
  ownerId: '1',
  name: 'Casa Timisoara Nord',
  address: 'Str. Vasile Parvan nr. 2, Timisoara',
  location: fakeHome,
  currentConsumptionKw: 1.8,
  batteryCapacityKwh: 13.5,
  solarPanelCount: 1,
  batteries: initialBatteries,
  solarPanels: initialSolarPanels,
};

const delay = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms));

class StateStream<T> implements Observable<T> {
  private listeners = new Set<(value: T) => void>();

  constructor(private currentValue: T) {}

  get value(): T {
    return this.currentValue;
  }

  set value(next: T) {
    this.currentValue = next;
    this.listeners.forEach((listener) => listener(next));
  }

  subscribe(listener: (value: T) => void): Unsubscribe {
    this.listeners.add(listener);
    listener(this.currentValue);
    return () => {
      this.listeners.delete(listener);
    };
  }

  map<R>(transform: (value: T) => R): Observable<R> {
    return {
      subscribe: (listener: (value: R) => void): Unsubscribe =>
        this.subscribe((val) => listener(transform(val))),
    };
  }
}

export class FakeAuthRepository implements AuthRepository {
  private readonly user = new StateStream<User | null>(null);

  async login(email: string, password: string): Promise<Result<User>> {
    await delay(FAKE_DELAY_MS);
    const normalized = email.trim().toLowerCase();
    const found =
      [fakeUser, fakeAdmin].find((u) => u.email.toLowerCase() === normalized) ??
      (normalized.includes('admin') ? fakeAdmin : fakeUser);
    if (normalized && password.length > 0) {
      this.user.value = found;
      return Result.success(found);
    }
    return Result.failure('Introduceti email si parola');
  }

  async logout(): Promise<void> {
    this.user.value = null;
  }

  currentUser(): Observable<User | null> {
    return this.user;
  }
}

export class FakeHouseRepository implements HouseRepository {
  private batteries: BatteryUnit[] = [...initialBatteries];
  private solarPanels: SolarPanelUnit[] = [...initialSolarPanels];
  private evApproaching = false;

  setEvApproaching(approaching: boolean): void {
    this.evApproaching = approaching;
  }

  async getHouseStatus(houseId: string): Promise<Result<HouseStatus>> {
    await delay(FAKE_DELAY_MS);
    const totalCap = this.batteries.reduce((sum, b) => sum + b.capacityKwh, 0);
    const avgCharge =
      this.batteries.length > 0
        ? Math.round(
            this.batteries.reduce((sum, b) => sum + b.currentChargePercentage, 0) /
              this.batteries.length,
          )
        : 0;
    return Result.success({
      houseId,
      batteryLevelPercent: avgCharge,
      batteryCapacityKwh: totalCap,
      currentConsumptionKw: 1.8,
      currentSolarProductionKw: 4.2,
      evApproachingHome: this.evApproaching,
      updatedAt: new Date().toISOString(),
    });
  }

  async getHouseConfig(houseId: string): Promise<Result<HouseConfig>> {
    await delay(FAKE_DELAY_MS);
    const totalCap = this.batteries.reduce((sum, b) => sum + b.capacityKwh, 0);
    return Result.success({
      ...fakeHouse,
      houseId,
      batteryCapacityKwh: totalCap,
      solarPanelCount: this.solarPanels.length,
      batteries: [...this.batteries],
      solarPanels: [...this.solarPanels],
    });
  }

  async getHouseMetrics(houseId: string): Promise<Result<AggregatedMetrics>> {
    await delay(FAKE_DELAY_MS);
    const now = new Date();
    const start = new Date(now.getTime() - 24 * 3600_000);
    return Result.success({
      houseId,
      averageConsumptionKw: 1.65,
      peakConsumptionKw: 3.9,
      totalConsumptionKwh: 18.4,
      totalSolarProductionKwh: 26.8,
      netEnergyBalanceKwh: 8.4,
      periodStart: start.toISOString(),
      periodEnd: now.toISOString(),
    });
  }

  async getBatteries(_houseId: string): Promise<Result<BatteryUnit[]>> {
    await delay(FAKE_DELAY_MS);
    return Result.success([...this.batteries]);
  }

  async addBattery(_houseId: string, battery: BatteryUnit): Promise<Result<BatteryUnit>> {
    await delay(FAKE_DELAY_MS);
    const created: BatteryUnit = { ...battery, id: Date.now() };
    this.batteries = [...this.batteries, created];
    return Result.success(created);
  }

  async updateBattery(batteryId: number, battery: BatteryUnit): Promise<Result<BatteryUnit>> {
    await delay(FAKE_DELAY_MS);
    const updated: BatteryUnit = { ...battery, id: batteryId };
    this.batteries = this.batteries.map((b) => (b.id === batteryId ? updated : b));
    return Result.success(updated);
  }

  async deleteBattery(batteryId: number): Promise<Result<void>> {
    await delay(FAKE_DELAY_MS);
    this.batteries = this.batteries.filter((b) => b.id !== batteryId);
    return Result.success(undefined);
  }

  async getSolarPanels(_houseId: string): Promise<Result<SolarPanelUnit[]>> {
    await delay(FAKE_DELAY_MS);
    return Result.success([...this.solarPanels]);
  }

  async addSolarPanel(
    _houseId: string,
    panel: SolarPanelUnit,
  ): Promise<Result<SolarPanelUnit>> {
    await delay(FAKE_DELAY_MS);
    const created: SolarPanelUnit = { ...panel, id: Date.now() };
    this.solarPanels = [...this.solarPanels, created];
    return Result.success(created);
  }

  async updateSolarPanel(
    panelId: number,
    panel: SolarPanelUnit,
  ): Promise<Result<SolarPanelUnit>> {
    await delay(FAKE_DELAY_MS);
    const updated: SolarPanelUnit = { ...panel, id: panelId };
    this.solarPanels = this.solarPanels.map((p) => (p.id === panelId ? updated : p));
    return Result.success(updated);
  }

  async deleteSolarPanel(panelId: number): Promise<Result<void>> {
    await delay(FAKE_DELAY_MS);
    this.solarPanels = this.solarPanels.filter((p) => p.id !== panelId);
    return Result.success(undefined);
  }
}

export class FakeForecastRepository implements ForecastRepository {
  async getForecast(location: GeoPoint): Promise<Result<Forecast>> {
    await delay(FAKE_DELAY_MS);
    const now = new Date();
    now.setMinutes(0, 0, 0);
    const points: ForecastPoint[] = Array.from({ length: 24 }, (_, h) => {
      const hourOfDay = (now.getHours() + h) % 24;
      const isDaylight = hourOfDay >= 7 && hourOfDay <= 19;
      const solarPeak = isDaylight
        ? Math.round(Math.sin(((hourOfDay - 7) / 12) * Math.PI) * 850)
        : 0;
      const isEveningPeak = hourOfDay >= 18 && hourOfDay <= 21;
      const price = isEveningPeak
        ? Number((0.42 + (hourOfDay - 17) * 0.05).toFixed(2))
        : Number((0.14 + (hourOfDay % 5) * 0.02).toFixed(2));
      return {
        time: new Date(now.getTime() + h * 3600_000).toISOString(),
        solarRadiationWm2: solarPeak,
        pricePerKwh: price,
      };
    });
    return Result.success({
      latitude: location.latitude,
      longitude: location.longitude,
      regionName: 'Timisoara, RO',
      generatedAt: now.toISOString(),
      horizonHours: 24,
      points,
    });
  }
}

export class FakeProposalRepository implements ProposalRepository {
  private readonly proposals = new StateStream<BatteryProposal[]>([
    {
      id: 'p-1',
      houseId: '1',
      description: 'Vinde 40% din baterie la varful de tarif de la 19:00',
      reasoning:
        'Productia solara de la pranz incarca bateria la 95%, iar pretul retelei urca la 0.57 EUR/kWh la ora 19:00.',
      actionType: BatteryActionType.SELL_TO_GRID,
      sellPercent: 40,
      executeAt: new Date(Date.now() + 4 * 3600_000).toISOString(),
      estimatedProfit: 4.85,
      status: ProposalStatus.PENDING,
      createdAt: new Date().toISOString(),
    },
    {
      id: 'p-2',
      houseId: '1',
      description: 'Incarca bateria din surplusul solar intre 12:00 - 15:00',
      reasoning:
        'Radiatia solara estimata depaseste 800 W/m2 la pranz, acoperind consumul casei si stocand 5.4 kWh.',
      actionType: BatteryActionType.CHARGE_FROM_SOLAR,
      sellPercent: 35,
      executeAt: new Date(Date.now() + 2 * 3600_000).toISOString(),
      estimatedProfit: 2.3,
      status: ProposalStatus.PENDING,
      createdAt: new Date().toISOString(),
    },
  ]);

  observePendingProposals(houseId: string): Observable<BatteryProposal[]> {
    return this.proposals.map((list) =>
      list.filter((p) => p.houseId === houseId && p.status === ProposalStatus.PENDING),
    );
  }

  accept(proposalId: string): Promise<Result<void>> {
    return this.update(proposalId, ProposalStatus.ACCEPTED);
  }

  reject(proposalId: string): Promise<Result<void>> {
    return this.update(proposalId, ProposalStatus.REJECTED);
  }

  private async update(id: string, status: ProposalStatus): Promise<Result<void>> {
    await delay(FAKE_DELAY_MS);
    if (!this.proposals.value.some((p) => p.id === id)) {
      return Result.failure(`Propunere inexistenta: ${id}`);
    }
    this.proposals.value = this.proposals.value.map((p) =>
      p.id === id ? { ...p, status } : p,
    );
    return Result.success(undefined);
  }
}

export class FakeProximityRepository implements ProximityRepository {
  readonly received: Array<{ houseId: string; event: ProximityEvent }> = [];

  constructor(private readonly houseRepo?: FakeHouseRepository) {}

  async notifyProximity(houseId: string, event: ProximityEvent): Promise<Result<void>> {
    this.received.push({ houseId, event });
    this.houseRepo?.setEvApproaching(event === ProximityEvent.APPROACHING_HOME);
    return Result.success(undefined);
  }
}

export class FakeAdminRepository implements AdminRepository {
  private readonly houses: HouseConfig[] = [fakeHouse];

  async listUsers(): Promise<Result<User[]>> {
    return Result.success([fakeUser, fakeAdmin]);
  }

  async listHouses(): Promise<Result<HouseConfig[]>> {
    return Result.success([...this.houses]);
  }

  async updateHouse(config: HouseConfig): Promise<Result<HouseConfig>> {
    const idx = this.houses.findIndex((h) => h.houseId === config.houseId);
    if (idx < 0) {
      return Result.failure(`Casa inexistenta: ${config.houseId}`);
    }
    this.houses[idx] = config;
    return Result.success(config);
  }
}

export class FakeAppContainer implements AppContainer {
  readonly authRepository = new FakeAuthRepository();
  readonly houseRepository = new FakeHouseRepository();
  readonly forecastRepository = new FakeForecastRepository();
  readonly proposalRepository = new FakeProposalRepository();
  readonly proximityRepository = new FakeProximityRepository(this.houseRepository);
  readonly adminRepository = new FakeAdminRepository();
  readonly locationProvider = new DeviceLocationProvider(fakeHome);
  readonly geofenceManager = new InMemoryGeofenceManager();
  readonly proximityDetector = new HaversineProximityDetector(
    this.locationProvider,
    this.geofenceManager,
  );
}
