# sf-opt-kiosk — Installation & Cloud Registration Guide

This guide explains how to build, install, and run the Android kiosk app on a phone and connect it to the SmartFuel OPT cloud. It also covers the first‑run auto‑registration flow and how to activate the kiosk in POSMaster.

---

## 1) Overview
- The app (module: `app`) launches `OPTService`, which connects to the OPT API.
- On the very first run, the device auto‑registers itself in the cloud (created as Inactive) using a unique device ID.
- In POSMaster, you activate and assign the kiosk to a store. After activation, the app authenticates and pulls configuration automatically.

---

## 2) Requirements
- Android phone (Android 7.1+, minSdk 25) with internet access
- Android Studio (latest) with JDK 17 installed
- USB debugging enabled and ADB authorized
- Optional but recommended: Google Play Services (for Advertising ID). The app falls back to Android ID if not available.

Note: The project expects JDK 17. Check `opt/sf-opt-kiosk/gradle.properties` if you need to point Gradle to your JDK 17 path.

---

## 3) Environments and Build Variants
- Debug build → Staging cloud: `https://apioptstaging.posmaster.com.au`
- Release build → Production cloud: `https://apiopt.posmaster.app`

These base URLs are defined in `opt/sf-opt-service/Service/build.gradle` via `BuildConfig.kiosk_api` (release vs debug).

---

## 4) Build in Android Studio
1. Open Android Studio → Open folder: `opt/sf-opt-kiosk`
2. Let Gradle sync. The service module is included via `settings.gradle`:
   - `include ':app', ':SmartFuelService'` → maps `SmartFuelService` to `../sf-opt-service/Service`
3. Choose Build Variant:
   - For Production: set `app` to `release`
   - For Staging: set `app` to `debug`

---

## 5) Create a Signed APK (Release / Production)
Release builds must be signed.

- Android Studio → Build → Generate Signed Bundle/APK → APK
- Choose or create a keystore (a sample keystore file may exist under `opt/sf-opt-kiosk/keystore/`; use only if appropriate)
- Select the `release` variant and finish. Note the APK output path.

Tip: If just testing and you prefer installing from Android Studio directly, you can also set up a release signingConfig in `app/build.gradle`. Otherwise, use the Generated Signed APK.

---

## 6) Install on the Phone
- Option A (Android Studio): Connect the phone via USB, select it as the run target, and Run the app.
- Option B (ADB):
  - Enable Developer options + USB debugging on the phone
  - `adb install <path-to-signed-release-apk>`

---

## 7) First Launch: Auto‑Registration
- Launch the app. The service will:
  1) Call `GET /api/kiosk/valid/{deviceId}`
  2) If the device is new, the cloud will create a kiosk record (Inactive) and respond that the kiosk must be configured in POSMaster
  3) The app stores identifiers locally once validation succeeds

Device ID used:
- Advertising ID (preferred) if Google Play Services is present
- Otherwise, Android ID

You can find/confirm the device ID if needed (varies by Android version). As fallback, use:
- `adb shell settings get secure android_id`

---

## 8) Activate in POSMaster (Production or Staging)
1. Log into POSMaster for the chosen environment
2. Go to Kiosks and find the newly created entry (named like `New device {deviceId}`)
3. Set Active = true and assign it to the correct Store
4. Save

---

## 9) Relaunch and Sync
- Close and reopen the app after activation
- The app will:
  - Validate successfully and save a `kiosk_hash_key`
  - Authenticate to receive a Bearer token
  - Pull configuration (store info, pos_id, etc.)

Note: On a normal phone (no forecourt), the service may log a forecourt controller connection error; that’s expected if you’re only validating cloud connectivity.

---

## 10) Troubleshooting
- Gradle/JDK issues: ensure JDK 17 is installed and configured; re‑sync Gradle
- First run shows an error: likely the expected “needs to be configured in POSMaster”. Proceed to POSMaster and activate
- No kiosk appears in POSMaster:
  - Ensure the phone has internet
  - Verify you built the right variant (release → production; debug → staging)
  - Try again and look for the latest created kiosk entries
