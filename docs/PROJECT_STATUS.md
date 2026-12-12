# NavMirror — Project Progress & Architecture Record

**Project Path:** `/home/yash-jaint/Desktop/NavMirror`  
**Package ID:** `com.navmirror.app`  
**Last Updated:** 2026-12-10

---

## 1. Where We Are Right Now

We have completed **all coding, unit testing, APK rebuild, and presentation slides**, and **live execution is working** across Primary and Secondary displays.  
Only final **end-to-end demo checks and presentation rehearsal** remain.

### Phase Breakdown & Honest Status

| Phase | Description | Status | Notes |
| :--- | :--- | :--- | :--- |
| **Phase 0** | Environment, Emulator check, GCP Billing & API Key | **Done** | API key saved in `local.properties`; `Medium_Phone_API_35` (Google Play) verified available. |
| **Phase 1** | Project skeleton (`:domain` + `:app`), Hilt DI, Permissions, Role Screen, Base Map | **Done** | Compiles and wires `NavigationView` + `NavigationApi.getNavigator`. |
| **Phase 2** | Places Search, Map Pin, Route & ETA, Start/Stop Guidance, Telemetry Pipeline | **Done** | `GooglePlacesRepository`, `GoogleNavigationRepository` (`NavigationUpdatesOptions` fixed), `NavInfoReceivingService`, `Simulate Drive`. |
| **Phase 3** | Mirroring Protocol, NSD Discovery, WebSocket Server/Client, `Connect Display` UI | **Done** | JSON protocol (`HELLO`, `WELCOME`, `NAV_STARTED`, `NAV_UPDATE`, `NAV_STOPPED`, `PING`/`PONG`), `ConnectDisplaySheet`. |
| **Phase 4** | Secondary Vehicle Cluster Screen & Smooth Motion | **Done** | Dark `MapView` (`cluster_map_style.json`), rotated car puck, `ValueAnimator` smoothing, turn banner & distance countdown. |
| **Phase 5** | Automated Tests + Live Device/Emulator Verification | **Done (Check Final Edge Cases)** | Automated tests: **17/17 passing**. Live app verified working; verify Stop, Disconnect, and full 10-step run before presentation. |
| **Phase 6** | Presentation Deliverable (Architecture, Code Design, Mirroring Protocols) | **Done** | Built `docs/presentation.html` (8 slides) + `README.md`. |

---

## 2. What Is Left to Do

1. **Final 1-minute Live Edge-Case Check on Devices:**
   * Confirm **Places Search** (typing a destination) and **Map Long-Press** both calculate route + ETA cleanly.
   * Confirm **Stop** navigation immediately clears mirroring on the Secondary Cluster.
   * Confirm **Disconnect** (from either screen) stops mirroring without breaking Primary navigation.
2. **Presentation Rehearsal:**
   * Open `docs/presentation.html` in a browser (`F11` fullscreen, `←`/`→` arrows) and walk through the 8 slides alongside a live demo run.
3. **Deliverable Packaging (when submitting):**
   * Share Git repo (`local.properties` is `.gitignore`d so your API key stays private) and/or `app/build/outputs/apk/debug/app-debug.apk` + `docs/presentation.html`.

---

## 3. Frameworks & Libraries Used (Plain English)

| Technology | Version | What It Does in Simple Terms |
| :--- | :--- | :--- |
| **Kotlin** | `2.0.20` | Programming language for the entire project (`minSdk 26`, `targetSdk 35`). |
| **Jetpack Compose + Material 3** | BOM `2024.11.00` | Modern declarative UI framework used for all screens, search bars, cards, sheets, and turn banners. |
| **AndroidView (Compose Interop)** | Built-in | Hosts Google's View-based `NavigationView` (Primary) and `MapView` (Secondary) inside Compose screens. |
| **Hilt DI** | `2.52` (via KSP) | Dependency injection — creates shared objects once (`@Singleton`) and hands them cleanly to ViewModels and `NavInfoReceivingService`. |
| **Coroutines & StateFlow** | `1.8.1` | Background threading and reactive data streams so UI updates automatically whenever GPS, routes, or socket messages arrive. |
| **Google Navigation SDK** | `6.3.3` | Powers the Primary turn-by-turn map, route calculation, road-snapped GPS, `NavInfo` turn feed, and route simulator. |
| **Google Places SDK (New)** | `4.3.1` | Powers destination autocomplete search and converts selected places into lat/lng coordinates. |
| **Fused Location Provider** | `21.3.0` | Gets the initial GPS location quickly when the map first opens. |
| **Android NSD (`NsdManager`)** | Android OS API | Broadcasts and discovers nearby Secondary Displays on the same Wi-Fi/Hotspot (`_navmirror._tcp.`). |
| **OkHttp + Java-WebSocket** | `4.12.0` / `1.5.7` | Opens a persistent two-way WebSocket pipe (`OkHttp` client on Phone ↔ `Java-WebSocket` server on Cluster). |
| **Kotlinx Serialization JSON** | `1.7.3` | Converts protocol messages (`NavStarted`, `NavUpdate`, etc.) to/from JSON cleanly. |

