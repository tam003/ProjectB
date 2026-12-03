# M1 — Bộ gõ tiếng Việt + bàn phím cơ bản: Kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use subagent-driven-development (recommended) or executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Một bàn phím Android gõ được tiếng Việt (Telex/VNI/VIQR) trong mọi app, kèm app cài đặt có màn hình hướng dẫn bật bàn phím và vài cài đặt kiểu gõ.

**Architecture:** Bộ máy gõ là Kotlin thuần (`:core:vietnamese`). Mỗi lần bấm phím, nó dựng lại cả từ từ chuỗi phím thô, nên bỏ dấu ở đâu cũng được và xoá lùi chính xác. `:core:data` giữ cài đặt bằng DataStore. `:keyboard` chứa `InputMethodService`, giao diện phím vẽ bằng Canvas, layout JSON, và `InputController` (logic soạn từ, tách khỏi Android để test được). `:app` là app cài đặt viết bằng Compose.

**Tech Stack:** Kotlin 2.1.10, AGP 8.7.3, Gradle 8.12 (chạy bằng JDK 21), compileSdk/targetSdk 35, minSdk 26, Jetpack Compose (BOM 2025.01.01), DataStore Preferences 1.1.2, kotlinx.serialization 1.8.0, JUnit 4 + kotlin-test.

**Spec:** `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md` (mục 2.1, 3, 5.1, 5.2, 9, 10, 11-M1)

---

## Quy ước chung

- Thư mục làm việc: `E:\Personal Project\ProjectB`. Project Gradle ở `android/`.
- Lệnh chạy trong **Git Bash**. Gradle 8.12 không chạy trên Java 25 (mặc định của máy), nên mọi lệnh Gradle đều có tiền tố `JAVA_HOME`. Ví dụ dưới đây viết tắt là `GW`:

  ```bash
  cd "/e/Personal Project/ProjectB/android" && JAVA_HOME="/c/Program Files/Java/jdk-21.0.10" ./gradlew <task>
  ```

- Android SDK ở `C:\Android\sdk` (biến `ANDROID_HOME` đã đặt sẵn, không cần `local.properties`).
- Comment trong code viết **tiếng Việt** và chỉ để giải thích *tại sao* (quy tắc giống tam003). Không comment diễn giải lại code.
- Mỗi task kết thúc bằng một commit. Mọi commit message kết thúc bằng dòng `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

### Những thứ CỐ Ý chưa làm ở M1 (đã có trong spec, thuộc mốc sau)

| Hạng mục | Mốc |
|---|---|
| Thanh gợi ý, tự sửa, gõ tắt, nhấn giữ ra ký tự phụ, vuốt xoá từ, vuốt di con trỏ, emoji, clipboard | M2 |
| Chế độ thay chữ trực tiếp (không dùng composing), bàn phím số/điện thoại, chỉnh layout, âm thanh/rung tuỳ chỉnh | M3 |
| Theme, popup phóng to phím, hiệu ứng | M4 |

## Cấu trúc file

```
android/
  settings.gradle.kts, build.gradle.kts, gradle.properties, gradle/libs.versions.toml, gradlew(.bat)
  core/vietnamese/                       # Kotlin JVM thuần
    src/main/kotlin/vn/projectb/vietnamese/
      Types.kt              # Tone, Mark, Letter (internal), InputMethod, EngineConfig (public)
      VietChars.kt          # bảng chữ có dấu: render / decompose
      Nucleus.kt            # tìm cụm nguyên âm chính (xử lý qu, gi)
      TonePlacement.kt      # chọn nguyên âm mang dấu thanh (kiểu cũ/mới) và dựng chữ có dấu
      SyllableValidator.kt  # kiểm tra tiền tố âm tiết hợp lệ (kể cả cụm còn chờ dấu phụ)
      Composer.kt           # phím thô -> chữ (Telex/VNI/VIQR), kèm chữ chốt từ (ươ cuối từ -> uơ)
      Encoder.kt            # chữ -> phím thô (dùng khi xoá lùi)
      VietnameseEngine.kt   # API công khai: accepts/type/backspace/finishWord/reset, có trạng thái theo từ
    src/test/kotlin/vn/projectb/vietnamese/*Test.kt
  core/data/                             # Android library
    src/main/kotlin/vn/projectb/data/
      KeyboardSettings.kt, SettingsRepository.kt
    src/test/kotlin/vn/projectb/data/SettingsRepositoryTest.kt
  keyboard/                              # Android library
    src/main/kotlin/vn/projectb/keyboard/
      layout/LayoutSpec.kt, layout/LayoutRepository.kt, layout/KeyboardGeometry.kt
      input/EditorPort.kt, input/InputController.kt, input/FieldPolicy.kt, input/ShiftState.kt
      input/CursorTracker.kt   # theo dõi vị trí con trỏ (đoán trước, xác nhận qua onUpdateSelection)
      input/Graphemes.kt       # độ dài cụm ký tự cuối (emoji, dấu tổ hợp) cho xoá lùi
      input/KeyRepeat.kt       # nhịp lặp nhanh dần của phím xoá lùi
      view/KeyboardView.kt
      ime/ProjectBImeService.kt
    src/main/assets/layouts/{qwerty,qwerty_number_row,symbols,symbols_shift}.json
    src/main/res/xml/method.xml, src/main/res/values/strings.xml
    src/test/kotlin/vn/projectb/keyboard/**/*Test.kt
  app/                                   # Android application (applicationId vn.projectb.keyboard)
    src/main/kotlin/vn/projectb/app/MainActivity.kt, SetupScreen.kt, SetupStatus.kt
    src/test/kotlin/vn/projectb/app/SetupStatusTest.kt
```

---

### Task 1: Dựng project Gradle

**Files:**
- Create: `.gitattributes`
- Create: `android/settings.gradle.kts`, `android/build.gradle.kts`, `android/gradle.properties`, `android/gradle/libs.versions.toml`
- Create: `android/core/vietnamese/build.gradle.kts`
- Create: `android/core/data/build.gradle.kts`, `android/core/data/src/main/AndroidManifest.xml`
- Create: `android/keyboard/build.gradle.kts`, `android/keyboard/src/main/AndroidManifest.xml`
- Create: `android/app/build.gradle.kts`, `android/app/src/main/AndroidManifest.xml`

- [ ] **Step 1: `.gitattributes` ở gốc repo** (giữ `gradlew` là LF, nếu không Git Bash sẽ không chạy được)

```gitattributes
* text=auto
gradlew text eol=lf
*.bat text eol=crlf
*.jar binary
```

- [ ] **Step 2: `android/settings.gradle.kts`**

```kotlin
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