- Switching environments: use build variants (avoid code changes). If necessary, adjust `BuildConfig.kiosk_api` in the Service module, but variants already cover common cases

---

## 11) Useful ADB Commands
- Verify device:
  - `adb devices`
- Install APK:
  - `adb install app-release.apk`
- Uninstall or clear state to simulate first run:
  - `adb shell pm clear com.smartfuel`
  - `adb uninstall com.smartfuel`
- Get Android ID (fallback identifier):
  - `adb shell settings get secure android_id`

---

## 12) Reference
- Base URLs:

---

## 12a) POSMaster Credentials and Usage
These settings control how the kiosk communicates with the POSMaster portal for uploads and updates. Configure them in POSMaster under the kiosk’s configuration so the app can pull them, or provide them via your environment if you manage configs centrally.

- POSMaster Host (posmaster_host): Base URL of your POSMaster API (e.g., https://posmaster.yourdomain.com.au)
- POSMaster Username (posmaster_username): Basic Auth username configured on the POSMaster server
- POSMaster Password (posmaster_password): Basic Auth password configured on the POSMaster server
- Store ID (store_id): The GUID of the store this kiosk belongs to (provided by POSMaster)

What they are used for by the app:
- Heartbeat and file downloaded notifications:
  - GET/POST to /api/Synchronizer endpoints with Basic Auth
- Transaction export uploads to POSMaster (if enabled):
  - POST multipart ZIP to the POSMaster upload endpoint using Basic Auth

Your POSMaster server holds the authoritative credentials (e.g., in appsettings.json under AppSettings.UploadUsername/UploadPassword). Ensure the kiosk’s configuration matches these values, otherwise uploads/heartbeats will be unauthorized.


  - `opt/sf-opt-service/Service/build.gradle` (Release → Production, Debug → Staging)
- Startup flow:
  - `opt/sf-opt-service/Service/src/main/java/com/smartfuel/service/OPTService.java`
  - Key calls: `validateKiosk()`, `authenticateKiosk()`, `getKioskConfig()`

---

---

## 12b) Payment Service Type (PAXService / USB / Fake)
Controls how the kiosk connects to the payment terminal (IM30).

- PAXService: Connect via the PAX service/API (networked IM30)
- USB: Direct USB connection to IM30 via OTG
- Fake: Test mode without real terminal interaction


When to use:
- PAXService: Production kiosks with IM30 connected via the PAX service over Ethernet/Wi‑Fi. Typical deployed setup.
- USB: Tablet/kiosk with a PAX IM30 attached via USB OTG. Ensure OTG power and grant USB permissions. Common in lab or fixed installs.
- Fake: Development/demo on a phone without IM30 hardware. Simulates flows; no real payment is taken.

Note: If the configured service (PAXService/USB) fails to connect at startup, the app may fall back to Fake mode for testing.

Code reference (constructor selects the terminal based on payment_service_type):

```
public CardTransactionService(TransactionServiceType serviceType, Context serviceContext) throws ConnectionException {
    this.serviceType = serviceType;
    switch (serviceType) {
        case USB:
            myServiceContext = serviceContext;
            usbConnection = UsbPrinterConnection.selectPAXIM30USB(serviceContext);
            myUsbManager = (UsbManager) serviceContext.getSystemService(Context.USB_SERVICE);
            try {
                myUsbDevice = usbConnection.getDevice();
                checkUSBPermission();
                im30Terminal = new Terminal(new UsbConnection(myUsbManager, myUsbDevice));
            }
            catch (Exception e){
                throw new ConnectionException("IM30 Connection Failed", e);
            }
            break;
        case PAXService:
            im30Terminal = new Terminal(PAXServiceConnection.getInstance(serviceContext));
            break;
        case Fake:
            im30Terminal = new Terminal(FakeServiceConnection.getInstance(serviceContext));
            break;
    }
}
```

Set this in POSMaster under the kiosk’s configuration: `payment_service_type = PAXService | USB | Fake`.


## 13) Notes
- Keep keystore credentials secure if you sign for Release.
- For forecourt integration testing, additional on‑site network/controller setup is required and outside this basic install guide.