*(Build tooling: Gradle `8.7`, Android Gradle Plugin `8.6.0`, Core Library Desugaring `2.0.4`, Java 17.)*

---

## 4. Simple Explanation of the Architecture

We use **one single APK** with **two modes** (`Driver Phone` and `Vehicle Display`), organized into **2 Gradle modules** and **3 Clean Architecture layers**:

```text
  [ UI Layer (:app/ui) ]         Jetpack Compose screens + ViewModels (holds screen state)
           │
           ▼
  [ Domain Layer (:domain) ]     Pure Kotlin rules, protocol models, PolylineCodec, UseCases
           ▲                     (ZERO Android or Google SDK imports!)
           │
  [ Data Layer (:app/data) ]     Google Navigation SDK, Places Search, NSD + WebSocket
```

### How It Works in Plain Steps
1. **Role Selection:** Open the app on Phone 1 → pick **Driver Phone (Primary)**. Open on Phone 2 / Emulator → pick **Vehicle Display (Secondary)**.
2. **Primary Phone (`ui/primary` → `data/navigation` & `data/places`):**
   * Requests location permission → initializes Google Navigation SDK → centers map on current location.
   * User searches a place (Places SDK) or long-presses the map → `Navigator` calculates route + ETA.
   * User taps **Connect Display** → NSD / manual IP connects via WebSocket (`HELLO` / `WELCOME`).
   * User taps **Start Navigation** → `Navigator.startGuidance()` begins turn-by-turn navigation.
3. **Automatic Mirroring Bridge (`MirrorSessionCoordinator` in `:domain`):**
   * Automatically detects navigation started → compresses the route with `PolylineCodec` → sends `NAV_STARTED`.
   * As the vehicle moves, `RoadSnappedLocationProvider` (lat, lng, bearing, speed) + `NavInfoReceivingService` (upcoming turn, distance to turn, ETA) feed live telemetry → sends `NAV_UPDATE` frames (~1/sec) over WebSocket.
   * If rerouted, sends `ROUTE_UPDATED`. Every 2s, `PING/PONG` checks the connection.
4. **Secondary Cluster (`ui/secondary`):**
   * `ClusterStateReducer` updates `ClusterDisplayState`.
   * Displays a dark automotive `MapView` with a glowing route line, a custom car arrow animated smoothly with `ValueAnimator`, a large upcoming-turn banner, live distance countdown, speed, and ETA.
   * Stops mirroring immediately on `NAV_STOPPED`, arrival, or connection drop.

---

## 5. Automated Verification Completed So Far

Last run: `./gradlew :domain:test :app:testDebugUnitTest :app:assembleDebug --no-daemon`
* **`:domain:test`:** **14 / 14 passed** (0 failures, 0 skipped)
  * `PolylineCodecTest` (3), `NavigationFormattersTest` (4), `MirrorProtocolCodecTest` (1), `MirrorSessionCoordinatorTest` (3), `ClusterStateReducerTest` (3)
* **`:app:testDebugUnitTest`:** **3 / 3 passed** (0 failures, 0 skipped)
  * `ManeuverMapperTest` (2), `WebSocketMirrorTransportIntegrationTest` (1 — tests full 10-step mirroring over real loopback WebSockets)
* **APK Build:** `app/build/outputs/apk/debug/app-debug.apk` built cleanly with `MAPS_API_KEY` from `local.properties`.
