# SteerWheel Android TV + Phone APK Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build two native Android APKs — a phone controller (gyroscope steering) and a TV app (WebView game display + WebSocket server) — that together form a standalone steering wheel system for browser driving games, requiring no laptop.

**Architecture:** Gradle multi-module project with 3 modules: `shared` (signal processing + protocol), `phone-app` (sensors + Compose UI + WS client), `tv-app` (Ktor WS server + WebView + gamepad injection). Phone discovers TV via mDNS, connects over WSS, sends steering/button data. TV injects virtual gamepad JS into WebView so any browser game sees analog controller input.

**Tech Stack:** Kotlin, Jetpack Compose, Ktor (embedded server), OkHttp (WS client), Android NSD (mDNS), kotlinx.serialization, Android WebView, JUnit5 + MockK (testing)

---

## Dependency Graph

```
PHASE 1: SCAFFOLDING + SHARED          PHASE 2: TV SERVER        PHASE 4: PHONE SENSORS
─────────────────────────               ──────────────            ──────────────────────

T1 (Gradle Setup) ──────┐
                         ▼
                    T2 (Constants)
                         │
                    ┌────┴────┐
                    ▼         ▼
              T3 (Message  T4 (Steering ─────────────────────────────┐
               Protocol)   Processor)                                │
                    │         │                                      │
                    ▼         │         PHASE 4 (parallel w/ Ph2)    │
              T5 (TV Cert)   │         T13 (SensorController) ◄─────┤
                    │         │              │                       │
                    ▼         │         T14 (WS Client) ◄───────────┤
              T6 (TV WS      │              │                       │
               Server)  ◄────┘         T15 (NSD Discovery) ◄───────┘
                    │                        │
              T7 (TV mDNS)                   │
                    │                        │
                    │                        │
PHASE 3: TV UI      │         PHASE 5: PHONE UI
──────────          │         ──────────────────
                    │
T8 (JS Asset) ─────┤         T16 (Phone Theme)
                    ▼              │
              T9 (GameWebView)     ▼
                    │         T17 (SteeringWheel)
              T10 (TV Home)        │
                    │         T18 (DriveButton)
              T11 (TV Game         │
               Screen)        T19 (ControllerScreen) ◄── T14, T15, T13
                    │              │
              T12 (TV Main    T20 (Phone Main
               Activity)      Activity)
                    │              │
                    └──────┬───────┘
                           ▼
                    PHASE 6: INTEGRATION
                    ────────────────────
                    T21 (E2E Test)
                           │
                    T22 (Build APKs)
```

### Parallel Execution Opportunities

| Can Run in Parallel | Why |
|---|---|
| **Phase 2 (TV Server) ∥ Phase 4 (Phone Sensors)** | Completely independent after shared module |
| **Phase 3 (TV UI) ∥ Phase 5 (Phone UI)** | Independent apps, different files |
| T5 (Cert) ∥ T8 (JS Asset) ∥ T13 (Sensor) | All independent, different modules |
| T14 (WS Client) ∥ T15 (NSD Discovery) | Independent network modules |
| T17 (SteeringWheel) ∥ T18 (DriveButton) | Independent composables |
| T10 (TV Home) ∥ T11 (TV Game Screen) | Independent screens |

### Critical Path

```
T1 → T2 → T4 → T6 → T9 → T11 → T12 → T21 → T22
```

---

## Phase 1: Project Scaffolding + Shared Module

### Task 1: Gradle Multi-Module Project Setup

**Files:**
- Create: `android/build.gradle.kts` (root)
- Create: `android/settings.gradle.kts`
- Create: `android/gradle.properties`
- Create: `android/shared/build.gradle.kts`
- Create: `android/phone-app/build.gradle.kts`
- Create: `android/tv-app/build.gradle.kts`
- Create: `android/gradle/wrapper/gradle-wrapper.properties`

- [ ] **Step 1: Create the android project directory**

```bash
mkdir -p android
cd android
```

- [ ] **Step 2: Initialize Gradle wrapper**

```bash
cd android
gradle wrapper --gradle-version 8.7
```

If `gradle` is not installed, download the wrapper files manually or use:
```bash
brew install gradle && gradle wrapper --gradle-version 8.7
```

- [ ] **Step 3: Create settings.gradle.kts**

```kotlin
// android/settings.gradle.kts
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "SteerWheel"
include(":shared")
include(":phone-app")
include(":tv-app")
```

- [ ] **Step 4: Create root build.gradle.kts**

```kotlin
// android/build.gradle.kts
plugins {
    id("com.android.application") version "8.4.0" apply false
    id("com.android.library") version "8.4.0" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "1.9.24" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "1.9.24" apply false
}
```

- [ ] **Step 5: Create gradle.properties**

```properties
# android/gradle.properties
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
```

- [ ] **Step 6: Create shared module build.gradle.kts**

```kotlin
// android/shared/build.gradle.kts
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.steerwheel.shared"
    compileSdk = 34
    defaultConfig {
        minSdk = 21
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    testImplementation("junit:junit:4.13.2")
}
```

- [ ] **Step 7: Create phone-app build.gradle.kts**

```kotlin
// android/phone-app/build.gradle.kts
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.steerwheel.phone"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.steerwheel.phone"
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared"))
    // Compose
    implementation(platform("androidx.compose:compose-bom:2024.05.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.0")
    // Network
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    // Test
    testImplementation("junit:junit:4.13.2")
}
```

- [ ] **Step 8: Create tv-app build.gradle.kts**

```kotlin
// android/tv-app/build.gradle.kts
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.steerwheel.tv"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.steerwheel.tv"
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared"))
    // Compose for TV
    implementation(platform("androidx.compose:compose-bom:2024.05.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.0")
    // Ktor server
    implementation("io.ktor:ktor-server-core:2.3.11")
    implementation("io.ktor:ktor-server-netty:2.3.11")
    implementation("io.ktor:ktor-server-websockets:2.3.11")
    implementation("io.ktor:ktor-network-tls-certificates:2.3.11")
    // Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    // Test
    testImplementation("junit:junit:4.13.2")
}
```

- [ ] **Step 9: Create minimal source directories and placeholder files**

```bash
# Shared
mkdir -p android/shared/src/main/java/com/steerwheel/shared
mkdir -p android/shared/src/test/java/com/steerwheel/shared

# Phone
mkdir -p android/phone-app/src/main/java/com/steerwheel/phone
mkdir -p android/phone-app/src/main/res/values
mkdir -p android/phone-app/src/test/java/com/steerwheel/phone

# TV
mkdir -p android/tv-app/src/main/java/com/steerwheel/tv
mkdir -p android/tv-app/src/main/res/values
mkdir -p android/tv-app/src/main/assets
mkdir -p android/tv-app/src/test/java/com/steerwheel/tv
```

Create placeholder AndroidManifest.xml for phone-app:
```xml
<!-- android/phone-app/src/main/AndroidManifest.xml -->
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
    <uses-permission android:name="android.permission.VIBRATE" />
    <application
        android:allowBackup="false"
        android:label="SteerWheel"
        android:theme="@style/Theme.SteerWheel">
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:screenOrientation="landscape"
            android:configChanges="orientation|screenSize"
            android:keepScreenOn="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

Create placeholder AndroidManifest.xml for tv-app:
```xml
<!-- android/tv-app/src/main/AndroidManifest.xml -->
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
    <uses-feature android:name="android.software.leanback" android:required="true" />
    <uses-feature android:name="android.hardware.touchscreen" android:required="false" />
    <application
        android:allowBackup="false"
        android:label="SteerWheel TV"
        android:theme="@style/Theme.SteerWheel"
        android:hardwareAccelerated="true"
        android:usesCleartextTraffic="true">
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:screenOrientation="landscape"
            android:configChanges="orientation|screenSize|keyboard|keyboardHidden">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

