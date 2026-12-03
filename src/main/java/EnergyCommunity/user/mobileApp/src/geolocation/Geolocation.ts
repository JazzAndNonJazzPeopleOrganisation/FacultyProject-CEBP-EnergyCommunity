import { GeoPoint, ProximityEvent } from '../domain/model/Models';
import { Observable } from '../domain/repository/Repositories';

/** Emite pozitia telefonului. Implementare reala in `impl/DeviceLocationProvider.ts`. */
export interface LocationProvider {
  locationUpdates(): Observable<GeoPoint>;
  lastKnownLocation(): Promise<GeoPoint | null>;
  /** Permite suprascrierea manuala a pozitiei (ex. simulator EV pentru demo). */
  setSimulatedLocation?(point: GeoPoint): void;
  /** Porneste/opreste o ruta simulata de apropiere catre casa. */
  startSimulatedApproach?(home: GeoPoint, startDistanceMeters?: number): void;
  stopSimulation?(): void;
  isSimulationActive?(): boolean;
}

/** Inregistreaza o zona (geofence) in jurul casei. */
export interface GeofenceManager {
  registerHomeGeofence(home: GeoPoint, radiusMeters: number): void;
  unregisterHomeGeofence(): void;
  getRegisteredGeofence?(): { home: GeoPoint; radiusMeters: number } | null;
}

/** Snapshot detaliat al distantei si starii de proximitate EV. */
export interface ProximitySnapshot {
  currentLocation: GeoPoint;
  homeLocation: GeoPoint;
  distanceMeters: number;
  radiusMeters: number;
  isInsideGeofence: boolean;
  lastEvent: ProximityEvent | null;
  updatedAt: string;
}

/** Decide cand utilizatorul "se apropie de casa" pe baza pozitiilor. */
export interface ProximityDetector {
  observe(home: GeoPoint, radiusMeters: number): Observable<ProximityEvent>;
  observeSnapshot?(home: GeoPoint, radiusMeters: number): Observable<ProximitySnapshot>;
  computeDistanceMeters?(a: GeoPoint, b: GeoPoint): number;
}
