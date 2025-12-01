# Building Signed Release APK - Quick Reference

## Output Location
**Final APK is saved to:** `C:\reposGitHub\opt\sf-opt-kiosk\app\build\outputs\apk\release\`

- `SmartFuelTerminal_2.0.1_53.apk` - Single APK containing both Kiosk + Service (signed)

## Prerequisites
- Keystore file: `C:\secure\smartfuel-release.jks`
- Keystore password: `smartfuel123!@#`
- Key alias: `smartfuel_release`
- Key password: `smartfuel123!@#`
- Android SDK build-tools 36.0.0 installed

## Complete Workflow: Build Single APK (Kiosk + Service)

### Step 1: Update Version Code

**Kiosk App (includes Service library):** `C:\reposGitHub\opt\sf-opt-kiosk\app\build.gradle`
```gradle
versionCode 53  // Change this number
versionName "2.0.1"
```

### Step 2: Build Release APK

The kiosk project includes the service as a library module (`:SmartFuelService`), so building the kiosk APK creates a single APK with both components.

```bash
cd C:\reposGitHub\opt\sf-opt-kiosk
.\gradlew.bat clean :app:assembleRelease --console=plain
```

### Step 3: Verify the APK

```bash
cd C:\reposGitHub\opt\sf-opt-kiosk
C:\Users\Vlad.Nikolsky\AppData\Local\Android\Sdk\build-tools\36.0.0\aapt.exe dump badging app\build\outputs\apk\release\app-release.apk | findstr package:
```

Expected output: `package: name='com.smartfuel' versionCode='53' versionName='2.0.1'`

### Step 4: Rename APK with Version Info

```bash
Copy-Item 'C:\reposGitHub\opt\sf-opt-kiosk\app\build\outputs\apk\release\app-release.apk' 'C:\reposGitHub\opt\sf-opt-kiosk\app\build\outputs\apk\release\SmartFuelTerminal_2.0.1_53.apk'
```

**Final APK Location:**
`C:\reposGitHub\opt\sf-opt-kiosk\app\build\outputs\apk\release\SmartFuelTerminal_2.0.1_53.apk`

This single APK contains:
- ✅ Kiosk application (UI, terminal interface)
- ✅ Service library (background services, payment processing)

---

## Troubleshooting

### APK has wrong versionCode after build
- **Problem:** build.gradle shows versionCode 53, but APK has 52
- **Solution:** 
  1. Clear all caches: `Remove-Item -Recurse -Force '.gradle'` and `Remove-Item -Recurse -Force 'app/build'`
  2. Rebuild with `.\gradlew.bat clean :app:assembleRelease`
  3. Verify the actual file on disk (not cached view): `type app\build.gradle | findstr versionCode`

### Signing fails
- **Problem:** "keystore not found" or password error
- **Solution:** Verify keystore path and passwords are correct in the sign command

### APK not installing on device
- **Problem:** Version code is lower than installed version
- **Solution:** Increment versionCode higher than current installed version

---

## Quick Commands (Copy-Paste Ready)

**Build Single APK (versionCode 53):**
```bash
cd C:\reposGitHub\opt\sf-opt-kiosk
.\gradlew.bat clean :app:assembleRelease --console=plain
```

**Verify & Rename APK:**
```bash
cd C:\reposGitHub\opt\sf-opt-kiosk
C:\Users\Vlad.Nikolsky\AppData\Local\Android\Sdk\build-tools\36.0.0\aapt.exe dump badging app\build\outputs\apk\release\app-release.apk | findstr package:
Copy-Item 'app\build\outputs\apk\release\app-release.apk' 'app\build\outputs\apk\release\SmartFuelTerminal_2.0.1_53.apk'
```

**Verify Signature:**
```bash
C:\Users\Vlad.Nikolsky\AppData\Local\Android\Sdk\build-tools\36.0.0\apksigner.bat verify --print-certs C:\reposGitHub\opt\sf-opt-kiosk\app\build\outputs\apk\release\SmartFuelTerminal_2.0.1_53.apk
```

---

## Key Takeaways

1. **Always update `app/build.gradle` versionCode FIRST** before building
2. **Use `clean` flag** to ensure fresh build: `.\gradlew.bat clean :app:assembleRelease`
3. **Zipalign BEFORE signing** - this is required for proper APK alignment
4. **Verify AFTER signing** - always check the final APK has correct version and valid signature
5. **Check actual file on disk** - don't trust cached views, use `type` command to verify build.gradle