Create `android/phone-app/src/main/res/values/themes.xml`:
```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.SteerWheel" parent="android:Theme.Material.NoActionBar" />
</resources>
```

Create `android/tv-app/src/main/res/values/themes.xml`:
```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.SteerWheel" parent="android:Theme.Material.NoActionBar" />
</resources>
```

- [ ] **Step 10: Verify project compiles**

```bash
cd android && ./gradlew build
```

Expected: BUILD SUCCESSFUL (with warnings about missing source files, that's OK)

- [ ] **Step 11: Commit**

```bash
git add android/
git commit -m "feat: scaffold Gradle multi-module project (shared + phone-app + tv-app)"
```

---

### Task 2: Shared — Constants

**Files:**
- Create: `android/shared/src/main/java/com/steerwheel/shared/Constants.kt`

- [ ] **Step 1: Create Constants.kt**

```kotlin
// android/shared/src/main/java/com/steerwheel/shared/Constants.kt
package com.steerwheel.shared

object Constants {
    const val SERVICE_TYPE = "_steerwheel._tcp."
    const val SERVICE_NAME = "SteerWheel"
    const val SERVER_PORT = 8443
    const val WS_PATH = "/ws/phone"
    const val PROTOCOL_VERSION = 1

    // Steering defaults (road car feel)
    const val FILTER_ALPHA = 0.08f
    const val DEAD_ZONE = 0.06f
    const val MAX_ANGLE = 80.0f
    const val DEFAULT_SENSITIVITY = 0.55f
    const val MIN_SENSITIVITY = 0.05f
    const val MAX_SENSITIVITY = 2.0f
    const val BASE_EXPONENT = 1.6f

    // Timing
    const val SEND_INTERVAL_MS = 16L    // ~60fps
    const val PING_INTERVAL_MS = 2000L
    val RECONNECT_DELAYS_MS = longArrayOf(500, 1000, 2000, 4000, 8000)
}
```

- [ ] **Step 2: Commit**

```bash
git add android/shared/src/main/java/com/steerwheel/shared/Constants.kt
git commit -m "feat(shared): add constants for protocol, steering defaults, and timing"
```

---

### Task 3: Shared — MessageProtocol

**Files:**
- Create: `android/shared/src/main/java/com/steerwheel/shared/MessageProtocol.kt`
- Test: `android/shared/src/test/java/com/steerwheel/shared/MessageProtocolTest.kt`

- [ ] **Step 1: Write failing test**

```kotlin
// android/shared/src/test/java/com/steerwheel/shared/MessageProtocolTest.kt
package com.steerwheel.shared

import org.junit.Assert.*
import org.junit.Test

class MessageProtocolTest {

    @Test
    fun `serialize orientation message`() {
        val msg = SteerMessage.Orientation(steering = 0.55f, rawBeta = 5.0f)
        val json = SteerMessage.toJson(msg)
        assertTrue(json.contains("\"type\":\"orientation\""))
        assertTrue(json.contains("\"steering\":0.55"))
    }

    @Test
    fun `deserialize orientation message`() {
        val json = """{"type":"orientation","steering":0.55,"rawBeta":5.0}"""
        val msg = SteerMessage.fromJson(json)
        assertTrue(msg is SteerMessage.Orientation)
        assertEquals(0.55f, (msg as SteerMessage.Orientation).steering, 0.01f)
    }

    @Test
    fun `serialize button message`() {
        val msg = SteerMessage.Button(name = "gas", pressed = true)
        val json = SteerMessage.toJson(msg)
        assertTrue(json.contains("\"type\":\"button\""))
        assertTrue(json.contains("\"name\":\"gas\""))
        assertTrue(json.contains("\"pressed\":true"))
    }

    @Test
    fun `deserialize button message`() {
        val json = """{"type":"button","name":"gas","pressed":true}"""
        val msg = SteerMessage.fromJson(json)
        assertTrue(msg is SteerMessage.Button)
        assertEquals("gas", (msg as SteerMessage.Button).name)
        assertTrue(msg.pressed)
    }

    @Test
    fun `serialize url message`() {
        val msg = SteerMessage.Url(url = "https://slowroads.io")
        val json = SteerMessage.toJson(msg)
        assertTrue(json.contains("\"type\":\"url\""))
        assertTrue(json.contains("slowroads.io"))
    }

    @Test
    fun `deserialize url message`() {
        val json = """{"type":"url","url":"https://slowroads.io"}"""
        val msg = SteerMessage.fromJson(json)
        assertTrue(msg is SteerMessage.Url)
        assertEquals("https://slowroads.io", (msg as SteerMessage.Url).url)
    }

    @Test
    fun `deserialize unknown type returns null`() {
        val json = """{"type":"unknown","data":123}"""
        val msg = SteerMessage.fromJson(json)
        assertNull(msg)
    }

    @Test
    fun `deserialize invalid json returns null`() {
        val msg = SteerMessage.fromJson("not json")
        assertNull(msg)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

```bash
cd android && ./gradlew :shared:test
```

Expected: FAIL — class `SteerMessage` not found

- [ ] **Step 3: Implement MessageProtocol.kt**

```kotlin
// android/shared/src/main/java/com/steerwheel/shared/MessageProtocol.kt
package com.steerwheel.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

sealed class SteerMessage {

    @Serializable
    data class Orientation(
        val type: String = "orientation",
        val steering: Float,
        val rawBeta: Float = 0f,
    ) : SteerMessage()

    @Serializable
    data class Button(
        val type: String = "button",
        val name: String,
        val pressed: Boolean,
    ) : SteerMessage()

    @Serializable
    data class Url(
        val type: String = "url",
        val url: String,
    ) : SteerMessage()

    companion object {
        fun toJson(msg: SteerMessage): String = when (msg) {
            is Orientation -> json.encodeToString(Orientation.serializer(), msg)
            is Button -> json.encodeToString(Button.serializer(), msg)
            is Url -> json.encodeToString(Url.serializer(), msg)
        }

        fun fromJson(text: String): SteerMessage? {
            return try {
                val obj = json.parseToJsonElement(text).jsonObject
                val type = obj["type"]?.jsonPrimitive?.content ?: return null
                when (type) {
                    "orientation" -> json.decodeFromString(Orientation.serializer(), text)
                    "button" -> json.decodeFromString(Button.serializer(), text)
                    "url" -> json.decodeFromString(Url.serializer(), text)
                    else -> null
                }
            } catch (e: Exception) {
                null
            }
        }
    }
}
```

- [ ] **Step 4: Run tests**

```bash
cd android && ./gradlew :shared:test
```

Expected: All 8 tests PASS

- [ ] **Step 5: Commit**

```bash
git add android/shared/src/
git commit -m "feat(shared): add SteerMessage protocol with JSON serialization"
```

---

### Task 4: Shared — SteeringProcessor

**Files:**
- Create: `android/shared/src/main/java/com/steerwheel/shared/SteeringProcessor.kt`
- Test: `android/shared/src/test/java/com/steerwheel/shared/SteeringProcessorTest.kt`

- [ ] **Step 1: Write failing tests**

```kotlin
// android/shared/src/test/java/com/steerwheel/shared/SteeringProcessorTest.kt
package com.steerwheel.shared

import org.junit.Assert.*
import org.junit.Test

class SteeringProcessorTest {

    @Test
    fun `lowPassFilter first value passes through`() {
        val result = SteeringProcessor.lowPassFilter(10f, null, 0.3f)
        assertEquals(10f, result, 0.001f)
    }

    @Test
    fun `lowPassFilter smooths sudden change`() {
        val result = SteeringProcessor.lowPassFilter(10f, 0f, 0.3f)
        assertEquals(3f, result, 0.001f) // 0.3*10 + 0.7*0
    }

    @Test
    fun `applyDeadZone zeros small values`() {
        assertEquals(0f, SteeringProcessor.applyDeadZone(0.02f, 0.05f), 0.001f)
    }

    @Test
    fun `applyDeadZone passes large values`() {
        assertEquals(0.5f, SteeringProcessor.applyDeadZone(0.5f, 0.05f), 0.001f)
    }

    @Test
    fun `normalizeAxis maps correctly`() {
        assertEquals(1f, SteeringProcessor.normalizeAxis(80f, 80f), 0.001f)
        assertEquals(-1f, SteeringProcessor.normalizeAxis(-80f, 80f), 0.001f)
        assertEquals(0.5f, SteeringProcessor.normalizeAxis(40f, 80f), 0.001f)
    }

    @Test
    fun `normalizeAxis clamps beyond max`() {
        assertEquals(1f, SteeringProcessor.normalizeAxis(120f, 80f), 0.001f)
    }

    @Test
    fun `progressiveCurve reduces center values`() {
        val result = SteeringProcessor.applyProgressiveCurve(0.5f, 2f)
        assertEquals(0.25f, result, 0.001f) // 0.5^2 = 0.25
    }

    @Test
    fun `progressiveCurve preserves sign`() {
        val result = SteeringProcessor.applyProgressiveCurve(-0.5f, 2f)
        assertEquals(-0.25f, result, 0.001f)
    }

    @Test
    fun `progressiveCurve full tilt is always 1`() {
        assertEquals(1f, SteeringProcessor.applyProgressiveCurve(1f, 3f), 0.001f)
        assertEquals(-1f, SteeringProcessor.applyProgressiveCurve(-1f, 3f), 0.001f)
    }

    @Test
    fun `processSteering full pipeline`() {
        val processor = SteeringProcessor()
        val result = processor.process(rawAngle = 40f, calibrationOffset = 0f, sensitivity = 1f)
        // 40/80 = 0.5 normalized, exponent at sens 1.0 ≈ 2.46
        // 0.5^2.46 ≈ 0.18
        assertTrue(result.axisValue > 0f)
        assertTrue(result.axisValue < 0.5f) // progressive curve reduces it
    }

    @Test
    fun `processSteering within dead zone returns zero`() {
        val processor = SteeringProcessor()
        val result = processor.process(rawAngle = 2f, calibrationOffset = 0f, sensitivity = 1f)
        // 2/80 = 0.025, below dead zone 0.06
        assertEquals(0f, result.axisValue, 0.001f)
    }

    @Test
    fun `processSteering full tilt reaches full lock at any sensitivity`() {
        val processor = SteeringProcessor()
        val lowSens = processor.process(rawAngle = 80f, calibrationOffset = 0f, sensitivity = 0.1f)
        val highSens = processor.process(rawAngle = 80f, calibrationOffset = 0f, sensitivity = 2f)
        assertEquals(1f, lowSens.axisValue, 0.01f)
        assertEquals(1f, highSens.axisValue, 0.01f)
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

```bash
cd android && ./gradlew :shared:test
```

Expected: FAIL — class `SteeringProcessor` not found

- [ ] **Step 3: Implement SteeringProcessor.kt**

```kotlin
// android/shared/src/main/java/com/steerwheel/shared/SteeringProcessor.kt
package com.steerwheel.shared

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign

data class SteeringResult(
    val axisValue: Float,
    val filteredAngle: Float,
)

class SteeringProcessor(
    private val filterAlpha: Float = Constants.FILTER_ALPHA,
    private val deadZone: Float = Constants.DEAD_ZONE,
    private val maxAngle: Float = Constants.MAX_ANGLE,
) {
    private var previousFiltered: Float? = null

    fun reset() {
        previousFiltered = null
    }

    fun process(
        rawAngle: Float,
        calibrationOffset: Float,
        sensitivity: Float,
    ): SteeringResult {
        val calibrated = rawAngle - calibrationOffset
        val filtered = lowPassFilter(calibrated, previousFiltered, filterAlpha)
        previousFiltered = filtered

        var normalized = normalizeAxis(filtered, maxAngle)
        normalized = applyDeadZone(normalized, deadZone)

        // Sensitivity controls curve exponent (0.05..2.0 → 4.0..1.0)
        val t = (sensitivity - Constants.MIN_SENSITIVITY) /
                (Constants.MAX_SENSITIVITY - Constants.MIN_SENSITIVITY)
        val effectiveExponent = 4.0f - t * 3.0f

        var curved = applyProgressiveCurve(normalized, effectiveExponent)
        curved = max(-1f, min(1f, curved))

        return SteeringResult(axisValue = curved, filteredAngle = filtered)
    }

    companion object {
        fun lowPassFilter(current: Float, previous: Float?, alpha: Float): Float {
            if (previous == null) return current
            return alpha * current + (1f - alpha) * previous
        }

        fun applyDeadZone(value: Float, threshold: Float): Float {
            return if (abs(value) <= threshold) 0f else value
        }

        fun normalizeAxis(angle: Float, maxAngle: Float): Float {
            return max(-1f, min(1f, angle / maxAngle))
        }

        fun applyProgressiveCurve(value: Float, exponent: Float): Float {
            return sign(value) * abs(value).pow(exponent)
        }
    }
}
```

- [ ] **Step 4: Run tests**

```bash
cd android && ./gradlew :shared:test
```

Expected: All 12 tests PASS

- [ ] **Step 5: Commit**

```bash
git add android/shared/src/
git commit -m "feat(shared): add SteeringProcessor with filter, dead zone, progressive curve"
```

---

## Phase 2: TV APK — Server

### Task 5: TV — CertificateManager

**Files:**
- Create: `android/tv-app/src/main/java/com/steerwheel/tv/server/CertificateManager.kt`
- Test: `android/tv-app/src/test/java/com/steerwheel/tv/server/CertificateManagerTest.kt`

- [ ] **Step 1: Write failing test**

```kotlin
// android/tv-app/src/test/java/com/steerwheel/tv/server/CertificateManagerTest.kt
package com.steerwheel.tv.server

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File

class CertificateManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `generateKeyStore creates keystore file`() {
        val file = File(tempFolder.root, "keystore.jks")
        val ks = CertificateManager.getOrCreateKeyStore(file, "testpass")
        assertNotNull(ks)
        assertTrue(file.exists())
    }

    @Test
    fun `getOrCreateKeyStore reuses existing file`() {
        val file = File(tempFolder.root, "keystore.jks")
        CertificateManager.getOrCreateKeyStore(file, "testpass")
        val mtime = file.lastModified()
        // Call again — should reuse, not regenerate
        CertificateManager.getOrCreateKeyStore(file, "testpass")
        assertEquals(mtime, file.lastModified())
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

```bash
cd android && ./gradlew :tv-app:test
```

Expected: FAIL — class `CertificateManager` not found

- [ ] **Step 3: Implement CertificateManager.kt**

```kotlin
// android/tv-app/src/main/java/com/steerwheel/tv/server/CertificateManager.kt
package com.steerwheel.tv.server

import io.ktor.network.tls.certificates.*
import java.io.File
import java.security.KeyStore

object CertificateManager {

    private const val KEY_ALIAS = "steerwheel"

    fun getOrCreateKeyStore(file: File, password: String): KeyStore {
        if (file.exists()) {
            return KeyStore.getInstance("JKS").apply {
                load(file.inputStream(), password.toCharArray())
            }
        }

        val keyStore = buildKeyStore {
            certificate(KEY_ALIAS) {
                hash = io.ktor.network.tls.certificates.HashAlgorithm.SHA256
                sign = io.ktor.network.tls.certificates.SignAlgorithm.RSA
                keySizeInBits = 2048
                password = password
            }
        }

        keyStore.saveToFile(file, password)
        return keyStore
    }
}
```

- [ ] **Step 4: Run tests**

```bash
cd android && ./gradlew :tv-app:test
```

Expected: 2 tests PASS

- [ ] **Step 5: Commit**

```bash
git add android/tv-app/src/
git commit -m "feat(tv): add CertificateManager for self-signed SSL"
```

---

### Task 6: TV — WebSocket Server

**Files:**
- Create: `android/tv-app/src/main/java/com/steerwheel/tv/server/WebSocketServer.kt`

- [ ] **Step 1: Implement WebSocketServer.kt**

```kotlin
// android/tv-app/src/main/java/com/steerwheel/tv/server/WebSocketServer.kt
package com.steerwheel.tv.server

import com.steerwheel.shared.Constants
import com.steerwheel.shared.SteerMessage
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.io.File
import java.security.KeyStore

class WebSocketServer(
    private val keystoreFile: File,
    private val keystorePassword: String = "steerwheel",
) {
    private var server: ApplicationEngine? = null
    private val _messages = MutableSharedFlow<SteerMessage>(extraBufferCapacity = 64)
    val messages: SharedFlow<SteerMessage> = _messages

    private val _connectionState = MutableSharedFlow<Boolean>(replay = 1)
    val connectionState: SharedFlow<Boolean> = _connectionState

    fun start() {
        val keyStore = CertificateManager.getOrCreateKeyStore(keystoreFile, keystorePassword)

        server = embeddedServer(Netty, applicationEngineEnvironment {
            sslConnector(
                keyStore = keyStore,
                keyAlias = "steerwheel",
                keyStorePassword = { keystorePassword.toCharArray() },
                privateKeyPassword = { keystorePassword.toCharArray() },
            ) {
                host = "0.0.0.0"
                port = Constants.SERVER_PORT
            }

            module {
                install(WebSockets)
                routing {
                    webSocket(Constants.WS_PATH) {
                        _connectionState.emit(true)
                        try {
                            for (frame in incoming) {
                                when (frame) {
                                    is Frame.Text -> {
                                        val text = frame.readText()
                                        if (text == "ping") {
                                            send(Frame.Text("pong"))
                                            continue
                                        }
                                        val msg = SteerMessage.fromJson(text)
                                        if (msg != null) {
                                            _messages.emit(msg)
                                        }
                                    }
                                    else -> {}
                                }
                            }
                        } finally {
                            _connectionState.emit(false)
                        }
                    }
                }
            }
        })

        server?.start(wait = false)
    }

    fun stop() {
        server?.stop(1000, 2000)
        server = null
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add android/tv-app/src/main/java/com/steerwheel/tv/server/WebSocketServer.kt
git commit -m "feat(tv): add embedded Ktor WebSocket server with SSL"
```

---

### Task 7: TV — mDNS Service Advertiser

**Files:**
- Create: `android/tv-app/src/main/java/com/steerwheel/tv/discovery/ServiceAdvertiser.kt`

- [ ] **Step 1: Implement ServiceAdvertiser.kt**

```kotlin
// android/tv-app/src/main/java/com/steerwheel/tv/discovery/ServiceAdvertiser.kt
package com.steerwheel.tv.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.steerwheel.shared.Constants

class ServiceAdvertiser(context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var registrationListener: NsdManager.RegistrationListener? = null

    fun startAdvertising() {
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = Constants.SERVICE_NAME
            serviceType = Constants.SERVICE_TYPE
            port = Constants.SERVER_PORT
        }

        registrationListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                Log.i(TAG, "mDNS service registered: ${info.serviceName}")
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.e(TAG, "mDNS registration failed: $errorCode")
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) {
                Log.i(TAG, "mDNS service unregistered")
            }

            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.e(TAG, "mDNS unregistration failed: $errorCode")
            }
        }

        nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
    }

    fun stopAdvertising() {
        registrationListener?.let {
            try {
                nsdManager.unregisterService(it)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to unregister mDNS service", e)
            }
        }
        registrationListener = null
    }

    companion object {
        private const val TAG = "ServiceAdvertiser"
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add android/tv-app/src/main/java/com/steerwheel/tv/discovery/ServiceAdvertiser.kt
git commit -m "feat(tv): add mDNS service advertiser for phone auto-discovery"
```

---

## Phase 3: TV APK — WebView + UI

### Task 8: TV — Gamepad Spoof JS Asset

**Files:**
- Create: `android/tv-app/src/main/assets/gamepad_spoof_tv.js`

- [ ] **Step 1: Create the simplified gamepad spoof for WebView injection**

```javascript
// android/tv-app/src/main/assets/gamepad_spoof_tv.js
(function() {
    "use strict";
    var gp = {
        id: "SteerWheel Virtual Controller",
        index: 0, connected: true, timestamp: performance.now(),
        mapping: "standard", axes: [0,0,0,0],
        buttons: Array.from({length:17}, function() { return {pressed:false,touched:false,value:0}; }),
        vibrationActuator: null
    };
    var BMAP = {gas:7, brake:6, handbrake:0};
    var orig = navigator.getGamepads.bind(navigator);
    navigator.getGamepads = function() { return [gp, null, null, null]; };
    window.dispatchEvent(Object.assign(new Event("gamepadconnected"), {gamepad: gp}));

    window.__updateSteerWheel = function(d) {
        gp.axes[0] = d.steering || 0;
        gp.timestamp = performance.now();
    };
    window.__updateSteerWheelButton = function(d) {
        var i = BMAP[d.name];
        if (i === undefined) return;
        gp.buttons[i].pressed = !!d.pressed;
        gp.buttons[i].value = d.pressed ? 1 : 0;
        gp.timestamp = performance.now();
    };

    console.log("[SteerWheel] Virtual gamepad injected.");
})();
```

- [ ] **Step 2: Commit**

```bash
git add android/tv-app/src/main/assets/gamepad_spoof_tv.js
git commit -m "feat(tv): add gamepad spoof JS for WebView injection"
```

---

### Task 9: TV — GameWebView

**Files:**
- Create: `android/tv-app/src/main/java/com/steerwheel/tv/webview/GameWebView.kt`

- [ ] **Step 1: Implement GameWebView.kt**

```kotlin
// android/tv-app/src/main/java/com/steerwheel/tv/webview/GameWebView.kt
package com.steerwheel.tv.webview

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import com.steerwheel.shared.SteerMessage

@SuppressLint("SetJavaScriptEnabled")
class GameWebView(context: Context) : WebView(context) {

    private var spoofJs: String = ""

    init {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        setLayerType(LAYER_TYPE_HARDWARE, null)

        // Load the gamepad spoof JS from assets
        spoofJs = try {
            context.assets.open("gamepad_spoof_tv.js").bufferedReader().readText()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load gamepad_spoof_tv.js", e)
            ""
        }

        webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectGamepadSpoof()
            }
        }

        webChromeClient = WebChromeClient()
    }

    private fun injectGamepadSpoof() {
        if (spoofJs.isNotEmpty()) {
            evaluateJavascript(spoofJs, null)
            Log.i(TAG, "Gamepad spoof injected")
        }
    }

    fun updateSteering(msg: SteerMessage.Orientation) {
        val js = "window.__updateSteerWheel && window.__updateSteerWheel({steering:${msg.steering}})"
        evaluateJavascript(js, null)
    }

    fun updateButton(msg: SteerMessage.Button) {
        val pressed = if (msg.pressed) "true" else "false"
        val js = "window.__updateSteerWheelButton && window.__updateSteerWheelButton({name:'${msg.name}',pressed:$pressed})"
        evaluateJavascript(js, null)
    }

    companion object {
        private const val TAG = "GameWebView"
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add android/tv-app/src/main/java/com/steerwheel/tv/webview/GameWebView.kt
git commit -m "feat(tv): add GameWebView with auto-injecting gamepad spoof"
```

---

### Task 10: TV — Home Screen

**Files:**
- Create: `android/tv-app/src/main/java/com/steerwheel/tv/ui/HomeScreen.kt`
- Create: `android/tv-app/src/main/java/com/steerwheel/tv/ui/theme/Theme.kt`

- [ ] **Step 1: Create TV theme**

```kotlin
// android/tv-app/src/main/java/com/steerwheel/tv/ui/theme/Theme.kt
package com.steerwheel.tv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color.White,
    background = Color(0xFF0A0A0F),
    onBackground = Color(0xFFE0E0E0),
    surface = Color(0xFF1A1A24),
    onSurface = Color(0xFFE0E0E0),
)

@Composable
fun SteerWheelTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
```

- [ ] **Step 2: Create HomeScreen composable**

```kotlin
// android/tv-app/src/main/java/com/steerwheel/tv/ui/HomeScreen.kt
package com.steerwheel.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeScreen(
    isPhoneConnected: Boolean,
    onNavigateToGame: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0F)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text(
                text = "SteerWheel",
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF3B82F6),
            )

            Text(
                text = if (isPhoneConnected) "Phone Connected!"
                       else "Waiting for phone...",
                fontSize = 20.sp,
                color = if (isPhoneConnected) Color(0xFF4ADE80) else Color(0xFF94A3B8),
            )

            if (!isPhoneConnected) {
                Text(
                    text = "Open SteerWheel app on your phone",
                    fontSize = 16.sp,
                    color = Color(0xFF64748B),
                )
            }

            if (isPhoneConnected) {
                Text(
                    text = "Enter a game URL on your phone to start",
                    fontSize = 16.sp,
                    color = Color(0xFF94A3B8),
                )
            }
        }
    }
}
```

- [ ] **Step 3: Commit**

```bash
git add android/tv-app/src/main/java/com/steerwheel/tv/ui/
git commit -m "feat(tv): add HomeScreen and theme for TV app"
```

---

### Task 11: TV — Game Screen

**Files:**
- Create: `android/tv-app/src/main/java/com/steerwheel/tv/ui/GameScreen.kt`

- [ ] **Step 1: Implement GameScreen composable**

```kotlin
// android/tv-app/src/main/java/com/steerwheel/tv/ui/GameScreen.kt
package com.steerwheel.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.steerwheel.shared.SteerMessage
import com.steerwheel.tv.webview.GameWebView

