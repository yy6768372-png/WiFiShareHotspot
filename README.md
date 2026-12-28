# WiFi Share Hotspot

Status: this code has NOT been compiled or tested on a phone. No APK is included.

## How it works
The J2 stays on Wi-Fi and creates a Wi-Fi Direct group, which other phones see as a normal
network (DIRECT-xx-...). Android does not route internet into that group, so the app runs a
small HTTP/HTTPS proxy. The other phone must enter the proxy settings. No root.

## Works / does not work
| Feature | J2 |
|---|---|
| Scan and connect Wi-Fi (open, WPA/WPA2) | Expected to work |
| Wi-Fi + Wi-Fi Direct together | Depends on chip and firmware; Start Sharing is the real test |
| Web browsing and apps that respect the proxy | Expected to work |
| Games, VPNs, most calls, apps ignoring the proxy | Will NOT work |
| Normal system hotspot / true Wi-Fi repeater | Not available to a normal app |
| LocalOnlyHotspot | Needs Android 8+ and gives no internet sharing, so not used |
| Device list | Wi-Fi Direct list may omit ordinary phones; the proxy list shows active ones |

J2 versions: J200 (2015) ships Android 5.1; J2 2016/Prime 6.0; J2 2018 7.1; J2 Core 8.1.
Check Settings > About phone. The app also shows it.

## Build with Android Studio
1. Unzip, then File > Open the WiFiShareHotspot folder. Use JDK 17.
2. Let Gradle sync (install SDK 34 if asked). If asked for a wrapper, use Gradle 8.7.
3. Build > Build Bundle(s) / APK(s) > Build APK(s).
4. APK: app/build/outputs/apk/debug/app-debug.apk

## Build without Android Studio (GitHub)
1. Create a GitHub repository and upload the unzipped contents, including the .github folder.
2. Actions tab > Build APK > Run workflow.
3. Download the artifact WiFiShareHotspot-apk and unzip it.

## Install on the J2
Copy the APK to the phone, allow "Unknown sources" in Settings > Security (on Android 8:
"Install unknown apps"), and open the file.

## Test with a second phone
1. On the J2: turn Location ON, connect to Wi-Fi, check "Internet: working".
2. Press Start Sharing. Note the name, password, host and port. Check that the J2 still shows Wi-Fi.
3. Second phone: turn mobile data OFF. Connect to the DIRECT- network.
4. Long-press that network > Modify network > Advanced > Proxy: Manual.
   Host 192.168.49.1, port 8282. (iPhone: (i) > Configure Proxy > Manual.)
   "No internet" warnings can appear; choose to stay connected.
5. Open a website in Chrome. The second phone should appear under "Devices using the proxy".
6. Press Stop Sharing. Remove the proxy setting afterwards.

Share only Wi-Fi you are allowed to share. Anyone with the password can use it.