rootProject.name = "ProjectBKeyboard"
include(":core:vietnamese", ":core:data", ":keyboard", ":app")
```

- [ ] **Step 3: `android/gradle/libs.versions.toml`**

```toml
[versions]
agp = "8.7.3"
kotlin = "2.1.10"
coreKtx = "1.15.0"
activityCompose = "1.10.0"
composeBom = "2025.01.01"
datastore = "1.1.2"
coroutines = "1.10.1"
serialization = "1.8.0"
junit = "4.13.2"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "coreKtx" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-ui-tooling = { group = "androidx.compose.ui", name = "ui-tooling" }
androidx-compose-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }
androidx-datastore-preferences = { group = "androidx.datastore", name = "datastore-preferences", version.ref = "datastore" }
kotlinx-coroutines-core = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-core", version.ref = "coroutines" }
kotlinx-coroutines-android = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-android", version.ref = "coroutines" }
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutines" }
kotlinx-serialization-json = { group = "org.jetbrains.kotlinx", name = "kotlinx-serialization-json", version.ref = "serialization" }
junit = { group = "junit", name = "junit", version.ref = "junit" }
kotlin-test = { group = "org.jetbrains.kotlin", name = "kotlin-test-junit", version.ref = "kotlin" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
android-library = { id = "com.android.library", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-jvm = { id = "org.jetbrains.kotlin.jvm", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
```

- [ ] **Step 4: `android/build.gradle.kts` và `android/gradle.properties`**

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
```

```properties
org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8
android.useAndroidX=true
android.nonTransitiveRClass=true
kotlin.code.style=official
```

- [ ] **Step 5: `android/core/vietnamese/build.gradle.kts`**

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}
```

- [ ] **Step 6: `android/core/data/build.gradle.kts` và manifest**

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "vn.projectb.data"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(project(":core:vietnamese"))
    api(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.datastore.preferences)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
```

`android/core/data/src/main/AndroidManifest.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" />
```

- [ ] **Step 7: `android/keyboard/build.gradle.kts` và manifest tạm**

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "vn.projectb.keyboard"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core:vietnamese"))
    implementation(project(":core:data"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}
```

`android/keyboard/src/main/AndroidManifest.xml` (Task 14 sẽ thêm service):

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" />
```

- [ ] **Step 8: `android/app/build.gradle.kts` và manifest tạm**

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "vn.projectb.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "vn.projectb.keyboard"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    buildTypes {
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core:vietnamese"))
    implementation(project(":core:data"))
    implementation(project(":keyboard"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}
```

`android/app/src/main/AndroidManifest.xml` (Task 15 sẽ thêm activity):

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application
        android:label="ProjectB Keyboard"
        android:supportsRtl="true" />
</manifest>
```

- [ ] **Step 9: Sinh Gradle wrapper bằng bản Gradle 8.12 đã có trong cache**

```bash
cd "/e/Personal Project/ProjectB/android" && JAVA_HOME="/c/Program Files/Java/jdk-21.0.10" "/c/Users/Tam003/.gradle/wrapper/dists/gradle-8.12-all/ejduaidbjup3bmmkhw3rie4zb/gradle-8.12/bin/gradle" wrapper --gradle-version 8.12 --distribution-type all
```

Kết quả mong đợi: `BUILD SUCCESSFUL`, xuất hiện `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`.

- [ ] **Step 10: Build thử toàn bộ**

Run: `GW assembleDebug`
Expected: `BUILD SUCCESSFUL`. Lần đầu sẽ tải thư viện từ Google Maven/Maven Central. Nếu lỗi mạng thì dừng lại và báo người dùng, đừng đổi phiên bản.

- [ ] **Step 11: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add .gitattributes android && git commit -m "build: dựng project Gradle cho bàn phím Android" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 2: Bảng chữ có dấu (`VietChars`)

**Files:**
- Create: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/Types.kt`
- Create: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/VietChars.kt`
- Test: `android/core/vietnamese/src/test/kotlin/vn/projectb/vietnamese/VietCharsTest.kt`

- [ ] **Step 1: `Types.kt`** (chỉ là kiểu dữ liệu, chưa có logic)

```kotlin
package vn.projectb.vietnamese

enum class InputMethod { TELEX, VNI, VIQR }

data class EngineConfig(
    val method: InputMethod = InputMethod.TELEX,
    /** Kiểu mới: hoà, khoẻ, thuý. Kiểu cũ (mặc định): hòa, khỏe, thúy. */
    val newToneStyle: Boolean = false,
    val restoreInvalid: Boolean = true,
    val telexWAsU: Boolean = true,
    val telexBrackets: Boolean = false,
)

internal enum class Tone { NONE, SAC, HUYEN, HOI, NGA, NANG }

internal enum class Mark { NONE, CIRCUMFLEX, BREVE, HORN, STROKE }

/** Một chữ cái trong từ đang soạn. `base` luôn là chữ thường không dấu (a-z) hoặc ký tự gõ thẳng. */
internal data class Letter(val base: Char, val mark: Mark = Mark.NONE, val upper: Boolean = false) {
    val isVowel: Boolean get() = base in "aeiouy"
}
```

- [ ] **Step 2: Viết test (sẽ fail vì chưa có `VietChars`)**

```kotlin
package vn.projectb.vietnamese

import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VietCharsTest {
    private val all = "aáàảãạăắằẳẵặâấầẩẫậeéèẻẽẹêếềểễệiíìỉĩịoóòỏõọôốồổỗộơớờởỡợuúùủũụưứừửữựyýỳỷỹỵđ"

    @Test
    fun rendersMarkAndTone() {
        assertEquals('á', VietChars.render(Letter('a'), Tone.SAC))
        assertEquals('ợ', VietChars.render(Letter('o', Mark.HORN), Tone.NANG))
        assertEquals('Đ', VietChars.render(Letter('d', Mark.STROKE, upper = true), Tone.NONE))
        assertEquals('Ừ', VietChars.render(Letter('u', Mark.HORN, upper = true), Tone.HUYEN))
        assertEquals('b', VietChars.render(Letter('b'), Tone.SAC))
    }

    @Test
    fun decomposesCharacters() {
        assertEquals(Letter('o', Mark.HORN, upper = true) to Tone.NANG, VietChars.decompose('Ợ'))
        assertEquals(Letter('b') to Tone.NONE, VietChars.decompose('b'))
        assertEquals(Letter('d', Mark.STROKE) to Tone.NONE, VietChars.decompose('đ'))
    }

    @Test
    fun roundTripsEveryVietnameseLetter() {
        for (c in all + all.uppercase()) {
            val (letter, tone) = VietChars.decompose(c)
            assertEquals(c, VietChars.render(letter, tone), "char=$c")
        }
    }

    @Test
    fun tableIsPrecomposedUnicode() {
        assertTrue(Normalizer.isNormalized(all, Normalizer.Form.NFC))
        assertEquals(all.length, all.codePointCount(0, all.length))
    }
}
```

- [ ] **Step 3: Chạy test, xác nhận fail**

Run: `GW :core:vietnamese:test --tests "vn.projectb.vietnamese.VietCharsTest"`
Expected: FAIL, lỗi biên dịch `Unresolved reference: VietChars`.

- [ ] **Step 4: Viết `VietChars.kt`**

```kotlin
package vn.projectb.vietnamese

internal object VietChars {
    // Thứ tự trong mỗi chuỗi phải khớp thứ tự enum Tone: không dấu, sắc, huyền, hỏi, ngã, nặng.
    private val TONED = mapOf(
        'a' to "aáàảãạ", 'ă' to "ăắằẳẵặ", 'â' to "âấầẩẫậ",
        'e' to "eéèẻẽẹ", 'ê' to "êếềểễệ",
        'i' to "iíìỉĩị",
        'o' to "oóòỏõọ", 'ô' to "ôốồổỗộ", 'ơ' to "ơớờởỡợ",
        'u' to "uúùủũụ", 'ư' to "ưứừửữự",
        'y' to "yýỳỷỹỵ",
    )

    private val MARKED = mapOf(
        ('a' to Mark.CIRCUMFLEX) to 'â',
        ('a' to Mark.BREVE) to 'ă',
        ('e' to Mark.CIRCUMFLEX) to 'ê',
        ('o' to Mark.CIRCUMFLEX) to 'ô',
        ('o' to Mark.HORN) to 'ơ',
        ('u' to Mark.HORN) to 'ư',
        ('d' to Mark.STROKE) to 'đ',
    )

    private val UNMARKED: Map<Char, Pair<Char, Mark>> = MARKED.entries.associate { (key, value) -> value to key }

    private val UNTONED: Map<Char, Pair<Char, Tone>> = buildMap {
        for ((plain, row) in TONED) row.forEachIndexed { i, c -> put(c, plain to Tone.entries[i]) }
    }

    /** Chữ thường có dấu phụ (â, ơ, đ...) nhưng chưa có dấu thanh. */
    fun toneless(letter: Letter): Char = MARKED[letter.base to letter.mark] ?: letter.base

    fun render(letter: Letter, tone: Tone): Char {
        val plain = toneless(letter)
        val toned = if (tone == Tone.NONE) plain else TONED[plain]?.get(tone.ordinal) ?: plain
        return if (letter.upper) toned.uppercaseChar() else toned
    }

    fun decompose(c: Char): Pair<Letter, Tone> {
        val lower = c.lowercaseChar()
        val (plain, tone) = UNTONED[lower] ?: (lower to Tone.NONE)
        val (base, mark) = UNMARKED[plain] ?: (plain to Mark.NONE)
        return Letter(base, mark, c.isUpperCase()) to tone
    }
}
```

- [ ] **Step 5: Chạy test, xác nhận pass**

Run: `GW :core:vietnamese:test --tests "vn.projectb.vietnamese.VietCharsTest"`
Expected: PASS (4 test).

- [ ] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/vietnamese && git commit -m "feat(vietnamese): bảng chữ có dấu render/decompose" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 3: Cụm nguyên âm và vị trí dấu thanh

**Files:**
- Create: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/Nucleus.kt`
- Create: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/TonePlacement.kt`
- Test: `android/core/vietnamese/src/test/kotlin/vn/projectb/vietnamese/TonePlacementTest.kt`

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TonePlacementTest {
    private fun letters(word: String) = word.map { VietChars.decompose(it).first }

    /** Đặt dấu [tone] vào từ không dấu thanh [word] rồi dựng lại thành chuỗi. */
    private fun place(word: String, tone: Tone = Tone.SAC, newStyle: Boolean = false): String {
        val letters = letters(word)
        val nucleus = assertNotNull(Nucleus.find(letters), "word=$word")
        val position = TonePlacement.position(letters, nucleus, newStyle)
        return letters.mapIndexed { i, l -> VietChars.render(l, if (i == position) tone else Tone.NONE) }.joinToString("")
    }

    @Test
    fun findsNucleus() {
        assertEquals(2..2, Nucleus.find(letters("qua")))
        assertEquals(2..2, Nucleus.find(letters("gia")))
        assertEquals(1..1, Nucleus.find(letters("gi")))
        assertEquals(2..4, Nucleus.find(letters("người")))
        assertEquals(1..2, Nucleus.find(letters("hoàn")))
        assertEquals(2..2, Nucleus.find(letters("giữ")))
        assertEquals(2..2, Nucleus.find(letters("quốc")))
        assertNull(Nucleus.find(letters("tr")))
        assertNull(Nucleus.find(letters("qu")))
    }

    @Test
    fun placesToneOnMarkedVowel() {
        assertEquals("người", place("ngươi", Tone.HUYEN))
        assertEquals("tuyến", place("tuyên"))
        assertEquals("mứa", place("mưa"))
        assertEquals("ướu", place("ươu"))
        assertEquals("thuở", place("thuơ", Tone.HOI))
        assertEquals("cứu", place("cưu"))
    }

    @Test
    fun placesToneByClusterShape() {
        assertEquals("múa", place("mua"))
        assertEquals("cháo", place("chao"))
        assertEquals("toán", place("toan"))
        assertEquals("oái", place("oai"))
        assertEquals("khuýu", place("khuyu"))
        assertEquals("quá", place("qua"))
        assertEquals("giá", place("gia"))
        assertEquals("gí", place("gi"))
    }

    @Test
    fun oldAndNewStyleOnlyDifferForOpenOaOeUy() {
        assertEquals("hóa", place("hoa"))
        assertEquals("hoá", place("hoa", newStyle = true))
        assertEquals("khỏe", place("khoe", Tone.HOI))
        assertEquals("khoẻ", place("khoe", Tone.HOI, newStyle = true))
        assertEquals("thúy", place("thuy"))
        assertEquals("thuý", place("thuy", newStyle = true))
        assertEquals("hoán", place("hoan"))
        assertEquals("hoán", place("hoan", newStyle = true))
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:vietnamese:test --tests "vn.projectb.vietnamese.TonePlacementTest"`
Expected: FAIL, `Unresolved reference: Nucleus`.

- [ ] **Step 3: `Nucleus.kt`**

```kotlin
package vn.projectb.vietnamese

internal object Nucleus {
    /**
     * Khoảng chỉ số của cụm nguyên âm đầu tiên trong từ.
     * `u` sau `q` và `i` của `gi` khi theo sau là nguyên âm khác thuộc về phụ âm đầu (qua, gia), không thuộc cụm.
     */
    fun find(letters: List<Letter>): IntRange? {
        var start = letters.indexOfFirst { it.isVowel }
        if (start < 0) return null
        val previous = letters.getOrNull(start - 1)?.base
        val current = letters[start]
        if (previous == 'q' && current.base == 'u' && current.mark == Mark.NONE) {
            start++
        } else if (previous == 'g' && current.base == 'i' && letters.getOrNull(start + 1)?.isVowel == true) {
            start++
        }
        if (start >= letters.size || !letters[start].isVowel) return null
        var end = start
        while (end + 1 < letters.size && letters[end + 1].isVowel) end++
        return start..end
    }
}
```

- [ ] **Step 4: `TonePlacement.kt`**

```kotlin
package vn.projectb.vietnamese

internal object TonePlacement {
    private val NEW_STYLE_PAIRS = setOf("oa", "oe", "uy")

    /** Dựng [letters] thành chữ, đặt dấu [tone] vào đúng vị trí theo kiểu bỏ dấu. */
    fun render(letters: List<Letter>, tone: Tone, newStyle: Boolean): String {
        val nucleus = Nucleus.find(letters)
        val position = if (tone != Tone.NONE && nucleus != null) position(letters, nucleus, newStyle) else -1
        return buildString {
            letters.forEachIndexed { i, letter -> append(VietChars.render(letter, if (i == position) tone else Tone.NONE)) }
        }
    }

    fun position(letters: List<Letter>, nucleus: IntRange, newStyle: Boolean): Int {
        val marked = nucleus.lastOrNull { letters[it].mark != Mark.NONE }
        if (marked != null) return marked
        val size = nucleus.last - nucleus.first + 1
        val hasFinal = nucleus.last < letters.lastIndex
        val pair = "${letters[nucleus.first].base}${letters[nucleus.last].base}"
        return when {
            size == 1 -> nucleus.first
            size >= 3 -> nucleus.first + 1
            hasFinal -> nucleus.last
            newStyle && pair in NEW_STYLE_PAIRS -> nucleus.last
            else -> nucleus.first
        }
    }
}
```

- [ ] **Step 5: Chạy test, xác nhận pass**

Run: `GW :core:vietnamese:test --tests "vn.projectb.vietnamese.TonePlacementTest"`
Expected: PASS (4 test).

- [ ] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/vietnamese && git commit -m "feat(vietnamese): tìm cụm nguyên âm và vị trí dấu thanh" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 4: Kiểm tra âm tiết (`SyllableValidator`)

**Files:**
- Create: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/SyllableValidator.kt`
- Test: `android/core/vietnamese/src/test/kotlin/vn/projectb/vietnamese/SyllableValidatorTest.kt`

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyllableValidatorTest {
    private fun check(word: String, validator: (List<Letter>, Tone) -> Boolean): Boolean {
        val decomposed = word.map { VietChars.decompose(it) }
        val tone = decomposed.map { it.second }.firstOrNull { it != Tone.NONE } ?: Tone.NONE
        return validator(decomposed.map { it.first }, tone)
    }

    private fun valid(word: String) = check(word, SyllableValidator::isValidPrefix)

    @Test
    fun acceptsCompleteSyllablesAndPrefixes() {
        val words = listOf(
            "", "ng", "ngh", "qu", "tiê", "tiên", "tiếng", "người", "khuya", "giữ", "ă", "tă",
            "xoong", "quốc", "thuở", "anh", "gì", "được", "khuỷu", "tuấn",
            "quýt", "quỵt", "quỳn", "quỳnh",
            // Chưa có dấu thanh thì cụm chưa đủ dấu phụ vẫn có thể đang gõ dở.
            "đuo", "đuon", "tien", "yen", "nguoi", "khuyen", "ech",
            "huơ", "khuơ", "quở", "tươ", "ngườ", "dượ",
        )
        words.forEach { assertTrue(valid(it), "word=$it") }
    }

    @Test
    fun rejectsNonVietnamese() {
        val words = listOf(
            "cl", "clá", "tian", "as", "tàc", "ơnh", "test", "w", "qa", "tanao", "ưo",
            // Đã có dấu thanh mà cụm vẫn thiếu dấu phụ thì không phải đang gõ dở.
            "ýe", "ủe", "tíen",
            "tuơ", "uơ", "nguơ", "nguờ", "duợ",
        )
        words.forEach { assertFalse(valid(it), "word=$it") }
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:vietnamese:test --tests "vn.projectb.vietnamese.SyllableValidatorTest"`
Expected: FAIL, `Unresolved reference: SyllableValidator`.

- [ ] **Step 3: `SyllableValidator.kt`**

```kotlin
package vn.projectb.vietnamese

internal object SyllableValidator {
    private val INITIALS = setOf(
        "", "b", "c", "ch", "d", "đ", "g", "gh", "gi", "h", "k", "kh", "l", "m", "n", "ng", "ngh",
        "nh", "p", "ph", "qu", "r", "s", "t", "th", "tr", "v", "x",
    )
    private val FINALS = setOf("c", "ch", "m", "n", "ng", "nh", "p", "t")
    private val STOP_FINALS = setOf("c", "ch", "p", "t")
    private val STOP_TONES = setOf(Tone.NONE, Tone.SAC, Tone.NANG)

    /** Cụm nguyên âm đứng cuối âm tiết được (không cần âm cuối). */
    private val OPEN = setOf(
        "a", "e", "ê", "i", "o", "ô", "ơ", "u", "ư", "y",
        "ai", "ao", "au", "ay", "âu", "ây", "eo", "êu", "ia", "iu", "oa", "oe", "oi", "ôi", "ơi",
        "ua", "uê", "ui", "uơ", "uy", "ưa", "ưi", "ưu",
        "iêu", "oai", "oay", "oeo", "uây", "uôi", "uya", "uyu", "ươi", "ươu", "yêu",
    )

    /** `uơ` mở chỉ có trong huơ, khuơ, thuở. Quở cũng đúng nhưng `u` của `qu` không thuộc cụm nên cụm chỉ là `ơ`. */
    private val OPEN_UO_INITIALS = setOf("h", "kh", "th")

    /** Cụm nguyên âm có thể đi với phụ âm cuối. */
    private val CLOSED = setOf(
        "a", "ă", "â", "e", "ê", "i", "o", "ô", "ơ", "u", "ư", "y",
        "oa", "oă", "oe", "oo", "uâ", "uê", "uô", "uy", "ươ", "iê", "yê", "uyê",
    )

    private val CLUSTER_PREFIXES = (OPEN + CLOSED).flatMap { c -> (1..c.length).map { c.take(it) } }.toSet()

    private val UNMARKED = mapOf('ă' to 'a', 'â' to 'a', 'ê' to 'e', 'ô' to 'o', 'ơ' to 'o', 'ư' to 'u')

    /** Đúng nếu [letters] là một âm tiết tiếng Việt, hoặc phần đầu của một âm tiết đang gõ dở. */
    fun isValidPrefix(letters: List<Letter>, tone: Tone): Boolean {
        val chars = letters.map { VietChars.toneless(it) }
        val nucleus = Nucleus.find(letters)
            ?: return chars.joinToString("").let { typed -> INITIALS.any { it.startsWith(typed) } }
        val initial = chars.subList(0, nucleus.first).joinToString("")
        val cluster = chars.subList(nucleus.first, nucleus.last + 1).joinToString("")
        val final = chars.subList(nucleus.last + 1, chars.size).joinToString("")
        if (initial !in INITIALS) return false
        if (cluster == "uơ" && initial !in OPEN_UO_INITIALS) return false
        if (final.isEmpty()) return completions(cluster, tone, CLUSTER_PREFIXES).isNotEmpty()
        if (final !in FINALS) return false
        // Âm cuối ch, nh chỉ đi sau a, ê, i, y (sách, ếch, ích, huých).
        val closed = completions(cluster, tone, CLOSED).filter { (final != "ch" && final != "nh") || it.last() in "aêiy" }
        if (closed.isEmpty()) return false
        return final !in STOP_FINALS || tone in STOP_TONES
    }

    /**
     * Những cụm trong [pool] mà [cluster] còn có thể thành. Cụm chưa có dấu phụ nào và chưa có dấu thanh có thể
     * đang chờ dấu gõ sau (đuon → đương, tien → tiên), nên không coi là sai để khỏi khôi phục phím thô giữa chừng.
     * Đã có dấu thanh mà cụm vẫn trơn thì gần như chắc là chữ tiếng Anh (yes → ýe), không chờ nữa.
     */
    private fun completions(cluster: String, tone: Tone, pool: Set<String>): List<String> {
        val unmarked = cluster.none { it in UNMARKED }
        if (!unmarked || tone != Tone.NONE) return listOfNotNull(cluster.takeIf { it in pool })
        return pool.filter { full -> full.map { UNMARKED[it] ?: it }.joinToString("") == cluster }
    }
}
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: `GW :core:vietnamese:test --tests "vn.projectb.vietnamese.SyllableValidatorTest"`
Expected: PASS (2 test).

- [ ] **Step 5: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/vietnamese && git commit -m "feat(vietnamese): kiểm tra tiền tố âm tiết hợp lệ" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 5: Bộ dựng từ, `Encoder` và `VietnameseEngine`

**Files:**
- Create: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/Composer.kt`
- Create: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/Encoder.kt`
- Create: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/VietnameseEngine.kt`
- Test: `android/core/vietnamese/src/test/kotlin/vn/projectb/vietnamese/TelexTest.kt`

Ba file main viết một lần ở dạng cuối cùng. `Composer` có sẵn cả ba kiểu gõ (Telex, VNI, VIQR; Task 6 chỉ thêm test cho VNI/VIQR). `Encoder` (chữ thành phím thô) là phần xoá lùi của `VietnameseEngine` cần; Task 7 test phần đó. Test của task này chỉ dùng Telex.

Quy tắc khôi phục: nếu từ có biến đổi (dấu thanh hoặc dấu phụ, kể cả bị huỷ) mà kết quả không phải tiền tố âm tiết hợp lệ, và `restoreInvalid` bật, thì hiện đúng chuỗi phím thô (`class`, `windows`). Chữ sinh ra khi gõ lặp để huỷ dấu (`ass` thành `as`, `ww` thành `w`) là chủ ý nên không tính khi soát chính tả: `ass` luôn hiện `as`, dù khôi phục bật hay tắt.

Hai chỗ cố ý khác với kiểu hiện chữ thông thường:
- Cụm `ươ` đang gõ vẫn hiện `ươ` (người, được, tương còn gõ tiếp được). Chỉ lúc chốt từ (`finishWord`), `ươ` cuối từ sau `h`/`th`/`kh` mới đổi thành `uơ` (thuở, huơ). Sau chữ khác thì `ươ` cuối từ không phải âm tiết nên chốt khôi phục phím thô (`two`) nếu khôi phục bật.
- Chưa có dấu thanh thì cụm nguyên âm thiếu dấu phụ chưa bị coi là sai (`đuong` còn chờ `w`), để không khôi phục phím thô giữa chừng.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals

class TelexTest {
    private fun type(keys: String, config: EngineConfig = EngineConfig()): String {
        val engine = VietnameseEngine(config)
        keys.forEach { engine.type(it) }
        return engine.composing
    }

    private fun assertTyping(cases: Map<String, String>, config: EngineConfig = EngineConfig()) {
        cases.forEach { (keys, expected) -> assertEquals(expected, type(keys, config), "keys=$keys") }
    }

    @Test
    fun commonWords() = assertTyping(
        mapOf(
            "vieetj" to "việt", "tieengs" to "tiếng", "tieesng" to "tiếng", "nguwowif" to "người",
            "dduwowcj" to "được", "hoaf" to "hòa", "thuys" to "thúy", "khoer" to "khỏe", "hoanf" to "hoàn",
            "toans" to "toán", "quas" to "quá", "quoocs" to "quốc", "gif" to "gì", "giuwx" to "giữ",
            "khuyeens" to "khuyến", "nguyeenx" to "nguyễn", "muaf" to "mùa", "cuwus" to "cứu",
            "tuaans" to "tuấn", "chaof" to "chào", "ddaay" to "đây", "khoong" to "không",
            "thuowng" to "thương", "ruwowuj" to "rượu", "ddi" to "đi",
        ),
    )

    @Test
    fun wAfterUaHornsTheU() = assertTyping(
        mapOf(
            "muaw" to "mưa", "chuaw" to "chưa", "cuawr" to "cửa", "cuarw" to "cửa", "giuawx" to "giữa",
            "dduaw" to "đưa", "vuawf" to "vừa", "quawng" to "quăng", "muwa" to "mưa", "hoawcj" to "hoặc",
        ),
    )

    @Test
    fun openUoShowsHornedWhileTyping() = assertTyping(
        mapOf("nguwow" to "ngươ", "thuow" to "thươ", "tuwow" to "tươ", "thuowr" to "thưở", "huow" to "hươ"),
    )

    @Test
    fun keepsLetterCase() = assertTyping(mapOf("Vieetj" to "Việt", "VIEETJ" to "VIỆT", "Ddi" to "Đi"))

    @Test
    fun wAloneBecomesU() = assertTyping(mapOf("tw" to "tư", "w" to "ư"))

    @Test
    fun zRemovesToneAndTripleVowelUndoes() = assertTyping(mapOf("asz" to "a", "xooong" to "xoong"))

    @Test
    fun restoresEnglishWords() = assertTyping(
        listOf(
            "class", "windows", "text", "facebook", "mother", "office", "coffee", "password", "google", "write",
            "water", "staff", "between", "user", "yes",
        ).associateWith { it },
    )

    @Test
    fun undoGivesPlainLetters() {
        val cases = mapOf(
            "ww" to "w", "aaa" to "aa", "ddd" to "dd", "ass" to "as", "tieengss" to "tiêngs", "thuoww" to "thuow",
        )
        assertTyping(cases)
        assertTyping(cases, EngineConfig(restoreInvalid = false))
    }

    @Test
    fun noRestoreWhileMarksMayStillCome() {
        val engine = VietnameseEngine()
        val shown = "dduongwf".map { engine.type(it) }
        assertEquals(listOf("d", "đ", "đu", "đuo", "đuon", "đuong", "đương", "đường"), shown)
    }

    private fun finish(keys: String, config: EngineConfig = EngineConfig()): String {
        val engine = VietnameseEngine(config)
        keys.forEach { engine.type(it) }
        return engine.finishWord()
    }

    @Test
    fun openUoOnlyAfterHThKhQuWhenFinished() {
        val cases = mapOf(
            "huow" to "huơ", "khuow" to "khuơ", "thuowr" to "thuở", "quowr" to "quở", "two" to "two", "wow" to "wow",
            "huowf" to "huờ", "THUOWR" to "THUỞ", "Khuow" to "Khuơ", "nguwow" to "nguwow", "tuwowj" to "tuwowj",
        )
        cases.forEach { (keys, expected) -> assertEquals(expected, finish(keys), "keys=$keys") }
        val noRestore = EngineConfig(restoreInvalid = false)
        assertEquals("tươ", finish("two", noRestore))
        assertEquals("thuở", finish("thuowr", noRestore))
    }

    @Test
    fun thuoShowsHornedUntilCommitted() {
        val engine = VietnameseEngine()
        assertEquals(listOf("t", "th", "thu", "thuo", "thươ", "thưở"), "thuowr".map { engine.type(it) })
        assertEquals("thuở", engine.finishWord())
    }

    @Test
    fun finishWordReturnsComposingOtherwise() {
        val cases = mapOf("nguwowif" to "người", "thuowng" to "thương", "class" to "class", "ass" to "as", "tuo" to "tuo")
        cases.forEach { (keys, expected) -> assertEquals(expected, finish(keys), "keys=$keys") }
    }

    @Test
    fun finishWordResetsEngine() {
        val engine = VietnameseEngine()
        "two".forEach { engine.type(it) }
        engine.finishWord()
        assertEquals("", engine.composing)
        assertEquals("", engine.finishWord())
        "ddi".forEach { engine.type(it) }
        assertEquals("đi", engine.composing)
    }

    @Test
    fun noRestoreWhileTypingWordsThatPassThroughOpenUo() {
        val engine = VietnameseEngine()
        val shown = "nguwowif".map { engine.type(it) }
        assertEquals(listOf("n", "ng", "ngu", "ngư", "ngươ", "ngươ", "ngươi", "người"), shown)
        val tuong = VietnameseEngine()
        assertEquals(listOf("t", "tu", "tư", "tươ", "tươ", "tươn", "tương"), "tuwowng".map { tuong.type(it) })
    }

    @Test
    fun newToneStyle() = assertTyping(
        mapOf("hoaf" to "hoà", "thuys" to "thuý", "khoer" to "khoẻ", "hoanf" to "hoàn"),
        EngineConfig(newToneStyle = true),
    )

    @Test
    fun optionalTelexKeys() {
        assertTyping(mapOf("w" to "w", "tw" to "tw"), EngineConfig(telexWAsU = false))
        assertTyping(
            mapOf("[" to "ơ", "t]" to "tư", "T]" to "Tư", "TR]" to "TRƯ", "TR[" to "TRƠ", "Tr]" to "Trư"),
            EngineConfig(telexBrackets = true),
        )
    }

    @Test
    fun resetStartsNewWord() {
        val engine = VietnameseEngine()
        "vieetj".forEach { engine.type(it) }
        engine.reset()
        assertEquals("", engine.composing)
        "ddi".forEach { engine.type(it) }
        assertEquals("đi", engine.composing)
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:vietnamese:test --tests "vn.projectb.vietnamese.TelexTest"`
Expected: FAIL, `Unresolved reference: VietnameseEngine`.

- [ ] **Step 3: `Composer.kt`**

```kotlin
package vn.projectb.vietnamese

/** [finished] là chữ ghi ra khi chốt từ, null nếu chốt như vậy không phải âm tiết tiếng Việt. */
internal data class ComposeResult(val text: String, val transformed: Boolean, val valid: Boolean, val finished: String?)

/** Dựng một từ từ chuỗi phím thô. Luôn dựng lại từ đầu nên bỏ dấu ở vị trí nào cũng ra cùng kết quả. */
internal class Composer private constructor(private val config: EngineConfig) {
    private val letters = mutableListOf<Letter>()
    private var tone = Tone.NONE
    private var transformed = false
    private val disabledKeys = mutableSetOf<Char>()
    private var insertedUIndex = -1

    /** Vị trí các chữ sinh ra khi gõ lặp để huỷ dấu (ass → as). */
    private val undoLiterals = mutableSetOf<Int>()

    private fun feed(key: Char) {
        val k = key.lowercaseChar()
        if (k !in disabledKeys && transform(key, k)) {
            transformed = true
        } else {
            appendLiteral(key)
        }
    }

    private fun transform(key: Char, k: Char): Boolean = when (config.method) {
        InputMethod.TELEX -> telex(key, k)
        InputMethod.VNI -> vni(key, k)
        InputMethod.VIQR -> viqr(key, k)
    }

    private fun telex(key: Char, k: Char): Boolean {
        TELEX_TONES[k]?.let { return setTone(it, key) }
        return when (k) {
            'z' -> clearTone()
            'a', 'e', 'o' -> circumflex(key, k.toString())
            'w' -> hornOrBreve(key, allowBreve = true) || insertU(key)
            // `dd` chỉ thành `đ` khi gõ liền ở đầu từ, để "did", "dad" không bị biến đổi.
            'd' -> letters.size == 1 && stroke(key)
            '[' -> config.telexBrackets && insertHorned('o')
            ']' -> config.telexBrackets && insertHorned('u')
            else -> false
        }
    }

    private fun vni(key: Char, k: Char): Boolean {
        VNI_TONES[k]?.let { return setTone(it, key) }
        return when (k) {
            '0' -> clearTone()
            '6' -> circumflex(key, "aeo")
            '7' -> hornOrBreve(key, allowBreve = false)
            '8' -> breve(key)
            '9' -> stroke(key)
            else -> false
        }
    }

    private fun viqr(key: Char, k: Char): Boolean {
        VIQR_TONES[k]?.let { return setTone(it, key) }
        return when (k) {
            '^' -> circumflex(key, "aeo")
            '+' -> hornOrBreve(key, allowBreve = false)
            '(' -> breve(key)
            'd' -> letters.size == 1 && stroke(key)
            else -> false
        }
    }

    private fun breve(key: Char): Boolean {
        val i = lastInNucleus { it.base == 'a' } ?: return false
        return toggle(key, listOf(i), Mark.BREVE)
    }

    private fun setTone(newTone: Tone, key: Char): Boolean {
        if (Nucleus.find(letters) == null) return false
        if (tone == newTone) return undo(key) { tone = Tone.NONE }
        tone = newTone
        return true
    }

    private fun clearTone(): Boolean {
        if (tone == Tone.NONE) return false
        tone = Tone.NONE
        return true
    }

    private fun circumflex(key: Char, bases: String): Boolean {
        val i = lastInNucleus { it.base in bases } ?: return false
        if (letters[i].mark == Mark.CIRCUMFLEX) return undo(key) { setMark(i, Mark.NONE) }
        setMark(i, Mark.CIRCUMFLEX)
        return true
    }

    private fun hornOrBreve(key: Char, allowBreve: Boolean): Boolean {
        val nucleus = Nucleus.find(letters) ?: return false
        // `ua` + w là `ưa` (mưa, cửa), không phải `uă`: `uă` chỉ có sau `q`, mà `u` của `qu` không nằm trong cụm.
        val u = nucleus.firstOrNull { it < nucleus.last && letters[it].base == 'u' && letters[it + 1].base in "oa" }
        if (u != null) {
            val horned = if (letters[u + 1].base == 'o') listOf(u, u + 1) else listOf(u)
            return toggle(key, horned, Mark.HORN)
        }
        if (allowBreve) lastInNucleus { it.base == 'a' }?.let { return toggle(key, listOf(it), Mark.BREVE) }
        lastInNucleus { it.base == 'o' }?.let { return toggle(key, listOf(it), Mark.HORN) }
        nucleus.firstOrNull { letters[it].base == 'u' }?.let { return toggle(key, listOf(it), Mark.HORN) }
        return false
    }

    private fun stroke(key: Char): Boolean {
        if (letters.firstOrNull()?.base != 'd') return false
        if (letters[0].mark == Mark.STROKE) return undo(key) { setMark(0, Mark.NONE) }
        setMark(0, Mark.STROKE)
        return true
    }

    private fun toggle(key: Char, indices: List<Int>, mark: Mark): Boolean {
        if (indices.any { letters[it].mark != mark }) {
            indices.forEach { setMark(it, mark) }
            return true
        }
        return undo(key) {
            // `ư` sinh ra từ phím `w` đứng riêng thì huỷ bằng cách bỏ hẳn nó, để "ww" ra "w" chứ không ra "uw".
            if (indices == listOf(insertedUIndex)) {
                removeLetter(insertedUIndex)
                insertedUIndex = -1
            } else {
                indices.forEach { setMark(it, Mark.NONE) }
            }
        }
    }

    private fun insertU(key: Char): Boolean {
        if (!config.telexWAsU) return false
        insertedUIndex = letters.size
        letters += Letter('u', Mark.HORN, key.isUpperCase())
        return true
    }

    /**
     * Phím ngoặc không có dạng hoa nên theo hoa thường của từ: cả từ đã viết hoa thì viết hoa (TR] → TRƯ),
     * còn một chữ hoa đứng đầu chỉ là viết hoa chữ đầu (T] → Tư).
     */
    private fun insertHorned(base: Char): Boolean {
        letters += Letter(base, Mark.HORN, upper = letters.size >= 2 && letters.all { it.upper })
        return true
    }

    /** Gõ lặp phím dấu thì huỷ dấu, giữ phím đó làm chữ thường và không cho nó biến đổi nữa trong từ này. */
    private fun undo(key: Char, revert: () -> Unit): Boolean {
        revert()
        undoLiterals += letters.size
        appendLiteral(key)
        disabledKeys += key.lowercaseChar()
        return true
    }

    private fun appendLiteral(key: Char) {
        letters += Letter(key.lowercaseChar(), Mark.NONE, key.isUpperCase())
    }

    private fun removeLetter(index: Int) {
        letters.removeAt(index)
        val shifted = undoLiterals.filter { it != index }.map { if (it > index) it - 1 else it }
        undoLiterals.clear()
        undoLiterals += shifted
    }

    private fun setMark(index: Int, mark: Mark) {
        letters[index] = letters[index].copy(mark = mark)
    }

    private fun lastInNucleus(predicate: (Letter) -> Boolean): Int? =
        Nucleus.find(letters)?.lastOrNull { predicate(letters[it]) }

    private fun result(): ComposeResult {
        hornOAfterHornedU()
        val finished = finishedLetters()
        return ComposeResult(
            render(letters),
            transformed,
            isSpelled(letters),
            render(finished).takeIf { isSpelled(finished) },
        )
    }

    private fun render(word: List<Letter>) = TonePlacement.render(word, tone, config.newToneStyle)

    // Chữ huỷ dấu là người dùng chủ ý gõ thẳng nên không tính khi soát chính tả: "ass" ra "as" như Unikey,
    // còn "class", "staff" vẫn sai chính tả ở phần còn lại nên vẫn được khôi phục.
    private fun isSpelled(word: List<Letter>) =
        SyllableValidator.isValidPrefix(word.filterIndexed { i, _ -> i !in undoLiterals }, tone)

    /** `ưo` không phải cụm nguyên âm tiếng Việt nên luôn thành `ươ` (tw + o → tươ). */
    private fun hornOAfterHornedU() {
        for (i in 0 until letters.lastIndex) {
            val next = letters[i + 1]
            if (letters[i].isHorned('u') && next.base == 'o' && next.mark == Mark.NONE) setMark(i + 1, Mark.HORN)
        }
    }

    /**
     * `ươ` không có âm cuối thì viết là `uơ` (thuở, huơ). Chỉ đổi lúc chốt từ: đang gõ thì `ươ` còn có thể
     * thành người, được, tương, nên đổi sớm làm dấu móc của `u` mất rồi hiện lại.
     */
    private fun finishedLetters(): List<Letter> {
        val last = letters.lastIndex
        if (last < 1 || !letters[last - 1].isHorned('u') || !letters[last].isHorned('o')) return letters
        return letters.toMutableList().apply { this[last - 1] = this[last - 1].copy(mark = Mark.NONE) }
    }

    private fun Letter.isHorned(b: Char) = base == b && mark == Mark.HORN

    companion object {
        fun compose(keys: List<Char>, config: EngineConfig): ComposeResult {
            val composer = Composer(config)
            keys.forEach(composer::feed)
            return composer.result()
        }

        private val TELEX_TONES = mapOf(
            's' to Tone.SAC, 'f' to Tone.HUYEN, 'r' to Tone.HOI, 'x' to Tone.NGA, 'j' to Tone.NANG,
        )

        private val VNI_TONES = mapOf(
            '1' to Tone.SAC, '2' to Tone.HUYEN, '3' to Tone.HOI, '4' to Tone.NGA, '5' to Tone.NANG,
        )

        private val VIQR_TONES = mapOf(
            '\'' to Tone.SAC, '`' to Tone.HUYEN, '?' to Tone.HOI, '~' to Tone.NGA, '.' to Tone.NANG,
        )
    }
}
```

- [ ] **Step 4: `Encoder.kt`**

```kotlin
package vn.projectb.vietnamese

/** Chữ → chuỗi phím thô chuẩn: dấu phụ gõ ngay sau chữ cái, dấu thanh gõ ở cuối từ. */
internal object Encoder {
    fun encode(text: String, method: InputMethod): List<Char> {
        val keys = mutableListOf<Char>()
        var tone = Tone.NONE
        for (c in text) {
            val (letter, letterTone) = VietChars.decompose(c)
            if (letterTone != Tone.NONE) tone = letterTone
            keys += if (letter.upper) letter.base.uppercaseChar() else letter.base
            keys += markKeys(letter, method).toList()
        }
        if (tone != Tone.NONE) keys += toneKeys(method)[tone.ordinal - 1]
        return keys
    }

    private fun markKeys(letter: Letter, method: InputMethod): String = when (letter.mark) {
        Mark.NONE -> ""
        Mark.CIRCUMFLEX -> when (method) {
            InputMethod.TELEX -> letter.base.toString()
            InputMethod.VNI -> "6"
            InputMethod.VIQR -> "^"
        }
        Mark.BREVE -> when (method) {
            InputMethod.TELEX -> "w"
            InputMethod.VNI -> "8"
            InputMethod.VIQR -> "("
        }
        Mark.HORN -> when (method) {
            InputMethod.TELEX -> "w"
            InputMethod.VNI -> "7"
            InputMethod.VIQR -> "+"
        }
        Mark.STROKE -> when (method) {
            InputMethod.TELEX, InputMethod.VIQR -> "d"
            InputMethod.VNI -> "9"
        }
    }

    private fun toneKeys(method: InputMethod): String = when (method) {
        InputMethod.TELEX -> "sfrxj"
        InputMethod.VNI -> "12345"
        InputMethod.VIQR -> "'`?~."
    }
}
```

- [ ] **Step 5: `VietnameseEngine.kt`**

```kotlin
package vn.projectb.vietnamese

/** Bộ gõ cho một từ đang soạn. Không an toàn đa luồng: chỉ gọi từ luồng chính của IME. */
class VietnameseEngine(config: EngineConfig = EngineConfig()) {
    var config: EngineConfig = config
        set(value) {
            field = value
            recompute()
        }

    private val keys = mutableListOf<Char>()

    /** Từ đã bị xoá lùi tới trạng thái không mã hoá ngược được: phím sau chỉ nối thẳng, không biến đổi. */
    private var frozen = false

    /** Từ đã bị xoá lùi: [keys] là phím mã hoá lại chứ không phải phím người dùng gõ, nên không khôi phục được. */
    private var edited = false

    var composing: String = ""
        private set

    /** Phím [c] có thuộc về từ đang soạn không. Nếu không, IME phải chốt từ rồi gõ thẳng [c]. */
    fun accepts(c: Char): Boolean = when {
        c.isLetter() -> true
        config.method == InputMethod.TELEX -> config.telexBrackets && c in "[]"
        config.method == InputMethod.VNI -> keys.isNotEmpty() && c in "0123456789"
        else -> keys.isNotEmpty() && c in "'`?~.^+("
    }

    fun type(c: Char): String {
        keys += c
        recompute()
        return composing
    }

    fun backspace(): String {
        val target = composing.dropLast(1)
        keys.clear()
        frozen = false
        edited = true
        composing = target
        if (target.isEmpty()) return composing
        val encoded = Encoder.encode(target, config.method)
        val text = display(encoded)
        // Xoá chữ mang dấu thanh có thể làm dấu đổi chỗ (toán → toá → tóa): vẫn là cùng từ, dấu về đúng chỗ.
        if (sameWord(text, target)) {
            keys += encoded
            composing = text
        } else {
            keys += target.toList()
            frozen = true
        }
        return composing
    }

    /**
     * Chốt từ đang soạn: trả về chữ cần ghi vào ô nhập rồi [reset] để bắt đầu từ mới.
     * Thường là [composing], trừ `ươ` cuối từ sau h/th/kh được viết lại là `uơ` (thươ → thuơ). Từ đã biến đổi
     * mà chốt không thành âm tiết tiếng Việt (two hiện tươ) thì trả về phím thô nếu bật [EngineConfig.restoreInvalid];
     * tắt thì giữ nguyên như đang hiện.
     */
    fun finishWord(): String {
        val result = Composer.compose(keys, config)
        val final = when {
            frozen -> composing
            result.finished != null -> result.finished
            config.restoreInvalid && result.transformed && !edited -> keys.joinToString("")
            else -> composing
        }
        reset()
        return final
    }

    fun reset() {
        keys.clear()
        frozen = false
        edited = false
        composing = ""
    }

    private fun recompute() {
        composing = if (frozen) keys.joinToString("") else display(keys)
    }

    /** Hai chữ là một từ nếu cùng chữ cái và dấu thanh, chỉ có thể khác chỗ đặt dấu thanh. */
    private fun sameWord(a: String, b: String): Boolean {
        fun skeleton(text: String): Pair<List<Letter>, List<Tone>> {
            val parts = text.map(VietChars::decompose)
            return parts.map { it.first } to parts.map { it.second }.filter { it != Tone.NONE }
        }
        return skeleton(a) == skeleton(b)
    }

    private fun display(input: List<Char>): String {
        val result = Composer.compose(input, config)
        val restore = result.transformed && !result.valid && config.restoreInvalid
        return if (restore) input.joinToString("") else result.text
    }
}
```

- [ ] **Step 6: Chạy test, xác nhận pass**

Run: `GW :core:vietnamese:test --tests "vn.projectb.vietnamese.TelexTest"`
Expected: PASS (17 test). Nếu có ca fail, sửa `Composer`. Không sửa giá trị mong đợi trong test, trừ khi chứng minh được test sai chính tả.

- [ ] **Step 7: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/vietnamese && git commit -m "feat(vietnamese): bộ dựng từ, Encoder và VietnameseEngine" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 6: Test VNI và VIQR

**Files:**
- Test: `android/core/vietnamese/src/test/kotlin/vn/projectb/vietnamese/VniViqrTest.kt`

`Composer.transform` đã chọn theo `EngineConfig.method` từ Task 5 (`vni`, `viqr` dùng chung `setTone`, `circumflex`, `hornOrBreve`, `breve`, `stroke`), nên task này chỉ thêm test khoá hành vi hai kiểu gõ còn lại, kể cả cách chốt `ươ` cuối từ.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals

class VniViqrTest {
    private fun type(keys: String, config: EngineConfig): String {
        val engine = VietnameseEngine(config)
        keys.forEach { engine.type(it) }
        return engine.composing
    }

    private fun assertTyping(cases: Map<String, String>, config: EngineConfig) {
        cases.forEach { (keys, expected) -> assertEquals(expected, type(keys, config), "keys=$keys") }
    }

    private val vni = EngineConfig(method = InputMethod.VNI)
    private val viqr = EngineConfig(method = InputMethod.VIQR)

    @Test
    fun vniWords() = assertTyping(
        mapOf(
            "tie61ng" to "tiếng", "vie65t" to "việt", "nguo72i" to "người", "d9u7o7c5" to "được",
            "hoa2" to "hòa", "toi6" to "tôi", "a8n" to "ăn", "d9i" to "đi", "thuo73" to "thưở", "cu7u1" to "cứu",
        ),
        vni,
    )

    @Test
    fun vniUndo() {
        assertTyping(mapOf("a11" to "a1", "a66" to "a6"), vni.copy(restoreInvalid = false))
        assertTyping(mapOf("a11" to "a1", "a66" to "a6"), vni)
    }

    private fun finish(keys: String, config: EngineConfig): String {
        val engine = VietnameseEngine(config)
        keys.forEach { engine.type(it) }
        return engine.finishWord()
    }

    @Test
    fun openUoCommitsAsUoOnlyAfterHThKh() {
        val cases = mapOf(
            "thuo73" to "thuở", "thuo37" to "thuở", "huo7" to "huơ", "quo73" to "quở", "tu7o7" to "tu7o7",
            "ngu7o7" to "ngu7o7", "nguo72i" to "người",
        )
        cases.forEach { (keys, expected) -> assertEquals(expected, finish(keys, vni), "keys=$keys") }
        val viqrCases = mapOf(
            "thuo+?" to "thuở", "khu+o+" to "khuơ", "quo+?" to "quở", "tu+o+" to "tu+o+", "ngu+o+`i" to "người",
        )
        viqrCases.forEach { (keys, expected) -> assertEquals(expected, finish(keys, viqr), "keys=$keys") }
    }

    @Test
    fun viqrWords() = assertTyping(
        mapOf(
            "tie^'ng" to "tiếng", "vie^.t" to "việt", "ngu+o+`i" to "người", "ddu+o+.c" to "được",
            "a(n" to "ăn", "ddi" to "đi", "a." to "ạ", "hoa`" to "hòa",
        ),
        viqr,
    )
}
```

- [ ] **Step 2: Chạy toàn bộ test của module, xác nhận pass**

Run: `GW :core:vietnamese:test`
Expected: PASS hết (`VniViqrTest` 4 test, Telex vẫn pass). Ca fail nghĩa là `Composer` sai, không sửa giá trị mong đợi.

- [ ] **Step 3: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/vietnamese && git commit -m "test(vietnamese): kiểu gõ VNI và VIQR" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 7: Xoá lùi và phím được nhận vào từ

**Files:**
- Test: `android/core/vietnamese/src/test/kotlin/vn/projectb/vietnamese/EngineEditingTest.kt`

Ý tưởng (code `backspace`, `accepts`, `Encoder` đã có từ Task 5): xoá lùi xoá **ký tự cuối đang hiển thị** (giống Laban Key: `tiếng` thành `tiến`), không xoá phím thô cuối. Sau khi xoá, chữ còn lại được mã hoá ngược thành phím thô chuẩn (`Encoder`), để gõ tiếp vẫn biến đổi đúng. Dấu thanh được phép đổi chỗ (`toán` thành `toá` rồi `tóa`) vì vẫn là cùng một từ. Nếu mã hoá ngược không dựng lại đúng từ đó (ví dụ `aaan` xoá một chữ còn `aa`, mã hoá thành `â`), từ chuyển sang chế độ **đóng băng**: các phím sau chỉ được nối thẳng vào, không biến đổi nữa. Từ đã xoá lùi cũng không bị khôi phục phím thô khi chốt, vì phím trong bộ nhớ là phím mã hoá lại chứ không phải phím người dùng gõ.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EngineEditingTest {
    private fun engineWith(keys: String, config: EngineConfig = EngineConfig()) =
        VietnameseEngine(config).also { engine -> keys.forEach { engine.type(it) } }

    /** Gõ [sequence], trong đó `<` là phím xoá lùi. */
    private fun edit(sequence: String, config: EngineConfig = EngineConfig()): String {
        val engine = VietnameseEngine(config)
        sequence.forEach { if (it == '<') engine.backspace() else engine.type(it) }
        return engine.composing
    }

    private fun assertEditing(cases: Map<String, String>, config: EngineConfig = EngineConfig()) {
        cases.forEach { (sequence, expected) -> assertEquals(expected, edit(sequence, config), "sequence=$sequence") }
    }

    @Test
    fun backspaceIntoTrailingUoKeepsComposing() {
        assertEditing(
            mapOf(
                "duwowng<<" to "dươ", "duwowng<<cj" to "dược", "nguwowif<<r" to "ngử",
                "Tuwowngj<<" to "Tượ", "Tuwowngj<<ng" to "Tượng", "thuowng<<ngj" to "thượng",
            ),
        )
        assertEditing(mapOf("duo7ng<<c5" to "dược"), EngineConfig(method = InputMethod.VNI))
    }

    @Test
    fun backspaceMovesToneToConfiguredPosition() {
        assertEditing(mapOf("toans<" to "tóa", "toans<f" to "tòa", "hoafn<" to "hòa", "hoafn<r" to "hỏa"))
        assertEditing(mapOf("hoafn<" to "hoà", "hoafn<r" to "hoả"), EngineConfig(newToneStyle = true))
    }

    @Test
    fun encodesCanonicalKeys() {
        assertEquals("nguwowif".toList(), Encoder.encode("người", InputMethod.TELEX))
        assertEquals("ngu7o7i2".toList(), Encoder.encode("người", InputMethod.VNI))
        assertEquals("ddi".toList(), Encoder.encode("đi", InputMethod.VIQR))
        assertEquals("Vieetj".toList(), Encoder.encode("Việt", InputMethod.TELEX))
    }

    @Test
    fun backspaceRemovesLastVisibleCharacter() {
        val engine = engineWith("tieengs")
        assertEquals("tiến", engine.backspace())
        assertEquals("tiếng", engine.type('g'))
    }

    @Test
    fun backspaceOnRestoredWord() {
        val engine = engineWith("class")
        assertEquals("clas", engine.backspace())
        assertEquals("class", engine.type('s'))
    }

    @Test
    fun finishAfterBackspaceKeepsVisibleWord() {
        // Phím sau khi xoá lùi là phím mã hoá lại, không phải phím người dùng gõ: chốt đúng chữ đang hiện.
        val engine = VietnameseEngine()
        "duwowng<<".forEach { if (it == '<') engine.backspace() else engine.type(it) }
        assertEquals("dươ", engine.finishWord())
    }

    @Test
    fun finishAfterBackspaceStillWritesOpenUoAsUo() {
        val engine = VietnameseEngine()
        "thuowng<<".forEach { if (it == '<') engine.backspace() else engine.type(it) }
        assertEquals("thươ", engine.composing)
        assertEquals("thuơ", engine.finishWord())
    }

    @Test
    fun backspaceFreezesWhenWordCannotBeReencoded() {
        val engine = engineWith("aaan")
        assertEquals("aan", engine.composing)
        assertEquals("aa", engine.backspace())
        assertEquals("aaa", engine.type('a'))
    }

    @Test
    fun backspaceInsideUoKeepsVisibleText() {
        val engine = engineWith("nguwowif")
        assertEquals("ngườ", engine.backspace())
        assertEquals("người", engine.type('i'))
    }

    @Test
    fun backspaceToEmpty() {
        val engine = engineWith("as")
        assertEquals("", engine.backspace())
        assertEquals("", engine.backspace())
        engine.type('d')
        assertEquals("đ", engine.type('d'))
    }

    @Test
    fun acceptsLettersAndMethodMarks() {
        val telex = VietnameseEngine()
        assertTrue(telex.accepts('a'))
        assertFalse(telex.accepts('1'))
        assertFalse(telex.accepts('['))
        assertTrue(VietnameseEngine(EngineConfig(telexBrackets = true)).accepts('['))

        val vni = VietnameseEngine(EngineConfig(method = InputMethod.VNI))
        assertFalse(vni.accepts('1'))
        vni.type('a')
        assertTrue(vni.accepts('1'))

        val viqr = VietnameseEngine(EngineConfig(method = InputMethod.VIQR))
        assertFalse(viqr.accepts('\''))
        viqr.type('a')
        assertTrue(viqr.accepts('\''))
    }
}
```

- [ ] **Step 2: Chạy toàn bộ test của module, xác nhận pass**

Run: `GW :core:vietnamese:test`
Expected: PASS hết (`EngineEditingTest` 11 test, cả module 42 test).

- [ ] **Step 3: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/vietnamese && git commit -m "test(vietnamese): xoá lùi theo ký tự hiển thị và phím nhận vào từ" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 8: Lưu cài đặt (`:core:data`)

**Files:**
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/KeyboardSettings.kt`
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/SettingsRepository.kt`
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/SettingsRepositoryTest.kt`

- [ ] **Step 1: `KeyboardSettings.kt`**

```kotlin
package vn.projectb.data

import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod

data class KeyboardSettings(
    val vietnameseEnabled: Boolean = true,
    val inputMethod: InputMethod = InputMethod.TELEX,
    val newToneStyle: Boolean = false,
    val restoreInvalid: Boolean = true,
    val telexWAsU: Boolean = true,
    val telexBrackets: Boolean = false,
) {
    fun toEngineConfig() = EngineConfig(
        method = inputMethod,
        newToneStyle = newToneStyle,
        restoreInvalid = restoreInvalid,
        telexWAsU = telexWAsU,
        telexBrackets = telexBrackets,
    )
}
```

- [ ] **Step 2: Viết test**

```kotlin
package vn.projectb.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import vn.projectb.vietnamese.InputMethod
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.store(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tmp.root, "settings.preferences_pb") }

    @Test
    fun defaultsWhenEmpty() = runTest {
        assertEquals(KeyboardSettings(), SettingsRepository(store()).settings.first())
    }

    @Test
    fun updatePersists() = runTest {
        val repository = SettingsRepository(store())
        repository.update { it.copy(inputMethod = InputMethod.VNI, newToneStyle = true, vietnameseEnabled = false) }
        val saved = repository.settings.first()
        assertEquals(InputMethod.VNI, saved.inputMethod)
        assertEquals(true, saved.newToneStyle)
        assertEquals(false, saved.vietnameseEnabled)
    }

    @Test
    fun unknownMethodFallsBackToTelex() = runTest {
        val store = store()
        store.edit { it[stringPreferencesKey("input_method")] = "XYZ" }
        assertEquals(InputMethod.TELEX, SettingsRepository(store).settings.first().inputMethod)
    }
}
```

- [ ] **Step 3: Chạy test, xác nhận fail**

Run: `GW :core:data:testDebugUnitTest`
Expected: FAIL, `Unresolved reference: SettingsRepository`.

- [ ] **Step 4: `SettingsRepository.kt`**

```kotlin
package vn.projectb.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import vn.projectb.vietnamese.InputMethod

