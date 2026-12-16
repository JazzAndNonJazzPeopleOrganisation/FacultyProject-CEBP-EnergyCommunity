# Energy Community Mobile Client

React Native (Expo SDK 58 + TypeScript) mobile application for the **FacultyProject-CEBP-EnergyCommunity** distributed system.

## Tech Stack

- **Framework:** React Native + Expo SDK 58
- **Language:** TypeScript
- **Architecture:** Clean Architecture (`api`, `data`, `di`, `domain`, `geolocation`, `ui`)

## Project Structure

```text
mobileApp/
├── App.tsx                     # Entry point & USE_MOCK toggle
├── package.json
└── src/
    ├── api/                    # HTTP client, CoreEnergyApi, TelemetryApi
    ├── data/
    │   ├── fake/               # Offline mock container & data
    │   ├── local/              # In-memory local DAO
    │   ├── mapper/             # DTO <-> Domain mappers
    │   └── repository/         # Real repository implementations
    ├── di/                     # Dependency injection (AppContainer, RealAppContainer)
    ├── domain/                 # Domain models, repository interfaces, use cases
    ├── geolocation/            # LocationProvider, GeofenceManager, ProximityDetector
    └── ui/                     # Screens, ViewModels, navigation, theme
        ├── admin/              # Admin screens (Users, Houses, Stats)
        ├── common/             # Shared UI components & bottom tab bar
        ├── login/              # LoginScreen & LoginViewModel
        ├── theme/              # Light/Dark color schemes & typography
        └── user/               # User screens (Home, Forecast, Proposals, Settings, Profile)
```

## Configuration (Mock vs. Real Backend)

1. **Toggle Mock Mode** in `App.tsx`:
   - `const USE_MOCK = false;` connects to the Spring Boot backend (`CoreEnergyApplication` on port `8080`).
   - `const USE_MOCK = true;` uses offline fake data (`FakeAppContainer`).

2. **Backend Base URL** in `src/api/interceptor/HttpClient.ts`:
   - `DEFAULT_BASE_URL` defaults to `http://localhost:8080` (with `adb reverse tcp:8080 tcp:8080` on Android Emulator) or `http://10.0.2.2:8080` / your PC's local Wi-Fi IP (`http://192.168.x.x:8080`) for physical devices.

## Running the App

1. Start PostgreSQL and the Spring Boot backend (`CoreEnergyApplication`).
2. From `src/main/java/EnergyCommunity/user/mobileApp`:
   ```powershell
   npx expo start
   ```
3. If using the **Android Emulator** with `localhost:8080`:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" reverse tcp:8080 tcp:8080
   ```
4. Open the app in **Expo Go** (no native build required).

## Features

- **Authentication:** Supports both `USER` (`/api/v1/users`) and `ADMIN` (`/api/v1/admin/login`) roles.
- **User Home:** Displays Live Energy Status (battery charge %, solar production kW, current consumption kW), Hardware Overview (active batteries and solar panels), and 24h Energy Summary.
- **Hardware Management (Settings):** Add, update, and delete Batteries (`model`, `capacityKwh`, `maxPowerKw`, `currentChargePercentage`, `status`) and Solar Panels (`model`, `maxCapacityKw`, `efficiency`, `orientation`).
- **Admin Dashboard:** Manage community users, houses, and aggregated statistics.
- **Forecast & AI Proposals:** Integrated with `TelemetryApi` and `ProposalRepository` (active when `core.telemetry` and `core.mcpServer` services are running).