@Composable
fun GameScreen(
    gameUrl: String,
    steeringValue: Float,
    isPhoneConnected: Boolean,
) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<GameWebView?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        // WebView fills entire screen
        AndroidView(
            factory = {
                GameWebView(context).also { wv ->
                    webView = wv
                    wv.loadUrl(gameUrl)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Status overlay (top-right)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .background(
                    Color.Black.copy(alpha = 0.7f),
                    RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = "Steer: ${String.format("%.2f", steeringValue)} | " +
                       "Phone: ${if (isPhoneConnected) "OK" else "..."}",
                fontSize = 12.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = if (isPhoneConnected) Color(0xFF4ADE80) else Color(0xFFF87171),
            )
        }
    }

    // Expose webView for message updates
    DisposableEffect(webView) {
        onDispose { webView?.destroy() }
    }
}

/**
 * Helper: call from activity to route messages to the webview.
 * Store webView reference at activity level.
 */
fun GameWebView.handleMessage(msg: SteerMessage) {
    when (msg) {
        is SteerMessage.Orientation -> updateSteering(msg)
        is SteerMessage.Button -> updateButton(msg)
        is SteerMessage.Url -> {} // URL handled by activity
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add android/tv-app/src/main/java/com/steerwheel/tv/ui/GameScreen.kt
git commit -m "feat(tv): add GameScreen with WebView and status overlay"
```

---

### Task 12: TV — MainActivity

**Files:**
- Create: `android/tv-app/src/main/java/com/steerwheel/tv/MainActivity.kt`

- [ ] **Step 1: Implement TV MainActivity**

```kotlin
// android/tv-app/src/main/java/com/steerwheel/tv/MainActivity.kt
package com.steerwheel.tv

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import com.steerwheel.shared.SteerMessage
import com.steerwheel.tv.discovery.ServiceAdvertiser
import com.steerwheel.tv.server.WebSocketServer
import com.steerwheel.tv.ui.GameScreen
import com.steerwheel.tv.ui.HomeScreen
import com.steerwheel.tv.ui.theme.SteerWheelTheme
import com.steerwheel.tv.webview.GameWebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var wsServer: WebSocketServer
    private lateinit var serviceAdvertiser: ServiceAdvertiser
    private var gameWebView: GameWebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val keystoreFile = File(filesDir, "keystore.jks")
        wsServer = WebSocketServer(keystoreFile)
        serviceAdvertiser = ServiceAdvertiser(this)

        // Start server and mDNS
        wsServer.start()
        serviceAdvertiser.startAdvertising()
        Log.i(TAG, "Server started, mDNS advertising")

        setContent {
            val isConnected by wsServer.connectionState.collectAsState(initial = false)
            val steeringValue = remember { mutableFloatStateOf(0f) }
            var gameUrl by remember { mutableStateOf<String?>(null) }

            // Collect messages from phone
            LaunchedEffect(Unit) {
                wsServer.messages.collect { msg ->
                    when (msg) {
                        is SteerMessage.Orientation -> {
                            steeringValue.floatValue = msg.steering
                            gameWebView?.let {
                                launch(Dispatchers.Main) { it.updateSteering(msg) }
                            }
                        }
                        is SteerMessage.Button -> {
                            gameWebView?.let {
                                launch(Dispatchers.Main) { it.updateButton(msg) }
                            }
                        }
                        is SteerMessage.Url -> {
                            gameUrl = msg.url
                        }
                    }
                }
            }

            SteerWheelTheme {
                if (gameUrl != null) {
                    GameScreen(
                        gameUrl = gameUrl!!,
                        steeringValue = steeringValue.floatValue,
                        isPhoneConnected = isConnected,
                    )
                } else {
                    HomeScreen(
                        isPhoneConnected = isConnected,
                        onNavigateToGame = {},
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceAdvertiser.stopAdvertising()
        wsServer.stop()
        gameWebView?.destroy()
    }

    companion object {
        private const val TAG = "TVMainActivity"
    }
}
```

- [ ] **Step 2: Verify TV app compiles**

```bash
cd android && ./gradlew :tv-app:assembleDebug
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add android/tv-app/src/main/java/com/steerwheel/tv/MainActivity.kt
git commit -m "feat(tv): add MainActivity with server lifecycle and message routing"
```

---

## Phase 4: Phone APK — Sensors + Network

### Task 13: Phone — SensorController

**Files:**
- Create: `android/phone-app/src/main/java/com/steerwheel/phone/sensor/SensorController.kt`

- [ ] **Step 1: Implement SensorController.kt**

```kotlin
// android/phone-app/src/main/java/com/steerwheel/phone/sensor/SensorController.kt
package com.steerwheel.phone.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.atan2
import kotlin.math.sqrt

data class TiltAngles(val gamma: Float, val beta: Float)

class SensorController(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var listener: ((TiltAngles) -> Unit)? = null
    private val RAD_TO_DEG = (180.0 / Math.PI).toFloat()

    fun setOnTiltListener(callback: (TiltAngles) -> Unit) {
        listener = callback
    }

    fun start() {
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val ax = event.values[0]
        val ay = event.values[1]
        val az = event.values[2]

        // In landscape, X-axis is steering (left/right tilt)
        val gamma = atan2(ax, sqrt(ay * ay + az * az)) * RAD_TO_DEG
        val beta = atan2(ay, sqrt(ax * ax + az * az)) * RAD_TO_DEG

        listener?.invoke(TiltAngles(gamma = gamma, beta = beta))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
```

- [ ] **Step 2: Commit**

```bash
git add android/phone-app/src/main/java/com/steerwheel/phone/sensor/SensorController.kt
git commit -m "feat(phone): add SensorController with accelerometer tilt calculation"
```

---

### Task 14: Phone — WebSocket Client

**Files:**
- Create: `android/phone-app/src/main/java/com/steerwheel/phone/network/WebSocketClient.kt`

- [ ] **Step 1: Implement WebSocketClient.kt**

```kotlin
// android/phone-app/src/main/java/com/steerwheel/phone/network/WebSocketClient.kt
package com.steerwheel.phone.network

import android.util.Log
import com.steerwheel.shared.Constants
import com.steerwheel.shared.SteerMessage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.*
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.*

class WebSocketClient {

    private var webSocket: WebSocket? = null
    private var scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var reconnectAttempt = 0

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private val _latencyMs = MutableStateFlow<Long?>(null)
    val latencyMs: StateFlow<Long?> = _latencyMs

    private var pingStart = 0L
    private var pingJob: Job? = null

    // Trust all certs (local network only — self-signed TV cert)
    private val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    })

    private val client: OkHttpClient by lazy {
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, trustAllCerts, java.security.SecureRandom())
        }
        OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
            .hostnameVerifier { _, _ -> true }
            .readTimeout(0, TimeUnit.MILLISECONDS) // no timeout for WS
            .build()
    }

    fun connect(host: String, port: Int = Constants.SERVER_PORT) {
        val url = "wss://$host:$port${Constants.WS_PATH}"
        val request = Request.Builder().url(url).build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                Log.i(TAG, "Connected to $url")
                _connected.value = true
                reconnectAttempt = 0
                startPingLoop()
            }

            override fun onMessage(ws: WebSocket, text: String) {
                if (text == "pong") {
                    _latencyMs.value = System.currentTimeMillis() - pingStart
                }
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                _connected.value = false
                stopPingLoop()
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "Connection failed: ${t.message}")
                _connected.value = false
                stopPingLoop()
                scheduleReconnect(host, port)
            }
        })
    }

    fun send(msg: SteerMessage) {
        if (_connected.value) {
            webSocket?.send(SteerMessage.toJson(msg))
        }
    }

    fun sendPing() {
        pingStart = System.currentTimeMillis()
        webSocket?.send("ping")
    }

    fun disconnect() {
        stopPingLoop()
        webSocket?.close(1000, "bye")
        webSocket = null
        _connected.value = false
    }

    private fun startPingLoop() {
        stopPingLoop()
        pingJob = scope.launch {
            while (isActive) {
                delay(Constants.PING_INTERVAL_MS)
                sendPing()
            }
        }
    }

    private fun stopPingLoop() {
        pingJob?.cancel()
        pingJob = null
    }

    private fun scheduleReconnect(host: String, port: Int) {
        val delay = Constants.RECONNECT_DELAYS_MS[
            reconnectAttempt.coerceAtMost(Constants.RECONNECT_DELAYS_MS.size - 1)
        ]
        reconnectAttempt++
        scope.launch {
            delay(delay)
            connect(host, port)
        }
    }

    companion object {
        private const val TAG = "WebSocketClient"
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add android/phone-app/src/main/java/com/steerwheel/phone/network/WebSocketClient.kt
git commit -m "feat(phone): add OkHttp WebSocket client with auto-reconnect and ping"
```

---

### Task 15: Phone — mDNS Service Discovery

**Files:**
- Create: `android/phone-app/src/main/java/com/steerwheel/phone/network/ServiceDiscovery.kt`

- [ ] **Step 1: Implement ServiceDiscovery.kt**

```kotlin
// android/phone-app/src/main/java/com/steerwheel/phone/network/ServiceDiscovery.kt
package com.steerwheel.phone.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.steerwheel.shared.Constants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class DiscoveredService(val host: String, val port: Int)

class ServiceDiscovery(context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    private val _discovered = MutableStateFlow<DiscoveredService?>(null)
    val discovered: StateFlow<DiscoveredService?> = _discovered

    fun startDiscovery() {
        discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {
                Log.i(TAG, "Discovery started for $serviceType")
            }

            override fun onServiceFound(info: NsdServiceInfo) {
                Log.i(TAG, "Service found: ${info.serviceName}")
                if (info.serviceName.contains(Constants.SERVICE_NAME)) {
                    nsdManager.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                            Log.e(TAG, "Resolve failed: $errorCode")
                        }

                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val host = info.host.hostAddress ?: return
                            val port = info.port
                            Log.i(TAG, "Resolved: $host:$port")
                            _discovered.value = DiscoveredService(host, port)
                        }
                    })
                }
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                Log.i(TAG, "Service lost: ${info.serviceName}")
                _discovered.value = null
            }

            override fun onDiscoveryStopped(serviceType: String) {
                Log.i(TAG, "Discovery stopped")
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.e(TAG, "Discovery start failed: $errorCode")
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.e(TAG, "Discovery stop failed: $errorCode")
            }
        }

        nsdManager.discoverServices(Constants.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
    }

    fun stopDiscovery() {
        discoveryListener?.let {
            try {
                nsdManager.stopServiceDiscovery(it)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to stop discovery", e)
            }
        }
        discoveryListener = null
    }

    companion object {
        private const val TAG = "ServiceDiscovery"
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add android/phone-app/src/main/java/com/steerwheel/phone/network/ServiceDiscovery.kt
git commit -m "feat(phone): add mDNS service discovery to find TV on local network"
```

---

## Phase 5: Phone APK — UI

### Task 16: Phone — Theme

**Files:**
- Create: `android/phone-app/src/main/java/com/steerwheel/phone/ui/theme/Theme.kt`

- [ ] **Step 1: Create phone theme (same as TV theme)**

```kotlin
// android/phone-app/src/main/java/com/steerwheel/phone/ui/theme/Theme.kt
package com.steerwheel.phone.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color.White,
    background = Color(0xFF0A0A0F),
    onBackground = Color(0xFFE0E0E0),
    surface = Color(0xFF1A1A24),
    onSurface = Color(0xFFE0E0E0),
    error = Color(0xFFF87171),
)