class SettingsRepository(private val store: DataStore<Preferences>) {
    val settings: Flow<KeyboardSettings> = store.data.map { it.toSettings() }.distinctUntilChanged()

    suspend fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        store.edit { prefs -> prefs.write(transform(prefs.toSettings())) }
    }

    companion object {
        @Volatile
        private var instance: SettingsRepository? = null

        /**
         * Một instance cho cả tiến trình: DataStore cấm hai đối tượng cùng mở một file, mà IME và app cài đặt chạy chung tiến trình.
         * File đặt ở vùng device-protected để bàn phím đọc được cả khi máy vừa khởi động và chưa mở khoá (Direct Boot).
         */
        fun get(context: Context): SettingsRepository = instance ?: synchronized(this) {
            instance ?: SettingsRepository(
                PreferenceDataStoreFactory.create(
                    // File hỏng thì quay về mặc định, không để ngoại lệ làm sập bàn phím.
                    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                ) {
                    context.applicationContext.createDeviceProtectedStorageContext().preferencesDataStoreFile("keyboard_settings")
                },
            ).also { instance = it }
        }
    }
}

private object Keys {
    val VIETNAMESE = booleanPreferencesKey("vietnamese_enabled")
    val METHOD = stringPreferencesKey("input_method")
    val NEW_TONE_STYLE = booleanPreferencesKey("new_tone_style")
    val RESTORE_INVALID = booleanPreferencesKey("restore_invalid")
    val TELEX_W_AS_U = booleanPreferencesKey("telex_w_as_u")
    val TELEX_BRACKETS = booleanPreferencesKey("telex_brackets")
}

