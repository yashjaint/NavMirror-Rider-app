

https://github.com/user-attachments/assets/6c393695-63e2-425d-b6e6-01dec3b22ea7

# NavMirror — Google Navigation SDK + Secondary Display Cluster Mirroring

Native Kotlin Android application integrating the **Google Maps Navigation SDK** and mirroring live turn-by-turn navigation to a secondary Android device or emulator, simulating a two-wheeler / vehicle **TFT instrument cluster**.

> **Demo Video:** [`docs/demo.mp4`](docs/demo.mp4) *(4.9 MB H.264 MP4)*
>
> **Demo Notes:**
> - **Simulation Mode (`3.0x` speed):** This demo was recorded indoors using **Simulate Drive**, which drives along the route at `3.0x` speed for testing. Turning the toggle off uses real GPS.
> - **Primary Screen Recording Delay:** The slight visual lag on the Driver Phone window in the video is due to Android Studio's **Wi-Fi wireless debugging / screen-mirroring** to the laptop during recording — on the physical device and over direct Hotspot/USB mirroring, updates are smooth and real-time.

---

## Key Features & Requirements Mapping

### A. Google Maps Navigation (Driver Phone — Primary Mode)
- Integrates **Google Navigation SDK (`com.google.android.libraries.navigation:navigation:6.3.3`)** and **Places SDK (New) (`4.3.1`)**.
- Displays current location on Google Maps (`NavigationView`) with permission & GPS-off prompts.
- Destination search via Places Autocomplete (plus map long-press pin selection).
- Calculates driving route, total distance, and **ETA** with dynamic map padding so the full route stays visible.
- **Start Navigation** launches real-time turn-by-turn guidance with road-snapped GPS tracking.
- **Why "Simulate Drive (Indoor Demo)" is included:** Testing real turn-by-turn navigation normally requires physically driving on the road. The optional **Simulate Drive** toggle uses the Navigation SDK's `Simulator` (`3.0x` speed) so reviewers can test live turn-by-turn guidance, cluster mirroring, speed-based zoom, and destination arrival indoors at a desk. Turning the toggle **OFF** uses real device GPS directly.

### B. Navigation Screen Mirroring (Vehicle Display — Secondary Mode)
- **Connect Display** discovers nearby displays automatically via **Android NSD (`_navmirror._tcp.`)**, connects via manual `IP:Port`, or bridges over USB (`127.0.0.1:8765`).
- Automatically activates cluster mirroring once navigation starts (`MIRRORING LIVE`).
- Continuously updates the secondary display with:
  - **TFT Instrument Cluster Layout:** Includes a **14-segment live speed bar** at the top alongside the digital speedometer (`km/h`) to give the secondary display the authentic look and feel of a real production two-wheeler TFT cluster.
  - **Night / Day Map & HUD Toggle:** Custom dark cockpit style (`cluster_map_style.json`) or standard bright Google Maps style.
  - **3D Heading-Up + Dynamic Speed-Dependent Auto-Zoom:** Smooth `ValueAnimator` interpolation (`680 ms`) with `58°` tilt, lower-third look-ahead framing, and speed-based zoom (`19.1f` at low city speeds → `17.2f` on highways).
  - **Segment-Projected Route Polyline:** Dims the already-covered path behind the vehicle while keeping the remaining route ahead highlighted.
  - **Turn Guidance:** Maneuver icon, instruction, distance to next turn, next-step (`THEN`) preview, and remaining ETA.
- **Stop vs. Arrival Behavior:**
  - Stopping mid-route clears the cluster back to **Standby** and snaps the primary phone back to live GPS.
  - Reaching the destination displays the covered route polyline and **"DESTINATION REACHED"** summary with actual elapsed trip time (in seconds for short/simulated trips) on both screens.
- Stops mirroring immediately when navigation ends, the user disconnects, or the primary app closes (via `Disconnect` frame + 4s WebSocket heartbeat watchdog).

---

## Architecture

**2-Module Clean Architecture + MVVM + Hilt DI**

- **`:domain`** *(Pure Kotlin JVM module — zero Android or Google SDK imports)*
  - Models (`NavTelemetry`, `RouteOverview`, `ClusterDisplayState`, `MirrorMessage`, `ConnectionState`)
  - Ports (`NavigationRepository`, `PlaceSearchRepository`, `MirrorTransport`)
  - Codecs (`PolylineCodec`, `MirrorProtocolCodec`) & Formatters (`NavigationFormatters`)
  - Orchestration & Reducers (`MirrorSessionCoordinator`, `ClusterStateReducer`, UseCases)
- **`:app`** *(Android + Jetpack Compose + Hilt)*
  - `data/navigation/`: `GoogleNavigationRepository`, `@AndroidEntryPoint NavInfoReceivingService`, `ManeuverMapper`
  - `data/places/`: `GooglePlacesRepository`
  - `data/mirror/`: `NsdDisplayDiscovery`, `WebSocketMirrorTransport` (`OkHttp` client + embedded `Java-WebSocket` server + 1.5s heartbeat / 4s watchdog)
  - `di/`: `AppModule`, `NavigationModule`, `MirrorModule`
  - `ui/`: `RoleSelectionScreen`, `PrimaryScreen`, `ConnectDisplaySheet`, `SecondaryScreen`

---

## Setup & Running

### 1. Configure Google Maps API Key
Create or edit `local.properties` in the project root (not committed to Git) and add your Google Cloud API key with **Navigation SDK**, **Maps SDK for Android**, and **Places API (New)** enabled:
```properties
sdk.dir=/path/to/your/Android/Sdk
MAPS_API_KEY=AIza...YOUR_KEY...
```
*(If restricting by Android app in Google Cloud Console, use package `com.navmirror.app` and your debug keystore SHA-1.)*

### 2. Build & Run Unit Tests
```bash
./gradlew :domain:test :app:testDebugUnitTest :app:assembleDebug
```

### 3. Install the APK on Both Devices
Install `app/build/outputs/apk/debug/app-debug.apk` on both devices.

#### Option A: Two Physical Phones via Mobile Hotspot (Recommended — Wireless)
1. On **Phone A (Driver Phone)**, turn on **Mobile Hotspot**.
2. Connect **Phone B (Vehicle Display)** to Phone A's hotspot.
3. Open **NavMirror** on **Phone B** and select **Vehicle Display**.
4. Open **NavMirror** on **Phone A** and select **Driver Phone**.
5. On **Phone A**, search a destination (or long-press on the map) → tap **Connect Display** → select **Phone B** (discovered automatically via NSD, or enter the `IP:Port` shown on Phone B's Standby screen).
6. Tap **Start Navigation** — mirroring begins automatically on Phone B.

#### Option B: Two Devices on the Same Wi-Fi Network
Follow the exact same steps as Option A with both devices connected to the same Wi-Fi router (note: some corporate/office Wi-Fi networks block mDNS/NSD peer-to-peer traffic, in which case use **Option A (Hotspot)** or enter the `IP:Port` manually).

#### Option C: One Physical Phone + Android Emulator over USB (`adb`)
If you only have one physical phone and use an Android Emulator as the Secondary Vehicle Display:
1. Open **Vehicle Display** on the emulator first.
2. Run both `adb` bridge commands on your computer:
   ```bash
   adb -s emulator-5554 forward tcp:8765 tcp:8765
   adb -s <YOUR_PHONE_ID> reverse tcp:8765 tcp:8765
   ```
3. On your physical phone (**Driver Phone**), tap **Connect Display** and connect to **`127.0.0.1:8765`**.
