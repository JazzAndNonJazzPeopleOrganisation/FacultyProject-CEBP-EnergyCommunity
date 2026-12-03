import { GeoPoint, ProximityEvent } from '../../domain/model/Models';
import { Observable, Unsubscribe } from '../../domain/repository/Repositories';
import {
  GeofenceManager,
  LocationProvider,
  ProximityDetector,
  ProximitySnapshot,
} from '../Geolocation';

const EARTH_RADIUS_METERS = 6_371_000;
const DEFAULT_HOME: GeoPoint = { latitude: 45.7489, longitude: 21.2087 }; // Timisoara

/**
 * Calculeaza distanta in metri intre doua coordonate GPS folosind formula Haversine.
 */
export function haversineDistanceMeters(a: GeoPoint, b: GeoPoint): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(b.latitude - a.latitude);
  const dLon = toRad(b.longitude - a.longitude);
  const lat1 = toRad(a.latitude);
  const lat2 = toRad(b.latitude);

  const sinDLat = Math.sin(dLat / 2);
  const sinDLon = Math.sin(dLon / 2);
  const h =
    sinDLat * sinDLat + Math.cos(lat1) * Math.cos(lat2) * sinDLon * sinDLon;
  const c = 2 * Math.atan2(Math.sqrt(h), Math.sqrt(Math.max(0, 1 - h)));
  return Math.round(EARTH_RADIUS_METERS * c);
}

/**
 * deplaseaza un punct GPS pe directia Nord-Est cu `distanceMeters` fata de `origin`.
 */
export function offsetGeoPoint(origin: GeoPoint, distanceMeters: number, bearingDeg = 45): GeoPoint {
  const bearingRad = (bearingDeg * Math.PI) / 180;
  const dLat = (distanceMeters * Math.cos(bearingRad)) / 111_320;
  const cosLat = Math.max(0.01, Math.cos((origin.latitude * Math.PI) / 180));
  const dLon = (distanceMeters * Math.sin(bearingRad)) / (111_320 * cosLat);
  return {
    latitude: Number((origin.latitude + dLat).toFixed(6)),
    longitude: Number((origin.longitude + dLon).toFixed(6)),
  };
}

/**
 * Provider de locatie hibrid:
 * 1. Foloseste `navigator.geolocation` din React Native / Web atunci cand este disponibil si simularea este oprita.
 * 2. Ofera control manual (`setSimulatedLocation`) si simulare automata de apropiere EV (`startSimulatedApproach`)
 *    pentru demonstratii in laborator fara deplasare fizica.
 */
export class DeviceLocationProvider implements LocationProvider {
  private currentPoint: GeoPoint;
  private readonly listeners = new Set<(point: GeoPoint) => void>();
  private simulationTimer: ReturnType<typeof setInterval> | null = null;
  private watchId: number | null = null;
  private simulating = false;

  constructor(initialLocation: GeoPoint = DEFAULT_HOME) {
    // Pornim implicit la ~2.2 km de casa pentru a putea demonstra trecerea pragului de 1.5 km
    this.currentPoint = offsetGeoPoint(initialLocation, 2200);
  }

  locationUpdates(): Observable<GeoPoint> {
    return {
      subscribe: (listener: (value: GeoPoint) => void): Unsubscribe => {
        this.listeners.add(listener);
        listener(this.currentPoint);
        this.ensureNativeWatchStarted();

        return () => {
          this.listeners.delete(listener);
          if (this.listeners.size === 0) {
            this.stopNativeWatch();
          }
        };
      },
    };
  }

  async lastKnownLocation(): Promise<GeoPoint | null> {
    return this.currentPoint;
  }

  setSimulatedLocation(point: GeoPoint): void {
    this.stopSimulationTimer();
    this.simulating = true;
    this.emit(point);
  }

  startSimulatedApproach(home: GeoPoint, startDistanceMeters = 2800): void {
    this.stopSimulationTimer();
    this.simulating = true;

    let currentDistance = startDistanceMeters;
    this.emit(offsetGeoPoint(home, currentDistance));

    this.simulationTimer = setInterval(() => {
      // Avansam cu 350m la fiecare 1.5 secunde spre casa
      currentDistance = Math.max(0, currentDistance - 350);
      this.emit(offsetGeoPoint(home, currentDistance));

      if (currentDistance <= 50) {
        this.stopSimulationTimer();
      }
    }, 1500);
  }

  stopSimulation(): void {
    this.stopSimulationTimer();
    this.simulating = false;
  }

  isSimulationActive(): boolean {
    return this.simulationTimer !== null;
  }

  private emit(point: GeoPoint): void {
    this.currentPoint = point;
    this.listeners.forEach((listener) => listener(point));
  }

  private stopSimulationTimer(): void {
    if (this.simulationTimer !== null) {
      clearInterval(this.simulationTimer);
      this.simulationTimer = null;
    }
  }