private fun Preferences.toSettings(): KeyboardSettings {
    val defaults = KeyboardSettings()
    return KeyboardSettings(
        vietnameseEnabled = this[Keys.VIETNAMESE] ?: defaults.vietnameseEnabled,
        inputMethod = this[Keys.METHOD]?.let { name -> InputMethod.entries.firstOrNull { it.name == name } }
            ?: defaults.inputMethod,
        newToneStyle = this[Keys.NEW_TONE_STYLE] ?: defaults.newToneStyle,
        restoreInvalid = this[Keys.RESTORE_INVALID] ?: defaults.restoreInvalid,
        telexWAsU = this[Keys.TELEX_W_AS_U] ?: defaults.telexWAsU,
        telexBrackets = this[Keys.TELEX_BRACKETS] ?: defaults.telexBrackets,
    )
}

private fun MutablePreferences.write(settings: KeyboardSettings) {
    this[Keys.VIETNAMESE] = settings.vietnameseEnabled
    this[Keys.METHOD] = settings.inputMethod.name
    this[Keys.NEW_TONE_STYLE] = settings.newToneStyle
    this[Keys.RESTORE_INVALID] = settings.restoreInvalid
    this[Keys.TELEX_W_AS_U] = settings.telexWAsU
    this[Keys.TELEX_BRACKETS] = settings.telexBrackets
}
```

- [ ] **Step 5: Chạy test, xác nhận pass**

Run: `GW :core:data:testDebugUnitTest`
Expected: PASS (3 test).

- [ ] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/data && git commit -m "feat(data): lưu cài đặt bàn phím bằng DataStore" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 9: Layout JSON

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutSpec.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutRepository.kt`
- Create: `android/keyboard/src/main/assets/layouts/qwerty.json`, `qwerty_number_row.json`, `symbols.json`, `symbols_shift.json`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/LayoutSpecTest.kt`

- [ ] **Step 1: Viết test** (kiểm cả việc đọc JSON lẫn mọi file layout thật trong `assets`)

```kotlin
package vn.projectb.keyboard.layout

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LayoutSpecTest {
    @Test
    fun parsesKeysWithDefaults() {
        val layout = LayoutParser.parse(
            """{"rows":[{"indent":0.5,"keys":[{"label":"a"},{"code":"backspace","width":1.5}]}]}""",
        )
        val row = layout.rows.single()
        assertEquals(0.5f, row.indent)
        assertEquals(KeySpec(label = "a"), row.keys[0])
        assertEquals(KeySpec(code = KeyCode.BACKSPACE, width = 1.5f), row.keys[1])
        assertEquals(3.5f, row.units)
    }

    @Test
    fun everyBundledLayoutIsTenUnitsWide() {
        val files = File("src/main/assets/layouts").listFiles { f -> f.extension == "json" }.orEmpty()
        assertEquals(
            setOf("qwerty", "qwerty_number_row", "symbols", "symbols_shift"),
            files.map { it.nameWithoutExtension }.toSet(),
        )
        for (file in files) {
            val layout = LayoutParser.parse(file.readText())
            assertTrue(layout.rows.isNotEmpty(), file.name)
            layout.rows.forEachIndexed { i, row -> assertEquals(10f, row.units, "${file.name} row $i") }
        }
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.LayoutSpecTest"`
Expected: FAIL, `Unresolved reference: LayoutParser`.

- [ ] **Step 3: `LayoutSpec.kt`**

```kotlin
package vn.projectb.keyboard.layout

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class KeyCode {
    @SerialName("char") CHAR,
    @SerialName("shift") SHIFT,
    @SerialName("backspace") BACKSPACE,
    @SerialName("enter") ENTER,
    @SerialName("space") SPACE,
    @SerialName("symbols") SYMBOLS,
    @SerialName("symbols_shift") SYMBOLS_SHIFT,
    @SerialName("alphabet") ALPHABET,
    @SerialName("language") LANGUAGE,
}

@Serializable
data class KeySpec(
    val label: String? = null,
    val code: KeyCode = KeyCode.CHAR,
    val width: Float = 1f,
)

@Serializable
data class RowSpec(
    val keys: List<KeySpec>,
    val indent: Float = 0f,
) {
    /** Bề rộng của hàng tính theo đơn vị phím, gồm cả phần thụt hai bên. */
    val units: Float get() = indent * 2 + keys.fold(0f) { sum, key -> sum + key.width }
}

@Serializable
data class LayoutSpec(val rows: List<RowSpec>)

object LayoutParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): LayoutSpec = json.decodeFromString(LayoutSpec.serializer(), text)
}
```

- [ ] **Step 4: `LayoutRepository.kt`**

```kotlin
package vn.projectb.keyboard.layout

import android.content.res.AssetManager

class LayoutRepository(private val assets: AssetManager) {
    val qwerty: LayoutSpec by lazy { load("qwerty") }
    val qwertyNumberRow: LayoutSpec by lazy { load("qwerty_number_row") }
    val symbols: LayoutSpec by lazy { load("symbols") }
    val symbolsShift: LayoutSpec by lazy { load("symbols_shift") }

    private fun load(name: String): LayoutSpec =
        LayoutParser.parse(assets.open("layouts/$name.json").bufferedReader().use { it.readText() })
}
```

- [ ] **Step 5: Bốn file layout**

`android/keyboard/src/main/assets/layouts/qwerty.json`:

```json
{
  "rows": [
    { "keys": [ {"label":"q"},{"label":"w"},{"label":"e"},{"label":"r"},{"label":"t"},{"label":"y"},{"label":"u"},{"label":"i"},{"label":"o"},{"label":"p"} ] },
    { "indent": 0.5, "keys": [ {"label":"a"},{"label":"s"},{"label":"d"},{"label":"f"},{"label":"g"},{"label":"h"},{"label":"j"},{"label":"k"},{"label":"l"} ] },
    { "keys": [ {"code":"shift","width":1.5},{"label":"z"},{"label":"x"},{"label":"c"},{"label":"v"},{"label":"b"},{"label":"n"},{"label":"m"},{"code":"backspace","width":1.5} ] },
    { "keys": [ {"code":"symbols","width":1.5},{"code":"language"},{"label":","},{"code":"space","width":4},{"label":"."},{"code":"enter","width":1.5} ] }
  ]
}
```

`android/keyboard/src/main/assets/layouts/qwerty_number_row.json`:

```json
{
  "rows": [
    { "keys": [ {"label":"1"},{"label":"2"},{"label":"3"},{"label":"4"},{"label":"5"},{"label":"6"},{"label":"7"},{"label":"8"},{"label":"9"},{"label":"0"} ] },
    { "keys": [ {"label":"q"},{"label":"w"},{"label":"e"},{"label":"r"},{"label":"t"},{"label":"y"},{"label":"u"},{"label":"i"},{"label":"o"},{"label":"p"} ] },
    { "indent": 0.5, "keys": [ {"label":"a"},{"label":"s"},{"label":"d"},{"label":"f"},{"label":"g"},{"label":"h"},{"label":"j"},{"label":"k"},{"label":"l"} ] },
    { "keys": [ {"code":"shift","width":1.5},{"label":"z"},{"label":"x"},{"label":"c"},{"label":"v"},{"label":"b"},{"label":"n"},{"label":"m"},{"code":"backspace","width":1.5} ] },
    { "keys": [ {"code":"symbols","width":1.5},{"code":"language"},{"label":","},{"code":"space","width":4},{"label":"."},{"code":"enter","width":1.5} ] }
  ]
}
```

`android/keyboard/src/main/assets/layouts/symbols.json`:

```json
{
  "rows": [
    { "keys": [ {"label":"1"},{"label":"2"},{"label":"3"},{"label":"4"},{"label":"5"},{"label":"6"},{"label":"7"},{"label":"8"},{"label":"9"},{"label":"0"} ] },
    { "keys": [ {"label":"@"},{"label":"#"},{"label":"₫"},{"label":"_"},{"label":"&"},{"label":"-"},{"label":"+"},{"label":"("},{"label":")"},{"label":"/"} ] },
    { "keys": [ {"code":"symbols_shift","width":1.5},{"label":"*"},{"label":"\""},{"label":"'"},{"label":":"},{"label":";"},{"label":"!"},{"label":"?"},{"code":"backspace","width":1.5} ] },
    { "keys": [ {"code":"alphabet","width":1.5},{"code":"language"},{"label":","},{"code":"space","width":4},{"label":"."},{"code":"enter","width":1.5} ] }
  ]
}
```

`android/keyboard/src/main/assets/layouts/symbols_shift.json`:

```json
{
  "rows": [
    { "keys": [ {"label":"~"},{"label":"`"},{"label":"|"},{"label":"•"},{"label":"√"},{"label":"π"},{"label":"÷"},{"label":"×"},{"label":"<"},{"label":">"} ] },
    { "keys": [ {"label":"£"},{"label":"€"},{"label":"$"},{"label":"¢"},{"label":"^"},{"label":"°"},{"label":"="},{"label":"{"},{"label":"}"},{"label":"\\"} ] },
    { "keys": [ {"code":"symbols","width":1.5},{"label":"%"},{"label":"©"},{"label":"®"},{"label":"™"},{"label":"✓"},{"label":"["},{"label":"]"},{"code":"backspace","width":1.5} ] },
    { "keys": [ {"code":"alphabet","width":1.5},{"code":"language"},{"label":","},{"code":"space","width":4},{"label":"."},{"code":"enter","width":1.5} ] }
  ]
}
```

- [ ] **Step 6: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.LayoutSpecTest"`
Expected: PASS (2 test).