val GasGreen = Color(0xFF4ADE80)
val BrakeRed = Color(0xFFFCA5A5)
val HandbrakeYellow = Color(0xFFFBBF24)
val GasBg = Color(0xFF166534)
val BrakeBg = Color(0xFF991B1B)
val HandbrakeBg = Color(0xFF92400E)

@Composable
fun SteerWheelTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
```

- [ ] **Step 2: Commit**

```bash
git add android/phone-app/src/main/java/com/steerwheel/phone/ui/theme/Theme.kt
git commit -m "feat(phone): add dark theme with driving color palette"
```

---

### Task 17: Phone — SteeringWheel Composable

**Files:**
- Create: `android/phone-app/src/main/java/com/steerwheel/phone/ui/components/SteeringWheel.kt`

- [ ] **Step 1: Implement SteeringWheel composable**

```kotlin
// android/phone-app/src/main/java/com/steerwheel/phone/ui/components/SteeringWheel.kt
package com.steerwheel.phone.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

@Composable
fun SteeringWheel(
    axisValue: Float,
    modifier: Modifier = Modifier,
) {
    val intensity = abs(axisValue)
    val color = when {
        intensity > 0.8f -> Color(0xFFEF4444)  // red
        intensity > 0.5f -> Color(0xFFF59E0B)  // yellow
        else -> Color(0xFF3B82F6)              // blue
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        // Wheel visual
        Canvas(
            modifier = Modifier
                .size(120.dp)
                .padding(4.dp),
        ) {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = size.minDimension / 2 - 8f

            // Outer ring
            drawCircle(
                color = color.copy(alpha = 0.3f),
                radius = radius,
                center = center,
                style = Stroke(width = 6f),
            )

            // Center dot
            drawCircle(
                color = color,
                radius = 8f,
                center = center,
            )

            // Indicator line (rotates with steering)
            val rotationDegrees = axisValue * 90f
            rotate(rotationDegrees, pivot = center) {
                drawLine(
                    color = color,
                    start = Offset(center.x, center.y - radius * 0.2f),
                    end = Offset(center.x, center.y - radius * 0.85f),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Numeric value
        Text(
            text = String.format("%.2f", axisValue),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = color,
        )
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add android/phone-app/src/main/java/com/steerwheel/phone/ui/components/SteeringWheel.kt
git commit -m "feat(phone): add SteeringWheel composable with rotating indicator"
```

---

### Task 18: Phone — DriveButton Composable

**Files:**
- Create: `android/phone-app/src/main/java/com/steerwheel/phone/ui/components/DriveButton.kt`

- [ ] **Step 1: Implement DriveButton composable**

```kotlin
// android/phone-app/src/main/java/com/steerwheel/phone/ui/components/DriveButton.kt
package com.steerwheel.phone.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DriveButton(
    label: String,
    backgroundColor: Color,
    textColor: Color,
    onPressChange: (pressed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    var isPressed by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isPressed) backgroundColor.copy(alpha = 0.85f)
                else backgroundColor,
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.any { it.pressed }
                        if (pressed != isPressed) {
                            isPressed = pressed
                            onPressChange(pressed)
                            if (pressed) {
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            }
                        }
                    }
                }
            },
    ) {
        Text(
            text = label,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            color = textColor,
        )
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add android/phone-app/src/main/java/com/steerwheel/phone/ui/components/DriveButton.kt
git commit -m "feat(phone): add DriveButton composable with haptic feedback"
```

---

### Task 19: Phone — ControllerScreen

**Files:**
- Create: `android/phone-app/src/main/java/com/steerwheel/phone/ui/ControllerScreen.kt`

- [ ] **Step 1: Implement ControllerScreen composable (landscape 3-column layout)**

```kotlin
// android/phone-app/src/main/java/com/steerwheel/phone/ui/ControllerScreen.kt
package com.steerwheel.phone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.steerwheel.phone.ui.components.DriveButton
import com.steerwheel.phone.ui.components.SteeringWheel
import com.steerwheel.phone.ui.theme.*

@Composable
fun ControllerScreen(
    axisValue: Float,
    isConnected: Boolean,
    latencyMs: Long?,
    sensitivity: Float,
    onSensitivityChange: (Float) -> Unit,
    onCalibrate: () -> Unit,
    onButtonPress: (name: String, pressed: Boolean) -> Unit,
    onUrlSubmit: (String) -> Unit,
) {
    var urlText by remember { mutableStateOf("https://slowroads.io") }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0F))) {
        // Status bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1A1A24))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isConnected) "Connected" else "Searching TV...",
                fontSize = 11.sp,
                color = if (isConnected) Color(0xFF4ADE80) else Color(0xFFF87171),
            )
            Text(
                text = latencyMs?.let { "${it}ms" } ?: "--ms",
                fontSize = 11.sp,
                color = Color(0xFF64748B),
                fontFamily = FontFamily.Monospace,
            )
        }

        // Main 3-column layout
        Row(modifier = Modifier.weight(1f)) {
            // Left: Gas + Brake
            Column(
                modifier = Modifier.weight(1f).padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DriveButton(
                    label = "GAS",
                    backgroundColor = GasBg,
                    textColor = GasGreen,
                    onPressChange = { onButtonPress("gas", it) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                DriveButton(
                    label = "BRAKE",
                    backgroundColor = BrakeBg,
                    textColor = BrakeRed,
                    onPressChange = { onButtonPress("brake", it) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }

            // Center: Wheel + controls
            Column(
                modifier = Modifier.weight(2f).padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                SteeringWheel(axisValue = axisValue)

                Spacer(modifier = Modifier.height(4.dp))

                // Calibrate button
                Button(
                    onClick = onCalibrate,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth(0.7f),
                ) {
                    Text("CALIBRATE", fontSize = 12.sp, letterSpacing = 1.sp)
                }

                // Sensitivity slider
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(0.7f),
                ) {
                    Text("Sens", fontSize = 10.sp, color = Color(0xFF64748B))
                    Slider(
                        value = sensitivity,
                        onValueChange = onSensitivityChange,
                        valueRange = 0.05f..2f,
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                    )
                    Text(
                        String.format("%.2f", sensitivity),
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8),
                        fontFamily = FontFamily.Monospace,
                    )
                }

                // URL input
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(0.8f),
                ) {
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        label = { Text("Game URL", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Button(
                        onClick = { onUrlSubmit(urlText) },
                        enabled = isConnected && urlText.isNotBlank(),
                    ) {
                        Text("GO", fontSize = 12.sp)
                    }
                }
            }

            // Right: Handbrake
            Column(
                modifier = Modifier.weight(1f).padding(6.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                DriveButton(
                    label = "HB",
                    backgroundColor = HandbrakeBg,
                    textColor = HandbrakeYellow,
                    onPressChange = { onButtonPress("handbrake", it) },
                    modifier = Modifier.fillMaxHeight(0.5f).fillMaxWidth(),
                )
            }
        }
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add android/phone-app/src/main/java/com/steerwheel/phone/ui/ControllerScreen.kt
git commit -m "feat(phone): add ControllerScreen with 3-column landscape layout"
```

---

### Task 20: Phone — MainActivity

**Files:**
- Create: `android/phone-app/src/main/java/com/steerwheel/phone/MainActivity.kt`

- [ ] **Step 1: Implement Phone MainActivity**

```kotlin
// android/phone-app/src/main/java/com/steerwheel/phone/MainActivity.kt
package com.steerwheel.phone

import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import com.steerwheel.phone.network.ServiceDiscovery
import com.steerwheel.phone.network.WebSocketClient
import com.steerwheel.phone.sensor.SensorController
import com.steerwheel.phone.ui.ControllerScreen
import com.steerwheel.phone.ui.theme.SteerWheelTheme
import com.steerwheel.shared.Constants
import com.steerwheel.shared.SteerMessage
import com.steerwheel.shared.SteeringProcessor
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var sensorController: SensorController
    private lateinit var wsClient: WebSocketClient
    private lateinit var serviceDiscovery: ServiceDiscovery
    private val steeringProcessor = SteeringProcessor()

    private var calibrationOffset = 0f
    private var sensitivity = Constants.DEFAULT_SENSITIVITY
    private var lastSendTime = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        sensorController = SensorController(this)
        wsClient = WebSocketClient()
        serviceDiscovery = ServiceDiscovery(this)

        // Discover TV and connect
        lifecycleScope.launch {
            serviceDiscovery.discovered.collect { service ->
                if (service != null) {
                    Log.i(TAG, "TV found at ${service.host}:${service.port}")
                    wsClient.connect(service.host, service.port)
                }
            }
        }

        // Process sensor data and send to TV
        var currentAxisValue = 0f
        sensorController.setOnTiltListener { angles ->
            val result = steeringProcessor.process(angles.gamma, calibrationOffset, sensitivity)
            currentAxisValue = result.axisValue

            val now = System.currentTimeMillis()
            if (now - lastSendTime >= Constants.SEND_INTERVAL_MS) {
                lastSendTime = now
                wsClient.send(
                    SteerMessage.Orientation(
                        steering = result.axisValue,
                        rawBeta = angles.beta,
                    )
                )
            }
        }

        setContent {
            val isConnected by wsClient.connected.collectAsState()
            val latencyMs by wsClient.latencyMs.collectAsState()
            var axisDisplay by remember { mutableFloatStateOf(0f) }
            var sensDisplay by remember { mutableFloatStateOf(sensitivity) }

            // Update display value from sensor callback
            LaunchedEffect(Unit) {
                while (true) {
                    axisDisplay = currentAxisValue
                    kotlinx.coroutines.delay(16) // ~60fps UI update
                }
            }

            SteerWheelTheme {
                ControllerScreen(
                    axisValue = axisDisplay,
                    isConnected = isConnected,
                    latencyMs = latencyMs,
                    sensitivity = sensDisplay,
                    onSensitivityChange = {
                        sensDisplay = it
                        sensitivity = it
                    },
                    onCalibrate = {
                        calibrationOffset = currentAxisValue * Constants.MAX_ANGLE
                        steeringProcessor.reset()
                    },
                    onButtonPress = { name, pressed ->
                        wsClient.send(SteerMessage.Button(name = name, pressed = pressed))
                    },
                    onUrlSubmit = { url ->
                        wsClient.send(SteerMessage.Url(url = url))
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        sensorController.start()
        serviceDiscovery.startDiscovery()
    }

    override fun onPause() {
        super.onPause()
        sensorController.stop()
        serviceDiscovery.stopDiscovery()
    }

    override fun onDestroy() {
        super.onDestroy()
        wsClient.disconnect()
    }

    companion object {
        private const val TAG = "PhoneMainActivity"
    }
}
```

- [ ] **Step 2: Verify phone app compiles**

```bash
cd android && ./gradlew :phone-app:assembleDebug
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add android/phone-app/src/main/java/com/steerwheel/phone/MainActivity.kt
git commit -m "feat(phone): add MainActivity with sensor, WS, and discovery lifecycle"
```

---

## Phase 6: Integration + Build

### Task 21: End-to-End Verification

**Files:** None (manual testing)

- [ ] **Step 1: Build both APKs**

```bash
cd android && ./gradlew assembleDebug
```

Expected: Two APKs:
- `android/phone-app/build/outputs/apk/debug/phone-app-debug.apk`
- `android/tv-app/build/outputs/apk/debug/tv-app-debug.apk`

- [ ] **Step 2: Install TV APK on Android TV**

```bash
adb connect <tv-ip>:5555
adb install android/tv-app/build/outputs/apk/debug/tv-app-debug.apk
```

- [ ] **Step 3: Install Phone APK on Android phone**

```bash
adb install android/phone-app/build/outputs/apk/debug/phone-app-debug.apk
```

Or transfer the APK file and install manually.

- [ ] **Step 4: End-to-end test checklist**

Verify:
- [ ] TV app opens and shows "Waiting for phone..."
- [ ] Phone app opens in landscape, shows "Searching TV..."
- [ ] Phone discovers TV → shows "Connected"
- [ ] TV shows "Phone Connected!"
- [ ] Type Slow Roads URL on phone → tap GO
- [ ] TV loads the game in WebView
- [ ] Tilt phone → steering overlay on TV changes
- [ ] Tap Gas/Brake/HB → overlay shows button states
- [ ] In Slow Roads: Settings → Gamepad → car responds to steering
- [ ] Calibrate works (sets neutral position)
- [ ] Sensitivity slider changes steering feel

- [ ] **Step 5: Commit any fixes**

```bash
git add -A && git commit -m "fix: e2e integration fixes"
```

---

### Task 22: Build Release APKs

- [ ] **Step 1: Build release APKs**

```bash
cd android && ./gradlew assembleRelease
```

Note: Release builds need signing. For sideloading, debug APKs are sufficient.

- [ ] **Step 2: Final commit**

```bash
git add -A && git commit -m "feat: complete SteerWheel Android TV + Phone APK system"
```

---

## Summary

| Phase | Tasks | Files | Can Parallelize |
|---|---|---|---|
| **1. Scaffolding + Shared** | T1-T4 | 12 files | T3 ∥ T4 after T2 |
| **2. TV Server** | T5-T7 | 3 files | T5 ∥ T8 (from Phase 3) |
| **3. TV UI** | T8-T12 | 5 files | T8 ∥ T10, T10 ∥ T11 |
| **4. Phone Sensors** | T13-T15 | 3 files | **All of Phase 4 ∥ Phase 2+3** |
| **5. Phone UI** | T16-T20 | 5 files | T17 ∥ T18 |
| **6. Integration** | T21-T22 | 0 files | Sequential |
| **Total** | **22 tasks** | **~28 files** | |

### Critical Path
```
T1 → T2 → T3 → T6 → T9 → T12 → T21 → T22
```

### Maximum Parallelism Plan
```
Wave 1: T1 (Gradle setup)
Wave 2: T2 (Constants)
Wave 3: T3 (Protocol) ∥ T4 (Processor)
Wave 4: T5 (Cert) ∥ T8 (JS) ∥ T13 (Sensor) ∥ T16 (Theme)
Wave 5: T6 (WS Server) ∥ T14 (WS Client) ∥ T17 (Wheel) ∥ T18 (Button)
Wave 6: T7 (mDNS Adv) ∥ T9 (WebView) ∥ T15 (NSD) ∥ T10 (Home)
Wave 7: T11 (Game Screen) ∥ T19 (Controller Screen)
Wave 8: T12 (TV Main) ∥ T20 (Phone Main)
Wave 9: T21 (E2E Test)
Wave 10: T22 (Build Release)
```

**10 waves instead of 22 sequential tasks — ~55% time savings with parallel agents.**
