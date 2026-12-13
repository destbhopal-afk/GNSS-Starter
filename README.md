# GNSS Starter (Android)

Minimal field app for a Bluetooth GNSS receiver such as the Sokkia GRX1.
It reads NMEA over Bluetooth (SPP), shows position, fix type (Single / DGPS /
RTK Float / RTK Fixed), satellites, HDOP and accuracy, and saves points to CSV.

## 1. Set up the receiver (once)
Using Sokkia's configuration utility on a Windows PC, on the ROVER:
- Enable Bluetooth.
- Output NMEA GGA (and GST for accuracy) at 1 Hz on the Bluetooth port.
- Rover mode with the UHF radio receiving corrections from your base.

## 2. Build the app
1. Install Android Studio and open this folder.
2. Let Gradle sync (it downloads what it needs; accept any upgrade prompts).
3. On your phone enable Developer options and USB debugging, connect it, press Run.

## 3. Use it
1. Pair the rover in Android Settings > Bluetooth (PIN is often 0000 or 1234).
2. Open the app, pick the receiver, tap Connect.
3. Wait for "RTK Fixed", enter pole height, tap Save point.
4. Export CSV shares the file to any app.

## Notes
- Heights: the app assumes the receiver reports the antenna's height; ground
  height = reported height minus the pole height you enter. Check this against a
  known benchmark before trusting it.
- Not tested on a device. Expect to fix small things on the first build.

## Next steps
Epoch averaging per point, stakeout, UTM/local grid conversion (PROJ),
DXF/GeoJSON export, map view, NTRIP client.