- [ ] **Step 7: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard && git commit -m "feat(keyboard): layout JSON QWERTY và ký hiệu" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 10: Hình học phím và chọn phím khi chạm

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/KeyboardGeometry.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/KeyboardGeometryTest.kt`

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.keyboard.layout

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class KeyboardGeometryTest {
    private val qwerty = LayoutParser.parse(File("src/main/assets/layouts/qwerty.json").readText())
    private val geometry = KeyboardGeometry(qwerty, width = 1000f, rowHeight = 100f)

    @Test
    fun placesKeysByUnitWidth() {
        assertEquals(400f, geometry.height)
        val q = geometry.keys.first { it.spec.label == "q" }
        assertEquals(KeyBounds(0f, 0f, 100f, 100f), q.bounds)
        val a = geometry.keys.first { it.spec.label == "a" }
        assertEquals(KeyBounds(50f, 100f, 150f, 200f), a.bounds)
        val space = geometry.keys.first { it.spec.code == KeyCode.SPACE }
        assertEquals(KeyBounds(350f, 300f, 750f, 400f), space.bounds)
    }

    @Test
    fun hitTestingPicksContainingOrNearestKey() {
        assertEquals("q", geometry.keyAt(10f, 10f)?.spec?.label)
        assertEquals("a", geometry.keyAt(10f, 150f)?.spec?.label)
        assertEquals(KeyCode.ENTER, geometry.keyAt(999f, 399f)?.spec?.code)
        assertEquals("p", geometry.keyAt(995f, -20f)?.spec?.label)
        assertEquals(KeyCode.SPACE, geometry.keyAt(500f, 900f)?.spec?.code)
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.KeyboardGeometryTest"`
Expected: FAIL, `Unresolved reference: KeyboardGeometry`.

- [ ] **Step 3: `KeyboardGeometry.kt`**

```kotlin
package vn.projectb.keyboard.layout

import kotlin.math.abs

data class KeyBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerX: Float get() = (left + right) / 2
}

data class PlacedKey(val spec: KeySpec, val bounds: KeyBounds)

/** Vị trí từng phím theo pixel. Bề rộng một đơn vị phím lấy theo hàng rộng nhất; hàng hẹp hơn được căn giữa. */
class KeyboardGeometry(layout: LayoutSpec, width: Float, private val rowHeight: Float) {
    private val rows: List<List<PlacedKey>>
    val keys: List<PlacedKey>
    val height: Float = rowHeight * layout.rows.size

    init {
        val unit = width / (layout.rows.maxOfOrNull { it.units } ?: 1f)
        rows = layout.rows.mapIndexed { r, row ->
            val top = r * rowHeight
            var x = (width - row.units * unit) / 2 + row.indent * unit
            row.keys.map { key ->
                val right = x + key.width * unit
                PlacedKey(key, KeyBounds(x, top, right, top + rowHeight)).also { x = right }
            }
        }
        keys = rows.flatten()
    }

    /** Chạm ngoài mọi phím (phần thụt đầu hàng, mép trên/dưới) vẫn chọn phím gần nhất trong hàng đó. */
    fun keyAt(x: Float, y: Float): PlacedKey? {
        if (rows.isEmpty()) return null
        val row = rows[(y / rowHeight).toInt().coerceIn(0, rows.lastIndex)]
        return row.firstOrNull { x >= it.bounds.left && x < it.bounds.right }
            ?: row.minByOrNull { abs(it.bounds.centerX - x) }
    }
}
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.KeyboardGeometryTest"`
Expected: PASS (2 test).

- [ ] **Step 5: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard && git commit -m "feat(keyboard): tính vị trí phím và chọn phím khi chạm" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 11: Trạng thái Shift

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/ShiftState.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/ShiftStateTest.kt`

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.keyboard.input

import kotlin.test.Test
import kotlin.test.assertEquals

class ShiftStateTest {
    @Test
    fun singleTapIsOneShotAndDoubleTapLocks() {
        val shift = ShiftState()
        shift.onShiftTap(now = 1_000)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
        shift.onShiftTap(now = 1_100)
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
        shift.onShiftTap(now = 2_000)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
    }

    @Test
    fun slowSecondTapTurnsOff() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.onShiftTap(now = 1_000)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
    }

    @Test
    fun typingClearsOneShotButNotLock() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.onCharacterTyped()
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.onShiftTap(now = 1_000)
        shift.onShiftTap(now = 1_100)
        shift.onCharacterTyped()
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
    }

    @Test
    fun autoCapsNeverOverridesLock() {
        val shift = ShiftState()
        shift.setAutoCaps(true)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
        shift.setAutoCaps(false)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.onShiftTap(now = 0)
        shift.onShiftTap(now = 100)
        shift.setAutoCaps(false)
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
    }

    @Test
    fun autoCapsOffKeepsManualOneShot() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.setAutoCaps(false)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
    }

    @Test
    fun autoCapsOffBetweenTapsStillAllowsDoubleTapLock() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.setAutoCaps(false)
        shift.onShiftTap(now = 100)
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
    }

    @Test
    fun userCancelOfAutoCapsSticksUntilNextCharacter() {
        val shift = ShiftState()
        shift.setAutoCaps(true)
        shift.onShiftTap(now = 0)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.setAutoCaps(true)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.onCharacterTyped()
        shift.setAutoCaps(true)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
    }

    @Test
    fun staleTapDoesNotLockAfterAutoCaps() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.onShiftTap(now = 100)
        shift.onShiftTap(now = 1_000)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.setAutoCaps(true)
        shift.onShiftTap(now = 1_200)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
    }

    @Test
    fun staleTapDoesNotLockAfterCharacter() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.onCharacterTyped()
        shift.onShiftTap(now = 100)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
    }

    @Test
    fun autoOneShotThenTwoQuickTapsFromOffLocks() {
        val shift = ShiftState()
        shift.setAutoCaps(true)
        shift.onShiftTap(now = 0)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.onShiftTap(now = 100)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
        shift.onShiftTap(now = 200)
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
    }

    @Test
    fun lockSetsLockedAndTapUnlocks() {
        val shift = ShiftState()
        shift.lock()
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
        shift.onCharacterTyped()
        shift.setAutoCaps(false)
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
        shift.onShiftTap(now = 0)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
    }

    @Test
    fun resetClearsModeCancelAndPendingTap() {
        val shift = ShiftState()
        shift.lock()
        shift.reset()
        assertEquals(ShiftState.Mode.OFF, shift.mode)

        shift.setAutoCaps(true)
        shift.onShiftTap(now = 0)
        shift.reset()
        shift.setAutoCaps(true)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)

        shift.reset()
        shift.onShiftTap(now = 1_000)
        shift.reset()
        shift.onShiftTap(now = 1_100)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.ShiftStateTest"`
Expected: FAIL, `Unresolved reference: ShiftState`.

- [ ] **Step 3: `ShiftState.kt`**

```kotlin
package vn.projectb.keyboard.input

class ShiftState(private val doubleTapMs: Long = 300) {
    enum class Mode { OFF, ONCE, LOCKED }

    var mode: Mode = Mode.OFF
        private set

    val isUpper: Boolean get() = mode != Mode.OFF

    private var lastTapAt: Long? = null

    // ONCE do tự viết hoa đầu câu (không phải do người dùng nhấn Shift).
    private var onceFromAutoCaps = false

    // Người dùng đã huỷ viết hoa tự động; giữ đến ký tự kế tiếp để service gọi lại setAutoCaps(true) không bật lại.
    private var autoCapsCancelled = false

    /** [now] phải là đồng hồ đơn điệu (`SystemClock.uptimeMillis()`); đồng hồ lùi sẽ bị tính là nhấn nhanh. */
    fun onShiftTap(now: Long) {
        val quick = lastTapAt?.let { now - it <= doubleTapMs } == true
        when (mode) {
            Mode.OFF -> {
                mode = Mode.ONCE
                onceFromAutoCaps = false
            }
            Mode.ONCE -> {
                // ONCE tự động: một lần nhấn là huỷ, không xét nhấn đôi.
                if (quick && !onceFromAutoCaps) {
                    mode = Mode.LOCKED
                } else {
                    mode = Mode.OFF
                    autoCapsCancelled = true
                }
                onceFromAutoCaps = false
            }
            Mode.LOCKED -> mode = Mode.OFF
        }
        lastTapAt = now
    }

    /** Nhấn giữ Shift: khoá chữ hoa. */
    fun lock() {
        mode = Mode.LOCKED
        onceFromAutoCaps = false
        lastTapAt = null
    }

    /** Sang ô nhập mới: không mang Shift/Caps Lock của ô cũ sang. */
    fun reset() {
        mode = Mode.OFF
        onceFromAutoCaps = false
        autoCapsCancelled = false
        lastTapAt = null
    }

    fun onCharacterTyped() {
        if (mode == Mode.ONCE) mode = Mode.OFF
        onceFromAutoCaps = false
        autoCapsCancelled = false
        lastTapAt = null
    }

    fun setAutoCaps(enabled: Boolean) {
        if (mode == Mode.LOCKED) return
        if (enabled) {
            if (mode == Mode.OFF && !autoCapsCancelled) {
                mode = Mode.ONCE
                onceFromAutoCaps = true
                lastTapAt = null
            }
        } else if (mode == Mode.ONCE && onceFromAutoCaps) {
            // Chỉ gỡ ONCE do tự viết hoa; ONCE do người dùng nhấn Shift thì giữ nguyên.
            mode = Mode.OFF
            onceFromAutoCaps = false
            lastTapAt = null
        }
        // Không đổi gì thì không reset lastTapAt, để nhấn đôi vẫn tính được khi service gọi xen giữa hai lần nhấn.
    }
}
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.ShiftStateTest"`
Expected: PASS (12 test).

- [ ] **Step 5: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard && git commit -m "feat(keyboard): trạng thái shift một lần/khoá" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 12: `InputController` và chính sách theo ô nhập

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/EditorPort.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/InputController.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/FieldPolicy.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/InputControllerTest.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FieldPolicyTest.kt`

- [ ] **Step 1: Viết test `InputControllerTest`**

```kotlin
package vn.projectb.keyboard.input

import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Mô phỏng ô nhập: `commit` thay vùng đang soạn như `InputConnection.commitText` thật. */
private class FakeEditor : EditorPort {
    val committed = StringBuilder()
    // @JvmField tránh trùng chữ ký JVM giữa setter của `composing` và `setComposing`
    @JvmField var composing = ""
    var enterCount = 0
    val text: String get() = committed.toString() + composing

    override fun setComposing(text: String) {
        composing = text
    }

    override fun finishComposing() {
        committed.append(composing)
        composing = ""
    }

    override fun commit(text: String) {
        composing = ""
        committed.append(text)
    }

    override fun deleteBackward() {
        if (committed.isNotEmpty()) committed.setLength(committed.length - 1)
    }

    override fun performEnter() {
        enterCount++
    }
}

class InputControllerTest {
    private fun setup(config: EngineConfig = EngineConfig()): Pair<FakeEditor, InputController> {
        val editor = FakeEditor()
        return editor to InputController(VietnameseEngine(config), editor)
    }

    private fun InputController.typeAll(text: String) = text.forEach { onCharacter(it.toString()) }

