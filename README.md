# Zahira Launcher Community

A remote-friendly Android TV launcher, originally built for Fire TV. The community edition is a separate, neutral distribution: no preconfigured identity, favorites, location, personal branding, signing credentials or private app integrations.

## Features
- Home screen with clock, configurable greeting, favorites and recently opened apps.
- Remote-controlled app grid, search, sorting and app information.
- Seven general-purpose visual themes.
- Optional weather via Open-Meteo (off by default; selecting a city sends the query and coordinates to Open-Meteo).
- Device RAM and storage display; cache information where usage-access permission is granted.
- Local PIN-based launcher app restrictions and kids layout. This is a convenience feature, not system-wide parental control or a security boundary.
- Optional accessibility-based home navigation and sleep timer, enabled by the device owner only. Device support varies.

## Build
Requires JDK 17 and Android SDK 35. The current UI language is German. The Android Gradle wrapper runs the build:

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

On Windows use `gradlew.bat`. The app uses a distinct application ID (`com.zahira.launcher.community`), so it does not overwrite the original installation. Use the standard Android developer installation procedure for the debug APK.

## Privacy and limitations
The app stores settings, usage history within the launcher and PIN configuration locally. It uses no account system. The optional weather feature makes network requests to Open-Meteo. The accessibility service observes window state and remote-key events for navigation and control, and is configured not to retrieve screen content. It must be manually enabled by the owner; disabling it in system settings is respected. No privileged settings are granted by this edition. Fire OS may prevent alternative default launchers or omit accessibility controls. If so, run it as a normal app. HDMI-CEC and sleep controls depend on device settings and firmware. No device compatibility or live test is implied by a successful build.

## Roadmap
- Reliable Android TV/Fire OS compatibility matrix and remote-input tests.
- Internationalization and improved accessibility.
- Reusable launcher UI components, device capabilities and testable app indexing.
- Community-maintained bug fixes and theme improvements.

Contributions welcome. Use issues for reproducible bugs; do not attach personal data, private device logs or signing material. Run the build before a pull request.

MIT License for the community project source. Android, Fire TV, and product names are used for identification only. Independent, unofficial project.