  private ensureNativeWatchStarted(): void {
    if (this.watchId !== null || this.simulating) {
      return;
    }
    const nav = typeof navigator !== 'undefined' ? (navigator as unknown as {
      geolocation?: {
        watchPosition?: (
          success: (pos: { coords: { latitude: number; longitude: number } }) => void,
          error?: (err: unknown) => void,
          options?: Record<string, unknown>,
        ) => number;
      };
    }) : undefined;

    if (nav?.geolocation?.watchPosition) {
      try {
        this.watchId = nav.geolocation.watchPosition(
          (pos) => {
            if (!this.simulating && pos?.coords) {
              this.emit({
                latitude: pos.coords.latitude,
                longitude: pos.coords.longitude,
              });
            }
          },
          () => {
            // Pastram ultima locatie cunoscuta/simulata daca permisiunea GPS este refuzata
          },
          { enableHighAccuracy: true, distanceFilter: 25, maximumAge: 5000 },
        );
      } catch {
        // Fallback silentios pe locatia simulata
      }
    }
  }

  private stopNativeWatch(): void {
    if (this.watchId === null) {
      return;
    }
    const nav = typeof navigator !== 'undefined' ? (navigator as unknown as {
      geolocation?: { clearWatch?: (id: number) => void };
    }) : undefined;
    try {
      nav?.geolocation?.clearWatch?.(this.watchId);
    } catch {
      // ignore
    }
    this.watchId = null;
  }
}

/**
 * Manager de Geofence in memorie pentru zona de proximitate a locuintei (ex. raza 1500m).
 */
export class InMemoryGeofenceManager implements GeofenceManager {
  private activeGeofence: { home: GeoPoint; radiusMeters: number } | null = null;

  registerHomeGeofence(home: GeoPoint, radiusMeters: number): void {
    this.activeGeofence = { home, radiusMeters };
  }

  unregisterHomeGeofence(): void {
    this.activeGeofence = null;
  }

  getRegisteredGeofence(): { home: GeoPoint; radiusMeters: number } | null {
    return this.activeGeofence;
  }
}

/**
 * Detector de proximitate EV bazat pe formula Haversine.
 * Emite `APPROACHING_HOME` la intrarea in raza `radiusMeters` (ex. 1.5 km)
 * si `LEFT_HOME_AREA` la iesirea din raza.
 */
export class HaversineProximityDetector implements ProximityDetector {
  constructor(
    private readonly locationProvider: LocationProvider,
    private readonly geofenceManager?: GeofenceManager,
  ) {}

  computeDistanceMeters(a: GeoPoint, b: GeoPoint): number {
    return haversineDistanceMeters(a, b);
  }

  observe(home: GeoPoint, radiusMeters: number): Observable<ProximityEvent> {
    return {
      subscribe: (listener: (value: ProximityEvent) => void): Unsubscribe => {
        this.geofenceManager?.registerHomeGeofence(home, radiusMeters);
        let wasInside: boolean | null = null;

        const unsub = this.locationProvider.locationUpdates().subscribe((pos) => {
          const dist = haversineDistanceMeters(home, pos);
          const isInside = dist <= radiusMeters;

          if (wasInside !== null && wasInside !== isInside) {
            listener(
              isInside ? ProximityEvent.APPROACHING_HOME : ProximityEvent.LEFT_HOME_AREA,
            );
          }
          wasInside = isInside;
        });

        return () => {
          unsub();
          this.geofenceManager?.unregisterHomeGeofence();
        };
      },
    };
  }

  observeSnapshot(home: GeoPoint, radiusMeters: number): Observable<ProximitySnapshot> {
    return {
      subscribe: (listener: (value: ProximitySnapshot) => void): Unsubscribe => {
        this.geofenceManager?.registerHomeGeofence(home, radiusMeters);
        let wasInside: boolean | null = null;
        let lastEvent: ProximityEvent | null = null;

        const unsub = this.locationProvider.locationUpdates().subscribe((pos) => {
          const distanceMeters = haversineDistanceMeters(home, pos);
          const isInsideGeofence = distanceMeters <= radiusMeters;

          if (wasInside === null) {
            lastEvent = isInsideGeofence
              ? ProximityEvent.APPROACHING_HOME
              : ProximityEvent.LEFT_HOME_AREA;
          } else if (wasInside !== isInsideGeofence) {
            lastEvent = isInsideGeofence
              ? ProximityEvent.APPROACHING_HOME
              : ProximityEvent.LEFT_HOME_AREA;
          }
          wasInside = isInsideGeofence;

          listener({
            currentLocation: pos,
            homeLocation: home,
            distanceMeters,
            radiusMeters,
            isInsideGeofence,
            lastEvent,
            updatedAt: new Date().toISOString(),
          });
        });

        return () => {
          unsub();
          this.geofenceManager?.unregisterHomeGeofence();
        };
      },
    };
  }
}