    @Test
    fun composesAndCommitsOnSpace() {
        val (editor, controller) = setup()
        controller.typeAll("vieetj ")
        assertEquals("việt ", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun backspaceEditsComposingWord() {
        val (editor, controller) = setup()
        controller.typeAll("tieengs")
        controller.onBackspace()
        assertEquals("tiến", editor.composing)
    }

    @Test
    fun backspaceDeletesCommittedTextWhenNotComposing() {
        val (editor, controller) = setup()
        controller.typeAll("ab ")
        controller.onBackspace()
        assertEquals("ab", editor.text)
    }

    @Test
    fun backspaceToEmptyEndsComposition() {
        val (editor, controller) = setup()
        controller.typeAll("a")
        controller.onBackspace()
        assertEquals("", editor.text)
        assertFalse(controller.isComposing)
    }

    @Test
    fun vietnameseOffOrDisallowedFieldTypesRaw() {
        val (editor, controller) = setup()
        controller.vietnameseEnabled = false
        controller.typeAll("vieetj")
        assertEquals("vieetj", editor.text)

        val (editor2, controller2) = setup()
        controller2.fieldAllowsVietnamese = false
        controller2.typeAll("vieetj")
        assertEquals("vieetj", editor2.text)
    }

    @Test
    fun vniDigitOutsideWordIsCommitted() {
        val (editor, controller) = setup(EngineConfig(method = InputMethod.VNI))
        controller.typeAll("1")
        assertEquals("1", editor.committed.toString())
        assertFalse(controller.isComposing)
    }

    @Test
    fun disablingVietnameseCommitsPendingWord() {
        val (editor, controller) = setup()
        controller.typeAll("vieetj")
        controller.vietnameseEnabled = false
        assertEquals("việt", editor.committed.toString())
    }

    @Test
    fun enterCommitsWordThenPerformsEnter() {
        val (editor, controller) = setup()
        controller.typeAll("ddi")
        controller.onEnter()
        assertEquals("đi", editor.committed.toString())
        assertEquals(1, editor.enterCount)
    }

    @Test
    fun configChangeCommitsCurrentWordAsIs() {
        val (editor, controller) = setup()
        controller.typeAll("hoaf")
        controller.updateConfig(EngineConfig(method = InputMethod.VNI))
        // Từ cũ được chốt nguyên trạng, không dựng lại bằng kiểu gõ mới.
        assertEquals("hòa", editor.committed.toString())
        assertEquals("", editor.composing)
        assertFalse(controller.isComposing)
    }

    @Test
    fun sameConfigKeepsComposing() {
        val (editor, controller) = setup()
        controller.typeAll("hoaf")
        controller.updateConfig(EngineConfig())
        assertEquals("hòa", editor.composing)
        assertTrue(controller.isComposing)
    }

    @Test
    fun resetForNewFieldDropsEngineStateWithoutTouchingEditor() {
        val (editor, controller) = setup()
        controller.typeAll("vieetj")
        controller.resetForNewField()
        assertFalse(controller.isComposing)
        assertEquals("việt", editor.composing)
        assertEquals("", editor.committed.toString())
        // Ký tự kế tiếp bắt đầu từ mới, không dính từ cũ.
        controller.typeAll("a")
        assertEquals("a", editor.composing)
    }

    @Test
    fun commitChecksWordAsComplete() {
        val (editor, controller) = setup()
        controller.typeAll("two ")
        assertEquals("two ", editor.text)
        controller.typeAll("thuowr ")
        assertEquals("two thuở ", editor.text)
        controller.typeAll("wow")
        controller.onEnter()
        assertEquals("two thuở wow", editor.committed.toString())
    }

    @Test
    fun commitAsShownKeepsVisibleWord() {
        val (editor, controller) = setup()
        controller.typeAll("two")
        controller.commitAsShown()
        assertEquals("tươ", editor.committed.toString())
        assertFalse(controller.isComposing)
    }

    @Test
    fun uppercaseInputComposesUppercase() {
        val (editor, controller) = setup()
        controller.typeAll("VIEETJ ")
        assertEquals("VIỆT ", editor.text)
    }
}
```

- [ ] **Step 2: Viết test `FieldPolicyTest`**

```kotlin
package vn.projectb.keyboard.input

import android.text.InputType
import android.view.inputmethod.EditorInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FieldPolicyTest {
    private val text = InputType.TYPE_CLASS_TEXT

    @Test
    fun vietnameseOnlyInPlainTextFields() {
        assertTrue(FieldPolicy.allowsVietnamese(text))
        assertTrue(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE))
        assertFalse(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertFalse(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertFalse(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertFalse(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertFalse(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_URI))
        assertFalse(FieldPolicy.allowsVietnamese(InputType.TYPE_CLASS_NUMBER))
    }

    @Test
    fun numericFieldsOpenOnSymbols() {
        assertTrue(FieldPolicy.prefersSymbols(InputType.TYPE_CLASS_NUMBER))
        assertTrue(FieldPolicy.prefersSymbols(InputType.TYPE_CLASS_PHONE))
        assertTrue(FieldPolicy.prefersSymbols(InputType.TYPE_CLASS_DATETIME))
        assertFalse(FieldPolicy.prefersSymbols(text))
    }

    @Test
    fun enterLabelFollowsImeAction() {
        assertEquals("Tìm", FieldPolicy.enterLabel(EditorInfo.IME_ACTION_SEARCH, text))
        assertEquals("Gửi", FieldPolicy.enterLabel(EditorInfo.IME_ACTION_SEND, text))
        assertEquals("↵", FieldPolicy.enterLabel(EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_ENTER_ACTION, text))
        assertEquals("↵", FieldPolicy.enterLabel(EditorInfo.IME_ACTION_SEND, text or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
        assertEquals("↵", FieldPolicy.enterLabel(EditorInfo.IME_ACTION_UNSPECIFIED, text))
    }

    @Test
    fun enterPerformsActionOnlyForSingleLineActions() {
        assertTrue(FieldPolicy.enterPerformsAction(EditorInfo.IME_ACTION_SEARCH, text))
        assertFalse(FieldPolicy.enterPerformsAction(EditorInfo.IME_ACTION_SEARCH, text or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
        assertFalse(FieldPolicy.enterPerformsAction(EditorInfo.IME_ACTION_NONE, text))
    }
}
```

- [ ] **Step 3: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.*"`
Expected: FAIL, `Unresolved reference: EditorPort` (và `FieldPolicy`).

- [ ] **Step 4: `EditorPort.kt`**

```kotlin
package vn.projectb.keyboard.input

/** Phần của ô nhập mà bộ soạn từ cần. Tách khỏi `InputConnection` để test được trên JVM. */
interface EditorPort {
    fun setComposing(text: String)
    fun finishComposing()
    fun commit(text: String)
    fun deleteBackward()
    fun performEnter()
}
```

- [ ] **Step 5: `InputController.kt`**

```kotlin
package vn.projectb.keyboard.input

import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.VietnameseEngine

class InputController(private val engine: VietnameseEngine, private val editor: EditorPort) {
    var vietnameseEnabled: Boolean = true
        set(value) {
            if (field == value) return
            commitPending()
            field = value
        }

    var fieldAllowsVietnamese: Boolean = true

    val isVietnameseActive: Boolean get() = vietnameseEnabled && fieldAllowsVietnamese

    val isComposing: Boolean get() = engine.composing.isNotEmpty()

    fun onCharacter(text: String) {
        val c = text.singleOrNull()
        if (c != null && isVietnameseActive && engine.accepts(c)) {
            editor.setComposing(engine.type(c))
        } else {
            commitPending()
            editor.commit(text)
        }
    }

    fun onBackspace() {
        if (!isComposing) {
            editor.deleteBackward()
            return
        }
        val rest = engine.backspace()
        editor.setComposing(rest)
        if (rest.isEmpty()) editor.finishComposing()
    }

    fun onEnter() {
        commitPending()
        editor.performEnter()
    }

    /** Chốt từ đang soạn. Chữ chốt có thể khác chữ đang hiện (two hiện tươ, chốt thành two). */
    fun commitPending() {
        if (!isComposing) return
        val shown = engine.composing
        val final = engine.finishWord()
        // Thay qua vùng soạn chứ không commit thẳng để CursorTracker ghi nhận đúng thao tác ô nhập sẽ báo lại.
        if (final != shown) editor.setComposing(final)
        editor.finishComposing()
    }

    /**
     * Chốt từ đang soạn nguyên chữ đang hiện, không sửa ô nhập. Dùng khi người dùng/app đã dời con trỏ:
     * lúc đó setComposing sẽ kéo con trỏ về từ cũ, hoặc chèn lại chữ vào ô nhập app vừa xoá.
     */
    fun commitAsShown() {
        if (!isComposing) return
        editor.finishComposing()
        engine.reset()
    }

    /** Sang ô nhập mới: bỏ trạng thái của từ cũ mà không đụng tới ô nhập. */
    fun resetForNewField() {
        engine.reset()
    }

    fun updateConfig(config: EngineConfig) {
        if (engine.config == config) return
        // Chốt từ cũ nguyên trạng: dựng lại từ đang soạn bằng kiểu gõ khác sẽ ra chữ sai (phím Telex thành VNI).
        commitPending()
        engine.config = config
    }
}
```

- [ ] **Step 6: `FieldPolicy.kt`**

```kotlin
package vn.projectb.keyboard.input

import android.text.InputType
import android.view.inputmethod.EditorInfo

object FieldPolicy {
    private val RAW_VARIATIONS = setOf(
        InputType.TYPE_TEXT_VARIATION_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
        InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
        InputType.TYPE_TEXT_VARIATION_URI,
    )

    fun allowsVietnamese(inputType: Int): Boolean {
        if ((inputType and InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT) return false
        return (inputType and InputType.TYPE_MASK_VARIATION) !in RAW_VARIATIONS
    }

    fun prefersSymbols(inputType: Int): Boolean = when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> true
        else -> false
    }

    fun enterPerformsAction(imeOptions: Int, inputType: Int): Boolean {
        if ((imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return false
        if ((inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) return false
        val action = imeOptions and EditorInfo.IME_MASK_ACTION
        return action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
    }

    fun enterLabel(imeOptions: Int, inputType: Int): String {
        if (!enterPerformsAction(imeOptions, inputType)) return "↵"
        return when (imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> "Đi"
            EditorInfo.IME_ACTION_SEARCH -> "Tìm"
            EditorInfo.IME_ACTION_SEND -> "Gửi"
            EditorInfo.IME_ACTION_NEXT -> "Tiếp"
            EditorInfo.IME_ACTION_PREVIOUS -> "Lùi"
            EditorInfo.IME_ACTION_DONE -> "Xong"
            else -> "↵"
        }
    }
}
```

- [ ] **Step 7: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS hết.

- [ ] **Step 8: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard && git commit -m "feat(keyboard): bộ soạn từ InputController và chính sách theo ô nhập" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 13: Giao diện phím (`KeyboardView`)

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/KeyRepeat.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/KeyRepeatTest.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt`

`KeyboardView` không có unit test, được kiểm bằng mắt ở Task 16 (logic chọn phím đã được test ở Task 10). Riêng nhịp lặp của phím xoá lùi nằm trong hàm thuần `KeyRepeat.intervalMs` nên test được: bắt đầu chậm (100 ms), nhanh dần tới 30 ms sau khoảng 1 giây giữ.

- [ ] **Step 1: Viết test `KeyRepeatTest.kt`**

```kotlin
package vn.projectb.keyboard.input

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KeyRepeatTest {
    @Test
    fun startsSlow() = assertEquals(100L, KeyRepeat.intervalMs(0))

    @Test
    fun endsFastAndStaysThere() {
        assertEquals(30L, KeyRepeat.intervalMs(1_000))
        assertEquals(30L, KeyRepeat.intervalMs(60_000))
    }

    @Test
    fun neverSlowsDown() {
        var previous = Long.MAX_VALUE
        for (held in 0L..1_500L step 50) {
            val interval = KeyRepeat.intervalMs(held)
            assertTrue(interval <= previous)
            previous = interval
        }
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.KeyRepeatTest"`
Expected: FAIL, `Unresolved reference: KeyRepeat`.

- [ ] **Step 3: `KeyRepeat.kt`**

```kotlin
package vn.projectb.keyboard.input

/** Nhịp lặp phím giữ (xoá lùi) nhanh dần: chậm lúc đầu để xoá từng ký tự được, rồi tăng tốc khi giữ lâu. */
object KeyRepeat {
    private const val SLOW_MS = 100L
    private const val FAST_MS = 30L
    private const val RAMP_MS = 1_000L

    /** [heldMs] là thời gian đã lặp (tính từ lần lặp đầu, không gồm độ trễ nhấn giữ). */
    fun intervalMs(heldMs: Long): Long {
        val t = heldMs.coerceIn(0L, RAMP_MS)
        return SLOW_MS - (SLOW_MS - FAST_MS) * t / RAMP_MS
    }
}
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.KeyRepeatTest"`
Expected: PASS (3 test).

- [ ] **Step 5: `KeyboardView.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Locale
import kotlin.math.roundToInt
import vn.projectb.keyboard.input.KeyRepeat
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.KeyboardGeometry
import vn.projectb.keyboard.layout.LayoutSpec
import vn.projectb.keyboard.layout.PlacedKey

class KeyboardView(context: Context) : View(context) {
    interface Listener {
        fun onKey(key: KeySpec)

        /** Trả về true nếu đã xử lý nhấn giữ; khi đó thả tay sẽ không gõ phím nữa. */
        fun onKeyLongPress(key: KeySpec): Boolean
    }

    data class State(
        val layout: LayoutSpec,
        val uppercase: Boolean,
        val shiftMode: ShiftState.Mode,
        val spaceLabel: String,
        val enterLabel: String,
    )

    private data class Palette(
        val background: Int,
        val key: Int,
        val functionKey: Int,
        val pressed: Int,
        val text: Int,
        val accent: Int,
    )

    var listener: Listener? = null

    private var state: State? = null
    private var geometry: KeyboardGeometry? = null
    private var pressedKey: PlacedKey? = null
    private var pressedPointerId = -1
    private var longPressConsumed = false
    private var labels: Map<KeySpec, String> = emptyMap()

    private val density = resources.displayMetrics.density
    private val rowHeight = 54f * density
    private val gap = 3f * density
    private val radius = 6f * density
    private val palette = if (isNightMode()) DARK else LIGHT
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()

    private val longPress = Runnable { onLongPressTimeout() }
    private var repeatStartedAt = 0L
    private val repeat = object : Runnable {
        override fun run() {
            val key = pressedKey ?: return
            listener?.onKey(key.spec)
            postDelayed(this, KeyRepeat.intervalMs(SystemClock.uptimeMillis() - repeatStartedAt))
        }
    }

    init {
        // Cửa sổ IME vẽ cả dưới thanh điều hướng (nút ẩn/đổi bàn phím nằm đè lên hàng dưới cùng),
        // nên chừa phần inset đó ở đáy; nền vẫn tô kín vì onDraw tô cả vùng padding.
        ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            if (v.paddingBottom != bottom) v.setPadding(0, 0, 0, bottom)
            insets
        }
    }

    fun setState(newState: State) {
        val layoutChanged = state?.layout != newState.layout
        state = newState
        // Tính nhãn một lần mỗi khi state đổi để onDraw không phải cấp phát chuỗi mới ở mỗi khung hình.
        labels = newState.layout.rows.flatMap { it.keys }.associateWith { labelFor(it, newState) }
        if (layoutChanged) {
            geometry = null
            requestLayout()
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val rows = state?.layout?.rows?.size ?: 4
        val height = (rows * rowHeight).roundToInt() + paddingTop + paddingBottom
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        geometry = null
    }

    private fun currentGeometry(): KeyboardGeometry? {
        val layout = state?.layout ?: return null
        if (width == 0) return null
        return geometry ?: KeyboardGeometry(layout, width.toFloat(), rowHeight).also { geometry = it }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(palette.background)
        val s = state ?: return
        val g = currentGeometry() ?: return
        for (key in g.keys) {
            val b = key.bounds
            rect.set(b.left + gap, b.top + gap, b.right - gap, b.bottom - gap)
            keyPaint.color = fillFor(key, s)
            canvas.drawRoundRect(rect, radius, radius, keyPaint)
            drawLabel(canvas, labels[key.spec].orEmpty(), key.spec)
            if (key.spec.code == KeyCode.SHIFT && s.shiftMode == ShiftState.Mode.LOCKED) drawLockBar(canvas)
        }
    }

    private fun fillFor(key: PlacedKey, s: State): Int = when {
        key === pressedKey -> palette.pressed
        key.spec.code == KeyCode.SHIFT && s.shiftMode != ShiftState.Mode.OFF -> palette.accent
        key.spec.code == KeyCode.CHAR || key.spec.code == KeyCode.SPACE -> palette.key
        else -> palette.functionKey
    }

    private fun drawLabel(canvas: Canvas, label: String, spec: KeySpec) {
        textPaint.color = palette.text
        val big = spec.code == KeyCode.CHAR && label.length == 1
        textPaint.textSize = (if (big) 22f else 15f) * density
        val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
        canvas.drawText(label, rect.centerX(), baseline, textPaint)
    }

    // Ký hiệu ⇪ khó phân biệt với ⇧ ở cỡ chữ nhỏ, nên Caps Lock thêm một gạch dưới để nhìn là biết.
    private fun drawLockBar(canvas: Canvas) {
        val halfWidth = 8f * density
        val top = rect.centerY() + 11f * density
        keyPaint.color = palette.text
        canvas.drawRoundRect(rect.centerX() - halfWidth, top, rect.centerX() + halfWidth, top + 2f * density, density, density, keyPaint)
    }

    private fun labelFor(spec: KeySpec, s: State): String = when (spec.code) {
        KeyCode.CHAR -> spec.label.orEmpty().let { if (s.uppercase) it.uppercase(Locale.ROOT) else it }
        KeyCode.SHIFT -> if (s.shiftMode == ShiftState.Mode.LOCKED) "⇪" else "⇧"
        KeyCode.BACKSPACE -> "⌫"
        KeyCode.ENTER -> s.enterLabel
        KeyCode.SPACE -> s.spaceLabel
        KeyCode.SYMBOLS -> "?123"
        KeyCode.SYMBOLS_SHIFT -> "=\\<"
        KeyCode.ALPHABET -> "ABC"
        KeyCode.LANGUAGE -> "🌐"
    }

    // Gõ khi thả tay (để còn huỷ được), riêng phím xoá chạy ngay khi chạm và lặp lại khi giữ.
    // Ngón trượt sang phím khác thì phím được gõ là phím dưới ngón lúc thả; trượt ra ngoài view thì huỷ.
    // Ngón thứ hai chạm xuống thì phím của ngón trước được gõ luôn, để gõ nhanh hai ngón không mất chữ.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                releasePressed(fire = true)
                val index = event.actionIndex
                currentGeometry()?.keyAt(event.getX(index), event.getY(index))?.let { press(it, event.getPointerId(index)) }
            }
            MotionEvent.ACTION_MOVE -> onMove(event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == pressedPointerId) releasePressed(fire = true)
            }
            MotionEvent.ACTION_CANCEL -> releasePressed(fire = false)
        }
        return true
    }

    private fun onMove(event: MotionEvent) {
        val index = event.findPointerIndex(pressedPointerId)
        if (index < 0) return
        // Phím xoá đang lặp thì giữ nguyên tới khi thả, kẻo trượt nhẹ làm mất nhịp xoá.
        if (pressedKey?.spec?.code == KeyCode.BACKSPACE) return
        val x = event.getX(index)
        val y = event.getY(index)
        if (x < 0f || y < 0f || x >= width || y >= height) {
            releasePressed(fire = false)
            return
        }
        val key = currentGeometry()?.keyAt(x, y) ?: return
        if (key !== pressedKey) beginKey(key)
    }

    private fun press(key: PlacedKey, pointerId: Int) {
        pressedPointerId = pointerId
        beginKey(key)
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    // Dùng chung cho chạm xuống và trượt sang phím mới; trượt không rung lại để khỏi rung liên tục.
    private fun beginKey(key: PlacedKey) {
        removeCallbacks(longPress)
        removeCallbacks(repeat)
        pressedKey = key
        longPressConsumed = false
        if (key.spec.code == KeyCode.BACKSPACE) {
            listener?.onKey(key.spec)
            repeatStartedAt = SystemClock.uptimeMillis() + LONG_PRESS_MS
            postDelayed(repeat, LONG_PRESS_MS)
        } else {
            postDelayed(longPress, LONG_PRESS_MS)
        }
        invalidate()
    }

    private fun releasePressed(fire: Boolean) {
        val key = pressedKey ?: return
        removeCallbacks(longPress)
        removeCallbacks(repeat)
        pressedKey = null
        pressedPointerId = -1
        if (fire && !longPressConsumed && key.spec.code != KeyCode.BACKSPACE) listener?.onKey(key.spec)
        invalidate()
    }

    override fun onDetachedFromWindow() {
        // IME ẩn giữa lúc đang giữ phím thì runnable lặp xoá/nhấn giữ không được chạy tiếp.
        releasePressed(fire = false)
        super.onDetachedFromWindow()
    }

    private fun onLongPressTimeout() {
        val key = pressedKey ?: return
        longPressConsumed = listener?.onKeyLongPress(key.spec) == true
    }

    private fun isNightMode(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private companion object {
        const val LONG_PRESS_MS = 400L

        val LIGHT = Palette(
            background = 0xFFE8EAED.toInt(),
            key = 0xFFFFFFFF.toInt(),
            functionKey = 0xFFC7CBD1.toInt(),
            pressed = 0xFFB0B5BC.toInt(),
            text = 0xFF202124.toInt(),
            accent = 0xFF8AB4F8.toInt(),
        )

        val DARK = Palette(
            background = 0xFF202124.toInt(),
            key = 0xFF3C4043.toInt(),
            functionKey = 0xFF2D2F31.toInt(),
            pressed = 0xFF5F6368.toInt(),
            text = 0xFFE8EAED.toInt(),
            accent = 0xFF1A73E8.toInt(),
        )
    }
}
```

- [ ] **Step 6: Biên dịch module**

Run: `GW :keyboard:compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 7: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard && git commit -m "feat(keyboard): KeyboardView vẽ phím bằng Canvas, xoá lặp nhanh dần" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 14: `InputMethodService`

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt`
- Create: `android/keyboard/src/main/res/xml/method.xml`
- Create: `android/keyboard/src/main/res/values/strings.xml`
- Modify: `android/keyboard/src/main/AndroidManifest.xml` (thay toàn bộ)
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/CursorTracker.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/CursorTrackerTest.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/Graphemes.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/GraphemesTest.kt`

- [ ] **Step 1: `strings.xml` và `method.xml`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="ime_name">ProjectB Keyboard</string>
    <string name="subtype_vi">Tiếng Việt</string>
</resources>
```

```xml
<?xml version="1.0" encoding="utf-8"?>
<input-method xmlns:android="http://schemas.android.com/apk/res/android"
    android:settingsActivity="vn.projectb.app.MainActivity"
    android:supportsSwitchingToNextInputMethod="true">
    <!-- subtypeId cố định: hệ thống lưu kiểu gõ đã bật theo id này, đổi id là người dùng mất lựa chọn. -->
    <subtype
        android:imeSubtypeLocale="vi_VN"
        android:languageTag="vi-VN"
        android:imeSubtypeMode="keyboard"
        android:isAsciiCapable="true"
        android:subtypeId="0x7669564e"
        android:label="@string/subtype_vi" />
</input-method>
```

- [ ] **Step 2: Manifest của `:keyboard`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application>
        <service
            android:name="vn.projectb.keyboard.ime.ProjectBImeService"
            android:directBootAware="true"
            android:exported="true"
            android:label="@string/ime_name"
            android:permission="android.permission.BIND_INPUT_METHOD">
            <intent-filter>
                <action android:name="android.view.InputMethod" />
            </intent-filter>
            <meta-data
                android:name="android.view.im"
                android:resource="@xml/method" />
        </service>
    </application>
</manifest>
```

- [ ] **Step 3: `CursorTracker` và `Graphemes` (viết test trước)**

`onUpdateSelection` tới không đồng bộ: ở app chậm, bản báo của thao tác cũ (vd. dấu cách) có thể tới khi đã soạn từ mới, so `newSel` với `candidatesEnd` sẽ chốt nhầm từ đó (`d`,`d` thành `dd` thay vì `đ`). `CursorTracker` ghi lại vị trí mà mỗi thao tác của bàn phím tạo ra và chỉ coi là dời con trỏ khi bản báo không khớp vị trí nào còn chờ báo.

```kotlin
package vn.projectb.keyboard.input

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CursorTrackerTest {
    private var now = 0L
    private fun tracker() = CursorTracker(clock = { now })

    @Test
    fun ownComposingUpdateIsNotExternal() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("d")
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
        tracker.onSetComposing("đ")
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
    }

    @Test
    fun staleUpdateFromEarlierCommitDoesNotSplitNextWord() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("a")
        tracker.onFinishComposing()
        tracker.onCommit(" ")
        tracker.onSetComposing("d")
        // Ô nhập chậm: các cập nhật của "a" và dấu cách tới sau khi đã bắt đầu soạn "d".
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
        assertFalse(tracker.isExternalMove(1, 1, -1, -1))
        assertFalse(tracker.isExternalMove(2, 2, -1, -1))
        tracker.onSetComposing("đ")
        assertFalse(tracker.isExternalMove(3, 3, 2, 3))
        assertFalse(tracker.isExternalMove(3, 3, 2, 3))
    }

    @Test
    fun tapElsewhereIsExternal() {
        val tracker = tracker()
        tracker.reset(5, 5)
        tracker.onSetComposing("ab")
        assertFalse(tracker.isExternalMove(7, 7, 5, 7))
        assertTrue(tracker.isExternalMove(2, 2, 5, 7))
    }

    @Test
    fun selectionIsExternal() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("ab")
        assertTrue(tracker.isExternalMove(0, 2, 0, 2))
    }

    @Test
    fun appClearingFieldIsExternal() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("xin ")
        tracker.onSetComposing("ch")
        assertFalse(tracker.isExternalMove(6, 6, 4, 6))
        assertTrue(tracker.isExternalMove(0, 0, -1, -1))
    }

    @Test
    fun appFinishingOurComposingIsExternal() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("ab")
        assertTrue(tracker.isExternalMove(2, 2, -1, -1))
    }

    @Test
    fun textInsertedByAppIsExternal() {
        val tracker = tracker()
        tracker.reset(3, 3)
        tracker.onSetComposing("a")
        assertTrue(tracker.isExternalMove(9, 9, 3, 4))
    }

    @Test
    fun oldPositionIsExternalOnceEditorHasCaughtUp() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("ab ")
        tracker.onSetComposing("c")
        assertFalse(tracker.isExternalMove(4, 4, 3, 4))
        // Ô nhập đã báo vị trí mới nhất nên vị trí 3 lúc này là người dùng chạm vào.
        assertTrue(tracker.isExternalMove(3, 3, -1, -1))
    }

    @Test
    fun externalMoveBecomesTheNewReference() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("ab")
        assertTrue(tracker.isExternalMove(10, 10, -1, -1))
        tracker.onSetComposing("c")
        assertFalse(tracker.isExternalMove(11, 11, 10, 11))
    }

    @Test
    fun reverseSelectionReportIsNormalised() {
        val tracker = tracker()
        tracker.reset(5, 2)
        tracker.onCommit("x")
        assertFalse(tracker.isExternalMove(3, 3, -1, -1))
    }

    @Test
    fun emptyComposingRemovesComposingSpan() {
        val tracker = tracker()
        tracker.reset(4, 4)
        tracker.onSetComposing("a")
        tracker.onSetComposing("")
        tracker.onFinishComposing()
        assertFalse(tracker.isExternalMove(4, 4, -1, -1))
    }

    @Test
    fun resetDropsPendingPositions() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("abc")
        tracker.reset(0, 0)
        tracker.onSetComposing("d")
        assertTrue(tracker.isExternalMove(3, 3, -1, -1))
    }

    @Test
    fun deleteBackwardIsPredictedExactly() {
        val tracker = tracker()
        tracker.reset(5, 5)
        tracker.onDeleteBackward(2)
        tracker.onSetComposing("d")
        // Bản báo của lần xoá tới trễ, sau khi đã soạn "d".
        assertFalse(tracker.isExternalMove(3, 3, -1, -1))
        assertFalse(tracker.isExternalMove(4, 4, 3, 4))
        assertTrue(tracker.isExternalMove(5, 5, 3, 4))
    }

    @Test
    fun deleteOnEmptyFieldLeavesNothingThatAbsorbsLaterMoves() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onDeleteBackward(0)
        tracker.onCommit("2")
        tracker.onCommit(" ")
        tracker.onSetComposing("d")
        assertFalse(tracker.isExternalMove(1, 1, -1, -1))
        assertFalse(tracker.isExternalMove(2, 2, -1, -1))
        assertFalse(tracker.isExternalMove(3, 3, 2, 3))
        tracker.onSetComposing("đ")
        tracker.onSetComposing("đi")
        assertFalse(tracker.isExternalMove(3, 3, 2, 3))
        assertFalse(tracker.isExternalMove(4, 4, 2, 4))
        assertTrue(tracker.isExternalMove(1, 1, 2, 4))
    }

    @Test
    fun unknownStartTakesFirstUpdateAsReference() {
        val tracker = tracker()
        tracker.reset(-1, -1)
        tracker.onSetComposing("ab")
        assertFalse(tracker.isExternalMove(12, 12, 10, 12))
        tracker.onSetComposing("abc")
        assertFalse(tracker.isExternalMove(13, 13, 10, 13))
        assertTrue(tracker.isExternalMove(4, 4, 10, 13))
    }

    @Test
    fun unknownEditTakesNextUpdateAsReference() {
        val tracker = tracker()
        tracker.reset(3, 3)
        // Enter / lệnh của ô nhập: ô nhập tự quyết kết quả (xuống dòng, xoá ô nhập sau khi Gửi...).
        tracker.onUnknownEdit()
        assertFalse(tracker.isExternalMove(0, 0, -1, -1))
        tracker.onSetComposing("d")
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
        assertTrue(tracker.isExternalMove(3, 3, 0, 1))
    }

    @Test
    fun hiddenKeyboardKeepsTrackingWithoutReset() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("xin ")
        assertFalse(tracker.isExternalMove(4, 4, -1, -1))
        // Ẩn rồi hiện lại bàn phím ở cùng ô nhập: không reset về initialSelStart cũ (0) mà đoán tiếp từ vị trí 4.
        tracker.onSetComposing("d")
        tracker.onSetComposing("đ")
        assertFalse(tracker.isExternalMove(5, 5, 4, 5))
        assertFalse(tracker.isExternalMove(5, 5, 4, 5))
    }

    @Test
    fun staleEntriesExpireSoTheyCannotAbsorbATap() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("a")
        tracker.onSetComposing("ab")
        tracker.onSetComposing("a")
        tracker.onSetComposing("")
        // Ô nhập gộp các bản báo nên vị trí (0, không soạn) không bao giờ được báo.
        now = 1_500
        tracker.onSetComposing("c")
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
        now = 1_600
        assertTrue(tracker.isExternalMove(0, 0, -1, -1))
    }

    @Test
    fun recentStaleEntriesStillMatch() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit(" ")
        now = 900
        tracker.onSetComposing("d")
        assertFalse(tracker.isExternalMove(1, 1, -1, -1))
        assertFalse(tracker.isExternalMove(2, 2, 1, 2))
    }
}
```

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.CursorTrackerTest"`
Expected: FAIL, `Unresolved reference: CursorTracker`.

```kotlin
package vn.projectb.keyboard.input

import kotlin.math.max
import kotlin.math.min

/**
 * Đoán vùng chọn và vùng soạn mà ô nhập sẽ báo qua `onUpdateSelection` sau mỗi thao tác của bàn phím.
 * Các bản báo tới không đồng bộ: ở app chậm, bản báo của thao tác cũ có thể tới khi bàn phím đã soạn từ mới,
 * nên chỉ coi là người dùng/app dời con trỏ khi bản báo không khớp vị trí nào bàn phím đã tạo ra mà ô nhập chưa báo.
 *
 * [clock] tính bằng mili giây, đơn điệu (`SystemClock.uptimeMillis()`).
 */
class CursorTracker(private val clock: () -> Long) {
    private data class Snapshot(val selStart: Int, val selEnd: Int, val composeStart: Int, val composeEnd: Int) {
        val composing: Boolean get() = composeStart >= 0
    }

    private class Entry(val snapshot: Snapshot, val at: Long)

    // Cũ trước mới sau; phần tử cuối là trạng thái sau thao tác mới nhất.
    private val pending = ArrayDeque<Entry>()

    // Không biết vị trí thật: lấy bản báo kế tiếp làm mốc, không đoán gì trước đó.
    private var awaitingReference = true

    /** Ô nhập mới; vị trí âm (ô nhập không cho biết) thì chờ bản báo đầu tiên. */
    fun reset(selStart: Int, selEnd: Int) {
        pending.clear()
        awaitingReference = selStart < 0 || selEnd < 0
        if (!awaitingReference) {
            pending.addLast(Entry(Snapshot(min(selStart, selEnd), max(selStart, selEnd), NONE, NONE), clock()))
        }
    }

    fun onSetComposing(text: String) {
        val now = current() ?: return
        val start = if (now.composing) now.composeStart else now.selStart
        val end = start + text.length
        // Vùng soạn rỗng thì ô nhập không còn vùng soạn.
        push(Snapshot(end, end, if (text.isEmpty()) NONE else start, if (text.isEmpty()) NONE else end))
    }

    fun onCommit(text: String) {
        val now = current() ?: return
        val end = (if (now.composing) now.composeStart else now.selStart) + text.length
        push(Snapshot(end, end, NONE, NONE))
    }

    fun onFinishComposing() {
        val now = current() ?: return
        if (now.composing) push(now.copy(composeStart = NONE, composeEnd = NONE))
    }

    /** Đã xoá [length] đơn vị ngay trước con trỏ (không có vùng chọn). 0 là không xoá gì nên ô nhập cũng không báo. */
    fun onDeleteBackward(length: Int) {
        if (length == 0) return
        val now = current() ?: return
        val cursor = now.selStart - length
        push(Snapshot(cursor, cursor, NONE, NONE))
    }

    /** Thao tác mà ô nhập tự quyết kết quả (phím Enter, lệnh của ô nhập, phím DEL thật). */
    fun onUnknownEdit() {
        pending.clear()
        awaitingReference = true
    }

    fun isExternalMove(newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int): Boolean {
        val noCandidates = candidatesStart < 0 || candidatesEnd < 0
        val actual = Snapshot(
            min(newSelStart, newSelEnd),
            max(newSelStart, newSelEnd),
            if (noCandidates) NONE else candidatesStart,
            if (noCandidates) NONE else candidatesEnd,
        )
        if (awaitingReference) {
            awaitingReference = false
            pending.addLast(Entry(actual, clock()))
            return false
        }
        expire()
        val index = pending.indexOfFirst { it.snapshot == actual }
        if (index < 0) {
            pending.clear()
            pending.addLast(Entry(actual, clock()))
            return true
        }
        // Bản báo tới theo thứ tự nên các trạng thái cũ hơn sẽ không còn được báo nữa.
        repeat(index) { pending.removeFirst() }
        return false
    }

    private fun current(): Snapshot? = if (awaitingReference) null else pending.lastOrNull()?.snapshot

    private fun push(snapshot: Snapshot) {
        pending.addLast(Entry(snapshot, clock()))
        expire()
    }

    // Ô nhập gộp bản báo (Compose, Chromium) thì có vị trí không bao giờ được báo; để lâu nó sẽ nuốt nhầm một lần chạm.
    private fun expire() {
        val expiredBefore = clock() - MAX_AGE_MS
        while (pending.size > 1 && pending.first().at < expiredBefore) pending.removeFirst()
    }

    private companion object {
        const val NONE = -1
        const val MAX_AGE_MS = 1_000L
    }
}
```

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.CursorTrackerTest"`
Expected: PASS (19 test).

Xoá lùi tự làm bằng `deleteSurroundingText` theo cụm ký tự cuối (thay vì gửi phím DEL) để tracker biết trước con trỏ về đâu. Phần tính độ dài cụm ký tự tách ra để test trên JVM:

```kotlin
package vn.projectb.keyboard.input

import kotlin.test.Test
import kotlin.test.assertEquals

class GraphemesTest {
    @Test
    fun emptyTextHasNothingToDelete() {
        assertEquals(0, Graphemes.lastLength(""))
    }

    @Test
    fun plainLetterIsOneUnit() {
        assertEquals(1, Graphemes.lastLength("xin"))
        assertEquals(1, Graphemes.lastLength("chào"))
    }

    @Test
    fun surrogatePairIsDeletedWhole() {
        assertEquals(2, Graphemes.lastLength("a😀"))
    }

    @Test
    fun zwjFamilyIsDeletedWhole() {
        val family = "👨‍👩‍👧"
        assertEquals(family.length, Graphemes.lastLength("hi $family"))
    }

    @Test
    fun flagIsDeletedWhole() {
        assertEquals(4, Graphemes.lastLength("a🇻🇳"))
    }

    @Test
    fun decomposedVowelIsDeletedWithItsMark() {
        assertEquals(2, Graphemes.lastLength("cá"))
    }

    @Test
    fun crlfIsOneCluster() {
        assertEquals(2, Graphemes.lastLength("a\r\n"))
    }
}
```

```kotlin
package vn.projectb.keyboard.input

import java.text.BreakIterator

object Graphemes {
    /** Số đơn vị UTF-16 của cụm ký tự cuối [text] (emoji ghép, cờ, chữ kèm dấu tách rời); 0 nếu rỗng. */
    fun lastLength(text: CharSequence): Int {
        if (text.isEmpty()) return 0
        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(text.toString())
        val end = iterator.last()
        return end - iterator.previous()
    }
}
```

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.GraphemesTest"`
Expected: PASS (7 test).

- [ ] **Step 4: `ProjectBImeService.kt`**

```kotlin
package vn.projectb.keyboard.ime

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SettingsRepository
import vn.projectb.keyboard.input.CursorTracker
import vn.projectb.keyboard.input.EditorPort
import vn.projectb.keyboard.input.FieldPolicy
import vn.projectb.keyboard.input.Graphemes
import vn.projectb.keyboard.input.InputController
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutRepository
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine

class ProjectBImeService : InputMethodService(), KeyboardView.Listener {
    private enum class Page { ALPHABET, SYMBOLS, SYMBOLS_SHIFT }

    // Lỗi lọt khỏi coroutine (đọc/ghi cài đặt) chỉ được ghi log: để nó lên luồng chính là sập cả bàn phím.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, e -> Log.e(TAG, "Lỗi trong coroutine của bàn phím", e) },
    )
    private val cursor = CursorTracker(SystemClock::uptimeMillis)
    private val editor = ImeEditor()
    private val controller = InputController(VietnameseEngine(), editor)
    private val shift = ShiftState()
    private lateinit var repository: SettingsRepository
    private lateinit var layouts: LayoutRepository
    private var settings = KeyboardSettings()
    private var page = Page.ALPHABET
    private var keyboardView: KeyboardView? = null

    override fun onCreate() {
        super.onCreate()
        repository = SettingsRepository.get(this)
        layouts = LayoutRepository(assets)
        scope.launch {
            repository.settings
                .catch { e ->
                    Log.w(TAG, "Không đọc được cài đặt, dùng mặc định", e)
                    emit(KeyboardSettings())
                }
                .collect { newSettings ->
                    // Bắt từng lần: lỗi khi áp một bản cài đặt không được làm dừng hẳn việc theo dõi cài đặt.
                    try {
                        applySettings(newSettings)
                    } catch (e: RuntimeException) {
                        Log.e(TAG, "Không áp dụng được cài đặt", e)
                    }
                }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View = KeyboardView(this).also {
        it.listener = this
        keyboardView = it
        render()
    }

    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        // Chỉ ở đây EditorInfo mới: khi ẩn rồi hiện lại bàn phím, onStartInputView nhận lại EditorInfo cũ với
        // initialSelStart từ lần chạm đầu, còn tracker thì vẫn nhận bản báo trong lúc ẩn nên đã đúng vị trí.
        cursor.reset(attribute.initialSelStart, attribute.initialSelEnd)
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Khởi động lại giữa chừng (xoay màn hình ở Chrome...) thì từ đang soạn vẫn là vùng soạn trong ô nhập:
        // không chốt lại thì lần setComposingText kế tiếp sẽ ghi đè mất từ đó.
        if (controller.isComposing) editor.finishComposing()
        controller.resetForNewField()
        controller.fieldAllowsVietnamese = FieldPolicy.allowsVietnamese(info.inputType)
        if (!restarting) {
            shift.reset()
            page = if (FieldPolicy.prefersSymbols(info.inputType)) Page.SYMBOLS else Page.ALPHABET
        }
        updateAutoCaps()
        render()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        // Không sửa chữ: ô nhập có thể đã bỏ vùng soạn, setComposing lúc này sẽ chèn lại chữ.
        controller.commitAsShown()
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // Người dùng/app dời con trỏ (chạm chỗ khác, chọn chữ, app xoá ô nhập sau khi Gửi): chốt từ đang soạn tại chỗ cũ.
        // Phải hỏi tracker cả khi không soạn để nó bỏ các vị trí đã được báo.
        val external = cursor.isExternalMove(newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (external && controller.isComposing) controller.commitAsShown()
        if (!controller.isComposing && updateAutoCaps()) render()
    }

    override fun onKey(key: KeySpec) {
        try {
            handleKey(key)
        } catch (e: RuntimeException) {
            // Bàn phím không được sập giữa chừng: bỏ từ đang soạn và gõ thẳng ký tự của phím vừa bấm.
            Log.e(TAG, "Lỗi khi xử lý phím $key", e)
            controller.resetForNewField()
            editor.finishComposing()
            if (key.code == KeyCode.CHAR) {
                key.label?.let {
                    editor.commit(withShift(it))
                    shift.onCharacterTyped()
                }
            }
        }
        render()
    }

    override fun onKeyLongPress(key: KeySpec): Boolean {
        return when (key.code) {
            KeyCode.SHIFT -> {
                shift.lock()
                render()
                true
            }
            KeyCode.LANGUAGE -> {
                getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
                true
            }
            else -> false
        }
    }

    private fun handleKey(key: KeySpec) {
        when (key.code) {
            KeyCode.CHAR -> {
                val label = key.label ?: return
                controller.onCharacter(withShift(label))
                shift.onCharacterTyped()
            }
            KeyCode.SPACE -> controller.onCharacter(" ")
            KeyCode.BACKSPACE -> controller.onBackspace()
            KeyCode.ENTER -> controller.onEnter()
            KeyCode.SHIFT -> shift.onShiftTap(SystemClock.uptimeMillis())
            KeyCode.SYMBOLS -> page = Page.SYMBOLS
            KeyCode.SYMBOLS_SHIFT -> page = Page.SYMBOLS_SHIFT
            KeyCode.ALPHABET -> page = Page.ALPHABET
            KeyCode.LANGUAGE -> scope.launch {
                try {
                    repository.update { it.copy(vietnameseEnabled = !it.vietnameseEnabled) }
                } catch (e: IOException) {
                    Log.w(TAG, "Không lưu được chế độ tiếng Việt", e)
                }
            }
        }
        if (key.code != KeyCode.SHIFT && (!controller.isComposing || capsAllCharacters())) updateAutoCaps()
    }

    private fun capsAllCharacters(): Boolean =
        ((currentInputEditorInfo?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0

    // Locale.ROOT: tránh lỗi 'i' thành 'İ' khi máy đặt ngôn ngữ Thổ Nhĩ Kỳ
    private fun withShift(label: String): String =
        if (page == Page.ALPHABET && shift.isUpper) label.uppercase(Locale.ROOT) else label

    private fun applySettings(newSettings: KeyboardSettings) {
        settings = newSettings
        controller.vietnameseEnabled = newSettings.vietnameseEnabled
        controller.updateConfig(newSettings.toEngineConfig())
        render()
    }

    /** Trả về true nếu trạng thái shift đổi. */
    private fun updateAutoCaps(): Boolean {
        val before = shift.mode
        val info = currentInputEditorInfo
        // Ô viết hoa toàn bộ thì luôn viết hoa, kể cả giữa từ đang soạn; còn lại getCursorCapsMode xét đầu từ/đầu câu.
        val wantsCaps = info != null && (
            capsAllCharacters() ||
                (info.inputType and CAP_FLAGS) != 0 &&
                (currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0) != 0
            )
        shift.setAutoCaps(wantsCaps)
        return shift.mode != before
    }

    private fun render() {
        val view = keyboardView ?: return
        try {
            val layout = when (page) {
                Page.ALPHABET -> if (settings.inputMethod == InputMethod.VNI) layouts.qwertyNumberRow else layouts.qwerty
                Page.SYMBOLS -> layouts.symbols
                Page.SYMBOLS_SHIFT -> layouts.symbolsShift
            }
            val info = currentInputEditorInfo
            view.setState(
                KeyboardView.State(
                    layout = layout,
                    uppercase = page == Page.ALPHABET && shift.isUpper,
                    shiftMode = shift.mode,
                    spaceLabel = if (controller.isVietnameseActive) "Tiếng Việt · ${methodName()}" else "English",
                    enterLabel = FieldPolicy.enterLabel(info?.imeOptions ?: 0, info?.inputType ?: 0),
                ),
            )
        } catch (e: IOException) {
            Log.e(TAG, "Không đọc được bố cục phím", e)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Không dựng được bàn phím", e)
        }
    }

    private fun methodName(): String = when (settings.inputMethod) {
        InputMethod.TELEX -> "Telex"
        InputMethod.VNI -> "VNI"
        InputMethod.VIQR -> "VIQR"
    }

    private inner class ImeEditor : EditorPort {
        override fun setComposing(text: String) {
            val ic = currentInputConnection ?: return
            ic.setComposingText(text, 1)
            cursor.onSetComposing(text)
        }

        override fun finishComposing() {
            val ic = currentInputConnection ?: return
            ic.finishComposingText()
            cursor.onFinishComposing()
        }

        override fun commit(text: String) {
            val ic = currentInputConnection ?: return
            ic.commitText(text, 1)
            cursor.onCommit(text)
        }

        // Tự xoá thay vì gửi phím DEL để biết trước con trỏ về đâu: DEL có thể bỏ cả cụm emoji. Riêng khi trước
        // con trỏ không còn gì thì vẫn gửi DEL, vì nhiều app dựa vào đó (ô OTP lùi về ô trước, chip bị xoá).
        override fun deleteBackward() {
            val ic = currentInputConnection ?: return
            // Ô TYPE_NULL (vd. terminal) chỉ hiểu phím thật.
            if ((currentInputEditorInfo?.inputType ?: InputType.TYPE_NULL) == InputType.TYPE_NULL) return deleteByKey()
            if (!ic.getSelectedText(0).isNullOrEmpty()) {
                ic.commitText("", 1)
                cursor.onCommit("")
                return
            }
            val before = ic.getTextBeforeCursor(GRAPHEME_LOOKBACK, 0) ?: return deleteByKey()
            val length = Graphemes.lastLength(before)
            if (length == 0) return deleteByKey()
            ic.deleteSurroundingText(length, 0)
            cursor.onDeleteBackward(length)
        }

        private fun deleteByKey() {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            cursor.onUnknownEdit()
        }

        override fun performEnter() {
            val info = currentInputEditorInfo
            if (info != null && FieldPolicy.enterPerformsAction(info.imeOptions, info.inputType)) {
                currentInputConnection?.performEditorAction(info.imeOptions and EditorInfo.IME_MASK_ACTION)
            } else {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            }
            cursor.onUnknownEdit()
        }
    }

    private companion object {
        const val TAG = "ProjectBIme"

        // Đủ cho cụm emoji dài nhất hay gặp (gia đình nhiều người kèm màu da).
        const val GRAPHEME_LOOKBACK = 64
        const val CAP_FLAGS = InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
            InputType.TYPE_TEXT_FLAG_CAP_WORDS or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }
}
```

- [ ] **Step 5: Biên dịch và chạy test của module**

Run: `GW :keyboard:assembleDebug :keyboard:testDebugUnitTest`
Expected: `BUILD SUCCESSFUL`, test vẫn PASS.

- [ ] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard && git commit -m "feat(keyboard): InputMethodService nối bộ gõ với giao diện phím" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 15: App cài đặt và hướng dẫn bật bàn phím

**Files:**
- Create: `android/app/src/main/kotlin/vn/projectb/app/SetupStatus.kt`
- Create: `android/app/src/main/kotlin/vn/projectb/app/SetupScreen.kt`
- Create: `android/app/src/main/kotlin/vn/projectb/app/MainActivity.kt`
- Modify: `android/app/src/main/AndroidManifest.xml` (thay toàn bộ)
- Test: `android/app/src/test/kotlin/vn/projectb/app/SetupStatusTest.kt`

- [ ] **Step 1: Viết test `SetupStatusTest`**

```kotlin
package vn.projectb.app

import kotlin.test.Test
import kotlin.test.assertEquals

class SetupStatusTest {
    private val ours = "vn.projectb.keyboard/vn.projectb.keyboard.ime.ProjectBImeService"
    private val other = "com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME"

    @Test
    fun walksThroughSteps() {
        assertEquals(SetupStep.ENABLE, SetupStatus.step(listOf(other), other, ours))
        assertEquals(SetupStep.SELECT, SetupStatus.step(listOf(other, ours), other, ours))
        assertEquals(SetupStep.DONE, SetupStatus.step(listOf(other, ours), ours, ours))
        assertEquals(SetupStep.SELECT, SetupStatus.step(listOf(ours), null, ours))
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :app:testDebugUnitTest`
Expected: FAIL, `Unresolved reference: SetupStep`.

- [ ] **Step 3: `SetupStatus.kt`**

```kotlin
package vn.projectb.app

enum class SetupStep { ENABLE, SELECT, DONE }

object SetupStatus {
    /** Các id là tên component đầy đủ (`ComponentName.flattenToString()`). */
    fun step(enabledIds: List<String>, currentId: String?, ourId: String): SetupStep = when {
        ourId !in enabledIds -> SetupStep.ENABLE
        currentId != ourId -> SetupStep.SELECT
        else -> SetupStep.DONE
    }
}
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: `GW :app:testDebugUnitTest`
Expected: PASS (1 test).

- [ ] **Step 5: `SetupScreen.kt`**

```kotlin
package vn.projectb.app

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SettingsRepository
import vn.projectb.vietnamese.InputMethod

private const val TAG = "SetupScreen"

@Composable
fun SetupScreen(
    step: SetupStep,
    repository: SettingsRepository,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
) {
    val settings by repository.settings.collectAsState(initial = KeyboardSettings())
    val scope = rememberCoroutineScope()
    var testText by rememberSaveable { mutableStateOf("") }

    fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        scope.launch {
            try {
                repository.update(transform)
            } catch (e: IOException) {
                Log.w(TAG, "Không lưu được cài đặt", e)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("ProjectB Keyboard", style = MaterialTheme.typography.headlineSmall)

        SetupCard(
            title = "Bước 1: Bật bàn phím",
            body = "Bật ProjectB Keyboard trong danh sách bàn phím của hệ thống.",
            done = step != SetupStep.ENABLE,
            enabled = true,
            action = "Mở cài đặt bàn phím",
            onAction = onOpenImeSettings,
        )
        SetupCard(
            title = "Bước 2: Chọn làm bàn phím đang dùng",
            body = "Chọn ProjectB Keyboard trong hộp chọn bàn phím.",
            done = step == SetupStep.DONE,
            enabled = step != SetupStep.ENABLE,
            action = "Chọn bàn phím",
            onAction = onShowImePicker,
        )

        Text("Kiểu gõ", style = MaterialTheme.typography.titleMedium)
        InputMethod.entries.forEach { method ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = settings.inputMethod == method, onClick = { update { it.copy(inputMethod = method) } }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = settings.inputMethod == method, onClick = null)
                Text(methodLabel(method), Modifier.padding(start = 8.dp))
            }
        }

        SwitchRow("Gõ tiếng Việt", settings.vietnameseEnabled) { v -> update { it.copy(vietnameseEnabled = v) } }
        SwitchRow("Đặt dấu kiểu mới (oà, uý)", settings.newToneStyle) { v -> update { it.copy(newToneStyle = v) } }
        SwitchRow("Tự khôi phục từ không phải tiếng Việt", settings.restoreInvalid) { v -> update { it.copy(restoreInvalid = v) } }
        if (settings.inputMethod == InputMethod.TELEX) {
            SwitchRow("Telex: w thành ư", settings.telexWAsU) { v -> update { it.copy(telexWAsU = v) } }
            SwitchRow("Telex: [ ] thành ơ ư", settings.telexBrackets) { v -> update { it.copy(telexBrackets = v) } }
        }

        OutlinedTextField(
            value = testText,
            onValueChange = { testText = it },
            label = { Text("Gõ thử ở đây") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
    }
}

@Composable
private fun SetupCard(title: String, body: String, done: Boolean, enabled: Boolean, action: String, onAction: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (done) "✓ $title" else title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            if (!done) Button(onClick = onAction, enabled = enabled) { Text(action) }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun methodLabel(method: InputMethod): String = when (method) {
    InputMethod.TELEX -> "Telex (aa → â, s → sắc)"
    InputMethod.VNI -> "VNI (a6 → â, a1 → á)"
    InputMethod.VIQR -> "VIQR (a^ → â, a' → á)"
}
```

- [ ] **Step 6: `MainActivity.kt`**

```kotlin
package vn.projectb.app

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import vn.projectb.data.SettingsRepository
import vn.projectb.keyboard.ime.ProjectBImeService

class MainActivity : ComponentActivity() {
    private var setupStep by mutableStateOf(SetupStep.ENABLE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = SettingsRepository.get(this)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    SetupScreen(
                        step = setupStep,
                        repository = repository,
                        onOpenImeSettings = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                        onShowImePicker = { getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSetupStep()
    }

    // Hộp chọn bàn phím là dialog nên không gọi onResume khi đóng; chỉ lấy lại focus.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshSetupStep()
    }

    private fun refreshSetupStep() {
        val imm = getSystemService(InputMethodManager::class.java) ?: return
        val ours = ComponentName(this, ProjectBImeService::class.java).flattenToString()
        val enabled = imm.enabledInputMethodList.map { it.component.flattenToString() }
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.let { ComponentName.unflattenFromString(it)?.flattenToString() }
        setupStep = SetupStatus.step(enabled, current, ours)
    }
}
```

- [ ] **Step 7: Manifest của `:app`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application
        android:label="ProjectB Keyboard"
        android:supportsRtl="true"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity
            android:name="vn.projectb.app.MainActivity"
            android:exported="true"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

- [ ] **Step 8: Build cả app và chạy toàn bộ test**

Run: `GW assembleDebug test`
Expected: `BUILD SUCCESSFUL`, mọi test PASS. APK ở `android/app/build/outputs/apk/debug/app-debug.apk`.

- [ ] **Step 9: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/app && git commit -m "feat(app): màn hình hướng dẫn bật bàn phím và cài đặt kiểu gõ" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 16: Kiểm tra trên emulator

**Files:** không sửa code (trừ khi phát hiện lỗi; lỗi thì quay lại task tương ứng, viết test tái hiện trước rồi mới sửa).

- [ ] **Step 1: Khởi động emulator** (chạy nền, ví dụ Bash với `run_in_background`)

```bash
"/c/Android/sdk/emulator/emulator" -avd Medium_Phone_API_36.0 -no-snapshot-save
```

Sau đó đợi máy khởi động xong:

```bash
adb wait-for-device && until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done; echo booted
```

Expected: in ra `booted`.

- [ ] **Step 2: Cài app, bật và chọn bàn phím bằng adb**

```bash
cd "/e/Personal Project/ProjectB/android" && JAVA_HOME="/c/Program Files/Java/jdk-21.0.10" ./gradlew :app:installDebug && adb shell ime enable vn.projectb.keyboard/.ime.ProjectBImeService && adb shell ime set vn.projectb.keyboard/.ime.ProjectBImeService && adb shell am start -n vn.projectb.keyboard/vn.projectb.app.MainActivity
```

Expected: `Input method ... enabled`, `Input method ... selected`, app mở ra và hai thẻ hướng dẫn đều có dấu ✓.
Lưu ý: tên component phải viết gọn `vn.projectb.keyboard/.ime.ProjectBImeService` (tên đầy đủ bị `ime` báo "Unknown input method"). Nếu emulator có bàn phím cứng ảo mà bàn phím mềm không hiện khi chạm ô nhập, chạy `adb shell settings put secure show_ime_with_hard_keyboard 1` rồi mở lại app. `am force-stop` sẽ bỏ chọn bàn phím, nên chạy lại `ime enable` và `ime set` sau đó.

- [ ] **Step 3: Chụp màn hình, chạm vào ô "Gõ thử", chụp lại**

```bash
mkdir -p "/e/Personal Project/ProjectB/android/build/screens" && adb exec-out screencap -p > "/e/Personal Project/ProjectB/android/build/screens/m1-setup.png"
```

Xem ảnh để lấy toạ độ ô "Gõ thử", rồi `adb shell input tap <x> <y>` và chụp lại thành `android/build/screens/m1-keyboard.png`. Mong đợi: bàn phím QWERTY 4 hàng hiện ra, phím cách ghi "Tiếng Việt · Telex", phím shift đang sáng (tự viết hoa đầu câu).

- [ ] **Step 4: Gõ thử bằng chạm toạ độ**

Từ ảnh `m1-keyboard.png`, tính tâm các phím. Hàng cao 54dp, bàn phím nằm sát đáy màn hình. Gõ lần lượt `v i e e t j` rồi phím cách, sau đó `d d u w o w c j`. Chụp màn hình.

Expected: ô nhập hiện `Việt được` (chữ V hoa do tự viết hoa đầu câu).

- [ ] **Step 5: Kiểm thêm, mỗi mục chụp một ảnh**

1. Bấm 🌐: phím cách đổi thành "English", gõ `vieetj` ra `vieetj`. Bấm 🌐 lần nữa để bật lại tiếng Việt.
2. Bấm `?123`: hiện bảng ký hiệu có `₫`. Bấm `=\<`: hiện bảng ký hiệu thứ hai. `ABC` quay lại chữ.
3. Trong app, chọn VNI: bàn phím có thêm hàng số, gõ `vie65t` ra `việt`.
4. Giữ phím ⌫: xoá liên tục.
5. Giữ 🌐: hiện hộp chọn bàn phím của hệ thống.

- [ ] **Step 6: Chạy lại toàn bộ test lần cuối**

Run: `GW test`
Expected: `BUILD SUCCESSFUL`, mọi test PASS.

- [ ] **Step 7: Báo cáo**

Báo người dùng: những gì chạy được (kèm ảnh chụp), những gì chưa kiểm được trên emulator (Zalo, Messenger, Chrome theo spec mục 10 cần người dùng thử trên máy thật hoặc cài thêm app), và mọi lỗi đã gặp.

---

## Tự rà soát (đối chiếu spec)

| Yêu cầu trong spec | Task |
|---|---|
| 2.1 module `:core:vietnamese`, `:core:data`, `:keyboard`, `:app` (minSdk 26) | 1 |
| 3 Bộ đệm phím thô, dựng lại cả từ, bỏ dấu tự do | 5 |
| 3 Telex (`aa aw ee oo ow uw dd`, `s f r x j`, `z`, bấm lặp huỷ, `w`→`ư`, `[ ]`) | 5 |
| 3 VNI, VIQR | 6 |
| 3 Đặt dấu kiểu cũ/mới | 3 |
| 3 Kiểm tra âm tiết + tự khôi phục (tắt được) | 4, 5 |
| 3 Composing text, NFC | 2 (NFC), 12, 14 |
| 3 Xoá lùi chính xác | 7 |
| 4 Quyền riêng tư: không gõ tiếng Việt và không học trong ô mật khẩu | 12 (`FieldPolicy`); M1 chưa có học từ |
| 5.1 QWERTY, QWERTY có hàng số (VNI), ký hiệu 1 và 2 | 9, 14 |
| 5.2 View Canvas, chọn phím gần nhất, đa chạm, giữ xoá lặp lại, giữ 🌐 đổi bàn phím | 10, 13, 14 |
| 5.3 Cài đặt lưu DataStore, IME theo dõi qua Flow | 8, 14, 15 |
| 9 IME không sập (bắt lỗi theo từng phím), kiểm `InputConnection` null, Direct Boot | 14 (try/catch, `?.`), 8 (device-protected), 14 (`directBootAware`) |
| 10 Test bảng lớn cho bộ gõ, test thủ công trên emulator | 2–7, 16 |
| 11-M1 Màn hình hướng dẫn bật bàn phím | 15 |
