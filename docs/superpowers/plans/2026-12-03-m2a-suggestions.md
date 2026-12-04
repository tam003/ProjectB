# M2a — Gợi ý từ, tự sửa, gõ tắt: Kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use subagent-driven-development (recommended) or executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Thanh gợi ý trên bàn phím (gợi ý khi gõ, khôi phục dấu `khong` → `không`, đoán từ tiếp theo), tự sửa thận trọng có hoàn tác bằng xoá lùi, gõ tắt, học từ người dùng, và mở lại từ đã chốt để sửa tiếp.

**Architecture:** Module JVM thuần mới `:core:suggest` chứa định dạng từ điển nhị phân, `Suggester` (gợi ý, đoán từ, tự sửa), `ShortcutExpander` và interface `UserStore`. Công cụ JVM `:tools:dictbuilder` dựng `vi.dict`/`en.dict` từ câu của Leipzig Corpora Collection, file dựng xong được commit vào `assets`. `:core:data` thêm Room (từ đã học, từ cá nhân, gõ tắt); IME nạp dữ liệu học vào bộ nhớ rồi ghi xuống Room ở luồng IO. `InputController` vẫn tách khỏi Android: gọi `Suggester` mỗi lần từ đang soạn đổi, áp gõ tắt và tự sửa khi chốt bằng dấu cách/dấu câu, và mở lại từ trước con trỏ qua các thao tác mới của `EditorPort`.

**Tech Stack:** Kotlin 2.1.10, AGP 8.7.3, Gradle 8.12 (chạy bằng JDK 21), compileSdk 35, minSdk 26, Room 2.6.1 + KSP 2.1.10-1.0.31, Robolectric 4.14.1 (test Room và DataStore ở `:core:data`; test service, rò rỉ bộ nhớ và kích thước view ở `:keyboard`), androidx.test core 1.6.1, kotlinx.coroutines 1.10.1, Jetpack Compose (BOM 2025.01.01), JUnit 4 + kotlin-test.

**Spec:** `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md` (mục 2.1, 4, 5.2 thanh trên cùng, 5.3, 9 Direct Boot, 10, 11-M2)

---

## Quy ước chung

- Thư mục làm việc: `E:\Personal Project\ProjectB`. Project Gradle ở `android/`.
- Lệnh chạy trong **Git Bash**. Gradle 8.12 không chạy trên Java 25 (mặc định của máy), nên mọi lệnh Gradle đều có tiền tố `JAVA_HOME`. Ví dụ dưới đây viết tắt là `GW`:

  ```bash
  cd "/e/Personal Project/ProjectB/android" && JAVA_HOME="/c/Program Files/Java/jdk-21.0.10" ./gradlew <task>
  ```

- Android SDK ở `C:\Android\sdk` (biến `ANDROID_HOME` đã đặt sẵn).
- Comment trong code viết **tiếng Việt** và chỉ để giải thích *tại sao*. Không comment diễn giải lại code.
- Mỗi task kết thúc bằng một commit. Mọi commit message kết thúc bằng dòng `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Thư viện mới (Room, KSP, Robolectric) phải tải từ Google Maven/Maven Central ở lần build đầu. Robolectric tải thêm `android-all` cho SDK 34 ở lần chạy test đầu. Lỗi mạng thì dừng lại và báo người dùng, đừng đổi phiên bản.
- Từ lưu trong từ điển và dữ liệu học luôn là chữ thường (`Locale.ROOT`), Unicode NFC. Gợi ý trả ra được viết lại theo kiểu hoa/thường của chữ người dùng đang gõ.

### Những thứ CỐ Ý chưa làm ở M2a

| Hạng mục | Mốc |
|---|---|
| Nhấn giữ ra ký tự phụ, vuốt xoá từ, vuốt di con trỏ, emoji, clipboard, thanh công cụ (lấp chỗ trống của thanh gợi ý khi không gõ) | M2b |
| Màn hình từ điển cá nhân (thêm, xoá từ), nhấn giữ gợi ý để xoá khỏi gợi ý, app cài đặt đầy đủ | M3 (dữ liệu và `UserStore.addPersonal/removeWord` đã có từ M2a) |
| Tự sửa từ tiếng Việt khi bộ gõ đã khôi phục phím thô (`khoog` hiện ra phím thô nên không sửa thành `không`) | Sau M2a, cần dữ liệu thực tế |
| Đo thời gian tính gợi ý dưới 5 ms trên máy tầm trung thật (benchmark hiện chạy trên JVM của máy dev) | Trước khi phát hành, cần máy thật |
| Kiểm tay trên Zalo, Messenger, Chrome (vùng soạn, batch edit, NBSP, nút Gửi) | Trước khi phát hành, cần máy thật |
| Định kỳ cắt bớt dữ liệu học trong bộ nhớ (hiện chỉ cắt lúc nạp), TalkBack cho thanh gợi ý | M2b |

### Thứ tự và làm song song

Mỗi dòng là một đợt: các task trong cùng đợt không sửa chung file và không dùng code của nhau, nên giao cho các subagent khác nhau được. Làm song song thì mỗi subagent dùng worktree riêng (Gradle khoá thư mục build, hai lệnh `GW` chạy cùng một thư mục sẽ chờ nhau). Task ở đợt sau chỉ bắt đầu khi mọi task nó phụ thuộc đã commit.

| Đợt | Task | Phụ thuộc |
|---|---|---|
| 1 | 1 (`VietnameseText`), 2 (`restore`), 3 (module `:core:suggest`), 13 (cài đặt), 14 (`FieldPolicy`), 15 (`EditorPort`/`CursorTracker`) | không |
| 2 | 4 (định dạng từ điển), 5 (`UserStore`), 8 (gõ tắt), 19 (thanh gợi ý) | 4, 5, 19: Task 3. 8: Task 1, 3 |
| 3 | 6 (`Suggester`), 9 (`dictbuilder`), 11 (Room học từ) | 6: 4, 5. 9: 1, 4. 11: 5 |
| 4 | 7 (tự sửa), 12 (Room gõ tắt) | 7: 1, 6. 12: 8, 11 |
| 5 | 10 (dựng từ điển, cần người dùng cho phép tải), 16 (`InputController` gợi ý), 21 (app) | 10: 6, 7, 9. 16: 6, 15. 21: 12, 13 |
| 6 | 17 → 18 → 20 → 22 (tuần tự) | 17: 7, 8, 16. 18: 2, 17. 20: 12, 13, 14, 18, 19 (và 10 nếu muốn có gợi ý thật). 22: tất cả |

### Điểm dễ hỏng cần soát kỹ

Những tình huống spec không nói rõ nhưng người dùng sẽ gặp; mỗi dòng có test ở task sở hữu code:

1. App sửa chữ trong ô nhập giữa lúc tự sửa/gõ tắt và lúc xoá lùi: chỉ hoàn tác khi chữ trước con trỏ đúng là chữ đã ghi, không thì xoá lùi bình thường (Task 17, `revertSkippedWhenTextChangedUnderneath`).
2. Chạm vào giữa một từ rồi gõ chữ: không được mở lại nửa từ trước con trỏ, chữ gõ chèn vào bình thường (Task 18, `noReopenInsideWord`).
3. Từ điển thiếu, hỏng, hoặc tính gợi ý ném lỗi: bàn phím vẫn gõ được, chỉ mất gợi ý (Task 4 `rejectsForeignFiles`, Task 16 `suggestionErrorsAreSwallowed`).
4. Chữ hoa: `Ko`, `KO`, `Kh`, `KHONG` phải ra `Không`, `KHÔNG` (Task 3 `CasePatternTest`, Task 6 `keepsCaseOfTypedWord`, Task 8 `followsCapitalization`).
5. Ô mật khẩu và ô có `IME_FLAG_NO_PERSONALIZED_LEARNING`: không gợi ý, không học (Task 14 `learningOffForPasswordsAndIncognito`, Task 16 `noLearningWhenFlagOff`, kiểm lại trên emulator ở Task 22).

## Cấu trúc file

```
android/
  settings.gradle.kts                    # thêm :core:suggest, :tools:dictbuilder
  build.gradle.kts, gradle/libs.versions.toml   # thêm KSP, Room, Robolectric
  core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/
    VietnameseText.kt     # MỚI: isSyllable (lọc từ điển), encodeKeys (so phím thô của gõ tắt)
    SyllableValidator.kt  # thêm isComplete (âm tiết trọn vẹn, đúng chính tả k/gh/ngh)
    VietnameseEngine.kt   # thêm restore, rawKeys, looksForeign
  core/suggest/                          # MỚI, Kotlin JVM thuần, package vn.projectb.suggest
    src/main/kotlin/vn/projectb/suggest/
      Types.kt            # Language, SuggestionKind, Suggestion
      Toneless.kt         # khoá không dấu (khong ↔ không)
      CasePattern.kt      # viết gợi ý theo hoa/thường của chữ đang gõ
      DictionaryWriter.kt # định dạng .dict + LogScale
      Dictionary.kt       # đọc .dict, tra tiền tố có dấu/không dấu, bigram
      TopK.kt             # giữ k phần tử điểm cao nhất
      UserStore.kt        # interface + UserSnapshot
      InMemoryUserStore.kt
      Suggester.kt        # gợi ý, đoán từ tiếp theo, tự sửa
      Edits.kt            # ứng viên cách một lỗi gõ, phím kề nhau trên QWERTY
      ShortcutExpander.kt # gõ tắt + danh sách mặc định
    src/test/kotlin/vn/projectb/suggest/*Test.kt, TestDictionaries.kt
  tools/dictbuilder/                     # MỚI, Kotlin JVM application, package vn.projectb.dictbuilder
    src/main/kotlin/vn/projectb/dictbuilder/Tokenizer.kt, CorpusCounter.kt, Main.kt
    src/test/kotlin/vn/projectb/dictbuilder/*Test.kt
    corpus/                              # dữ liệu Leipzig tải về, bị .gitignore
  core/data/src/main/kotlin/vn/projectb/data/
    KeyboardSettings.kt, SettingsRepository.kt   # thêm 4 công tắc
    KeyboardDatabase.kt   # MỚI: Room, bảng learned_unigram, learned_bigram, personal_word, shortcut
    LearningDao.kt, ShortcutDao.kt, RoomUserStore.kt, ShortcutRepository.kt, UserData.kt   # MỚI
  keyboard/
    src/main/assets/dict/vi.dict, en.dict, NOTICE.txt   # MỚI
    src/main/kotlin/vn/projectb/keyboard/
      input/EditorPort.kt, CursorTracker.kt, FieldPolicy.kt, InputController.kt   # mở rộng
      view/KeyboardPalette.kt, SuggestionSlots.kt, SuggestionStripView.kt         # MỚI
      view/KeyboardView.kt                                                         # dùng KeyboardPalette
      ime/ProjectBImeService.kt                                                    # thanh gợi ý, nạp từ điển, Room
    src/test/kotlin/vn/projectb/keyboard/input/FakeEditor.kt, TestDictionaries.kt  # MỚI
  app/src/main/kotlin/vn/projectb/app/
    SetupScreen.kt, MainActivity.kt      # công tắc gợi ý, xoá dữ liệu đã học, mở màn gõ tắt
    ShortcutScreen.kt, ShortcutInput.kt  # MỚI
```

Từ ghép tiếng Việt (`Việt Nam`, `học sinh`) không lưu thành mục riêng: từ điển VI chỉ chứa âm tiết, còn từ ghép được phủ bằng bigram âm tiết (gõ `Việt` rồi dấu cách thì `Nam` được đoán tiếp; gõ `học s` thì `sinh` được xếp trên nhờ bigram `học → sinh`).

---

### Task 1: Âm tiết trọn vẹn và mã hoá phím (`VietnameseText`)

**Files:**
- Modify: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/SyllableValidator.kt` (thêm `isComplete`, `initialFits`; tách dấu thanh cho âm tắc lúc gõ và khi đã viết xong)
- Create: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/VietnameseText.kt`
- Modify: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/Encoder.kt` (Telex gõ lặp o để huỷ dấu mũ: boong → booong)
- Test: `android/core/vietnamese/src/test/kotlin/vn/projectb/vietnamese/VietnameseTextTest.kt`

**Phụ thuộc:** không. Song song được với Task 2 (khác file trong cùng module), 3, 13, 14, 15.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VietnameseTextTest {
    @Test
    fun completeSyllables() {
        val words = listOf(
            "a", "ăn", "không", "được", "người", "nghiêng", "quốc", "gì", "giữ", "gìn", "khuỷu", "thuở", "huơ",
            "xoong", "ếch", "sách", "tuấn", "Việt", "ĐƯỢC", "y", "yêu", "khuya", "kỳ", "ghế", "cũng", "ngày",
        )
        words.forEach { assertTrue(VietnameseText.isSyllable(it), "word=$it") }
    }

    @Test
    fun rejectsPrefixesForeignWordsAndMisspellings() {
        val words = listOf(
            "", "ng", "ngh", "qu", "tiê", "tien", "nguoi", "ech", "đc", "sdt", "ko", "ge", "nghe1", "windows",
            "test", "tuơ", "ýe", "tác1", "việt nam", "ngườii", "fan", "wow", "zo", "ci",
        )
        words.forEach { assertFalse(VietnameseText.isSyllable(it), "word=$it") }
    }

    @Test
    fun stopFinalsOnlyTakeSacOrNang() {
        assertTrue(VietnameseText.isSyllable("tốt"))
        assertTrue(VietnameseText.isSyllable("học"))
        assertFalse(VietnameseText.isSyllable("tồt"))
        listOf("hoc", "mot", "cac", "nhat", "lap", "sach", "hot", "top", "chat").forEach {
            assertFalse(VietnameseText.isSyllable(it), "word=$it")
        }
    }

    @Test
    fun rejectsMisplacedTone() {
        // Dấu phải nằm ở chỗ kiểu cũ hoặc kiểu mới đặt: qúy, hóan, muà là viết sai.
        listOf("qúy", "hóan", "muà", "gía", "tóan").forEach { assertFalse(VietnameseText.isSyllable(it), "word=$it") }
        listOf("hòa", "hoà", "khỏe", "khoẻ", "thủy", "thuỷ", "quý", "hoán", "của", "giá").forEach {
            assertTrue(VietnameseText.isSyllable(it), "word=$it")
        }
    }

    @Test
    fun movesToneToRequestedStyle() {
        assertEquals("hoà", VietnameseText.withToneStyle("hòa", newStyle = true))
        assertEquals("hòa", VietnameseText.withToneStyle("hoà", newStyle = false))
        assertEquals("khoẻ", VietnameseText.withToneStyle("khỏe", newStyle = true))
        assertEquals("thủy", VietnameseText.withToneStyle("thuỷ", newStyle = false))
        assertEquals("Hoà", VietnameseText.withToneStyle("Hòa", newStyle = true))
        assertEquals("hoàn", VietnameseText.withToneStyle("hoàn", newStyle = true))
        assertEquals("không", VietnameseText.withToneStyle("không", newStyle = true))
        // Không phải âm tiết thì để nguyên, không dời dấu của chữ nước ngoài.
        listOf("café", "qúy", "the", "", "hoa").forEach { assertEquals(it, VietnameseText.withToneStyle(it, newStyle = true)) }
    }

    @Test
    fun normalizesDecomposedInput() {
        assertTrue(VietnameseText.isSyllable("Việt"))
        assertTrue(VietnameseText.isSyllable("học"))
    }

    @Test
    fun encodesKeysPerMethod() {
        assertEquals("ddc", VietnameseText.encodeKeys("đc", InputMethod.TELEX))
        assertEquals("d9c", VietnameseText.encodeKeys("đc", InputMethod.VNI))
        assertEquals("khoong", VietnameseText.encodeKeys("không", InputMethod.TELEX))
        assertEquals("sddt", VietnameseText.encodeKeys("sđt", InputMethod.TELEX))
        // oo gõ thẳng thành ô nên chữ o thứ hai phải gõ lặp để huỷ dấu mũ.
        assertEquals("booong", VietnameseText.encodeKeys("boong", InputMethod.TELEX))
        assertEquals("ngoeoof", VietnameseText.encodeKeys("ngoèo", InputMethod.TELEX))
        assertEquals("boong", VietnameseText.encodeKeys("boong", InputMethod.VNI))
        for (word in listOf("boong", "ngoèo", "moóc", "xoong")) {
            val engine = VietnameseEngine()
            VietnameseText.encodeKeys(word, InputMethod.TELEX).forEach { engine.type(it) }
            assertEquals(word, engine.finishWord())
        }
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:vietnamese:test`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'VietnameseText'`.

- [ ] **Step 3: Thêm `isComplete` vào `SyllableValidator.kt`**

Âm cuối c, ch, p, t chỉ đi với sắc hoặc nặng, nên chữ đã viết xong như `hoc`, `mot`, `chat` không phải âm tiết. Lúc đang gõ thì vẫn phải nhận (dấu thường gõ sau cùng), nên tách hai tập. Thay dòng `STOP_TONES` bằng:

```kotlin
    private val STOP_TONES = setOf(Tone.SAC, Tone.NANG)

    // Lúc đang gõ, âm tắc chưa dấu vẫn hợp lệ vì dấu sắc/nặng thường gõ sau cùng (hoc → học).
    private val STOP_TONES_TYPING = STOP_TONES + Tone.NONE
```

Dòng cuối của `isValidPrefix` đổi thành `return final !in STOP_FINALS || tone in STOP_TONES_TYPING` (cách gõ của M1 giữ nguyên). Rồi thêm hai hàm sau vào trong `object SyllableValidator`, ngay sau hàm `isValidPrefix` (giữ nguyên mọi thứ khác):

```kotlin
    /**
     * Đúng nếu [letters] là một âm tiết trọn vẹn và viết đúng chính tả. Chặt hơn [isValidPrefix]: không nhận từ gõ dở
     * (tien, ech) và xét cả luật k/gh/ngh. Chỉ dùng cho chữ đã viết xong (lọc từ điển), không dùng lúc đang gõ để
     * cách khôi phục phím thô của M1 giữ nguyên.
     */
    fun isComplete(letters: List<Letter>, tone: Tone): Boolean {
        val nucleus = Nucleus.find(letters) ?: return false
        val chars = letters.map { VietChars.toneless(it) }
        val initial = chars.subList(0, nucleus.first).joinToString("")
        val cluster = chars.subList(nucleus.first, nucleus.last + 1).joinToString("")
        val final = chars.subList(nucleus.last + 1, chars.size).joinToString("")
        if (initial !in INITIALS || !initialFits(initial, cluster.first())) return false
        if (final.isEmpty()) return cluster in OPEN && (cluster != "uơ" || initial in OPEN_UO_INITIALS)
        if (final !in FINALS || cluster !in CLOSED) return false
        if ((final == "ch" || final == "nh") && cluster.last() !in "aêiy") return false
        // Âm cuối c, ch, p, t chỉ đi với sắc hoặc nặng: hoc, mot, chat không phải chữ đã viết xong.
        return final !in STOP_FINALS || tone in STOP_TONES
    }

    // k, gh, ngh chỉ đứng trước i, e, ê (k cả y); c, g, ng thì không (g trước i là gi: gì, gìn).
    private fun initialFits(initial: String, first: Char): Boolean = when (initial) {
        "k" -> first in "ieêy"
        "gh", "ngh" -> first in "ieê"
        "c" -> first !in "ieêy"
        "g" -> first !in "eê"
        "ng" -> first !in "ieê"
        else -> true
    }
```

- [ ] **Step 4: `VietnameseText.kt`**

```kotlin
package vn.projectb.vietnamese

import java.text.Normalizer

/** Tiện ích trên chữ đã viết (không phải phím đang gõ), cho module gợi ý và công cụ dựng từ điển. */
object VietnameseText {
    /** Đúng nếu [word] là một âm tiết tiếng Việt trọn vẹn, viết đúng chính tả, tối đa một dấu thanh. */
    fun isSyllable(word: String): Boolean {
        // Chữ dán vào hoặc từ kho văn bản có thể ở dạng tách dấu (NFD): ghép lại để mỗi chữ cái là một ký tự.
        val text = Normalizer.normalize(word, Normalizer.Form.NFC)
        if (text.isEmpty() || text.length > MAX_SYLLABLE_LENGTH) return false
        var tone = Tone.NONE
        val letters = ArrayList<Letter>(text.length)
        for (c in text) {
            val (letter, letterTone) = VietChars.decompose(c)
            if (letter.base !in 'a'..'z') return false
            if (letterTone != Tone.NONE) {
                if (tone != Tone.NONE) return false
                tone = letterTone
            }
            letters += letter
        }
        return SyllableValidator.isComplete(letters, tone)
    }

    /** Chuỗi phím chuẩn để gõ ra [word] bằng [method] (Telex: đ → dd, ô → oo, dấu thanh ở cuối). */
    fun encodeKeys(word: String, method: InputMethod): String = Encoder.encode(word, method).joinToString("")

    // nghiêng, nghiệp: âm tiết dài nhất có 7 chữ cái.
    private const val MAX_SYLLABLE_LENGTH = 7
}
```

- [ ] **Step 4b: `Encoder.kt` gõ lặp o khi cần**

Telex biến `oo` thành ô, nên `encodeKeys("boong")` kiểu M1 (`boong`) gõ lại ra `bông`. Gõ thêm một o huỷ dấu mũ và để lại chữ o. Thay hàm `encode` bằng:

```kotlin
    fun encode(text: String, method: InputMethod): List<Char> {
        val keys = mutableListOf<Char>()
        var tone = Tone.NONE
        val vowelRun = StringBuilder()
        for (c in text) {
            val (letter, letterTone) = VietChars.decompose(c)
            if (letterTone != Tone.NONE) tone = letterTone
            val key = if (letter.upper) letter.base.uppercaseChar() else letter.base
            keys += key
            // Telex: o gõ khi trong cụm nguyên âm đã có o sẽ thành dấu mũ cho chữ o trước (boong → bông, ngoeo → ngôe).
            // Gõ o lần nữa huỷ dấu mũ và để lại chữ o. Tiếng Việt không có aa, ee nên không cần cho a, e.
            if (method == InputMethod.TELEX && letter.mark == Mark.NONE && letter.base == 'o' && 'o' in vowelRun) keys += key
            keys += markKeys(letter, method).toList()
            if (letter.isVowel) vowelRun.append(letter.base) else vowelRun.setLength(0)
        }
        if (tone != Tone.NONE) keys += toneKeys(method)[tone.ordinal - 1]
        return keys
    }
```

- [ ] **Step 5: Chạy test, xác nhận pass**

Run: `GW :core:vietnamese:test`
Expected: PASS (5 test mới trong `VietnameseTextTest`, mọi test cũ vẫn PASS).

- [ ] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/vietnamese && git commit -m "feat(vietnamese): kiểm tra âm tiết trọn vẹn và mã hoá phím cho chữ đã viết" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 2: Mở lại từ đã viết trong bộ gõ (`restore`)

**Files:**
- Modify: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/VietnameseEngine.kt` (thay toàn bộ)
- Test: `android/core/vietnamese/src/test/kotlin/vn/projectb/vietnamese/EngineRestoreTest.kt`

**Phụ thuộc:** không. Song song được với Task 1, 3, 13, 14, 15.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EngineRestoreTest {
    @Test
    fun restoreReentersComposingForVisibleWord() {
        val engine = VietnameseEngine()
        assertTrue(engine.restore("việt"))
        assertEquals("việt", engine.composing)
        assertEquals("vieetj", engine.rawKeys)
        assertEquals("viết", engine.type('s'))
    }

    @Test
    fun restoreKeepsCase() {
        val engine = VietnameseEngine()
        assertTrue(engine.restore("Việt"))
        assertEquals("Việt", engine.composing)
    }

    @Test
    fun restoreWithVni() {
        val engine = VietnameseEngine(EngineConfig(method = InputMethod.VNI))
        assertTrue(engine.restore("được"))
        assertEquals("d9u7o7c5", engine.rawKeys)
        assertEquals("đước", engine.type('1'))
    }

    @Test
    fun restoreRefusesWordThatDoesNotRecompose() {
        val engine = VietnameseEngine()
        // Mã hoá lại "thuở" ra phím thuowr, gõ lại hiện thưở: không phải cùng chữ.
        assertFalse(engine.restore("thuở"))
        assertEquals("", engine.composing)
        assertFalse(engine.restore("a1"))
        assertFalse(engine.restore(""))
    }

    @Test
    fun restoredWordIsNeverRawRestoredOnFinish() {
        val engine = VietnameseEngine()
        assertTrue(engine.restore("tươ"))
        // Gõ thật thì "tươ" chốt thành phím thô; từ mở lại thì giữ nguyên chữ người dùng đã thấy.
        assertEquals("tươ", engine.finishWord())
    }

    @Test
    fun restoredForeignWordStaysAsIs() {
        val engine = VietnameseEngine()
        assertTrue(engine.restore("windows"))
        assertEquals("windows", engine.composing)
        assertEquals("windowss", engine.type('s'))
    }

    @Test
    fun looksForeignTracksInvalidWords() {
        val engine = VietnameseEngine()
        "vieet".forEach { engine.type(it) }
        assertFalse(engine.looksForeign)
        engine.reset()
        "teh".forEach { engine.type(it) }
        assertTrue(engine.looksForeign)
        engine.reset()
        "win".forEach { engine.type(it) }
        assertEquals("win", engine.composing)
        assertTrue(engine.looksForeign)
        engine.reset()
        assertFalse(engine.looksForeign)
    }

    @Test
    fun restoreRefusesWordThatFinishWouldRewrite() {
        val engine = VietnameseEngine()
        // Chốt sẽ viết lại ươ cuối từ sau h/th/kh thành uơ: không nhận để từ mở lại không bị đổi mà không ai sửa.
        assertFalse(engine.restore("hươ"))
        assertFalse(engine.restore("thươ"))
        assertEquals("", engine.composing)
        assertTrue(engine.restore("tươ"))
        assertEquals("tươ", engine.finishWord())
    }

    @Test
    fun restoredPlainLetterWordKeepsRawKeyFallback() {
        val engine = VietnameseEngine()
        assertTrue(engine.restore("t"))
        engine.type('w')
        engine.type('o')
        // Phím mã hoá lại của "t" chưa biến đổi gì, nên "two" vẫn khôi phục được về phím thô.
        assertEquals("two", engine.finishWord())
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:vietnamese:test`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'restore'`.

- [ ] **Step 3: Thay toàn bộ `VietnameseEngine.kt`**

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

    /** Từ đã bị xoá lùi hoặc mở lại: [keys] là phím mã hoá lại chứ không phải phím người dùng gõ, nên không khôi phục được. */
    private var edited = false

    /** Lần dựng gần nhất có ra (phần đầu của) một âm tiết tiếng Việt không. */
    private var composedValid = true

    var composing: String = ""
        private set

    /** Phím của từ đang soạn. Sau xoá lùi hoặc [restore] là phím mã hoá lại, không phải phím người dùng bấm. */
    val rawKeys: String get() = keys.joinToString("")

    /** Chữ đang hiện không phải (phần đầu của) âm tiết tiếng Việt: đã khôi phục phím thô (win) hoặc chưa từng hợp lệ (teh). */
    val looksForeign: Boolean get() = composing.isNotEmpty() && (frozen || !composedValid)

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
        val (text, valid) = display(encoded)
        // Xoá chữ mang dấu thanh có thể làm dấu đổi chỗ (toán → toá → tóa): vẫn là cùng từ, dấu về đúng chỗ.
        if (sameWord(text, target)) {
            keys += encoded
            composing = text
            composedValid = valid
        } else {
            keys += target.toList()
            frozen = true
        }
        return composing
    }

    /**
     * Soạn tiếp [word] đã có trong ô nhập (mở lại từ đã chốt). Trả về false và không đổi gì nếu [word] có ký tự không
     * phải chữ cái, hoặc gõ lại phím mã hoá của nó không ra đúng [word] (thuở mã hoá thành thưở).
     */
    fun restore(word: String): Boolean {
        if (word.isEmpty() || !word.all { it.isLetter() }) return false
        val encoded = Encoder.encode(word, config.method)
        if (display(encoded).first != word) return false
        val composed = Composer.compose(encoded, config)
        // Chốt sẽ viết lại từ này (hươ → huơ) mà người dùng chưa sửa gì: không nhận, để từ mở lại giữ đúng chữ đã thấy.
        if (composed.finished != null && composed.finished != word) return false
        reset()
        keys += encoded
        // Như sau xoá lùi, phím là phím mã hoá lại nên không khôi phục về phím thô được. Riêng từ toàn chữ thường
        // (encoded chưa biến đổi gì) thì phím mã hoá lại chính là phím người dùng gõ, vẫn khôi phục được.
        edited = composed.transformed
        recompute()
        return true
    }

    /**
     * Chốt từ đang soạn: trả về chữ cần ghi vào ô nhập rồi [reset] để bắt đầu từ mới.
     * Thường là [composing], trừ `ươ` cuối từ sau h/th/kh được viết lại là `uơ` (thươ → thuơ). Từ đã biến đổi
     * mà chốt không thành âm tiết tiếng Việt (two hiện tươ) thì trả về phím thô nếu bật [EngineConfig.restoreInvalid];
     * tắt thì giữ nguyên như đang hiện.
     */
    fun finishWord(): String = finalWord.also { reset() }

    /** Chữ [finishWord] sẽ trả về lúc này, nhưng không chốt: từ vẫn đang soạn. Rỗng khi không soạn gì. */
    val finalWord: String
        get() {
            if (frozen || keys.isEmpty()) return composing
            val result = Composer.compose(keys, config)
            return when {
                result.finished != null -> result.finished
                config.restoreInvalid && result.transformed && !edited -> keys.joinToString("")
                else -> composing
            }
        }

    fun reset() {
        keys.clear()
        frozen = false
        edited = false
        composedValid = true
        composing = ""
    }

    private fun recompute() {
        if (frozen) {
            composing = keys.joinToString("")
            return
        }
        val (text, valid) = display(keys)
        composing = text
        composedValid = valid
    }

    /** Hai chữ là một từ nếu cùng chữ cái và dấu thanh, chỉ có thể khác chỗ đặt dấu thanh. */
    private fun sameWord(a: String, b: String): Boolean {
        fun skeleton(text: String): Pair<List<Letter>, List<Tone>> {
            val parts = text.map(VietChars::decompose)
            return parts.map { it.first } to parts.map { it.second }.filter { it != Tone.NONE }
        }
        return skeleton(a) == skeleton(b)
    }

    /** Chữ hiện ra cho chuỗi phím [input], kèm cho biết chữ dựng được có là (phần đầu của) âm tiết hợp lệ không. */
    private fun display(input: List<Char>): Pair<String, Boolean> {
        val result = Composer.compose(input, config)
        val restore = result.transformed && !result.valid && config.restoreInvalid
        return (if (restore) input.joinToString("") else result.text) to result.valid
    }
}
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: `GW :core:vietnamese:test`
Expected: PASS (7 test mới trong `EngineRestoreTest`, mọi test cũ vẫn PASS).

- [ ] **Step 5: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/vietnamese && git commit -m "feat(vietnamese): mở lại từ đã viết để soạn tiếp, lộ phím thô và trạng thái không phải tiếng Việt" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 3: Module `:core:suggest`, kiểu dữ liệu, khoá không dấu, hoa/thường

**Files:**
- Modify: `android/settings.gradle.kts`
- Create: `android/core/suggest/build.gradle.kts`
- Modify: `android/keyboard/build.gradle.kts` (thêm phụ thuộc `:core:suggest`)
- Create: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/Types.kt`
- Create: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/Toneless.kt`
- Create: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/CasePattern.kt`
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/TonelessTest.kt`
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/CasePatternTest.kt`

**Phụ thuộc:** không. Song song được với Task 1, 2, 13, 14, 15.

- [ ] **Step 1: Đăng ký module**

`android/settings.gradle.kts`, thay dòng `include(...)`:

```kotlin
include(":core:vietnamese", ":core:suggest", ":core:data", ":keyboard", ":app")
```

`android/core/suggest/build.gradle.kts`:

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
    // api: ShortcutExpander nhận InputMethod trong chữ ký công khai.
    api(project(":core:vietnamese"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}
```

`android/keyboard/build.gradle.kts`, trong `dependencies { ... }` thêm ngay sau dòng `implementation(project(":core:data"))`:

```kotlin
    implementation(project(":core:suggest"))
```

- [ ] **Step 2: Viết test**

`TonelessTest.kt`:

```kotlin
package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TonelessTest {
    @Test
    fun stripsTonesMarksAndStroke() {
        assertEquals("khong", Toneless.key("không"))
        assertEquals("duoc", Toneless.key("được"))
        assertEquals("duoc", Toneless.key("ĐƯỢC"))
        assertEquals("nguyen", Toneless.key("Nguyễn"))
        assertEquals("don't", Toneless.key("Don't"))
    }

    @Test
    fun stripsOnlyToneMarks() {
        assertEquals("đươc", Toneless.stripTones("được"))
        assertEquals("ngươi", Toneless.stripTones("người"))
        assertEquals("viêt", Toneless.stripTones("việt"))
        assertEquals("ĐƯƠC", Toneless.stripTones("ĐƯỢC"))
        assertEquals("the", Toneless.stripTones("the"))
    }

    @Test
    fun findsToneMark() {
        assertEquals(null, Toneless.toneOf("đươc"))
        assertEquals(null, Toneless.toneOf("khong"))
        assertEquals(Toneless.toneOf("cái"), Toneless.toneOf("kái"))
        assertTrue(Toneless.toneOf("cái") != Toneless.toneOf("cài"))
        assertTrue(Toneless.toneOf("được") != null)
    }

    @Test
    fun acceptsDecomposedInput() {
        assertEquals("viet", Toneless.key("việt"))
    }
}
```

`CasePatternTest.kt`:

```kotlin
package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals

class CasePatternTest {
    @Test
    fun followsSourceCapitalization() {
        assertEquals("không", CasePattern.apply("ko", "không"))
        assertEquals("Không", CasePattern.apply("Ko", "không"))
        assertEquals("KHÔNG", CasePattern.apply("KO", "không"))
        assertEquals("Như thế nào", CasePattern.apply("Ntn", "như thế nào"))
        assertEquals("NHƯ THẾ NÀO", CasePattern.apply("NTN", "như thế nào"))
        // Một chữ hoa đứng một mình là viết hoa chữ đầu, không phải viết hoa cả từ.
        assertEquals("Được", CasePattern.apply("Đ", "được"))
    }
}
```

- [ ] **Step 3: Chạy test, xác nhận fail**

Run: `GW :core:suggest:test`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'Toneless'`.

- [ ] **Step 4: `Types.kt`, `Toneless.kt`, `CasePattern.kt`**

`Types.kt`:

```kotlin
package vn.projectb.suggest

enum class Language { VI, EN }

enum class SuggestionKind {
    /** Chính chữ đang gõ, để người dùng giữ nguyên được. */
    TYPED,

    /** Từ bắt đầu bằng chữ đang gõ, hoặc chữ đang gõ thêm dấu (khong → không). */
    COMPLETION,

    /** Từ cách chữ đang gõ một lỗi gõ. */
    CORRECTION,

    /** Từ đoán tiếp sau dấu cách. */
    NEXT,
}

data class Suggestion(val text: String, val kind: SuggestionKind, val score: Double)
```

`Toneless.kt`:

```kotlin
package vn.projectb.suggest

import java.text.Normalizer
import java.util.Locale

/** Khoá để khớp khi người dùng chưa gõ dấu: chữ thường, bỏ dấu thanh và dấu phụ, đ → d. */
object Toneless {
    fun key(word: String): String {
        val decomposed = Normalizer.normalize(word.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val out = StringBuilder(decomposed.length)
        for (c in decomposed) {
            when {
                c in '\u0300'..'\u036f' -> Unit
                c == 'đ' -> out.append('d')
                else -> out.append(c)
            }
        }
        return out.toString()
    }
}
```

`CasePattern.kt`:

```kotlin
package vn.projectb.suggest

import java.util.Locale

internal object CasePattern {
    /** Viết [word] theo hoa/thường của [source]: từ 2 chữ cái trở lên mà viết hoa hết thì viết hoa hết, chữ đầu hoa thì viết hoa chữ đầu. */
    fun apply(source: String, word: String): String {
        val letters = source.filter { it.isLetter() }
        return when {
            letters.length >= 2 && letters.all { it.isUpperCase() } -> word.uppercase(Locale.ROOT)
            source.firstOrNull()?.isUpperCase() == true -> word.replaceFirstChar { it.uppercaseChar() }
            else -> word
        }
    }
}
```

- [ ] **Step 5: Chạy test và biên dịch `:keyboard` với phụ thuộc mới**

Run: `GW :core:suggest:test :keyboard:compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`, 3 test PASS.

- [ ] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/settings.gradle.kts android/core/suggest android/keyboard/build.gradle.kts && git commit -m "build(suggest): thêm module gợi ý, khoá không dấu và giữ hoa thường" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 4: Định dạng từ điển nhị phân (`DictionaryWriter`, `Dictionary`)

**Files:**
- Create: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/DictionaryWriter.kt`
- Create: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/Dictionary.kt`
- Create: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/TopK.kt`
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/DictionaryTest.kt`

**Phụ thuộc:** Task 3. Song song được với Task 5, 8, 19.

Định dạng (big-endian, chuỗi ghi bằng `DataOutputStream.writeUTF`):

```
int  magic 0x50424443 ("PBDC")
short version = 1
float ln(số lần xuất hiện lớn nhất)              để dựng lại số lần gần đúng từ byte tần suất
int  n; n × (UTF từ, byte tần suất 1..255)       từ sắp tăng dần theo String.compareTo, id = vị trí
int  k; k × (UTF khoá không dấu, int id)         k = n, sắp theo khoá rồi tần suất giảm dần
int  m; (n + 1) × int vị trí bắt đầu             bigram của từ id nằm ở [start[id], start[id + 1])
m × (int id từ sau, byte điểm 1..255)            trong mỗi từ, sắp theo id từ sau để tìm nhị phân
```

Tần suất và điểm bigram là byte theo log: `1 + round(254 · ln(count) / ln(max))`. `max` của bigram chỉ tính trên các cặp được ghi (cặp có từ ngoài từ điển bị bỏ trước).

Khi nạp, mọi con số trong file được kiểm trước khi cấp mảng, sai thì ném `IOException` (IME chỉ bắt `IOException`): `n`, `k`, `m` không âm và không vượt số byte còn lại; `k == n`; `start[0] == 0`, `start` không giảm, `start[n] == m`; mọi id (khoá và bigram) nằm trong `[0, n)`. `load(InputStream)` đọc hết file vào bộ nhớ để biết độ dài.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.suggest

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DictionaryTest {
    private fun build(unigrams: Map<String, Long>, bigrams: Map<Pair<String, String>, Long>): Dictionary {
        val out = ByteArrayOutputStream()
        DictionaryWriter.write(unigrams, bigrams, out)
        return Dictionary.load(out.toByteArray())
    }

    private fun sample(): Dictionary = build(
        mapOf("không" to 1000L, "khống" to 20L, "khóc" to 50L, "là" to 900L, "có" to 800L, "người" to 700L, "ta" to 10L),
        mapOf(("không" to "có") to 300L, ("không" to "là") to 30L, ("là" to "người") to 100L, ("x" to "có") to 5L),
    )

    @Test
    fun roundTripsWordsAndFrequencies() {
        val dict = sample()
        assertEquals(7, dict.size)
        val id = dict.idOf("không")
        assertEquals("không", dict.word(id))
        assertEquals(255, dict.frequency(id))
        assertTrue(dict.frequency(dict.idOf("ta")) < dict.frequency(dict.idOf("khóc")))
        assertEquals(-1, dict.idOf("khongg"))
        assertEquals(1000.0, dict.approxCount(id), 1.0)
    }

    @Test
    fun exactPrefixOrderedByFrequency() {
        val dict = sample()
        assertEquals(listOf("không", "khóc", "khống"), dict.completions("kh", 5).map(dict::word))
        assertEquals(listOf("không"), dict.completions("kh", 1).map(dict::word))
        assertEquals(emptyList(), dict.completions("z", 5))
    }

    @Test
    fun tonelessPrefixRestoresAccents() {
        val dict = sample()
        assertEquals(listOf("không", "khống"), dict.tonelessMatches("khong", 5).map(dict::word))
        assertEquals(listOf("không", "khóc", "khống"), dict.tonelessMatches("kho", 5).map(dict::word))
        assertEquals(listOf("người"), dict.tonelessMatches("nguoi", 5).map(dict::word))
    }

    @Test
    fun strippedPrefixKeepsVowelMarks() {
        val dict = build(mapOf("được" to 900L, "đường" to 500L, "đuổi" to 300L, "dương" to 200L, "đưa" to 100L), emptyMap())
        assertEquals(listOf("được", "đường"), dict.strippedMatches("đươ", 5).map(dict::word))
        assertEquals(listOf("được"), dict.strippedMatches("đươc", 5).map(dict::word))
        assertEquals(listOf("dương"), dict.strippedMatches("dươ", 5).map(dict::word))
    }

    @Test
    fun keepTiesKeepsEveryCandidateAtTheCutoff() {
        val dict = build(mapOf("ta" to 50L, "tb" to 50L, "tc" to 50L, "td" to 100L), emptyMap())
        assertEquals(listOf("td", "ta"), dict.completions("t", 2).map(dict::word))
        assertEquals(listOf("td", "ta", "tb", "tc"), dict.completions("t", 2, keepTies = true).map(dict::word))
        assertEquals(4, dict.tonelessMatches("t", 2, keepTies = true).size)
    }

    @Test
    fun exposesKeysAndBigramRows() {
        val dict = sample()
        assertEquals("khong", dict.keyOf(dict.idOf("không")))
        val row = ArrayList<String>()
        dict.forEachNext(dict.idOf("không")) { id, _ -> row += dict.word(id) }
        assertEquals(setOf("có", "là"), row.toSet())
        dict.forEachNext(-1) { _, _ -> error("không được gọi") }
        assertEquals(setOf("không", "khống"), dict.idsWithKey("khong").map(dict::word).toSet())
    }

    @Test
    fun bigramsDropUnknownWordsAndRankByScore() {
        val dict = sample()
        val khong = dict.idOf("không")
        assertEquals(listOf("có", "là"), dict.nextWords(khong, 5).map { dict.word(it.first) })
        assertTrue(dict.bigramScore(khong, dict.idOf("có")) > dict.bigramScore(khong, dict.idOf("là")))
        assertEquals(0, dict.bigramScore(khong, dict.idOf("ta")))
        assertEquals(emptyList(), dict.nextWords(dict.idOf("ta"), 5))
    }

    @Test
    fun alphabetCoversAllLetters() {
        val dict = sample()
        assertTrue('ố' in dict.alphabet)
        assertTrue('g' in dict.alphabet)
    }

    @Test
    fun rejectsForeignFiles() {
        assertFailsWith<IOException> { Dictionary.load(byteArrayOf(1, 2, 3, 4, 0, 1)) }
        assertFailsWith<IOException> { Dictionary.load(ByteArray(0)) }
    }

    @Test
    fun exactTonelessKey() {
        val dict = sample()
        assertTrue(dict.hasTonelessKey("khong"))
        assertTrue(dict.hasTonelessKey("nguoi"))
        assertFalse(dict.hasTonelessKey("kho"))
        assertFalse(dict.hasTonelessKey("zz"))
    }

    @Test
    fun bigramScaleUsesKeptPairsOnly() {
        // Cặp bị bỏ (từ "x" không có trong từ điển) không được kéo điểm của các cặp còn lại xuống.
        val dict = build(mapOf("a" to 10L, "b" to 10L), mapOf(("a" to "b") to 50L, ("x" to "b") to 1_000_000L))
        assertEquals(255, dict.bigramScore(dict.idOf("a"), dict.idOf("b")))
    }

    @Test
    fun missingWordIdsAndNegativeLimitsAreHarmless() {
        val dict = sample()
        assertEquals(0, dict.bigramScore(-1, 0))
        assertEquals(0, dict.bigramScore(dict.size, 0))
        assertEquals(emptyList(), dict.nextWords(-1, 5))
        assertEquals(emptyList(), dict.completions("kh", -1))
        assertEquals(emptyList(), dict.tonelessMatches("kh", -1))
        assertEquals(emptyList(), TopK(-1).ids())
    }

    /** File `.dict` hai từ "a", "b" với cặp a → b, mỗi phần thay được để giả file hỏng. */
    private fun raw(
        n: Int = 2,
        words: List<String> = listOf("a", "b"),
        k: Int = 2,
        keyIds: List<Int> = listOf(0, 1),
        m: Int = 1,
        start: List<Int> = listOf(0, 1, 1),
        next: List<Int> = listOf(1),
    ): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeInt(DictionaryWriter.MAGIC)
            writeShort(DictionaryWriter.VERSION)
            writeFloat(1f)
            writeInt(n)
            words.forEach {
                writeUTF(it)
                writeByte(1)
            }
            writeInt(k)
            keyIds.forEachIndexed { i, id ->
                writeUTF(words.getOrElse(i) { "a" })
                writeInt(id)
            }
            writeInt(m)
            start.forEach(::writeInt)
            next.forEach {
                writeInt(it)
                writeByte(1)
            }
            flush()
        }
        return out.toByteArray()
    }

    @Test
    fun handBuiltFileLoads() {
        val dict = Dictionary.load(raw())
        assertEquals(listOf(1 to 1), dict.nextWords(0, 5))
        assertEquals(listOf(0), dict.tonelessMatches("a", 5))
    }

    @Test
    fun rejectsImpossibleCounts() {
        assertFailsWith<IOException> { Dictionary.load(raw(n = -1)) }
        assertFailsWith<IOException> { Dictionary.load(raw(n = Int.MAX_VALUE)) }
        assertFailsWith<IOException> { Dictionary.load(raw(n = 50_000_000)) }
        assertFailsWith<IOException> { Dictionary.load(raw(k = -1)) }
        assertFailsWith<IOException> { Dictionary.load(raw(k = Int.MAX_VALUE)) }
        assertFailsWith<IOException> { Dictionary.load(raw(m = -1)) }
        assertFailsWith<IOException> { Dictionary.load(raw(m = Int.MAX_VALUE)) }
        assertFailsWith<IOException> { Dictionary.load(raw(m = 50_000_000)) }
    }

    @Test
    fun rejectsKeyCountDifferentFromWordCount() {
        assertFailsWith<IOException> { Dictionary.load(raw(k = 1, keyIds = listOf(0))) }
    }

    @Test
    fun rejectsBadBigramOffsets() {
        assertFailsWith<IOException> { Dictionary.load(raw(start = listOf(1, 1, 1))) }
        assertFailsWith<IOException> { Dictionary.load(raw(m = 2, start = listOf(0, 3, 2), next = listOf(1, 0))) }
        assertFailsWith<IOException> { Dictionary.load(raw(start = listOf(0, 1, 0))) }
        assertFailsWith<IOException> { Dictionary.load(raw(start = listOf(0, 0, 0))) }
    }

    @Test
    fun rejectsIdsOutOfRange() {
        assertFailsWith<IOException> { Dictionary.load(raw(keyIds = listOf(0, 2))) }
        assertFailsWith<IOException> { Dictionary.load(raw(keyIds = listOf(-1, 1))) }
        assertFailsWith<IOException> { Dictionary.load(raw(next = listOf(2))) }
        assertFailsWith<IOException> { Dictionary.load(raw(next = listOf(-1))) }
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:suggest:test`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'DictionaryWriter'`.

- [ ] **Step 3: `TopK.kt`**

```kotlin
package vn.projectb.suggest

/** Giữ [limit] phần tử điểm cao nhất, cùng điểm thì giữ thứ tự đưa vào. k chỉ vài chục nên chèn tuyến tính nhanh hơn heap. */
internal class TopK(limit: Int) {
    // Giới hạn âm coi như 0 (không lấy gì) thay vì ném lỗi cấp mảng giữa lúc gõ.
    private val k = limit.coerceAtLeast(0)
    private val topIds = IntArray(k)
    private val topScores = IntArray(k)
    private var size = 0

    fun offer(id: Int, score: Int) {
        if (k == 0 || (size == k && score <= topScores[size - 1])) return
        var i = if (size < k) size++ else k - 1
        while (i > 0 && topScores[i - 1] < score) {
            topIds[i] = topIds[i - 1]
            topScores[i] = topScores[i - 1]
            i--
        }
        topIds[i] = id
        topScores[i] = score
    }

    fun ids(): List<Int> = List(size) { topIds[it] }

    fun entries(): List<Pair<Int, Int>> = List(size) { topIds[it] to topScores[it] }
}
```

- [ ] **Step 4: `DictionaryWriter.kt`**

```kotlin
package vn.projectb.suggest

import java.io.DataOutputStream
import java.io.OutputStream
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/** Ghi từ điển `.dict` (định dạng mô tả ở kế hoạch M2a, Task 4). Không đóng [out]. */
object DictionaryWriter {
    internal const val MAGIC = 0x50424443
    internal const val VERSION = 1

    /** Bigram có từ không nằm trong [unigrams] bị bỏ. */
    fun write(unigrams: Map<String, Long>, bigrams: Map<Pair<String, String>, Long>, out: OutputStream) {
        val words = unigrams.keys.sorted()
        val ids = HashMap<String, Int>(words.size * 2)
        words.forEachIndexed { i, w -> ids[w] = i }
        val maxCount = unigrams.values.maxOrNull() ?: 1L
        val freqs = IntArray(words.size) { LogScale.toByte(unigrams.getValue(words[it]), maxCount) }
        val keys = Array(words.size) { Toneless.key(words[it]) }
        val byKey = words.indices.sortedWith(compareBy<Int> { keys[it] }.thenByDescending { freqs[it] })
        val grouped = Array(words.size) { mutableListOf<Pair<Int, Long>>() }
        for ((pair, count) in bigrams) {
            val prev = ids[pair.first] ?: continue
            val next = ids[pair.second] ?: continue
            grouped[prev] += next to count
        }
        // Thang điểm tính trên các cặp được giữ: cặp bị bỏ không được kéo điểm của cặp còn lại xuống.
        val maxBigram = grouped.maxOfOrNull { list -> list.maxOfOrNull { it.second } ?: 1L } ?: 1L

        val data = DataOutputStream(out.buffered())
        data.writeInt(MAGIC)
        data.writeShort(VERSION)
        data.writeFloat(ln(maxCount.toDouble()).toFloat())
        data.writeInt(words.size)
        words.forEachIndexed { i, w ->
            data.writeUTF(w)
            data.writeByte(freqs[i])
        }
        data.writeInt(byKey.size)
        for (id in byKey) {
            data.writeUTF(keys[id])
            data.writeInt(id)
        }
        data.writeInt(grouped.sumOf { it.size })
        var offset = 0
        for (list in grouped) {
            data.writeInt(offset)
            offset += list.size
        }
        data.writeInt(offset)
        for (list in grouped) {
            for ((next, count) in list.sortedBy { it.first }) {
                data.writeInt(next)
                data.writeByte(LogScale.toByte(count, maxBigram))
            }
        }
        data.flush()
    }
}

/** Đếm theo log nén vào 1..255: một byte vẫn giữ được thứ bậc của cả từ hiếm lẫn từ rất phổ biến. */
internal object LogScale {
    fun toByte(count: Long, max: Long): Int {
        if (count <= 1 || max <= 1) return 1
        return (1 + 254 * ln(count.toDouble()) / ln(max.toDouble())).roundToInt().coerceIn(1, 255)
    }

    fun toCount(byte: Int, lnMax: Double): Double = exp((byte - 1) / 254.0 * lnMax)
}
```

- [ ] **Step 5: `Dictionary.kt`**

```kotlin
package vn.projectb.suggest

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream

/** Từ điển chỉ đọc, nạp hết vào mảng. Đọc từ nhiều luồng được vì không đổi sau khi nạp. */
class Dictionary private constructor(
    private val words: Array<String>,
    private val freqs: ByteArray,
    private val keys: Array<String>,
    private val keyIds: IntArray,
    private val bigramStart: IntArray,
    private val bigramNext: IntArray,
    private val bigramScores: ByteArray,
    private val lnMaxCount: Double,
) {
    val size: Int get() = words.size

    /** Mọi ký tự có trong từ điển: bảng chữ để sinh ứng viên sửa lỗi gõ (tiếng Việt cần cả chữ có dấu). */
    val alphabet: CharArray by lazy { words.flatMapTo(sortedSetOf()) { it.asIterable() }.toCharArray() }

    fun word(id: Int): String = words[id]

    /** 1..255 theo log của số lần xuất hiện. */
    fun frequency(id: Int): Int = freqs[id].toInt() and 0xFF

    /** Số lần xuất hiện gần đúng trong kho văn bản, dựng lại từ byte tần suất. */
    fun approxCount(id: Int): Double = LogScale.toCount(frequency(id), lnMaxCount)

    fun idOf(word: String): Int {
        val i = words.binarySearch(word)
        return if (i >= 0) i else -1
    }

    /** Id các từ bắt đầu đúng bằng [prefix] (có dấu), tần suất giảm dần. */
    fun completions(prefix: String, limit: Int): List<Int> {
        val top = TopK(limit)
        var i = lowerBound(words, prefix)
        while (i < words.size && words[i].startsWith(prefix)) {
            top.offer(i, frequency(i))
            i++
        }
        return top.ids()
    }

    /** Id các từ có khoá không dấu bắt đầu bằng [prefix] (khong → không, khống), tần suất giảm dần. */
    fun tonelessMatches(prefix: String, limit: Int): List<Int> {
        val top = TopK(limit)
        var i = lowerBound(keys, prefix)
        while (i < keys.size && keys[i].startsWith(prefix)) {
            val id = keyIds[i]
            top.offer(id, frequency(id))
            i++
        }
        return top.ids()
    }

    /** Đúng nếu có từ mà khoá không dấu đúng bằng [key] (hoc → học). */
    fun hasTonelessKey(key: String): Boolean {
        val i = lowerBound(keys, key)
        return i < keys.size && keys[i] == key
    }

    /** Điểm 1..255 của cặp ([prevId], [nextId]); 0 nếu không có hoặc [prevId] không phải id trong từ điển. */
    fun bigramScore(prevId: Int, nextId: Int): Int {
        if (prevId !in words.indices) return 0
        val i = bigramNext.binarySearch(nextId, bigramStart[prevId], bigramStart[prevId + 1])
        return if (i >= 0) bigramScores[i].toInt() and 0xFF else 0
    }

    /** (id từ sau, điểm) của những từ hay đi sau [prevId] nhất; rỗng nếu [prevId] không phải id trong từ điển. */
    fun nextWords(prevId: Int, limit: Int): List<Pair<Int, Int>> {
        if (prevId !in words.indices) return emptyList()
        val top = TopK(limit)
        for (i in bigramStart[prevId] until bigramStart[prevId + 1]) top.offer(bigramNext[i], bigramScores[i].toInt() and 0xFF)
        return top.entries()
    }

    companion object {
        /** Không đóng [input]. Đọc hết vào bộ nhớ để biết độ dài file trước khi tin các con số trong đó. */
        fun load(input: InputStream): Dictionary = load(input.readBytes())

        /**
         * Ném [IOException] nếu không phải file `.dict`, file bị cắt, hoặc số liệu trong file sai. Mọi số đếm, vị trí
         * và id đều được kiểm trước khi cấp mảng: IME chỉ bắt [IOException], file hỏng không được làm sập bàn phím
         * (cấp mảng âm, hết bộ nhớ) hay để lại id sai gây lỗi lúc tra.
         */
        fun load(bytes: ByteArray): Dictionary {
            val stream = ByteArrayInputStream(bytes)
            val data = DataInputStream(stream)
            if (data.readInt() != DictionaryWriter.MAGIC) throw IOException("Không phải file từ điển ProjectB")
            val version = data.readShort().toInt()
            if (version != DictionaryWriter.VERSION) throw IOException("Không hỗ trợ từ điển phiên bản $version")
            val lnMax = data.readFloat().toDouble()
            val n = data.readInt()
            checkCount("n", n, stream.available(), WORD_MIN_BYTES)
            val words = Array(n) { "" }
            val freqs = ByteArray(n)
            for (i in 0 until n) {
                words[i] = data.readUTF()
                freqs[i] = data.readByte()
            }
            val k = data.readInt()
            if (k != n) throw IOException("Số khoá không dấu ($k) khác số từ ($n)")
            checkCount("k", k, stream.available(), KEY_MIN_BYTES)
            val keys = Array(k) { "" }
            val keyIds = IntArray(k)
            for (i in 0 until k) {
                keys[i] = data.readUTF()
                keyIds[i] = checkId(data.readInt(), n)
            }
            val m = data.readInt()
            if (m < 0) throw IOException("Số bigram âm: $m")
            // Còn (n + 1) vị trí bắt đầu, mỗi cái 4 byte, rồi m bigram.
            val afterStarts = stream.available() - 4L * (n + 1L)
            if (afterStarts < 0 || m > afterStarts / BIGRAM_BYTES) throw IOException("Số bigram $m vượt quá độ dài file")
            val start = IntArray(n + 1) { data.readInt() }
            if (start[0] != 0 || start[n] != m) throw IOException("Vị trí bigram phải bắt đầu ở 0 và kết thúc ở $m")
            for (i in 1..n) if (start[i] < start[i - 1]) throw IOException("Vị trí bigram giảm ở id $i")
            val next = IntArray(m)
            val scores = ByteArray(m)
            for (i in 0 until m) {
                next[i] = checkId(data.readInt(), n)
                scores[i] = data.readByte()
            }
            return Dictionary(words, freqs, keys, keyIds, start, next, scores, lnMax)
        }

        // Mỗi mục ít nhất: từ = 2 byte độ dài UTF + 1 byte tần suất; khoá = 2 byte độ dài + 4 byte id; bigram = 4 + 1.
        private const val WORD_MIN_BYTES = 3
        private const val KEY_MIN_BYTES = 6
        private const val BIGRAM_BYTES = 5

        private fun checkCount(name: String, count: Int, remaining: Int, minBytes: Int) {
            if (count < 0 || count > remaining / minBytes) throw IOException("Số mục $name = $count không khớp độ dài file")
        }

        private fun checkId(id: Int, n: Int): Int {
            if (id !in 0 until n) throw IOException("Id $id nằm ngoài [0, $n)")
            return id
        }

        private fun lowerBound(sorted: Array<String>, key: String): Int {
            var low = 0
            var high = sorted.size
            while (low < high) {
                val mid = (low + high) ushr 1
                if (sorted[mid] < key) low = mid + 1 else high = mid
            }
            return low
        }
    }
}
```

- [ ] **Step 6: Chạy test, xác nhận pass**

Run: `GW :core:suggest:test`
Expected: PASS (14 test mới trong `DictionaryTest`).

- [ ] **Step 7: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/suggest && git commit -m "feat(suggest): định dạng từ điển nhị phân, tra tiền tố có dấu, không dấu và bigram" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 5: Dữ liệu học từ người dùng (`UserStore`)

**Files:**
- Create: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/UserStore.kt`
- Create: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/InMemoryUserStore.kt`
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/InMemoryUserStoreTest.kt`

**Phụ thuộc:** Task 3. Song song được với Task 4, 8, 19.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InMemoryUserStoreTest {
    @Test
    fun recordCountsWordsAndPairsCaseInsensitively() {
        val store = InMemoryUserStore()
        store.record(null, "Xin")
        store.record("xin", "chào")
        store.record("Xin", "Chào")
        assertEquals(1, store.unigramCount("xin"))
        assertEquals(2, store.unigramCount("CHÀO"))
        assertEquals(2, store.bigramCount("xin", "chào"))
        assertEquals(listOf("chào"), store.nextWords("xin", 3))
    }

    @Test
    fun pairIsPredictedOnlyAfterTwoUses() {
        val store = InMemoryUserStore()
        store.record("xin", "chàoo")
        assertEquals(emptyList(), store.nextWords("xin", 3))
        store.record("xin", "chàoo")
        assertEquals(listOf("chàoo"), store.nextWords("xin", 3))
    }

    @Test
    fun decomposedInputIsTheSameWord() {
        val store = InMemoryUserStore()
        store.record("việt", "Nam")
        store.record("việt", "nam")
        assertEquals(2, store.unigramCount("Nam"))
        assertEquals(2, store.bigramCount("Việt", "nam"))
        store.addPersonal("Phở")
        assertTrue(store.isKnown("phở"))
    }

    @Test
    fun wordBecomesKnownAfterTwoUses() {
        val store = InMemoryUserStore()
        store.record(null, "zalo")
        assertFalse(store.isKnown("zalo"))
        assertEquals(emptyList(), store.completions("za", 3))
        store.record(null, "zalo")
        assertTrue(store.isKnown("zalo"))
        assertEquals(listOf("zalo"), store.completions("za", 3))
    }

    @Test
    fun personalWordsAreKnownImmediately() {
        val store = InMemoryUserStore()
        store.addPersonal("ProjectB")
        assertTrue(store.isKnown("projectb"))
        assertEquals(listOf("projectb"), store.completions("proj", 3))
    }

    @Test
    fun removedWordIsBlockedEverywhere() {
        val store = InMemoryUserStore()
        repeat(3) { store.record("ăn", "cơm") }
        store.removeWord("cơm")
        assertEquals(0, store.unigramCount("cơm"))
        assertTrue(store.isBlocked("cơm"))
        assertEquals(emptyList(), store.nextWords("ăn", 3))
        store.addPersonal("cơm")
        assertFalse(store.isBlocked("cơm"))
    }

    @Test
    fun loadAndClear() {
        val store = InMemoryUserStore()
        store.load(
            UserSnapshot(
                unigrams = mapOf("phở" to 5),
                bigrams = mapOf(("ăn" to "phở") to 4),
                personal = setOf("Grab"),
                blocked = setOf("xyz"),
            ),
        )
        assertEquals(5, store.unigramCount("phở"))
        assertEquals(4, store.bigramCount("ăn", "phở"))
        assertTrue(store.isKnown("grab"))
        assertTrue(store.isBlocked("xyz"))
        store.clearLearned()
        assertEquals(0, store.unigramCount("phở"))
        assertFalse(store.isKnown("grab"))
        assertFalse(store.isBlocked("xyz"))
    }

    @Test
    fun learnedWordsUseTheDictionaryToneStyle() {
        val store = InMemoryUserStore()
        store.record(null, "hoà")
        store.record(null, "hòa")
        assertEquals(2, store.unigramCount("hòa"))
        assertEquals(2, store.unigramCount("hoà"))
        assertEquals(listOf("hòa"), store.completions("hò", 5))
        repeat(2) { store.record(null, "hoàn") }
        // Tiền tố kiểu mới "hoà" vẫn là phần đầu của "hoàn".
        assertTrue("hoàn" in store.completions("hoà", 5))
    }

    @Test
    fun snapshotMergesBothToneStyles() {
        val store = InMemoryUserStore()
        store.load(UserSnapshot(unigrams = mapOf("hoà" to 2, "hòa" to 3), bigrams = mapOf(("hoà" to "bình") to 1, ("hòa" to "bình") to 2)))
        assertEquals(5, store.unigramCount("hòa"))
        assertEquals(3, store.bigramCount("hoà", "bình"))
    }

    @Test
    fun curlyApostropheIsStoredAsStraight() {
        val store = InMemoryUserStore()
        store.record(null, "don\u2019t")
        store.record("don't", "know")
        assertEquals(1, store.unigramCount("don't"))
        assertEquals(1, store.bigramCount("don\u02BCt", "know"))
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:suggest:test`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'InMemoryUserStore'`.

- [ ] **Step 3: `UserStore.kt`**

```kotlin
package vn.projectb.suggest

import java.text.Normalizer
import java.util.Locale
import vn.projectb.vietnamese.VietnameseText

/** Dữ liệu học từ người dùng. Từ được đưa về dạng [normalize] trước khi lưu và tra. Chỉ gọi từ luồng chính của IME. */
interface UserStore {
    fun unigramCount(word: String): Int

    fun bigramCount(prev: String, word: String): Int

    /** Từ người dùng đã gõ sau [prev] ít nhất [LEARNED_MIN] lần, nhiều trước. */
    fun nextWords(prev: String, limit: Int): List<String>

    /** Từ cá nhân và từ đã gõ ít nhất [LEARNED_MIN] lần, bắt đầu bằng [prefix], nhiều trước. */
    fun completions(prefix: String, limit: Int): List<String>

    /** Từ cá nhân hoặc đã gõ ít nhất [LEARNED_MIN] lần: không bao giờ bị tự sửa. */
    fun isKnown(word: String): Boolean

    fun isBlocked(word: String): Boolean

    /**
     * Như [unigramCount] nhưng [word] đã ở dạng [normalize] (từ trong từ điển): bỏ bước chuẩn hoá, vì mỗi phím gợi ý
     * tra hàng trăm từ. Kho tự chuẩn hoá khi lưu nên ghi đè được để tra thẳng.
     */
    fun unigramCountNormalized(word: String): Int = unigramCount(word)

    /** Như [isBlocked] với [word] đã ở dạng [normalize]. */
    fun isBlockedNormalized(word: String): Boolean = isBlocked(word)

    /**
     * Số lần gõ mỗi từ sau [prev] (cả hai đã ở dạng [normalize], chưa lọc [LEARNED_MIN]), để gợi ý tra một hàng thay vì
     * mỗi ứng viên một lần. Chỉ đọc, chỉ dùng trong lần gọi hiện tại. Null nếu kho không trả được cả hàng: khi đó dùng
     * [bigramCount].
     */
    fun bigramRowNormalized(prev: String): Map<String, Int>? = null

    /**
     * Tăng mỗi lần dữ liệu học đổi (ghi, xoá, chặn, nạp). Gợi ý dựa vào đây để biết kết quả đã tính còn đúng không;
     * null nếu kho không đếm được, khi đó không dùng lại kết quả nào.
     */
    val revision: Long? get() = null

    fun record(prev: String?, word: String)

    fun addPersonal(word: String)

    /** Bỏ từ khỏi dữ liệu học và không gợi ý nó nữa. */
    fun removeWord(word: String)

    /** Xoá mọi thứ đã học: đếm từ, cặp từ, từ cá nhân, từ bị chặn. Gõ tắt không thuộc dữ liệu học. */
    fun clearLearned()

    companion object {
        // Gõ một lần có thể là lỗi gõ; từ lần thứ hai mới coi là từ của người dùng.
        const val LEARNED_MIN = 2

        /**
         * NFC, chữ thường, dấu nháy thẳng, dấu đặt kiểu cũ như từ điển (hoà → hòa): chữ dán vào ở dạng tách dấu (NFD) hay gõ theo kiểu
         * đặt dấu khác vẫn là cùng một từ, nên đổi cài đặt kiểu dấu không làm mất từ đã học.
         */
        fun normalize(word: String): String = VietnameseText.withToneStyle(normalizePrefix(word), newStyle = false)

        /** Như [normalize] nhưng giữ chỗ đặt dấu: phần đầu "hoà" (kiểu mới) của "hoàn" không được thành "hòa". */
        fun normalizePrefix(prefix: String): String =
            Apostrophes.normalize(Normalizer.normalize(prefix, Normalizer.Form.NFC)).lowercase(Locale.ROOT)
    }
}

data class UserSnapshot(
    val unigrams: Map<String, Int> = emptyMap(),
    val bigrams: Map<Pair<String, String>, Int> = emptyMap(),
    val personal: Set<String> = emptySet(),
    val blocked: Set<String> = emptySet(),
)
```

- [ ] **Step 4: `InMemoryUserStore.kt`**

```kotlin
package vn.projectb.suggest

import java.util.TreeMap
import java.util.TreeSet

class InMemoryUserStore : UserStore {
    private val unigrams = TreeMap<String, Int>()
    private val bigrams = HashMap<String, HashMap<String, Int>>()
    private val personal = TreeSet<String>()
    private val blocked = HashSet<String>()
    private var changes = 0L

    override val revision: Long get() = changes

    fun load(snapshot: UserSnapshot) {
        clearLearned()
        // Dữ liệu ghi trước khi chuẩn hoá kiểu dấu có thể có cả hoà lẫn hòa: cộng lại thành một từ.
        snapshot.unigrams.forEach { (word, count) -> unigrams.merge(norm(word), count, Int::plus) }
        snapshot.bigrams.forEach { (pair, count) ->
            bigrams.getOrPut(norm(pair.first)) { HashMap() }.merge(norm(pair.second), count, Int::plus)
        }
        snapshot.personal.mapTo(personal, ::norm)
        snapshot.blocked.mapTo(blocked, ::norm)
    }

    override fun unigramCount(word: String): Int = unigrams[norm(word)] ?: 0

    override fun bigramCount(prev: String, word: String): Int = bigrams[norm(prev)]?.get(norm(word)) ?: 0

    override fun nextWords(prev: String, limit: Int): List<String> =
        bigrams[norm(prev)].orEmpty().entries
            // Cặp gõ một lần có thể là lỗi gõ, như với từ đơn (LEARNED_MIN).
            .filter { it.value >= UserStore.LEARNED_MIN && it.key !in blocked }
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }

    override fun completions(prefix: String, limit: Int): List<String> {
        val start = UserStore.normalizePrefix(prefix)
        if (start.isEmpty()) return emptyList()
        val end = start + Char.MAX_VALUE
        val learned = unigrams.subMap(start, end).filterValues { it >= UserStore.LEARNED_MIN }.keys
        return (learned + personal.subSet(start, end))
            .filter { it !in blocked }
            .sortedByDescending { unigrams[it] ?: 0 }
            .take(limit)
    }

    override fun isKnown(word: String): Boolean {
        val w = norm(word)
        return w in personal || (unigrams[w] ?: 0) >= UserStore.LEARNED_MIN
    }

    override fun isBlocked(word: String): Boolean = norm(word) in blocked

    override fun unigramCountNormalized(word: String): Int = unigrams[word] ?: 0

    override fun isBlockedNormalized(word: String): Boolean = word in blocked

    override fun bigramRowNormalized(prev: String): Map<String, Int> = bigrams[prev] ?: emptyMap()

    override fun record(prev: String?, word: String) {
        changes++
        val w = norm(word)
        unigrams.merge(w, 1, Int::plus)
        if (prev != null) bigrams.getOrPut(norm(prev)) { HashMap() }.merge(w, 1, Int::plus)
    }

    override fun addPersonal(word: String) {
        changes++
        val w = norm(word)
        personal += w
        blocked -= w
    }

    override fun removeWord(word: String) {
        changes++
        val w = norm(word)
        personal -= w
        unigrams.remove(w)
        bigrams.remove(w)
        bigrams.values.forEach { it.remove(w) }
        blocked += w
    }

    override fun clearLearned() {
        changes++
        unigrams.clear()
        bigrams.clear()
        personal.clear()
        blocked.clear()
    }

    private fun norm(word: String) = UserStore.normalize(word)
}
```

- [ ] **Step 5: Chạy test, xác nhận pass**

Run: `GW :core:suggest:test`
Expected: PASS (7 test mới trong `InMemoryUserStoreTest`).

- [ ] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/suggest && git commit -m "feat(suggest): interface dữ liệu học từ người dùng và bản trong bộ nhớ" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 6: Gợi ý và đoán từ tiếp theo (`Suggester`)

**Files:**
- Create: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/Suggester.kt`
- Create: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/TestDictionaries.kt`
- Modify: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/Toneless.kt` (`stripTones`, `toneOf`)
- Modify: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/Dictionary.kt` (`strippedMatches`, `keepTies`, `keyOf`, `idsWithKey`, `forEachNext`, `scaledFrequency`)
- Modify: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/VietnameseText.kt` (`withToneStyle`, `isSyllable` loại dấu đặt sai chỗ)
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/SuggesterTest.kt`
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/DictionaryTest.kt`, `TonelessTest.kt`, `android/core/vietnamese/src/test/kotlin/vn/projectb/vietnamese/VietnameseTextTest.kt` (thêm test)

**Phụ thuộc:** Task 4, 5. Song song được với Task 9, 11.

Điểm của một ứng viên từ từ điển: `tần_suất/255 + 1.5 · bigram/255 + 0.3 · ln(1 + số lần người dùng gõ) + 0.6 · ln(1 + số lần người dùng gõ sau từ trước)`, cộng 0.2 nếu trùng đúng chữ đang gõ. Từ chỉ có trong dữ liệu người dùng: `0.4 + phần người dùng`. Đoán từ tiếp theo: `1.5 · bigram/255 + 0.25 · tần_suất/255 + phần người dùng`.

Lấy ứng viên (sửa sau lần soát trên từ điển thật):

- Khớp tiền tố có dấu; chữ gõ chưa có dấu nào thì khớp theo khoá không dấu (`khong` → `không`); chữ gõ có dấu phụ (ơ, ư, â, ê, ô, ă, đ) mà chưa có dấu thanh thì khớp theo dạng đã bỏ dấu thanh (`đươ` → `được`, `đường`, vì Telex/VNI gõ dấu thanh sau cùng).
- Mỗi nguồn lấy 8 từ tần suất cao nhất, **giữ cả các từ đồng hạng ở chỗ cắt** (tối đa 32) để chỗ cắt không chọn theo thứ tự chữ cái trước khi cộng bigram và dữ liệu học.
- Có từ trước thì xét thêm **cả hàng bigram** của từ trước: từ sau nào khớp chữ đang gõ (có dấu, không dấu hoặc bỏ dấu thanh) đều vào danh sách, dù hiếm hơn 8 từ kia (`chúng t` → `tôi`, `bóng d` → `đá`).
- Từ điển lưu một kiểu đặt dấu (kiểu cũ: `hòa`, `khỏe`, `thủy`, xem Task 9). `Suggester.newToneStyle` (mặc định `false`, như `KeyboardSettings.newToneStyle`) viết lại gợi ý theo kiểu mới (`hoà`, `khoẻ`, `thuỷ`). Chữ gõ và dữ liệu người dùng được đưa về kiểu cũ để tra, tra cả chữ gõ nguyên văn (gõ kiểu mới `hoà` vẫn ra `hoàn`). Dữ liệu học tra theo kiểu của người dùng.
- Chữ gõ không dấu trùng một từ (`cam`) không được cộng 0.2 nếu có từ cùng khoá không dấu phổ biến gấp 2 lần trở lên (`cảm`); chữ gõ vẫn luôn có ô riêng.

- [ ] **Step 1: `TestDictionaries.kt` (dựng từ điển nhỏ cho test)**

```kotlin
package vn.projectb.suggest

import java.io.ByteArrayOutputStream

internal fun dictOf(unigrams: Map<String, Long>, bigrams: Map<Pair<String, String>, Long> = emptyMap()): Dictionary {
    val out = ByteArrayOutputStream()
    DictionaryWriter.write(unigrams, bigrams, out)
    return Dictionary.load(out.toByteArray())
}
```

- [ ] **Step 2: Viết test**

```kotlin
package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SuggesterTest {
    private val vi = dictOf(
        mapOf(
            "không" to 5000L, "khống" to 40L, "khi" to 3000L, "khác" to 2000L, "có" to 4000L, "là" to 4500L,
            "lúc" to 4800L, "người" to 3500L, "ta" to 800L, "chào" to 600L, "bạn" to 1500L, "xin" to 700L,
        ),
        mapOf(
            ("không" to "có") to 900L, ("không" to "là") to 600L, ("xin" to "chào") to 500L,
            ("chào" to "bạn") to 300L, ("người" to "ta") to 400L,
        ),
    )
    private val en = dictOf(
        mapOf("the" to 9000L, "they" to 3000L, "then" to 2500L, "window" to 400L, "windows" to 300L, "win" to 200L, "winter" to 150L),
    )

    private fun suggester(user: UserStore = InMemoryUserStore()) = Suggester(user).apply {
        vietnamese = vi
        english = en
    }

    @Test
    fun accentFreeInputSuggestsAccentedWords() {
        val result = suggester().suggest(null, "khong", Language.VI)
        assertEquals(listOf("không", "khống", "khong"), result.map { it.text })
        assertEquals(SuggestionKind.TYPED, result.last().kind)
    }

    @Test
    fun completionsRankByFrequencyAndKeepTypedWord() {
        assertEquals(listOf("không", "khi", "kh"), suggester().suggest(null, "kh", Language.VI).map { it.text })
    }

    @Test
    fun bigramContextReordersCandidates() {
        val s = suggester()
        assertEquals("lúc", s.suggest(null, "l", Language.VI).first().text)
        // Sau "không", "là" (bigram mạnh) vượt "lúc" dù "lúc" phổ biến hơn.
        assertEquals("là", s.suggest("Không", "l", Language.VI).first().text)
    }

    @Test
    fun nextWordPredictionAfterSpace() {
        val result = suggester().suggest("không", "", Language.VI)
        assertEquals(listOf("có", "là"), result.map { it.text })
        assertTrue(result.all { it.kind == SuggestionKind.NEXT })
        assertEquals(emptyList(), suggester().suggest(null, "", Language.VI))
    }

    @Test
    fun userBigramsJoinPredictions() {
        val user = InMemoryUserStore()
        repeat(5) { user.record("không", "sao") }
        assertEquals("sao", suggester(user).suggest("không", "", Language.VI).first().text)
    }

    @Test
    fun learnedWordsBoostCompletions() {
        val user = InMemoryUserStore()
        repeat(20) { user.record(null, "khác") }
        assertEquals("khác", suggester(user).suggest(null, "kh", Language.VI).first().text)
    }

    @Test
    fun keepsCaseOfTypedWord() {
        assertEquals("Không", suggester().suggest(null, "Kh", Language.VI).first().text)
        assertEquals("KHÔNG", suggester().suggest(null, "KHONG", Language.VI).first().text)
    }

    @Test
    fun englishOnlyInEnglishModeOrForForeignWords() {
        val s = suggester()
        assertTrue(s.suggest(null, "win", Language.VI).none { it.text == "window" })
        val mixed = s.suggest(null, "win", Language.VI, includeEnglish = true).map { it.text }
        assertEquals(listOf("win", "window", "windows"), mixed)
        assertEquals(mixed, s.suggest(null, "win", Language.EN).map { it.text })
        assertTrue(s.suggest(null, "kh", Language.EN).none { it.text == "không" })
    }

    @Test
    fun blockedWordsAreNeverSuggested() {
        val user = InMemoryUserStore()
        user.removeWord("khi")
        assertTrue(suggester(user).suggest(null, "kh", Language.VI).none { it.text == "khi" })
    }

    @Test
    fun bigramSuccessorBeyondTheFrequencyCutIsKept() {
        // "tôi" hiếm hơn 8 từ bắt đầu bằng t khác, nhưng là từ hay đi sau "chúng" nhất.
        val common = listOf("trong", "thì", "theo", "tại", "từ", "thành", "tới", "trên").associateWith { 5000L }
        val dict = dictOf(common + mapOf("chúng" to 900L, "tôi" to 300L), mapOf(("chúng" to "tôi") to 200L))
        val s = Suggester().apply { vietnamese = dict }
        assertEquals("tôi", s.suggest("chúng", "t", Language.VI).first().text)
    }

    @Test
    fun vowelMarksWithoutToneStillMatch() {
        val dict = dictOf(mapOf("được" to 9000L, "đường" to 4000L, "đưa" to 3000L, "dương" to 2000L))
        val s = Suggester().apply { vietnamese = dict }
        assertEquals(listOf("được", "đường", "đươ"), s.suggest(null, "đươ", Language.VI).map { it.text })
        assertEquals("được", s.suggest(null, "đươc", Language.VI).first().text)
    }

    @Test
    fun suggestionsFollowTheUserToneStyle() {
        val dict = dictOf(mapOf("hòa" to 900L, "hoàn" to 800L, "khỏe" to 700L))
        val s = Suggester().apply { vietnamese = dict }
        assertEquals("hòa", s.suggest(null, "hoa", Language.VI).first().text)
        s.newToneStyle = true
        assertEquals(listOf("hoà", "hoàn", "hoa"), s.suggest(null, "hoa", Language.VI).map { it.text })
        // Gõ kiểu mới "hoà" vẫn khớp cả "hòa" (từ trọn vẹn) lẫn "hoàn" (đang gõ dở).
        assertEquals(listOf("hoà", "hoàn"), s.suggest(null, "hoà", Language.VI).map { it.text })
        assertEquals("khoẻ", s.suggest(null, "khoe", Language.VI).first().text)
    }

    @Test
    fun exactMatchBonusYieldsToFarMoreCommonAccentedWord() {
        val dict = dictOf(mapOf("cam" to 1500L, "cảm" to 6500L, "ban" to 7000L, "bạn" to 10000L))
        val s = Suggester().apply { vietnamese = dict }
        assertEquals(listOf("cảm", "cam"), s.suggest(null, "cam", Language.VI).map { it.text })
        assertEquals(listOf("ban", "bạn"), s.suggest(null, "ban", Language.VI).map { it.text })
    }

    @Test
    fun correctionsRankBelowRealCompletions() {
        val dict = dictOf(mapOf("for" to 60_000L, "work" to 4_700L, "world" to 4_000L, "or" to 30_000L))
        val s = Suggester().apply { english = dict }
        assertEquals(listOf("work", "world", "wor"), s.suggest(null, "wor", Language.EN).map { it.text })
    }

    @Test
    fun learnedWordsFollowTheToneStyleSetting() {
        val dict = dictOf(mapOf("hóa" to 900L, "học" to 800L, "hòa" to 10L))
        val user = InMemoryUserStore()
        repeat(30) { user.record(null, "hoà") }
        val s = Suggester(user).apply { vietnamese = dict }
        assertEquals("hòa", s.suggest(null, "ho", Language.VI).first().text)
        s.newToneStyle = true
        assertEquals("hoà", s.suggest(null, "ho", Language.VI).first().text)
    }

    @Test
    fun noDictionaryStillOffersTypedWord() {
        assertEquals(listOf(Suggestion("abc", SuggestionKind.TYPED, 0.0)), Suggester().suggest(null, "abc", Language.VI))
    }

    /** Đếm các lần tra phải chuẩn hoá chữ (chậm) và các lần tra từ đã học theo tiền tố. */
    private class CountingStore(private val inner: InMemoryUserStore = InMemoryUserStore()) : UserStore by inner {
        var normalizingLookups = 0
        var completionCalls = 0

        override fun unigramCount(word: String): Int = inner.unigramCount(word).also { normalizingLookups++ }

        override fun bigramCount(prev: String, word: String): Int = inner.bigramCount(prev, word).also { normalizingLookups++ }

        override fun isBlocked(word: String): Boolean = inner.isBlocked(word).also { normalizingLookups++ }

        override fun completions(prefix: String, limit: Int): List<String> = inner.completions(prefix, limit).also { completionCalls++ }
    }

    @Test
    fun dictionaryCandidatesSkipNormalizingLookups() {
        val store = CountingStore().apply { repeat(3) { record("xin", "chào") } }
        val s = suggester(store)
        assertEquals("chào", s.suggest("xin", "ch", Language.VI).first().text)
        s.suggest("không", "", Language.VI)
        s.suggest(null, "khôg", Language.VI)
        assertEquals(0, store.normalizingLookups)
    }

    @Test
    fun autocorrectReusesTheStripJustShown() {
        val store = CountingStore()
        val s = suggester(store)
        s.suggest("xin", "khôg", Language.VI)
        val calls = store.completionCalls
        assertEquals("không", s.autocorrect("xin", "khôg", Language.VI))
        assertEquals(calls, store.completionCalls)
        // Từ trước khác thì thanh gợi ý có thể khác: phải tính lại.
        assertEquals("không", s.autocorrect(null, "khôg", Language.VI))
        assertTrue(store.completionCalls > calls)
    }

    @Test
    fun blockingAWordAfterTheStripStopsItsAutocorrect() {
        val store = InMemoryUserStore()
        val s = suggester(store)
        s.suggest(null, "khôg", Language.VI)
        assertEquals("không", s.autocorrect(null, "khôg", Language.VI))
        s.suggest(null, "khôg", Language.VI)
        // Người dùng xoá "không" khỏi gợi ý sau khi thanh gợi ý đã tính, không tính lại trước dấu cách.
        store.removeWord("không")
        assertEquals(null, s.autocorrect(null, "khôg", Language.VI))
    }

    @Test
    fun stripShownWithEnglishIsNotReusedForAutocorrect() {
        val store = CountingStore()
        val s = suggester(store)
        s.suggest("xin", "khôg", Language.VI, includeEnglish = true)
        val calls = store.completionCalls
        assertEquals("không", s.autocorrect("xin", "khôg", Language.VI))
        // Tự sửa tính trên thanh gợi ý không có tiếng Anh, như khi thanh gợi ý bị ẩn.
        assertTrue(store.completionCalls > calls)
    }

    // Dấu nháy cong (bàn phím iOS, chữ dán vào) là cùng dấu nháy trong từ: cùng gợi ý, cùng tự sửa như dấu nháy thẳng.
    @Test
    fun curlyApostropheBehavesLikeStraight() {
        val s = Suggester().apply { english = dictOf(mapOf("don't" to 5000L, "done" to 3000L, "can't" to 90_000L)) }
        val straight = s.suggest(null, "don'", Language.EN).map { it.text }
        assertEquals("can't", s.autocorrect(null, "cann't", Language.EN))
        for (a in listOf("\u2019", "\u02BC", "\u2018", "\u201B", "\u00B4", "`")) {
            val typed = "don$a"
            assertEquals(straight.map { if (it == "don'") typed else it }, s.suggest(null, typed, Language.EN).map { it.text }, a)
            assertEquals("can't", s.autocorrect(null, "cann${a}t", Language.EN), a)
        }
    }
}
```

Thêm vào `DictionaryTest.kt`:

```kotlin
    @Test
    fun strippedPrefixKeepsVowelMarks() {
        val dict = build(mapOf("được" to 900L, "đường" to 500L, "đuổi" to 300L, "dương" to 200L, "đưa" to 100L), emptyMap())
        assertEquals(listOf("được", "đường"), dict.strippedMatches("đươ", 5).map(dict::word))
        assertEquals(listOf("được"), dict.strippedMatches("đươc", 5).map(dict::word))
        assertEquals(listOf("dương"), dict.strippedMatches("dươ", 5).map(dict::word))
    }

    @Test
    fun keepTiesKeepsEveryCandidateAtTheCutoff() {
        val dict = build(mapOf("ta" to 50L, "tb" to 50L, "tc" to 50L, "td" to 100L), emptyMap())
        assertEquals(listOf("td", "ta"), dict.completions("t", 2).map(dict::word))
        assertEquals(listOf("td", "ta", "tb", "tc"), dict.completions("t", 2, keepTies = true).map(dict::word))
        assertEquals(4, dict.tonelessMatches("t", 2, keepTies = true).size)
    }

    @Test
    fun exposesKeysAndBigramRows() {
        val dict = sample()
        assertEquals("khong", dict.keyOf(dict.idOf("không")))
        val row = ArrayList<String>()
        dict.forEachNext(dict.idOf("không")) { id, _ -> row += dict.word(id) }
        assertEquals(setOf("có", "là"), row.toSet())
        dict.forEachNext(-1) { _, _ -> error("không được gọi") }
        assertEquals(setOf("không", "khống"), dict.idsWithKey("khong").map(dict::word).toSet())
    }
```

Thêm vào `TonelessTest.kt` (thêm `import kotlin.test.assertTrue`):

```kotlin
    @Test
    fun stripsOnlyToneMarks() {
        assertEquals("đươc", Toneless.stripTones("được"))
        assertEquals("ngươi", Toneless.stripTones("người"))
        assertEquals("viêt", Toneless.stripTones("việt"))
        assertEquals("ĐƯƠC", Toneless.stripTones("ĐƯỢC"))
        assertEquals("the", Toneless.stripTones("the"))
    }

    @Test
    fun findsToneMark() {
        assertEquals(null, Toneless.toneOf("đươc"))
        assertEquals(null, Toneless.toneOf("khong"))
        assertEquals(Toneless.toneOf("cái"), Toneless.toneOf("kái"))
        assertTrue(Toneless.toneOf("cái") != Toneless.toneOf("cài"))
        assertTrue(Toneless.toneOf("được") != null)
    }
```

Thêm vào `android/core/vietnamese/src/test/kotlin/vn/projectb/vietnamese/VietnameseTextTest.kt`:

```kotlin
    @Test
    fun rejectsMisplacedTone() {
        // Dấu phải nằm ở chỗ kiểu cũ hoặc kiểu mới đặt: qúy, hóan, muà là viết sai.
        listOf("qúy", "hóan", "muà", "gía", "tóan").forEach { assertFalse(VietnameseText.isSyllable(it), "word=$it") }
        listOf("hòa", "hoà", "khỏe", "khoẻ", "thủy", "thuỷ", "quý", "hoán", "của", "giá").forEach {
            assertTrue(VietnameseText.isSyllable(it), "word=$it")
        }
    }

    @Test
    fun movesToneToRequestedStyle() {
        assertEquals("hoà", VietnameseText.withToneStyle("hòa", newStyle = true))
        assertEquals("hòa", VietnameseText.withToneStyle("hoà", newStyle = false))
        assertEquals("khoẻ", VietnameseText.withToneStyle("khỏe", newStyle = true))
        assertEquals("thủy", VietnameseText.withToneStyle("thuỷ", newStyle = false))
        assertEquals("Hoà", VietnameseText.withToneStyle("Hòa", newStyle = true))
        assertEquals("hoàn", VietnameseText.withToneStyle("hoàn", newStyle = true))
        assertEquals("không", VietnameseText.withToneStyle("không", newStyle = true))
        // Không phải âm tiết thì để nguyên, không dời dấu của chữ nước ngoài.
        listOf("café", "qúy", "the", "", "hoa").forEach { assertEquals(it, VietnameseText.withToneStyle(it, newStyle = true)) }
    }
```

- [ ] **Step 3: Chạy test, xác nhận fail**

Run: `GW :core:vietnamese:test :core:suggest:test`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'Suggester'`, `'strippedMatches'`, `'withToneStyle'`.

- [ ] **Step 4: `Toneless.kt`, `Dictionary.kt`, `VietnameseText.kt`, `Suggester.kt`**

`Toneless.kt` (thay cả file):

```kotlin
package vn.projectb.suggest

import java.text.Normalizer
import java.util.Locale

/** Khoá để khớp khi người dùng chưa gõ dấu: chữ thường, bỏ dấu thanh và dấu phụ, đ → d. */
object Toneless {
    fun key(word: String): String {
        val decomposed = Normalizer.normalize(word.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val out = StringBuilder(decomposed.length)
        for (c in decomposed) {
            when {
                c in '\u0300'..'\u036F' -> Unit
                c == 'đ' -> out.append('d')
                else -> out.append(c)
            }
        }
        return out.toString()
    }

    /** Bỏ dấu thanh, giữ dấu phụ (ơ, ư, â, ê, ô, ă, đ): người gõ Telex/VNI thường gõ dấu thanh sau cùng (đươ → được). */
    fun stripTones(word: String): String {
        var out: StringBuilder? = null
        for (i in word.indices) {
            val plain = TONED[word[i]]?.first ?: continue
            if (out == null) out = StringBuilder(word)
            out.setCharAt(i, plain)
        }
        return out?.toString() ?: word
    }

    /** Dấu thanh (dạng dấu kết hợp U+0300...) có trong [word], null nếu không có. Chữ phải ở dạng NFC. */
    fun toneOf(word: String): Char? {
        for (c in word) TONED[c]?.let { return it.second }
        return null
    }

    // Chỉ năm dấu thanh; dấu phụ (U+0302 mũ, U+0306 trăng, U+031B móc) là một phần của chữ cái.
    private val TONE_MARKS = charArrayOf('\u0300', '\u0301', '\u0303', '\u0309', '\u0323')

    /** Chữ có dấu thanh → (chữ đã bỏ dấu thanh, dấu thanh). Dựng một lần cho cả dải Latin mở rộng của tiếng Việt. */
    private val TONED: Map<Char, Pair<Char, Char>> = buildMap {
        for (code in 0x00C0..0x1EF9) {
            val c = code.toChar()
            val decomposed = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
            val tone = decomposed.firstOrNull { it in TONE_MARKS } ?: continue
            val rest = Normalizer.normalize(decomposed.filterNot { it in TONE_MARKS }, Normalizer.Form.NFC)
            if (rest.length == 1) put(c, rest[0] to tone)
        }
    }
}
```

`Dictionary.kt` (thay cả file; định dạng file không đổi, chỉ thêm hàm tra):

```kotlin
package vn.projectb.suggest

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import kotlin.math.ln

/** Từ điển chỉ đọc, nạp hết vào mảng. Đọc từ nhiều luồng được vì không đổi sau khi nạp. */
class Dictionary private constructor(
    private val words: Array<String>,
    private val freqs: ByteArray,
    private val keys: Array<String>,
    private val keyIds: IntArray,
    private val bigramStart: IntArray,
    private val bigramNext: IntArray,
    private val bigramScores: ByteArray,
    private val lnMaxCount: Double,
) {
    val size: Int get() = words.size

    private val keyById: Array<String> = Array(words.size) { "" }.also { byId -> keys.forEachIndexed { i, key -> byId[keyIds[i]] = key } }

    /** Mọi ký tự có trong từ điển: bảng chữ để sinh ứng viên sửa lỗi gõ (tiếng Việt cần cả chữ có dấu). */
    val alphabet: CharArray by lazy { words.flatMapTo(sortedSetOf()) { it.asIterable() }.toCharArray() }

    fun word(id: Int): String = words[id]

    /** 1..255 theo log của số lần xuất hiện. */
    fun frequency(id: Int): Int = freqs[id].toInt() and 0xFF

    /** Số lần xuất hiện gần đúng trong kho văn bản, dựng lại từ byte tần suất. */
    fun approxCount(id: Int): Double = LogScale.toCount(frequency(id), lnMaxCount)

    /** [count] (có thể đã nhân hệ số) đổi về thang 0..1 của [frequency]/255, để so với điểm của từ khác. */
    fun scaledFrequency(count: Double): Double {
        if (count <= 1.0 || lnMaxCount <= 0.0) return 1.0 / 255
        return ((1 + 254 * ln(count) / lnMaxCount) / 255).coerceIn(1.0 / 255, 1.0)
    }

    fun idOf(word: String): Int {
        val i = words.binarySearch(word)
        return if (i >= 0) i else -1
    }

    /**
     * Id các từ bắt đầu đúng bằng [prefix] (có dấu), tần suất giảm dần. [keepTies]: giữ thêm mọi từ cùng tần suất với
     * từ cuối cùng lọt vào [limit], để chỗ cắt không chọn theo thứ tự chữ cái trước khi bigram và dữ liệu học được cộng.
     */
    fun completions(prefix: String, limit: Int, keepTies: Boolean = false): List<Int> {
        val from = lowerBound(words, prefix)
        var to = from
        while (to < words.size && words[to].startsWith(prefix)) to++
        return top(limit, keepTies, from, to, { it }, null)
    }

    /** Id các từ có khoá không dấu bắt đầu bằng [prefix] (khong → không, khống), tần suất giảm dần. */
    fun tonelessMatches(prefix: String, limit: Int, keepTies: Boolean = false): List<Int> {
        val (from, to) = keyRange(prefix)
        return top(limit, keepTies, from, to, { keyIds[it] }, null)
    }

    /**
     * Id các từ mà bỏ dấu thanh (giữ ơ, ư, â, ê, ô, ă, đ) thì bắt đầu bằng [prefix] (đươ → được, đường), tần suất giảm
     * dần. [prefix] không được có dấu thanh.
     */
    fun strippedMatches(prefix: String, limit: Int, keepTies: Boolean = false): List<Int> {
        val (from, to) = keyRange(Toneless.key(prefix))
        return top(limit, keepTies, from, to, { keyIds[it] }) { Toneless.stripTones(words[it]).startsWith(prefix) }
    }

    /** Khoá không dấu của từ [id]. */
    fun keyOf(id: Int): String = keyById[id]

    /** Mọi id có khoá không dấu đúng bằng [key] (khong → không, khống). */
    fun idsWithKey(key: String): List<Int> {
        val out = ArrayList<Int>(4)
        var i = lowerBound(keys, key)
        while (i < keys.size && keys[i] == key) out += keyIds[i++]
        return out
    }

    /** Gọi [action] với (id từ sau, điểm) của mọi bigram bắt đầu bằng [prevId]; không gọi gì nếu [prevId] không hợp lệ. */
    fun forEachNext(prevId: Int, action: (nextId: Int, score: Int) -> Unit) {
        if (prevId !in words.indices) return
        for (i in bigramStart[prevId] until bigramStart[prevId + 1]) action(bigramNext[i], bigramScores[i].toInt() and 0xFF)
    }

    private fun keyRange(prefix: String): Pair<Int, Int> {
        val from = lowerBound(keys, prefix)
        var to = from
        while (to < keys.size && keys[to].startsWith(prefix)) to++
        return from to to
    }

    /** [limit] id tần suất cao nhất trong vị trí [from, to) (đổi ra id bằng [idAt], lọc bằng [accept]). */
    private fun top(limit: Int, keepTies: Boolean, from: Int, to: Int, idAt: (Int) -> Int, accept: ((Int) -> Boolean)?): List<Int> {
        val top = TopK(limit)
        for (i in from until to) {
            val id = idAt(i)
            if (accept == null || accept(id)) top.offer(id, frequency(id))
        }
        val ids = top.ids()
        if (!keepTies || ids.size < limit || ids.isEmpty()) return ids
        val cutoff = frequency(ids.last())
        val out = ArrayList(ids)
        for (i in from until to) {
            if (out.size >= limit * MAX_TIE_FACTOR) break
            val id = idAt(i)
            if (frequency(id) == cutoff && id !in ids && (accept == null || accept(id))) out += id
        }
        return out
    }

    /** Đúng nếu có từ mà khoá không dấu đúng bằng [key] (hoc → học). */
    fun hasTonelessKey(key: String): Boolean {
        val i = lowerBound(keys, key)
        return i < keys.size && keys[i] == key
    }

    /** Điểm 1..255 của cặp ([prevId], [nextId]); 0 nếu không có hoặc [prevId] không phải id trong từ điển. */
    fun bigramScore(prevId: Int, nextId: Int): Int {
        if (prevId !in words.indices) return 0
        val i = bigramNext.binarySearch(nextId, bigramStart[prevId], bigramStart[prevId + 1])
        return if (i >= 0) bigramScores[i].toInt() and 0xFF else 0
    }

    /** (id từ sau, điểm) của những từ hay đi sau [prevId] nhất; rỗng nếu [prevId] không phải id trong từ điển. */
    fun nextWords(prevId: Int, limit: Int): List<Pair<Int, Int>> {
        if (prevId !in words.indices) return emptyList()
        val top = TopK(limit)
        for (i in bigramStart[prevId] until bigramStart[prevId + 1]) top.offer(bigramNext[i], bigramScores[i].toInt() and 0xFF)
        return top.entries()
    }

    companion object {
        /** Không đóng [input]. Đọc hết vào bộ nhớ để biết độ dài file trước khi tin các con số trong đó. */
        fun load(input: InputStream): Dictionary = load(input.readBytes())

        /**
         * Ném [IOException] nếu không phải file `.dict`, file bị cắt, hoặc số liệu trong file sai. Mọi số đếm, vị trí
         * và id đều được kiểm trước khi cấp mảng: IME chỉ bắt [IOException], file hỏng không được làm sập bàn phím
         * (cấp mảng âm, hết bộ nhớ) hay để lại id sai gây lỗi lúc tra.
         */
        fun load(bytes: ByteArray): Dictionary {
            val stream = ByteArrayInputStream(bytes)
            val data = DataInputStream(stream)
            if (data.readInt() != DictionaryWriter.MAGIC) throw IOException("Không phải file từ điển ProjectB")
            val version = data.readShort().toInt()
            if (version != DictionaryWriter.VERSION) throw IOException("Không hỗ trợ từ điển phiên bản $version")
            val lnMax = data.readFloat().toDouble()
            val n = data.readInt()
            checkCount("n", n, stream.available(), WORD_MIN_BYTES)
            val words = Array(n) { "" }
            val freqs = ByteArray(n)
            for (i in 0 until n) {
                words[i] = data.readUTF()
                freqs[i] = data.readByte()
            }
            val k = data.readInt()
            if (k != n) throw IOException("Số khoá không dấu ($k) khác số từ ($n)")
            checkCount("k", k, stream.available(), KEY_MIN_BYTES)
            val keys = Array(k) { "" }
            val keyIds = IntArray(k)
            for (i in 0 until k) {
                keys[i] = data.readUTF()
                keyIds[i] = checkId(data.readInt(), n)
            }
            val m = data.readInt()
            if (m < 0) throw IOException("Số bigram âm: $m")
            // Còn (n + 1) vị trí bắt đầu, mỗi cái 4 byte, rồi m bigram.
            val afterStarts = stream.available() - 4L * (n + 1L)
            if (afterStarts < 0 || m > afterStarts / BIGRAM_BYTES) throw IOException("Số bigram $m vượt quá độ dài file")
            val start = IntArray(n + 1) { data.readInt() }
            if (start[0] != 0 || start[n] != m) throw IOException("Vị trí bigram phải bắt đầu ở 0 và kết thúc ở $m")
            for (i in 1..n) if (start[i] < start[i - 1]) throw IOException("Vị trí bigram giảm ở id $i")
            val next = IntArray(m)
            val scores = ByteArray(m)
            for (i in 0 until m) {
                next[i] = checkId(data.readInt(), n)
                scores[i] = data.readByte()
            }
            return Dictionary(words, freqs, keys, keyIds, start, next, scores, lnMax)
        }

        // Mỗi mục ít nhất: từ = 2 byte độ dài UTF + 1 byte tần suất; khoá = 2 byte độ dài + 4 byte id; bigram = 4 + 1.
        private const val WORD_MIN_BYTES = 3
        private const val KEY_MIN_BYTES = 6
        private const val BIGRAM_BYTES = 5

        // Trần cho số từ đồng hạng giữ thêm: tiền tố ngắn có thể có hàng trăm từ hiếm cùng tần suất.
        private const val MAX_TIE_FACTOR = 4

        private fun checkCount(name: String, count: Int, remaining: Int, minBytes: Int) {
            if (count < 0 || count > remaining / minBytes) throw IOException("Số mục $name = $count không khớp độ dài file")
        }

        private fun checkId(id: Int, n: Int): Int {
            if (id !in 0 until n) throw IOException("Id $id nằm ngoài [0, $n)")
            return id
        }

        private fun lowerBound(sorted: Array<String>, key: String): Int {
            var low = 0
            var high = sorted.size
            while (low < high) {
                val mid = (low + high) ushr 1
                if (sorted[mid] < key) low = mid + 1 else high = mid
            }
            return low
        }
    }
}
```

`android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/VietnameseText.kt` (thay cả file):

```kotlin
package vn.projectb.vietnamese

import java.text.Normalizer

/** Tiện ích trên chữ đã viết (không phải phím đang gõ), cho module gợi ý và công cụ dựng từ điển. */
object VietnameseText {
    /** Đúng nếu [word] là một âm tiết tiếng Việt trọn vẹn, viết đúng chính tả, tối đa một dấu thanh. */
    fun isSyllable(word: String): Boolean = parse(word) != null

    /**
     * [word] với dấu thanh đặt theo kiểu mới ([newStyle], hoà, khoẻ, thuý) hoặc kiểu cũ (hòa, khỏe, thúy). Chữ không
     * phải âm tiết thì trả nguyên: dời dấu của chữ nước ngoài (café) sẽ làm hỏng chữ.
     */
    fun withToneStyle(word: String, newStyle: Boolean): String {
        if (word.all { it < '\u0080' }) return word
        val (letters, tone) = parse(word) ?: return word
        return TonePlacement.render(letters, tone, newStyle)
    }

    /** Chữ cái và dấu thanh của [word] nếu đó là âm tiết trọn vẹn với dấu đặt đúng chỗ (kiểu cũ hoặc mới), không thì null. */
    private fun parse(word: String): Pair<List<Letter>, Tone>? {
        // Chữ dán vào hoặc từ kho văn bản có thể ở dạng tách dấu (NFD): ghép lại để mỗi chữ cái là một ký tự.
        val text = Normalizer.normalize(word, Normalizer.Form.NFC)
        if (text.isEmpty() || text.length > MAX_SYLLABLE_LENGTH) return null
        var tone = Tone.NONE
        var tonePosition = -1
        val letters = ArrayList<Letter>(text.length)
        for (c in text) {
            val (letter, letterTone) = VietChars.decompose(c)
            if (letter.base !in 'a'..'z') return null
            if (letterTone != Tone.NONE) {
                if (tone != Tone.NONE) return null
                tone = letterTone
                tonePosition = letters.size
            }
            letters += letter
        }
        if (!SyllableValidator.isComplete(letters, tone)) return null
        if (tone != Tone.NONE) {
            // qúy, hóan: kho văn bản có những lỗi đặt dấu này, không được lọt vào từ điển như một từ riêng.
            val nucleus = Nucleus.find(letters) ?: return null
            val old = TonePlacement.position(letters, nucleus, newStyle = false)
            val new = TonePlacement.position(letters, nucleus, newStyle = true)
            if (tonePosition != old && tonePosition != new) return null
        }
        return letters to tone
    }

    /** Chuỗi phím chuẩn để gõ ra [word] bằng [method] (Telex: đ → dd, ô → oo, dấu thanh ở cuối). */
    fun encodeKeys(word: String, method: InputMethod): String = Encoder.encode(word, method).joinToString("")

    // nghiêng, nghiệp: âm tiết dài nhất có 7 chữ cái.
    private const val MAX_SYLLABLE_LENGTH = 7
}
```

`Suggester.kt`:

```kotlin
package vn.projectb.suggest

import java.text.Normalizer
import java.util.Locale
import kotlin.math.ln
import vn.projectb.vietnamese.VietnameseText

/** Gợi ý từ và đoán từ tiếp theo. Mọi hàm và thuộc tính (kể cả gán từ điển khi nạp xong) chỉ dùng từ luồng chính. */
class Suggester(var user: UserStore = InMemoryUserStore()) {
    var vietnamese: Dictionary? = null

    var english: Dictionary? = null

    /**
     * Kiểu đặt dấu của người dùng (mặc định kiểu cũ, như `KeyboardSettings.newToneStyle`). Từ điển lưu một kiểu duy
     * nhất (kiểu cũ: hòa, khỏe, thủy); gợi ý và tự sửa được viết lại theo kiểu này (hoà, khoẻ, thuỷ).
     */
    var newToneStyle: Boolean = false

    /**
     * Tối đa [MAX_SUGGESTIONS] gợi ý, tốt nhất đứng đầu. [composing] rỗng thì đoán từ sau [previousWord].
     * [includeEnglish]: đang gõ tiếng Việt mà chữ đang soạn không phải tiếng Việt thì gợi ý cả từ tiếng Anh.
     */
    fun suggest(previousWord: String?, composing: String, language: Language, includeEnglish: Boolean = false): List<Suggestion> {
        val inputs = inputs()
        return compute(previousWord, composing, language, includeEnglish)
            .also { lastStrip = LastStrip(previousWord, composing, language, includeEnglish, inputs, it) }
    }

    private fun compute(previousWord: String?, composing: String, language: Language, includeEnglish: Boolean): List<Suggestion> {
        val prev = previousWord?.let(UserStore::normalize)
        val learned = Learned(prev)
        val dictionaries = dictionaries(language, includeEnglish)
        if (composing.isEmpty()) return predictNext(prev, learned, dictionaries)
        // Dấu nháy cong (don’t) tra như dấu nháy thẳng của từ điển; ô chữ đang gõ vẫn hiện đúng chữ đã gõ.
        val raw = Apostrophes.normalize(composing).lowercase(Locale.ROOT)
        val typed = canonical(raw)
        // Kiểu cũ dời dấu khi có phụ âm cuối (hòa nhưng hoàn): "hòa" hay "hoà" đều có thể sắp thành "hoàn", nên tra cả
        // chữ gõ nguyên văn, dạng chuẩn của từ điển lẫn dạng dấu kiểu mới.
        val prefixes = listOf(typed, raw, VietnameseText.withToneStyle(typed, newStyle = true)).distinct()
        val typedKey = Toneless.key(typed)
        val match = when {
            typedKey == typed -> Match.TONELESS
            Toneless.toneOf(typed) == null -> Match.STRIPPED
            else -> Match.EXACT
        }
        val pool = Pool(exactBonus(language, typed))
        for (dict in dictionaries) {
            val prevId = prev?.let(dict::idOf) ?: -1
            // Từ trong từ điển đã ở dạng chuẩn (kiểu dấu cũ, chữ thường) nên tra thẳng, không chuẩn hoá lại.
            val offer = { id: Int -> pool.offer(dict.word(id), typed, score(dict, id, prevId, learned)) }
            for (prefix in prefixes) dict.completions(prefix, CANDIDATES, keepTies = true).forEach(offer)
            when (match) {
                // Chưa gõ dấu nào thì khớp cả từ có dấu (khong → không, khống).
                Match.TONELESS -> dict.tonelessMatches(typed, CANDIDATES, keepTies = true).forEach(offer)
                // Có dấu phụ mà chưa có dấu thanh: Telex/VNI gõ dấu thanh sau cùng (đươ → được, đường).
                Match.STRIPPED -> dict.strippedMatches(typed, CANDIDATES, keepTies = true).forEach(offer)
                Match.EXACT -> Unit
            }
            // Từ hay đi sau từ trước có thể hiếm hơn mọi từ lọt vào CANDIDATES (chúng t → tôi): xét cả hàng bigram.
            dict.forEachNext(prevId) { id, _ -> if (matches(dict, id, prefixes, typed, typedKey, match)) offer(id) }
            // Gõ sai dấu (cuả, tòan, đuợc, gía) thì chữ gõ không phải từ nào: đưa các từ cùng khoá không dấu lên để
            // chọn. Dấu thanh đã gõ là chủ ý: từ cùng dấu thanh đứng trước (gía → giá chứ không gia), rồi tới từ giữ
            // đúng các dấu phụ đã gõ (dựơc → dược trước được).
            if (match != Match.TONELESS && dict.idOf(typed) < 0) {
                val typedTone = Toneless.toneOf(typed)
                val typedBare = Toneless.stripTones(typed)
                for (id in dict.idsWithKey(typedKey)) {
                    val word = dict.word(id)
                    var bonus = 0.0
                    if (Toneless.toneOf(word) == typedTone) {
                        val sameMarks = hasMarksOf(typedBare, Toneless.stripTones(word))
                        // Chưa gõ dấu thanh: chỉ từ đúng dấu phụ đã gõ (huơng → hương) mới được đẩy lên, không phải mọi
                        // từ không dấu thanh cùng khoá.
                        if (typedTone != null) bonus += SAME_TONE_BONUS
                        if (sameMarks) bonus += if (typedTone != null) SAME_TONE_BONUS else 2 * SAME_TONE_BONUS
                    }
                    pool.offer(word, typed, score(dict, id, prevId, learned) + bonus)
                }
            }
        }
        // Tên tiếng Việt gõ không dấu khi đang ở tiếng Anh (Anh, Minh): chữ gõ đứng đầu, không nhường cho Anheuser, Minhaj.
        // Chỉ khi viết hoa: chữ thường (goi, tra, thu) thường là phần đầu từ tiếng Anh (going, travel, thus).
        if (language == Language.EN && composing[0].isUpperCase() && typed.length >= MIN_CORRECT_LENGTH &&
            typed.all { it < '\u0080' } && vietnamese?.hasTonelessKey(typed) == true
        ) {
            pool.offer(typed, SuggestionKind.TYPED, NAME_SCORE)
        }
        // Chữ đang gõ đã là một từ (có hoặc không dấu) thì không cần sửa: hoc → học chứ không → hoa.
        val capitalized = composing[0].isUpperCase()
        if (typed.length >= MIN_CORRECT_LENGTH && dictionaries.none { it.idOf(typed) >= 0 } && !isKnownWord(typed, typedKey, language, dictionaries)) {
            // Đang có từ bắt đầu bằng chữ gõ (wor → work, world) thì sửa một lỗi gõ (wor → for) ít khả năng hơn nhiều.
            val factor = if (pool.hasCompletion) CORRECTION_FACTOR_WITH_COMPLETIONS else CORRECTION_FACTOR
            for (dict in dictionaries) {
                for (candidate in corrections(typed, prev, dict, capitalized).take(CORRECTIONS_SHOWN)) {
                    pool.offer(candidate.word, SuggestionKind.CORRECTION, factor * dict.scaledFrequency(candidate.weight))
                }
            }
        }
        // Từ học lưu kiểu dấu cũ: "hoà" (kiểu mới) khớp hòa qua dạng chuẩn, khớp hoàn qua chữ gõ nguyên văn.
        for (prefix in prefixes) {
            for (word in user.completions(prefix, CANDIDATES)) pool.offer(word, typed, USER_BASE + learned.boost(word))
        }
        val ranked = pool.ranked().take(MAX_SUGGESTIONS).map {
            it.copy(text = if (it.kind == SuggestionKind.TYPED) composing else CasePattern.apply(composing, styled(it.text)))
        }
        // Luôn có chính chữ đang gõ để người dùng giữ nguyên được, nhất là khi chữ đó sắp bị tự sửa.
        if (ranked.any { it.kind == SuggestionKind.TYPED }) return ranked
        return ranked.take(MAX_SUGGESTIONS - 1) + Suggestion(composing, SuggestionKind.TYPED, 0.0)
    }

    /**
     * Chữ thay cho [typed] khi chốt bằng dấu cách/dấu câu, hoặc null nếu không đủ chắc. Chỉ trả đúng từ đang đứng đầu
     * thanh gợi ý, để chữ được chèn không bao giờ là chữ người dùng chưa thấy. Chế độ tiếng Việt chỉ sửa theo từ điển
     * tiếng Việt: sửa theo tiếng Anh ở đây sẽ phá chữ viết tắt kiểu "hok", "mik" thành "how", "mix".
     */
    fun autocorrect(previousWord: String?, typed: String, language: Language): String? {
        if (typed.length !in MIN_CORRECT_LENGTH..MAX_CORRECT_LENGTH) return null
        if (!typed.all { it.isLetter() || Apostrophes.isApostrophe(it) }) return null
        val lower = Apostrophes.normalize(typed).lowercase(Locale.ROOT)
        val word = canonical(lower)
        val dict = (if (language == Language.VI) vietnamese else english) ?: return null
        if (dict.idOf(word) >= 0 || user.isKnown(lower) || user.isKnown(word)) return null
        val key = Toneless.key(word)
        when (language) {
            Language.VI -> {
                // Bộ gõ để nguyên phím thô (link, team, hok, ntn): gõ toàn chữ không dấu khi bật Telex/VNI là cố ý.
                if (word.all { it < '\u0080' }) return null
                // Âm tiết đúng chính tả mà từ điển không có (từ hiếm, tên riêng) vẫn là chữ người dùng muốn gõ.
                if (VietnameseText.isSyllable(word)) return null
                // Chưa có dấu thanh mà các dấu phụ đã gõ là phần đầu của một từ (đươ → được): người dùng đang gõ dở,
                // Telex/VNI gõ dấu thanh sau cùng. Sửa lúc này sẽ bỏ mất dấu đã gõ (đươ → đưa).
                if (Toneless.toneOf(word) == null && dict.strippedMatches(word, 1).isNotEmpty()) return null
            }
            Language.EN -> {
                if (lower in EN_SLANG) return null
                // Viết hoa, thêm s vào một từ có thật: tên riêng số nhiều (Bostons, Kennedys), không phải lỗi gõ.
                if (typed[0].isUpperCase() && lower.endsWith("s") && dict.idOf(lower.dropLast(1)) >= 0) return null
                // Tên tiếng Việt gõ không dấu (Anh, Linh, Duc) không được thành And, Line, Due.
                if (vietnamese?.hasTonelessKey(word) == true) return null
            }
        }
        val prev = previousWord?.let(UserStore::normalize)
        val best = if (dict.hasTonelessKey(key)) {
            // Chỉ thiếu dấu so với một từ (hoc → học) thì thêm dấu chỉ là gợi ý; sai chỗ dấu (cuả, tòan) thì sửa sang
            // từ cùng khoá, cùng dấu thanh, giữ dấu phụ đã gõ. Không sửa sang từ khác cách một lỗi gõ (hoc → hoa).
            if (language != Language.VI) return null
            sameKeyFix(word, key, dict) ?: return null
        } else {
            val ranked = corrections(word, prev, dict, typed[0].isUpperCase())
            val first = ranked.firstOrNull() ?: return null
            val runnerUp = ranked.getOrNull(1)?.weight ?: 0.0
            if (first.weight < MIN_CORRECTION_COUNT || first.weight < DOMINANCE * runnerUp) return null
            first
        }
        // Có từ bắt đầu bằng chữ đang gõ mà thông dụng ít nhất bằng từ sửa (sto → stock, story): có thể chỉ là gõ dở.
        val bestFrequency = dict.frequency(dict.idOf(best.word))
        if (dict.completions(word, 1).any { dict.frequency(it) >= bestFrequency }) return null
        val shown = shownStrip(previousWord, typed, language).firstOrNull() ?: return null
        if (shown.kind == SuggestionKind.TYPED || canonical(shown.text.lowercase(Locale.ROOT)) != best.word) return null
        return CasePattern.apply(typed, styled(best.word))
    }

    /**
     * Thanh gợi ý đang hiện cho [typed]: lúc chốt từ, IME vừa gọi [suggest] với đúng chữ đó nên dùng lại, không tính
     * lại. Chỉ dùng lại khi từ điển, kho dữ liệu học và kiểu dấu vẫn là những cái đã dùng để tính.
     */
    private fun shownStrip(previousWord: String?, typed: String, language: Language): List<Suggestion> {
        val last = lastStrip
        val inputs = inputs()
        // Thanh gợi ý có tiếng Anh (chữ không phải tiếng Việt) không dùng lại: tự sửa không được tuỳ vào thanh gợi ý có hiện
        // hay không.
        if (last != null && inputs.revision != null && last.previousWord == previousWord && last.composing == typed &&
            last.language == language && !last.includeEnglish && last.inputs == inputs
        ) {
            return last.result
        }
        return suggest(previousWord, typed, language)
    }

    /** Từ cùng khoá không dấu với [word], cùng dấu thanh và đúng các dấu phụ đã gõ (cuả → của, gía → giá). */
    private fun sameKeyFix(word: String, key: String, dict: Dictionary): Candidate? {
        val tone = Toneless.toneOf(word)
        val bare = Toneless.stripTones(word)
        val ranked = dict.idsWithKey(key)
            .map(dict::word)
            .filter { Toneless.toneOf(it) == tone && hasMarksOf(bare, Toneless.stripTones(it)) && !isBlocked(it) }
            .map { Candidate(it, dict.approxCount(dict.idOf(it))) }
            .sortedByDescending { it.weight }
        val best = ranked.firstOrNull() ?: return null
        val runnerUp = ranked.getOrNull(1)?.weight ?: 0.0
        // Không cần [MIN_CORRECTION_COUNT]: cùng chữ, cùng dấu phụ, cùng dấu thanh, chỉ khác chỗ đặt dấu (chữ gõ không
        // phải âm tiết đúng), nên từ hiếm (đói, chuối) cũng chắc là từ người dùng muốn gõ.
        return best.takeIf { it.weight >= DOMINANCE * runnerUp }
    }

    /**
     * [candidate] (đã bỏ dấu thanh) có đúng các dấu phụ của [typed]: không thêm, không bớt, không đổi (dâù → dầu chứ
     * không đầu, lôị → lội chứ không lợi). Riêng uơ → ươ: Telex/VNI dễ để sót móc của u (đuợc → được).
     */
    private fun hasMarksOf(typed: String, candidate: String): Boolean =
        candidate == typed || candidate == typed.replace("uơ", "ươ")

    private enum class Match { TONELESS, STRIPPED, EXACT }

    private class Candidate(val word: String, val weight: Double)

    /**
     * Ứng viên cách [typed] một lỗi gõ trong [dict], trọng số giảm dần. [capitalized]: chữ gõ viết hoa chữ đầu. Lúc chốt
     * từ, [autocorrect] cần đúng danh sách [suggest] vừa tính cho chữ đó: giữ lại kết quả gần nhất thay vì sinh lại
     * hơn nghìn phép sửa.
     */
    private fun corrections(typed: String, prev: String?, dict: Dictionary, capitalized: Boolean): List<Candidate> {
        val key = CorrectionKey(typed, prev, dict, capitalized, inputs())
        lastCorrections?.let { (oldKey, result) -> if (key.inputs.revision != null && oldKey == key) return result }
        return computeCorrections(typed, prev, dict, capitalized).also { lastCorrections = key to it }
    }

    private fun computeCorrections(typed: String, prev: String?, dict: Dictionary, capitalized: Boolean): List<Candidate> {
        val prevId = prev?.let(dict::idOf) ?: -1
        // Sinh lỗi gõ từ dạng kiểu cũ như từ điển: hoàa (kiểu mới) → hòaa → hòa; xoá chữ a cuối của hoàa thì ra hoàn.
        val source = oldStyleVariant(typed)
        val typedKey = Toneless.key(source)
        val typedTone = Toneless.toneOf(source)
        val best = HashMap<String, Double>()
        for (edit in Edits.distanceOne(source, dict.alphabet)) {
            if (dropsMark(edit)) continue
            // Tên riêng số nhiều (Bostons) không phải sở hữu thiếu dấu nháy (Boston's).
            if (capitalized && edit.apostropheInsertion && edit.text.endsWith("'s") && source.endsWith("s")) continue
            val text = if (mayBeNewStyle(edit.text)) canonical(edit.text) else edit.text
            val id = dict.idOf(text)
            if (id < 0 || isBlocked(text)) continue
            // Chỉ khác dấu (khong → không) thì chỉ gợi ý, không bao giờ tự sửa.
            if (Toneless.key(text) == typedKey) continue
            // Dấu thanh người dùng đã gõ là chủ ý: kái → cái được, kái → khi thì không.
            if (typedTone != null && Toneless.toneOf(text) != typedTone) continue
            var weight = dict.approxCount(id)
            if (edit.adjacentSubstitution) weight *= ADJACENT_BONUS
            // Đảo hai chữ (wnat → want), thiếu dấu nháy (youre → you're) và viết k thay c (kái → cái) hay gặp hơn
            // gõ sai hẳn một chữ.
            if (edit.transposition) weight *= TRANSPOSE_BONUS
            if (edit.apostropheInsertion) weight *= APOSTROPHE_BONUS
            if (edit.sameSound && dict === vietnamese) weight *= SAME_SOUND_BONUS
            if (prevId >= 0) weight *= 1.0 + dict.bigramScore(prevId, id) / BIGRAM_DIVISOR
            if (weight > (best[text] ?: 0.0)) best[text] = weight
        }
        return best.map { Candidate(it.key, it.value) }.sortedWith(compareByDescending<Candidate> { it.weight }.thenBy { it.word })
    }

    /**
     * Dấu phụ đã gõ (â ă ê ô ơ ư đ) là chủ ý như dấu thanh: không xoá, không thay bằng chữ khác. Chỉ cho đổi sang chữ
     * cùng phím cùng dấu phụ khác (ô ↔ ơ, â ↔ ă) hoặc cùng chữ khác dấu thanh.
     */
    private fun dropsMark(edit: Edit): Boolean {
        val removed = edit.removed?.let { Toneless.stripTones(it.toString())[0] } ?: return false
        if (removed !in MARKED) return false
        val added = edit.added?.let { Toneless.stripTones(it.toString())[0] } ?: return true
        return !isSameKeyMark(removed, added)
    }

    private fun isSameKeyMark(typed: Char, other: Char): Boolean =
        typed == other || SIBLING_MARKS.any { typed in it && other in it }

    /** Có thể là dấu đặt kiểu mới: oà, oé, uỳ... Chỉ những chữ này mới cần đổi về kiểu cũ trước khi tra từ điển. */
    private fun mayBeNewStyle(text: String): Boolean {
        for (i in 1 until text.length) {
            val base = NEW_STYLE_TONED[text[i]] ?: continue
            if ((base == 'y' && text[i - 1] == 'u') || (base != 'y' && text[i - 1] == 'o')) return true
        }
        return false
    }

    /**
     * [typed] gõ kiểu mới mà thừa một chữ (hoàa, khoẻe, thuỷy, tuỳy) không phải âm tiết nên không đổi kiểu được: dời
     * dấu từ a, e (sau o) hay y (sau u) lên o, u khi sau đó là hết chữ hoặc chính chữ ấy gõ lặp. Có phụ âm cuối (hoàn)
     * thì kiểu cũ cũng đặt dấu như thế, giữ nguyên; qu + y (quý) là âm đệm nên cũng giữ nguyên.
     */
    private fun oldStyleVariant(typed: String): String {
        for (i in 1 until typed.length) {
            val base = NEW_STYLE_TONED[typed[i]] ?: continue
            val glide = typed[i - 1]
            if (!(base == 'y' && glide == 'u') && !(base != 'y' && glide == 'o')) continue
            if (i >= 2 && (typed[i - 2] in VOWELS || typed[i - 2] == 'q')) continue
            if (i + 1 < typed.length && typed[i + 1] != base) continue
            val tone = Toneless.toneOf(typed[i].toString()) ?: continue
            val toned = Normalizer.normalize("$glide$tone", Normalizer.Form.NFC)
            return typed.substring(0, i - 1) + toned + base + typed.substring(i + 1)
        }
        return typed
    }

    private fun predictNext(prev: String?, learned: Learned, dictionaries: List<Dictionary>): List<Suggestion> {
        if (prev == null) return emptyList()
        val pool = Pool(0.0)
        for (dict in dictionaries) {
            val prevId = dict.idOf(prev)
            if (prevId < 0) continue
            for ((id, bigram) in nextWords(dict, prevId)) {
                val word = dict.word(id)
                pool.offer(word, SuggestionKind.NEXT, W_BIGRAM * bigram / 255.0 + W_NEXT_FREQ * dict.frequency(id) / 255.0 + learned.boost(word))
            }
        }
        for (word in user.nextWords(prev, CANDIDATES)) pool.offer(word, SuggestionKind.NEXT, USER_BASE + learned.boost(word))
        return pool.ranked().take(MAX_SUGGESTIONS).map { it.copy(text = styled(it.text)) }
    }

    /** Bigram mạnh nhất sau [prevId], giữ cả các từ đồng hạng ở chỗ cắt để phần người dùng quyết định thứ tự. */
    private fun nextWords(dict: Dictionary, prevId: Int): List<Pair<Int, Int>> {
        val top = dict.nextWords(prevId, CANDIDATES)
        if (top.size < CANDIDATES) return top
        val cutoff = top.last().second
        val out = ArrayList(top)
        val seen = top.mapTo(HashSet()) { it.first }
        dict.forEachNext(prevId) { id, score -> if (score == cutoff && id !in seen && out.size < CANDIDATES * MAX_TIE_FACTOR) out += id to score }
        return out
    }

    private fun matches(dict: Dictionary, id: Int, prefixes: List<String>, typed: String, typedKey: String, match: Match): Boolean {
        val word = dict.word(id)
        if (prefixes.any { word.startsWith(it) }) return true
        return when (match) {
            Match.TONELESS -> dict.keyOf(id).startsWith(typed)
            Match.STRIPPED -> dict.keyOf(id).startsWith(typedKey) && Toneless.stripTones(word).startsWith(typed)
            Match.EXACT -> false
        }
    }

    private fun dictionaries(language: Language, includeEnglish: Boolean): List<Dictionary> = when (language) {
        Language.VI -> listOfNotNull(vietnamese, english.takeIf { includeEnglish })
        Language.EN -> listOfNotNull(english)
    }

    /**
     * [typed] là một từ có thật, chỉ có thể thiếu dấu: hoc (học) trong từ điển đang dùng; link, team ở tiếng Anh khi gõ
     * tiếng Việt; Anh, Linh ở tiếng Việt khi gõ tiếng Anh. Xét chéo ngôn ngữ chỉ khi chữ gõ toàn ASCII.
     */
    private fun isKnownWord(typed: String, typedKey: String, language: Language, dictionaries: List<Dictionary>): Boolean {
        if (dictionaries.any { it.hasTonelessKey(typedKey) }) return true
        if (typed.any { it >= '\u0080' }) return false
        return when (language) {
            Language.VI -> (english?.idOf(typed) ?: -1) >= 0
            Language.EN -> vietnamese?.hasTonelessKey(typedKey) == true
        }
    }

    /**
     * Chữ không dấu trùng một từ trong từ điển (ban, cam) được cộng [EXACT_BONUS] để người dùng gõ đúng chữ đó không bị
     * lấn. Trừ khi có từ cùng khoá thông dụng hơn hẳn (cam → cảm): khi đó chữ gõ vẫn có ô riêng ở cuối thanh gợi ý.
     */
    private fun exactBonus(language: Language, typed: String): Double {
        if (language != Language.VI || Toneless.key(typed) != typed) return EXACT_BONUS
        val dict = vietnamese ?: return EXACT_BONUS
        val id = dict.idOf(typed)
        if (id < 0) return EXACT_BONUS
        val own = dict.approxCount(id)
        return if (dict.idsWithKey(typed).any { it != id && dict.approxCount(it) >= ACCENTED_DOMINANCE * own }) 0.0 else EXACT_BONUS
    }

    private fun score(dict: Dictionary, id: Int, prevId: Int, learned: Learned): Double {
        val bigram = if (prevId >= 0) dict.bigramScore(prevId, id) else 0
        return dict.frequency(id) / 255.0 + W_BIGRAM * bigram / 255.0 + learned.boost(dict.word(id))
    }

    /**
     * Điểm cộng từ dữ liệu học cho một lần gợi ý sau [prev] (dạng chuẩn). Dữ liệu học lưu theo dạng chuẩn
     * ([UserStore.normalize]) như từ điển nên tra thẳng; hàng bigram của [prev] lấy một lần cho mọi ứng viên.
     */
    private inner class Learned(private val prev: String?) {
        private val row: Map<String, Int>? = prev?.let(user::bigramRowNormalized)

        fun boost(word: String): Double {
            val pair = when {
                prev == null -> 0
                row != null -> row[word] ?: 0
                else -> user.bigramCount(prev, word)
            }
            val uses = user.unigramCountNormalized(word)
            if (uses == 0 && pair == 0) return 0.0
            return W_USER * ln(1.0 + uses) + W_USER_BIGRAM * ln(1.0 + pair)
        }
    }

    /** [word] ở dạng chuẩn (từ điển, dữ liệu học); kho tự chuẩn hoá khi lưu nên chữ kiểu mới cũng đã thành dạng này. */
    private fun isBlocked(word: String): Boolean = user.isBlockedNormalized(word)

    /**
     * Những thứ quyết định kết quả [suggest] ngoài tham số: đổi một cái thì thanh gợi ý cũ không còn đúng. [revision]
     * theo dõi dữ liệu học (chặn từ sau khi thanh gợi ý đã tính); null thì không dùng lại kết quả nào.
     */
    private data class Inputs(
        val vietnamese: Dictionary?,
        val english: Dictionary?,
        val user: UserStore,
        val revision: Long?,
        val newToneStyle: Boolean,
    )

    private fun inputs() = Inputs(vietnamese, english, user, user.revision, newToneStyle)

    private class LastStrip(
        val previousWord: String?,
        val composing: String,
        val language: Language,
        val includeEnglish: Boolean,
        val inputs: Inputs,
        val result: List<Suggestion>,
    )

    // Thanh gợi ý tính gần nhất (luồng chính), để autocorrect lúc chốt từ không tính lại.
    private var lastStrip: LastStrip? = null

    private data class CorrectionKey(
        val typed: String,
        val prev: String?,
        val dict: Dictionary,
        val capitalized: Boolean,
        val inputs: Inputs,
    )

    private var lastCorrections: Pair<CorrectionKey, List<Candidate>>? = null

    /** Dạng lưu trong từ điển: dấu đặt kiểu cũ. */
    private fun canonical(word: String): String = VietnameseText.withToneStyle(word, newStyle = false)

    private fun styled(word: String): String = if (newToneStyle) VietnameseText.withToneStyle(word, newStyle = true) else word

    /** Mỗi từ (dạng chuẩn) một mục, giữ điểm cao nhất trong các nguồn (từ điển VI, EN, dữ liệu người dùng). */
    private inner class Pool(private val exactBonus: Double) {
        private val best = HashMap<String, Suggestion>()

        /** Có ít nhất một từ khác chính chữ đang gõ. */
        var hasCompletion = false
            private set

        fun offer(word: String, typed: String, score: Double) =
            offer(word, if (word == typed) SuggestionKind.TYPED else SuggestionKind.COMPLETION, score)

        fun offer(word: String, kind: SuggestionKind, score: Double) {
            if (isBlocked(word)) return
            if (kind == SuggestionKind.COMPLETION) hasCompletion = true
            val adjusted = if (kind == SuggestionKind.TYPED) score + exactBonus else score
            val old = best[word]
            if (old == null || old.score < adjusted) best[word] = Suggestion(word, kind, adjusted)
        }

        fun ranked(): List<Suggestion> = best.values.sortedWith(compareByDescending<Suggestion> { it.score }.thenBy { it.text })
    }

    private companion object {
        const val MAX_SUGGESTIONS = 3
        const val CANDIDATES = 8
        const val MAX_TIE_FACTOR = 4
        const val W_BIGRAM = 1.5
        const val W_NEXT_FREQ = 0.25
        const val W_USER = 0.3
        const val W_USER_BIGRAM = 0.6
        const val USER_BASE = 0.4
        const val EXACT_BONUS = 0.2
        const val ACCENTED_DOMINANCE = 2.0
        const val MIN_CORRECT_LENGTH = 3
        const val MAX_CORRECT_LENGTH = 20
        const val MIN_CORRECTION_COUNT = 300.0
        const val DOMINANCE = 4.0
        const val ADJACENT_BONUS = 2.0
        const val TRANSPOSE_BONUS = 6.0
        const val APOSTROPHE_BONUS = 50.0
        const val SAME_SOUND_BONUS = 4.0
        const val BIGRAM_DIVISOR = 128.0
        const val CORRECTIONS_SHOWN = 2
        const val CORRECTION_FACTOR = 0.9
        const val CORRECTION_FACTOR_WITH_COMPLETIONS = 0.5

        // Cao hơn mọi điểm từ điển (tần suất + bigram + dữ liệu học đều dưới 10).
        const val NAME_SCORE = 10.0

        // Lớn hơn chênh lệch tần suất (0..1): từ cùng dấu thanh với chữ gõ sai chỗ dấu đứng trước từ khác dấu thanh.
        const val SAME_TONE_BONUS = 1.0

        const val MARKED = "âăêôơưđ"
        val SIBLING_MARKS = listOf("ôơ", "âă")
        const val VOWELS = "aăâeêioôơuưy"

        /** Chữ a, e, y có dấu thanh → chữ gốc: chỗ kiểu mới đặt dấu trong oa, oe, uy. */
        val NEW_STYLE_TONED: Map<Char, Char> = "áàảãạéèẻẽẹýỳỷỹỵ".associateWith { Toneless.key(it.toString())[0] }

        // Chữ tiếng Anh thân mật hay gõ tắt: đúng ý người gõ, không phải lỗi (pls → plus, hehe → here).
        val EN_SLANG = setOf(
            "pls", "plz", "hehe", "haha", "hows", "lol", "lmao", "omg", "btw", "idk", "imo", "tbh", "thx", "brb",
            "gonna", "wanna", "gotta", "kinda", "yep", "yup", "nope", "nah", "hmm", "ugh", "cuz", "tho",
        )
    }
}
```

- [ ] **Step 5: Chạy test, xác nhận pass**

Run: `GW :core:suggest:test`
Run: `GW :core:vietnamese:test`
Expected: PASS (15 test trong `SuggesterTest`, 3 test mới trong `DictionaryTest`, 2 trong `TonelessTest`, 2 trong `VietnameseTextTest`).

- [ ] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/suggest android/core/vietnamese && git commit -m "feat(suggest): gợi ý theo tần suất, ngữ cảnh bigram và từ đã học, đoán từ tiếp theo" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 7: Tự sửa thận trọng

**Files:**
- Create: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/Edits.kt`
- Modify: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/Suggester.kt` (thêm `autocorrect`, `corrections`, `isKnownWord`, gợi ý loại `CORRECTION`)
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/EditsTest.kt`
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/AutocorrectTest.kt`

**Phụ thuộc:** Task 1, 6. Song song được với Task 12.

Luật (chỉ áp khi chốt bằng dấu cách/dấu câu, do Task 17 gọi): chữ gõ dài 3..20, không có trong từ điển lẫn từ của người dùng, không phải dạng thiếu dấu của một từ trong từ điển (`hoc` khi có `học`: không sửa gì cả, kể cả sang `hoa`); ứng viên cách một thao tác Damerau, không chỉ khác dấu (khác dấu là việc của gợi ý), và **giữ đúng dấu thanh người dùng đã gõ** (`kái` → `cái`, không thành `khi`); trọng số ứng viên = số lần xuất hiện gần đúng × 2 nếu là thay bằng phím kề × 6 nếu là đảo hai chữ liền nhau (`wnat` → `want`) × 20 nếu là chèn dấu nháy (`youre` → `you're`, không thành `your`) × 4 nếu là thay chữ cùng âm k ↔ c, i ↔ y (chỉ từ điển tiếng Việt) × (1 + bigram/128) nếu có từ trước; ứng viên tốt nhất phải ≥ 300 và ≥ 4 lần ứng viên kế.

Theo chế độ gõ:

- **Tiếng Việt** chỉ sửa theo từ điển tiếng Việt, và không sửa: chữ toàn ASCII (bộ gõ để nguyên phím thô vì người dùng cố ý gõ `link`, `team`, `hok`, `ntn`), chữ có trong từ điển tiếng Anh, âm tiết tiếng Việt trọn vẹn.
- **Tiếng Anh** không sửa chữ trùng khoá không dấu của một từ tiếng Việt (tên `Anh`, `Linh`, `Duc`, `Tuan`, `Phong`, `Thu`).

Gợi ý sửa trên thanh gợi ý (`CORRECTION`, tối đa 2 mỗi từ điển): bỏ qua khi chữ gõ là khoá không dấu của một từ trong từ điển đang dùng (`hoc`, `mot`), hoặc, nếu chữ gõ toàn ASCII, là một từ tiếng Anh khi gõ tiếng Việt (`link`) hay khoá không dấu của từ tiếng Việt khi gõ tiếng Anh (`anh`). Điểm = hệ số × trọng số ứng viên đổi về thang tần suất (`Dictionary.scaledFrequency`); hệ số 0.9 nếu không có từ nào bắt đầu bằng chữ gõ, 0.5 nếu có (`wor` → `work`, `world` trước `for`).

- [ ] **Step 1: Viết test**

`EditsTest.kt`:

```kotlin
package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EditsTest {
    private val alphabet = "abcdefghijklmnopqrstuvwxyz".toCharArray()

    @Test
    fun generatesAllDamerauNeighbours() {
        val edits = Edits.distanceOne("teh", alphabet).map { it.text }.toSet()
        assertTrue("the" in edits)
        assertTrue("te" in edits)
        assertTrue("tech" in edits)
        assertTrue("ten" in edits)
        assertFalse("teh" in edits)
    }

    @Test
    fun marksAdjacentKeySubstitutions() {
        val edits = Edits.distanceOne("helo", alphabet)
        assertTrue(edits.any { it.text == "help" && it.adjacentSubstitution && it.removed == 'o' && it.added == 'p' })
        assertTrue(edits.any { it.text == "held" && !it.adjacentSubstitution })
        assertTrue(edits.any { it.text == "hel" && it.removed == 'o' && it.added == null })
    }

    @Test
    fun marksTranspositionsAndApostropheInsertions() {
        val edits = Edits.distanceOne("youre", "abcdefghijklmnopqrstuvwxyz'".toCharArray())
        assertTrue(edits.any { it.text == "you're" && it.apostropheInsertion })
        assertTrue(edits.any { it.text == "your" && !it.apostropheInsertion && !it.transposition })
        assertTrue(Edits.distanceOne("wnat", alphabet).any { it.text == "want" && it.transposition })
    }

    @Test
    fun marksSameSoundSubstitutions() {
        val edits = Edits.distanceOne("kái", "abcghiklmyá".toCharArray())
        assertTrue(edits.any { it.text == "cái" && it.sameSound })
        assertTrue(edits.any { it.text == "gái" && !it.sameSound })
        assertTrue(Edits.distanceOne("kí", "kyý".toCharArray()).any { it.text == "ký" && it.sameSound })
    }

    @Test
    fun adjacencyIgnoresAccents() {
        assertTrue(KeyboardAdjacency.isAdjacent('ơ', 'p'))
        assertTrue(KeyboardAdjacency.isAdjacent('s', 'đ'))
        assertFalse(KeyboardAdjacency.isAdjacent('o', 'ô'))
        assertFalse(KeyboardAdjacency.isAdjacent('q', 'p'))
    }
}
```

`AutocorrectTest.kt`:

```kotlin
package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AutocorrectTest {
    private val en = dictOf(
        mapOf(
            "the" to 90_000L, "tea" to 2_000L, "ten" to 3_000L, "then" to 20_000L, "eh" to 500L,
            "cat" to 3_000L, "car" to 2_800L, "zebra" to 100L,
        ),
    )
    private val vi = dictOf(mapOf("không" to 50_000L, "khô" to 800L, "được" to 40_000L))

    private fun suggester(user: UserStore = InMemoryUserStore()) = Suggester(user).apply {
        english = en
        vietnamese = vi
    }

    @Test
    fun correctsClearTypo() {
        assertEquals("the", suggester().autocorrect(null, "teh", Language.EN))
        assertEquals("The", suggester().autocorrect(null, "Teh", Language.EN))
        assertEquals("không", suggester().autocorrect(null, "khôg", Language.VI))
    }

    @Test
    fun knownWordsAreNeverCorrected() {
        assertNull(suggester().autocorrect(null, "then", Language.EN))
        val user = InMemoryUserStore()
        user.addPersonal("teh")
        assertNull(suggester(user).autocorrect(null, "teh", Language.EN))
    }

    @Test
    fun ambiguousTypoIsLeftAlone() {
        // "cat" và "car" gần ngang nhau: không ứng viên nào gấp 4 lần ứng viên kia.
        assertNull(suggester().autocorrect(null, "cax", Language.EN))
    }

    @Test
    fun rareCandidateIsNotEnough() {
        assertNull(suggester().autocorrect(null, "zebrz", Language.EN))
    }

    @Test
    fun accentOnlyDifferenceIsNeverAutocorrected() {
        assertNull(suggester().autocorrect(null, "khong", Language.VI))
        assertNull(suggester().autocorrect(null, "đuoc", Language.VI))
    }

    @Test
    fun misplacedMarkWithTheSameToneIsFixed() {
        // Cùng dấu thanh, giữ dấu phụ đã gõ, chỉ thêm dấu còn thiếu: đuợc → được.
        assertEquals("được", suggester().autocorrect(null, "đuợc", Language.VI))
    }

    @Test
    fun accentFreeFormOfKnownWordIsOnlySuggested() {
        // "hoa" cách "hoc" một lỗi gõ và đủ phổ biến, nhưng người gõ "hoc" gần như chắc muốn "học".
        val dict = dictOf(mapOf("học" to 30_000L, "hoa" to 5_000L, "một" to 60_000L, "mét" to 4_000L))
        val s = Suggester().apply { vietnamese = dict }
        assertNull(s.autocorrect(null, "hoc", Language.VI))
        assertNull(s.autocorrect(null, "mot", Language.VI))
        assertTrue(s.suggest(null, "hoc", Language.VI).any { it.text == "học" })
    }

    @Test
    fun rawAsciiKeysAreLeftAloneInVietnameseMode() {
        val dict = dictOf(mapOf("linh" to 5_000L, "tham" to 4_000L, "cái" to 40_000L, "khi" to 60_000L, "gái" to 3_000L))
        val s = Suggester().apply {
            vietnamese = dict
            english = dictOf(mapOf("link" to 100L))
        }
        assertNull(s.autocorrect(null, "link", Language.VI))
        assertNull(s.autocorrect(null, "team", Language.VI))
        // Dấu sắc người dùng đã gõ phải còn: kái → cái, không thành khi.
        assertEquals("cái", s.autocorrect(null, "kái", Language.VI))
    }

    @Test
    fun englishModeLeavesVietnameseNamesAlone() {
        val s = Suggester().apply {
            english = dictOf(mapOf("and" to 150_000L, "line" to 1_600L))
            vietnamese = dictOf(mapOf("anh" to 20_000L, "linh" to 2_000L))
        }
        assertNull(s.autocorrect(null, "Anh", Language.EN))
        assertNull(s.autocorrect(null, "linh", Language.EN))
    }

    @Test
    fun missingApostropheAndSwappedLettersBeatCommonerWords() {
        val s = Suggester().apply {
            english = dictOf(mapOf("your" to 8_100L, "you're" to 1_800L, "what" to 9_000L, "want" to 3_600L))
        }
        assertEquals("you're", s.autocorrect(null, "youre", Language.EN))
        assertEquals("want", s.suggest(null, "wnat", Language.EN).first().text)
    }

    @Test
    fun vietnameseModeDoesNotUseEnglish() {
        assertNull(suggester().autocorrect(null, "teh", Language.VI))
    }

    @Test
    fun shortWordsAreLeftAlone() {
        assertNull(suggester().autocorrect(null, "th", Language.EN))
    }

    @Test
    fun correctionsAppearInStrip() {
        val result = suggester().suggest(null, "teh", Language.EN)
        assertEquals("the", result.first().text)
        assertEquals(SuggestionKind.CORRECTION, result.first().kind)
        assertTrue(result.any { it.kind == SuggestionKind.TYPED && it.text == "teh" })
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:suggest:test`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'Edits'` và `Unresolved reference 'autocorrect'`.

- [ ] **Step 3: `Edits.kt`**

```kotlin
package vn.projectb.suggest

import kotlin.math.abs

internal data class Edit(
    val text: String,
    val adjacentSubstitution: Boolean,
    val transposition: Boolean = false,
    val apostropheInsertion: Boolean = false,
    /** Thay bằng chữ cùng âm, chỉ khác chính tả tiếng Việt: k ↔ c, i ↔ y (kái → cái, kí → ký). */
    val sameSound: Boolean = false,
    /** Chữ của từ gốc bị xoá hoặc bị thay; null với chèn và đổi chỗ. */
    val removed: Char? = null,
    /** Chữ được chèn hoặc thay vào; null với xoá và đổi chỗ. */
    val added: Char? = null,
)

internal object Edits {
    /** Mọi chuỗi cách [word] đúng một thao tác Damerau: xoá, đổi chỗ hai chữ liền nhau, thay, chèn. */
    fun distanceOne(word: String, alphabet: CharArray): List<Edit> {
        val out = ArrayList<Edit>(word.length * alphabet.size * 2 + word.length * 2)
        for (i in word.indices) out += Edit(word.removeRange(i, i + 1), false, removed = word[i])
        for (i in 0 until word.length - 1) {
            if (word[i] != word[i + 1]) out += Edit(swap(word, i), false, transposition = true)
        }
        for (i in word.indices) {
            for (c in alphabet) {
                if (c != word[i]) {
                    out += Edit(
                        word.replaceRange(i, i + 1, c.toString()),
                        KeyboardAdjacency.isAdjacent(word[i], c),
                        sameSound = SameSound.isPair(word[i], c),
                        removed = word[i],
                        added = c,
                    )
                }
            }
        }
        for (i in 0..word.length) {
            for (c in alphabet) out += Edit(word.substring(0, i) + c + word.substring(i), false, apostropheInsertion = c == Apostrophes.STRAIGHT, added = c)
        }
        return out
    }

    private fun swap(word: String, i: Int): String = buildString {
        append(word, 0, i)
        append(word[i + 1])
        append(word[i])
        append(word, i + 2, word.length)
    }
}

/** Phím kề nhau trên QWERTY. Gõ trượt sang phím bên cạnh là lỗi gõ hay gặp nhất nên được ưu tiên khi sửa. */
internal object KeyboardAdjacency {
    private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val OFFSETS = doubleArrayOf(0.0, 0.5, 1.5)

    /** So chữ gốc đã bỏ dấu: `ơ` nằm trên phím `o`. Cùng một phím (o và ô) không tính là kề. */
    fun isAdjacent(a: Char, b: Char): Boolean {
        val pa = position(a) ?: return false
        val pb = position(b) ?: return false
        if (pa == pb) return false
        val rows = abs(pa.first - pb.first)
        val dx = abs(pa.second - pb.second)
        return rows <= 1 && dx <= 1.0
    }

    private fun position(c: Char): Pair<Int, Double>? {
        val base = Toneless.key(c.toString()).firstOrNull() ?: return null
        ROWS.forEachIndexed { row, keys ->
            val col = keys.indexOf(base)
            if (col >= 0) return row to col + OFFSETS[row]
        }
        return null
    }
}

internal object SameSound {
    private val PAIRS = setOf("kc", "ck", "iy", "yi")

    // Chữ → (chữ gốc, dấu thanh), chỉ cho k, c, i, y và i, y có dấu: hàm này chạy với mọi phép thay nên tra bảng.
    private val SOUNDS: Map<Char, Pair<Char, Char?>> = "kciyíìỉĩịýỳỷỹỵ".associateWith { Toneless.key(it.toString())[0] to Toneless.toneOf(it.toString()) }

    /** Cùng âm và cùng dấu thanh: kí → ký là cùng âm, kí → kỳ thì không. */
    fun isPair(a: Char, b: Char): Boolean {
        val sa = SOUNDS[a] ?: return false
        val sb = SOUNDS[b] ?: return false
        return sa.second == sb.second && "${sa.first}${sb.first}" in PAIRS
    }
}
```

- [ ] **Step 4: Sửa `Suggester.kt`**

4a. (`import vn.projectb.vietnamese.VietnameseText` đã có từ Task 6.) Thêm `import java.text.Normalizer` (dùng trong `oldStyleVariant`).

4b. Trong `suggest`, ngay trước dòng chú thích `// Từ học lưu kiểu dấu cũ` (vòng tra dữ liệu người dùng), thêm:

```kotlin
        // Tên tiếng Việt gõ không dấu khi đang ở tiếng Anh (Anh, Minh): chữ gõ đứng đầu, không nhường cho Anheuser, Minhaj.
        // Chỉ khi viết hoa: chữ thường (goi, tra, thu) thường là phần đầu từ tiếng Anh (going, travel, thus).
        if (language == Language.EN && composing[0].isUpperCase() && typed.length >= MIN_CORRECT_LENGTH &&
            typed.all { it < '\u0080' } && vietnamese?.hasTonelessKey(typed) == true
        ) {
            pool.offer(typed, SuggestionKind.TYPED, NAME_SCORE)
        }
        // Chữ đang gõ đã là một từ (có hoặc không dấu) thì không cần sửa: hoc → học chứ không → hoa.
        val capitalized = composing[0].isUpperCase()
        if (typed.length >= MIN_CORRECT_LENGTH && dictionaries.none { it.idOf(typed) >= 0 } && !isKnownWord(typed, typedKey, language, dictionaries)) {
            // Đang có từ bắt đầu bằng chữ gõ (wor → work, world) thì sửa một lỗi gõ (wor → for) ít khả năng hơn nhiều.
            val factor = if (pool.hasCompletion) CORRECTION_FACTOR_WITH_COMPLETIONS else CORRECTION_FACTOR
            for (dict in dictionaries) {
                for (candidate in corrections(typed, prev, dict, capitalized).take(CORRECTIONS_SHOWN)) {
                    pool.offer(candidate.word, SuggestionKind.CORRECTION, factor * dict.scaledFrequency(candidate.weight))
                }
            }
        }
```

4c. Thêm vào trong lớp `Suggester`: hàm `autocorrect`, `shownStrip`, `sameKeyFix` ngay sau hàm `suggest`; lớp `Candidate`, hàm `corrections`, `computeCorrections`, `dropsMark`, `isSameKeyMark`, `mayBeNewStyle`, `oldStyleVariant` ngay sau `private enum class Match`; lớp `CorrectionKey` và biến `lastCorrections` ngay sau biến `lastStrip`; hàm `isKnownWord` ngay trước `exactBonus`:

```kotlin
    /**
     * Chữ thay cho [typed] khi chốt bằng dấu cách/dấu câu, hoặc null nếu không đủ chắc. Chỉ trả đúng từ đang đứng đầu
     * thanh gợi ý, để chữ được chèn không bao giờ là chữ người dùng chưa thấy. Chế độ tiếng Việt chỉ sửa theo từ điển
     * tiếng Việt: sửa theo tiếng Anh ở đây sẽ phá chữ viết tắt kiểu "hok", "mik" thành "how", "mix".
     */
    fun autocorrect(previousWord: String?, typed: String, language: Language): String? {
        if (typed.length !in MIN_CORRECT_LENGTH..MAX_CORRECT_LENGTH) return null
        if (!typed.all { it.isLetter() || it == '\'' }) return null
        val lower = typed.lowercase(Locale.ROOT)
        val word = canonical(lower)
        val dict = (if (language == Language.VI) vietnamese else english) ?: return null
        if (dict.idOf(word) >= 0 || user.isKnown(lower) || user.isKnown(word)) return null
        val key = Toneless.key(word)
        when (language) {
            Language.VI -> {
                // Bộ gõ để nguyên phím thô (link, team, hok, ntn): gõ toàn chữ không dấu khi bật Telex/VNI là cố ý.
                if (word.all { it < '\u0080' }) return null
                // Âm tiết đúng chính tả mà từ điển không có (từ hiếm, tên riêng) vẫn là chữ người dùng muốn gõ.
                if (VietnameseText.isSyllable(word)) return null
                // Chưa có dấu thanh mà các dấu phụ đã gõ là phần đầu của một từ (đươ → được): người dùng đang gõ dở,
                // Telex/VNI gõ dấu thanh sau cùng. Sửa lúc này sẽ bỏ mất dấu đã gõ (đươ → đưa).
                if (Toneless.toneOf(word) == null && dict.strippedMatches(word, 1).isNotEmpty()) return null
            }
            Language.EN -> {
                if (lower in EN_SLANG) return null
                // Viết hoa, thêm s vào một từ có thật: tên riêng số nhiều (Bostons, Kennedys), không phải lỗi gõ.
                if (typed[0].isUpperCase() && lower.endsWith("s") && dict.idOf(lower.dropLast(1)) >= 0) return null
                // Tên tiếng Việt gõ không dấu (Anh, Linh, Duc) không được thành And, Line, Due.
                if (vietnamese?.hasTonelessKey(word) == true) return null
            }
        }
        val prev = previousWord?.let(UserStore::normalize)
        val best = if (dict.hasTonelessKey(key)) {
            // Chỉ thiếu dấu so với một từ (hoc → học) thì thêm dấu chỉ là gợi ý; sai chỗ dấu (cuả, tòan) thì sửa sang
            // từ cùng khoá, cùng dấu thanh, giữ dấu phụ đã gõ. Không sửa sang từ khác cách một lỗi gõ (hoc → hoa).
            if (language != Language.VI) return null
            sameKeyFix(word, key, dict) ?: return null
        } else {
            val ranked = corrections(word, prev, dict, typed[0].isUpperCase())
            val first = ranked.firstOrNull() ?: return null
            val runnerUp = ranked.getOrNull(1)?.weight ?: 0.0
            if (first.weight < MIN_CORRECTION_COUNT || first.weight < DOMINANCE * runnerUp) return null
            first
        }
        // Có từ bắt đầu bằng chữ đang gõ mà thông dụng ít nhất bằng từ sửa (sto → stock, story): có thể chỉ là gõ dở.
        val bestFrequency = dict.frequency(dict.idOf(best.word))
        if (dict.completions(word, 1).any { dict.frequency(it) >= bestFrequency }) return null
        val shown = shownStrip(previousWord, typed, language).firstOrNull() ?: return null
        if (shown.kind == SuggestionKind.TYPED || canonical(shown.text.lowercase(Locale.ROOT)) != best.word) return null
        return CasePattern.apply(typed, styled(best.word))
    }

    /**
     * Thanh gợi ý đang hiện cho [typed]: lúc chốt từ, IME vừa gọi [suggest] với đúng chữ đó nên dùng lại, không tính
     * lại. Chỉ dùng lại khi từ điển, kho dữ liệu học và kiểu dấu vẫn là những cái đã dùng để tính.
     */
    private fun shownStrip(previousWord: String?, typed: String, language: Language): List<Suggestion> {
        val last = lastStrip
        val inputs = inputs()
        // Thanh gợi ý có tiếng Anh (chữ không phải tiếng Việt) không dùng lại: tự sửa không được tuỳ vào thanh gợi ý có hiện
        // hay không.
        if (last != null && inputs.revision != null && last.previousWord == previousWord && last.composing == typed &&
            last.language == language && !last.includeEnglish && last.inputs == inputs
        ) {
            return last.result
        }
        return suggest(previousWord, typed, language)
    }

    /** Từ cùng khoá không dấu với [word], cùng dấu thanh và đúng các dấu phụ đã gõ (cuả → của, gía → giá). */
    private fun sameKeyFix(word: String, key: String, dict: Dictionary): Candidate? {
        val tone = Toneless.toneOf(word)
        val bare = Toneless.stripTones(word)
        val ranked = dict.idsWithKey(key)
            .map(dict::word)
            .filter { Toneless.toneOf(it) == tone && hasMarksOf(bare, Toneless.stripTones(it)) && !isBlocked(it) }
            .map { Candidate(it, dict.approxCount(dict.idOf(it))) }
            .sortedByDescending { it.weight }
        val best = ranked.firstOrNull() ?: return null
        val runnerUp = ranked.getOrNull(1)?.weight ?: 0.0
        // Không cần [MIN_CORRECTION_COUNT]: cùng chữ, cùng dấu phụ, cùng dấu thanh, chỉ khác chỗ đặt dấu (chữ gõ không
        // phải âm tiết đúng), nên từ hiếm (đói, chuối) cũng chắc là từ người dùng muốn gõ.
        return best.takeIf { it.weight >= DOMINANCE * runnerUp }
    }

    private class Candidate(val word: String, val weight: Double)

    /**
     * Ứng viên cách [typed] một lỗi gõ trong [dict], trọng số giảm dần. [capitalized]: chữ gõ viết hoa chữ đầu. Lúc chốt
     * từ, [autocorrect] cần đúng danh sách [suggest] vừa tính cho chữ đó: giữ lại kết quả gần nhất thay vì sinh lại
     * hơn nghìn phép sửa.
     */
    private fun corrections(typed: String, prev: String?, dict: Dictionary, capitalized: Boolean): List<Candidate> {
        val key = CorrectionKey(typed, prev, dict, capitalized, inputs())
        lastCorrections?.let { (oldKey, result) -> if (key.inputs.revision != null && oldKey == key) return result }
        return computeCorrections(typed, prev, dict, capitalized).also { lastCorrections = key to it }
    }

    private fun computeCorrections(typed: String, prev: String?, dict: Dictionary, capitalized: Boolean): List<Candidate> {
        val prevId = prev?.let(dict::idOf) ?: -1
        // Sinh lỗi gõ từ dạng kiểu cũ như từ điển: hoàa (kiểu mới) → hòaa → hòa; xoá chữ a cuối của hoàa thì ra hoàn.
        val source = oldStyleVariant(typed)
        val typedKey = Toneless.key(source)
        val typedTone = Toneless.toneOf(source)
        val best = HashMap<String, Double>()
        for (edit in Edits.distanceOne(source, dict.alphabet)) {
            if (dropsMark(edit)) continue
            // Tên riêng số nhiều (Bostons) không phải sở hữu thiếu dấu nháy (Boston's).
            if (capitalized && edit.apostropheInsertion && edit.text.endsWith("'s") && source.endsWith("s")) continue
            val text = if (mayBeNewStyle(edit.text)) canonical(edit.text) else edit.text
            val id = dict.idOf(text)
            if (id < 0 || isBlocked(text)) continue
            // Chỉ khác dấu (khong → không) thì chỉ gợi ý, không bao giờ tự sửa.
            if (Toneless.key(text) == typedKey) continue
            // Dấu thanh người dùng đã gõ là chủ ý: kái → cái được, kái → khi thì không.
            if (typedTone != null && Toneless.toneOf(text) != typedTone) continue
            var weight = dict.approxCount(id)
            if (edit.adjacentSubstitution) weight *= ADJACENT_BONUS
            // Đảo hai chữ (wnat → want), thiếu dấu nháy (youre → you're) và viết k thay c (kái → cái) hay gặp hơn
            // gõ sai hẳn một chữ.
            if (edit.transposition) weight *= TRANSPOSE_BONUS
            if (edit.apostropheInsertion) weight *= APOSTROPHE_BONUS
            if (edit.sameSound && dict === vietnamese) weight *= SAME_SOUND_BONUS
            if (prevId >= 0) weight *= 1.0 + dict.bigramScore(prevId, id) / BIGRAM_DIVISOR
            if (weight > (best[text] ?: 0.0)) best[text] = weight
        }
        return best.map { Candidate(it.key, it.value) }.sortedWith(compareByDescending<Candidate> { it.weight }.thenBy { it.word })
    }

    /**
     * Dấu phụ đã gõ (â ă ê ô ơ ư đ) là chủ ý như dấu thanh: không xoá, không thay bằng chữ khác. Chỉ cho đổi sang chữ
     * cùng phím cùng dấu phụ khác (ô ↔ ơ, â ↔ ă) hoặc cùng chữ khác dấu thanh.
     */
    private fun dropsMark(edit: Edit): Boolean {
        val removed = edit.removed?.let { Toneless.stripTones(it.toString())[0] } ?: return false
        if (removed !in MARKED) return false
        val added = edit.added?.let { Toneless.stripTones(it.toString())[0] } ?: return true
        return !isSameKeyMark(removed, added)
    }

    private fun isSameKeyMark(typed: Char, other: Char): Boolean =
        typed == other || SIBLING_MARKS.any { typed in it && other in it }

    /** Có thể là dấu đặt kiểu mới: oà, oé, uỳ... Chỉ những chữ này mới cần đổi về kiểu cũ trước khi tra từ điển. */
    private fun mayBeNewStyle(text: String): Boolean {
        for (i in 1 until text.length) {
            val base = NEW_STYLE_TONED[text[i]] ?: continue
            if ((base == 'y' && text[i - 1] == 'u') || (base != 'y' && text[i - 1] == 'o')) return true
        }
        return false
    }

    /**
     * [typed] gõ kiểu mới mà thừa một chữ (hoàa, khoẻe, thuỷy, tuỳy) không phải âm tiết nên không đổi kiểu được: dời
     * dấu từ a, e (sau o) hay y (sau u) lên o, u khi sau đó là hết chữ hoặc chính chữ ấy gõ lặp. Có phụ âm cuối (hoàn)
     * thì kiểu cũ cũng đặt dấu như thế, giữ nguyên; qu + y (quý) là âm đệm nên cũng giữ nguyên.
     */
    private fun oldStyleVariant(typed: String): String {
        for (i in 1 until typed.length) {
            val base = NEW_STYLE_TONED[typed[i]] ?: continue
            val glide = typed[i - 1]
            if (!(base == 'y' && glide == 'u') && !(base != 'y' && glide == 'o')) continue
            if (i >= 2 && (typed[i - 2] in VOWELS || typed[i - 2] == 'q')) continue
            if (i + 1 < typed.length && typed[i + 1] != base) continue
            val tone = Toneless.toneOf(typed[i].toString()) ?: continue
            val toned = Normalizer.normalize("$glide$tone", Normalizer.Form.NFC)
            return typed.substring(0, i - 1) + toned + base + typed.substring(i + 1)
        }
        return typed
    }

    private data class CorrectionKey(
        val typed: String,
        val prev: String?,
        val dict: Dictionary,
        val capitalized: Boolean,
        val inputs: Inputs,
    )

    private var lastCorrections: Pair<CorrectionKey, List<Candidate>>? = null

    /** Dạng lưu trong từ điển: dấu đặt kiểu cũ. */
    private fun canonical(word: String): String = VietnameseText.withToneStyle(word, newStyle = false)

    private fun styled(word: String): String = if (newToneStyle) VietnameseText.withToneStyle(word, newStyle = true) else word

    /**
     * [typed] là một từ có thật, chỉ có thể thiếu dấu: hoc (học) trong từ điển đang dùng; link, team ở tiếng Anh khi gõ
     * tiếng Việt; Anh, Linh ở tiếng Việt khi gõ tiếng Anh. Xét chéo ngôn ngữ chỉ khi chữ gõ toàn ASCII.
     */
    private fun isKnownWord(typed: String, typedKey: String, language: Language, dictionaries: List<Dictionary>): Boolean {
        if (dictionaries.any { it.hasTonelessKey(typedKey) }) return true
        if (typed.any { it >= '' }) return false
        return when (language) {
            Language.VI -> (english?.idOf(typed) ?: -1) >= 0
            Language.EN -> vietnamese?.hasTonelessKey(typedKey) == true
        }
    }
```

4d. Thêm vào `private companion object` của `Suggester`:

```kotlin
        const val MIN_CORRECT_LENGTH = 3
        const val MAX_CORRECT_LENGTH = 20
        const val MIN_CORRECTION_COUNT = 300.0
        const val DOMINANCE = 4.0
        const val ADJACENT_BONUS = 2.0
        const val TRANSPOSE_BONUS = 6.0
        const val APOSTROPHE_BONUS = 50.0
        const val SAME_SOUND_BONUS = 4.0
        const val BIGRAM_DIVISOR = 128.0
        const val CORRECTIONS_SHOWN = 2
        const val CORRECTION_FACTOR = 0.9
        const val CORRECTION_FACTOR_WITH_COMPLETIONS = 0.5

        // Cao hơn mọi điểm từ điển (tần suất + bigram + dữ liệu học đều dưới 10).
        const val NAME_SCORE = 10.0
        const val MARKED = "âăêôơưđ"
        val SIBLING_MARKS = listOf("ôơ", "âă")
        const val VOWELS = "aăâeêioôơuưy"

        /** Chữ a, e, y có dấu thanh → chữ gốc: chỗ kiểu mới đặt dấu trong oa, oe, uy. */
        val NEW_STYLE_TONED: Map<Char, Char> = "áàảãạéèẻẽẹýỳỷỹỵ".associateWith { Toneless.key(it.toString())[0] }

        // Chữ tiếng Anh thân mật hay gõ tắt: đúng ý người gõ, không phải lỗi (pls → plus, hehe → here).
        val EN_SLANG = setOf(
            "pls", "plz", "hehe", "haha", "hows", "lol", "lmao", "omg", "btw", "idk", "imo", "tbh", "thx", "brb",
            "gonna", "wanna", "gotta", "kinda", "yep", "yup", "nope", "nah", "hmm", "ugh", "cuz", "tho",
        )
```

- [ ] **Step 5: Chạy test, xác nhận pass**

Run: `GW :core:suggest:test`
Expected: PASS (5 test trong `EditsTest`, 12 test trong `AutocorrectTest`, `SuggesterTest` vẫn PASS).

- [ ] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/suggest && git commit -m "feat(suggest): tự sửa thận trọng theo khoảng cách Damerau và phím kề nhau" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 8: Gõ tắt (`ShortcutExpander`)

**Files:**
- Create: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/ShortcutExpander.kt`
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/ShortcutExpanderTest.kt`

**Phụ thuộc:** Task 1, 3. Song song được với Task 4, 5, 19.

Bộ gõ hiện chữ tắt có `đ` theo cách khó đoán, nên phải so nhiều dạng:
- Telex `ddc`: `dd` → `đ`, nhưng `đc` không phải âm tiết nên khi bật khôi phục phím thô, chữ hiện ra và chữ chốt đều là `ddc`. Tắt khôi phục thì là `đc`. VNI tương tự với `d9c`.
- Telex `sddt` hay `sdt`: `dd` chỉ thành `đ` khi đứng đầu từ, nên không gõ ra được `sđt`; chữ chốt là `sddt` hoặc `sdt`.

Vì vậy một từ chốt khớp chữ tắt nếu: chữ chốt trùng chữ tắt, hoặc phím thô trùng chữ tắt, hoặc phím thô trùng chữ tắt đã mã hoá theo kiểu gõ đang dùng (`đc` → `ddc`/`d9c`), hoặc chữ chốt trùng chữ tắt khi coi `đ` như `d` (`sdt` ↔ `sđt`, `dc` ↔ `đc`). Chỉ bỏ qua khác biệt đ/d, các dấu khác phải khớp đúng: chữ tắt `cà` không bung chữ `ca`, chữ `kó` không bung chữ tắt `ko`. Không phân biệt hoa thường.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.suggest

import vn.projectb.vietnamese.InputMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShortcutExpanderTest {
    private val expander = ShortcutExpander()

    @Test
    fun expandsDefaults() {
        assertEquals("không", expander.expand("ko", "ko", InputMethod.TELEX))
        assertEquals("như thế nào", expander.expand("ntn", "ntn", InputMethod.TELEX))
        assertNull(expander.expand("không", "khoong", InputMethod.TELEX))
    }

    @Test
    fun followsCapitalization() {
        assertEquals("Không", expander.expand("Ko", "Ko", InputMethod.TELEX))
        assertEquals("KHÔNG", expander.expand("KO", "KO", InputMethod.TELEX))
        assertEquals("Số điện thoại", expander.expand("Sdt", "Sdt", InputMethod.TELEX))
    }

    @Test
    fun matchesStrokeAbbreviationsHoweverTheyWereTyped() {
        assertEquals("được", expander.expand("ddc", "ddc", InputMethod.TELEX))
        assertEquals("được", expander.expand("đc", "ddc", InputMethod.TELEX))
        assertEquals("được", expander.expand("d9c", "d9c", InputMethod.VNI))
        assertEquals("số điện thoại", expander.expand("sdt", "sdt", InputMethod.TELEX))
        assertEquals("số điện thoại", expander.expand("sddt", "sddt", InputMethod.TELEX))
        assertEquals("số điện thoại", expander.expand("sđt", "sđt", null))
    }

    @Test
    fun accentedWordDoesNotMatchTonelessForm() {
        assertNull(expander.expand("kó", "kos", InputMethod.TELEX))
    }

    @Test
    fun unaccentedWordOnlyMatchesShortcutsDifferingByStroke() {
        val custom = ShortcutExpander(mapOf("cà" to "cà phê", "đt" to "điện thoại"))
        assertEquals("cà phê", custom.expand("cà", "caf", InputMethod.TELEX))
        assertNull(custom.expand("ca", "ca", InputMethod.TELEX))
        assertEquals("điện thoại", custom.expand("dt", "dt", InputMethod.TELEX))
    }

    @Test
    fun userShortcutsReplaceDefaults() {
        val custom = ShortcutExpander(mapOf("hn" to "Hà Nội"))
        assertEquals("Hà Nội", custom.expand("hn", "hn", InputMethod.TELEX))
        assertNull(custom.expand("ko", "ko", InputMethod.TELEX))
        custom.update(mapOf("ko" to "không"))
        assertNull(custom.expand("hn", "hn", InputMethod.TELEX))
        assertEquals("không", custom.expand("ko", "ko", InputMethod.TELEX))
    }

    // Kiểu dấu đổi sau khi đặt chữ tắt (hoà ↔ hòa, thuỷ ↔ thủy): chữ tắt vẫn bung.
    @Test
    fun keysMatchAcrossToneStyles() {
        assertEquals("hoà bình", ShortcutExpander(mapOf("hoà" to "hoà bình")).expand("hòa", "hoaf", null))
        assertEquals("hoà bình", ShortcutExpander(mapOf("hòa" to "hoà bình")).expand("hoà", "hoaf", null))
        assertEquals("thuỷ thủ", ShortcutExpander(mapOf("thủy" to "thuỷ thủ")).expand("Thuỷ", "thuyr", null)?.lowercase())
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:suggest:test`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'ShortcutExpander'`.

- [ ] **Step 3: `ShortcutExpander.kt`**

```kotlin
package vn.projectb.suggest

import java.util.Locale
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseText

/**
 * Gõ tắt: bung từ vừa chốt thành cụm từ đầy đủ. Bộ gõ hiện chữ tắt có `đ` theo nhiều cách (ddc là phím thô vì đc
 * không phải âm tiết; sđt không gõ ra được vì dd chỉ thành đ ở đầu từ), nên so cả phím thô, chữ tắt mã hoá theo
 * kiểu gõ, và dạng coi đ như d. Chỉ gọi từ luồng chính.
 */
class ShortcutExpander(shortcuts: Map<String, String> = DEFAULTS) {
    private var exact: Map<String, String> = emptyMap()
    private var stroked: Map<String, String> = emptyMap()
    private val encoded = HashMap<InputMethod, Map<String, String>>()

    init {
        update(shortcuts)
    }

    fun update(shortcuts: Map<String, String>) {
        exact = shortcuts.mapKeys { canonical(it.key) }
        // Chỉ bỏ qua khác biệt đ/d, không bỏ dấu khác: chữ tắt "cà" mà bung cả "ca" thì người dùng không gõ "ca" được.
        // Hai chữ tắt chỉ khác đ/d (dc, đc) thì chữ tắt viết bằng d được ưu tiên.
        stroked = buildMap {
            exact.entries.sortedBy { 'đ' in it.key }.forEach { putIfAbsent(unstroke(it.key), it.value) }
        }
        encoded.clear()
    }

    /** Cụm từ thay cho từ vừa chốt [visible] (gõ bằng phím [rawKeys] theo [method]; null khi không gõ tiếng Việt), hoặc null. */
    fun expand(visible: String, rawKeys: String, method: InputMethod?): String? {
        if (visible.isEmpty()) return null
        val shown = canonical(visible)
        val raw = rawKeys.lowercase(Locale.ROOT)
        val expansion = exact[shown]
            ?: exact[raw]
            ?: method?.let { encodedFor(it)[raw] }
            ?: stroked[unstroke(shown)]
            ?: return null
        return CasePattern.apply(visible, expansion)
    }

    private fun unstroke(word: String) = word.replace('đ', 'd')

    // Đưa cả chữ tắt và chữ gõ về kiểu dấu cũ như từ điển: đổi kiểu dấu (hoà ↔ hòa) sau khi đặt chữ tắt vẫn khớp.
    private fun canonical(word: String) = VietnameseText.withToneStyle(word.lowercase(Locale.ROOT), newStyle = false)

    private fun encodedFor(method: InputMethod): Map<String, String> = encoded.getOrPut(method) {
        exact.mapKeys { VietnameseText.encodeKeys(it.key, method).lowercase(Locale.ROOT) }
    }

    companion object {
        val DEFAULTS: Map<String, String> = linkedMapOf(
            "ko" to "không",
            "dc" to "được",
            "đc" to "được",
            "vs" to "với",
            "ntn" to "như thế nào",
            "bn" to "bao nhiêu",
            "mn" to "mọi người",
            "cx" to "cũng",
            "trc" to "trước",
            "sđt" to "số điện thoại",
        )
    }
}
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: `GW :core:suggest:test`
Expected: PASS (6 test mới trong `ShortcutExpanderTest`).

- [ ] **Step 5: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/suggest && git commit -m "feat(suggest): gõ tắt khớp cả phím thô và dạng không dấu, giữ hoa thường" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 9: Công cụ dựng từ điển (`:tools:dictbuilder`)

**Files:**
- Modify: `android/settings.gradle.kts`
- Create: `android/tools/dictbuilder/build.gradle.kts`
- Create: `android/tools/dictbuilder/src/main/kotlin/vn/projectb/dictbuilder/Tokenizer.kt`
- Create: `android/tools/dictbuilder/src/main/kotlin/vn/projectb/dictbuilder/CorpusCounter.kt`
- Create: `android/tools/dictbuilder/src/main/kotlin/vn/projectb/dictbuilder/Main.kt`
- Create: `android/tools/dictbuilder/src/main/kotlin/vn/projectb/dictbuilder/SeedBigrams.kt`
- Create: `android/tools/dictbuilder/src/main/kotlin/vn/projectb/dictbuilder/ApostropheForms.kt` (bỏ dont, cant... khi dạng có dấu nháy gặp nhiều hơn hẳn)
- Create: `android/tools/dictbuilder/seed/vi-bigrams.tsv` (cặp từ hội thoại tự soạn)
- Test: `android/tools/dictbuilder/src/test/kotlin/vn/projectb/dictbuilder/TokenizerTest.kt`
- Test: `android/tools/dictbuilder/src/test/kotlin/vn/projectb/dictbuilder/CorpusCounterTest.kt`
- Test: `android/tools/dictbuilder/src/test/kotlin/vn/projectb/dictbuilder/BuildDictionaryTest.kt`

**Phụ thuộc:** Task 1, 4. Song song được với Task 6, 11.

Tự đếm unigram/bigram từ file `*-sentences.txt` của Leipzig (mỗi dòng `<số>\t<câu>`), không dùng file `co_n`. Tách từ: chuẩn hoá NFC, chữ thường, cắt ở mọi ký tự không phải chữ cái. Dấu câu, chữ số và từ bị loại đều cắt chuỗi, nên bigram không vắt qua dấu phẩy hay qua từ nước ngoài. Lọc rác (sửa sau lần soát từ điển thật, bản đầu có cả chữ cái a–z, `th/st/nd/rd/s` của `4th`/`1990s`, `www/com/https/html/org`):

- `` ` `` `‘` `’` `‛` `´` `ʼ` coi như `'`; tiếng Anh giữ dấu nháy nằm giữa hai chữ cái.
- Bỏ cả cụm (giữa hai khoảng trắng) có `://`, `www.`, `@` hoặc dạng chữ.chữ (tên miền `dailymail.com`, `index.html`).
- Bỏ phần chữ dính vào chữ số (`4th`, `1990s`, `2024's`, `mp3`, `covid19`).
- Tiếng Anh: chữ cái đơn lẻ chỉ giữ `a`, `i`; bỏ `th`, `st`, `nd`, `rd` đứng riêng (đuôi số thứ tự, viết tắt Rd., St.).
- Tiếng Việt: chỉ giữ âm tiết trọn vẹn (`VietnameseText.isSyllable`, dấu phải đặt đúng chỗ kiểu cũ hoặc kiểu mới, nên `qúy` bị bỏ); âm tiết một chữ cái chỉ giữ các từ thật (`a à á ạ ả e ê ế o ô ồ ố ổ ơ ờ ở ợ u ủ ụ ừ ứ y ý ỷ`); mọi âm tiết được đưa về **dấu kiểu cũ** (`hoà` → `hòa`, `khoẻ` → `khỏe`, `thuỷ` → `thủy`) nên hai kiểu đặt dấu cộng chung số lần unigram và bigram. `Suggester` viết lại theo kiểu của người dùng (Task 6).

Cặp từ hội thoại tự soạn (`seed/vi-bigrams.tsv`, ~100 cặp, tham số thứ tư của lệnh dựng): kho tin tức thiếu `xin chào`, `cảm ơn`, `dạ vâng`, `đi nhé`. Mỗi cặp được cộng thêm 3 lần số lần của cặp mạnh nhất cùng từ trước (ít nhất 100), nhưng không vượt cặp mạnh nhất của cả kho (để không kéo thang điểm bigram của mọi cặp khác xuống); từ chưa có được thêm với số lần tối thiểu. Một từ trước chỉ nên có ít cặp tự soạn: các cặp cùng từ trước có điểm bigram gần nhau và xếp theo tần suất từ sau (vì thế chỉ giữ `dạ vâng`, không thêm `dạ em`, `dạ anh`). Giới hạn:

| | Số từ tối đa | Số lần tối thiểu của từ | Số bigram tối đa | Số lần tối thiểu của bigram |
|---|---|---|---|---|
| VI | 10 000 | 3 | 300 000 | 2 |
| EN | 50 000 | 3 | 200 000 | 3 |

- [ ] **Step 1: Đăng ký module**

`android/settings.gradle.kts`, thay dòng `include(...)`:

```kotlin
include(":core:vietnamese", ":core:suggest", ":core:data", ":keyboard", ":app", ":tools:dictbuilder")
```

`android/tools/dictbuilder/build.gradle.kts`:

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

application {
    mainClass.set("vn.projectb.dictbuilder.MainKt")
    // Bảng bigram của 300 nghìn câu tiếng Việt cần vài trăm MB.
    applicationDefaultJvmArgs = listOf("-Xmx3g")
}

dependencies {
    implementation(project(":core:suggest"))
    implementation(project(":core:vietnamese"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}
```

- [ ] **Step 2: Viết test**

`TokenizerTest.kt`:

```kotlin
package vn.projectb.dictbuilder

import vn.projectb.suggest.Language
import kotlin.test.Test
import kotlin.test.assertEquals

class TokenizerTest {
    @Test
    fun vietnameseKeepsSyllablesAndBreaksOnPunctuationAndDigits() {
        val runs = Tokenizer(Language.VI).runs("Hôm nay, tôi đi học ở Hà Nội lúc 7 giờ.")
        assertEquals(
            listOf(listOf("hôm", "nay"), listOf("tôi", "đi", "học", "ở", "hà", "nội", "lúc"), listOf("giờ")),
            runs,
        )
    }

    @Test
    fun vietnameseDropsForeignWordsAndSplitsAroundThem() {
        val runs = Tokenizer(Language.VI).runs("Tôi dùng Facebook mỗi ngày")
        assertEquals(listOf(listOf("tôi", "dùng"), listOf("mỗi", "ngày")), runs)
    }

    @Test
    fun vietnameseDropsUnaccentedStopSyllables() {
        // hot, top, chat: chữ tiếng Anh hoặc tiếng Việt bỏ dấu, âm tắc không dấu thanh nên không vào vi.dict.
        val runs = Tokenizer(Language.VI).runs("Tôi chat với bạn về tin hot top đầu")
        assertEquals(listOf(listOf("tôi"), listOf("với", "bạn", "về", "tin"), listOf("đầu")), runs)
    }

    @Test
    fun normalizesDecomposedText() {
        assertEquals(listOf(listOf("việt")), Tokenizer(Language.VI).runs("Việt"))
    }

    @Test
    fun englishKeepsInnerApostrophes() {
        val runs = Tokenizer(Language.EN).runs("Don’t stop: it's 2024's best.")
        assertEquals(listOf(listOf("don't", "stop"), listOf("it's"), listOf("best")), runs)
    }

    @Test
    fun englishNormalizesApostropheLookalikes() {
        val runs = Tokenizer(Language.EN).runs("I`m sure we‘re fine, it‛s ok, you´ll see, theyʼve gone")
        assertEquals(
            listOf(listOf("i'm", "sure", "we're", "fine"), listOf("it's", "ok"), listOf("you'll", "see"), listOf("they've", "gone")),
            runs,
        )
    }

    @Test
    fun dropsTokensGluedToDigits() {
        val runs = Tokenizer(Language.EN).runs("the 4th race in the 1990s used mp3 and covid19 data")
        assertEquals(listOf(listOf("the"), listOf("race", "in", "the"), listOf("used"), listOf("and"), listOf("data")), runs)
    }

    @Test
    fun dropsUrlsAndEmailChunks() {
        val runs = Tokenizer(Language.EN).runs("see https://example.com/page.html or www.site.org and mail me@site.org now")
        assertEquals(listOf(listOf("see"), listOf("or"), listOf("and", "mail"), listOf("now")), runs)
        val vi = Tokenizer(Language.VI).runs("xem tại https://vnexpress.net/tin hoặc gửi về ban@toà.vn nhé")
        assertEquals(listOf(listOf("xem", "tại"), listOf("hoặc", "gửi", "về"), listOf("nhé")), vi)
    }

    @Test
    fun dropsBareDomainsAndOrdinalSuffixes() {
        val runs = Tokenizer(Language.EN).runs("read it on DailyMail.com or index.html near Valley Rd and the 5 th st")
        assertEquals(listOf(listOf("read", "it", "on"), listOf("or"), listOf("near", "valley"), listOf("and", "the")), runs)
    }

    @Test
    fun englishSingleLettersOnlyAAndI() {
        val runs = Tokenizer(Language.EN).runs("a b c and i x went to the u s")
        assertEquals(listOf(listOf("a"), listOf("and", "i"), listOf("went", "to", "the")), runs)
    }

    @Test
    fun vietnameseSingleLettersOnlyRealWords() {
        // ạ, ở, ừ, ý là từ thật; ã, ĩ, ỡ chỉ là mảnh chữ hỏng hay ký hiệu.
        val runs = Tokenizer(Language.VI).runs("dạ ạ ừ ở đây có ý ã ĩ ỡ vậy")
        assertEquals(listOf(listOf("dạ", "ạ", "ừ", "ở", "đây", "có", "ý"), listOf("vậy")), runs)
    }

    @Test
    fun vietnameseMergesToneStylesAndDropsMisplacedTones() {
        val runs = Tokenizer(Language.VI).runs("hoà bình khoẻ mạnh thuỷ lợi qúy vị")
        assertEquals(listOf(listOf("hòa", "bình", "khỏe", "mạnh", "thủy", "lợi"), listOf("vị")), runs)
    }
}
```

`CorpusCounterTest.kt`:

```kotlin
package vn.projectb.dictbuilder

import kotlin.test.Test
import kotlin.test.assertEquals

class CorpusCounterTest {
    @Test
    fun countsAndPrunes() {
        val counter = CorpusCounter()
        repeat(5) { counter.add(listOf("xin", "chào", "bạn")) }
        repeat(2) { counter.add(listOf("chào", "em")) }
        counter.add(listOf("hiếm"))
        val counts = counter.prune(Limits(maxWords = 3, minCount = 2, maxBigrams = 10, minBigramCount = 2))
        assertEquals(mapOf("chào" to 7L, "xin" to 5L, "bạn" to 5L), counts.unigrams)
        assertEquals(mapOf(("xin" to "chào") to 5L, ("chào" to "bạn") to 5L), counts.bigrams)
    }

    @Test
    fun bigramLimitKeepsMostFrequent() {
        val counter = CorpusCounter()
        repeat(3) { counter.add(listOf("a", "b")) }
        repeat(2) { counter.add(listOf("b", "a")) }
        val counts = counter.prune(Limits(maxWords = 10, minCount = 1, maxBigrams = 1, minBigramCount = 1))
        assertEquals(mapOf(("a" to "b") to 3L), counts.bigrams)
    }
}
```

`BuildDictionaryTest.kt`:

```kotlin
package vn.projectb.dictbuilder

import java.io.File
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import vn.projectb.suggest.Dictionary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BuildDictionaryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun buildsLoadableDictionaryFromLeipzigSentences() {
        val input = tmp.newFile("vie-sentences.txt")
        input.writeText((1..3).joinToString("\n") { "$it\tXin chào bạn, chào em." }, Charsets.UTF_8)
        val output = File(tmp.root, "out/vi.dict")
        main(arrayOf("vi", input.path, output.path))
        val dict = output.inputStream().use { Dictionary.load(it) }
        assertEquals(listOf("bạn", "chào", "em", "xin"), (0 until dict.size).map(dict::word))
        val chao = dict.idOf("chào")
        assertEquals(listOf("bạn", "em"), dict.nextWords(chao, 5).map { dict.word(it.first) })
    }

    @Test
    fun seedPairsAreMergedWithABoost() {
        val input = tmp.newFile("vie-sentences.txt")
        val lines = (1..5).map { "Xin lỗi bạn." } + (1..2).map { "Cảm giác lạ." } + listOf("Cảm ơn.", "Chào bạn.")
        input.writeText(lines.mapIndexed { i, line -> "${i + 1}\t$line" }.joinToString("\n"), Charsets.UTF_8)
        val seed = tmp.newFile("seed.tsv")
        seed.writeText("# cặp từ hội thoại\nxin\tchào\nxin\tphép\ncảm\tơn\ndạ\tvâng\n", Charsets.UTF_8)
        val output = File(tmp.root, "out/vi.dict")
        main(arrayOf("vi", input.path, output.path, seed.path))
        val dict = output.inputStream().use { Dictionary.load(it) }
        fun next(word: String) = dict.nextWords(dict.idOf(word), 5).map { dict.word(it.first) }
        // Cặp tự soạn đầu tiên đứng trên cặp mạnh nhất của từ trước trong kho văn bản, cặp thứ hai đứng dưới nó.
        assertEquals(listOf("chào", "lỗi", "phép"), next("xin"))
        assertEquals("ơn", next("cảm").first())
        // Từ chỉ có trong cặp tự soạn vẫn vào từ điển.
        assertEquals(listOf("vâng"), next("dạ"))
    }

    @Test
    fun seedFileRejectsNonSyllables() {
        val seed = tmp.newFile("bad.tsv")
        seed.writeText("xin\thello\n", Charsets.UTF_8)
        val error = runCatching { SeedBigrams.read(seed) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException, error.toString())
        assertTrue("dòng 1" in error.message.orEmpty(), error.message)
    }

    @Test
    fun seedFileRejectsMoreThanTwoPairsPerWord() {
        val seed = tmp.newFile("many.tsv")
        seed.writeText("có\tthể\ncó\tgì\ncó\tkhỏe\n", Charsets.UTF_8)
        val error = runCatching { SeedBigrams.read(seed) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException, error.toString())
        assertTrue("dòng 3" in error.message.orEmpty(), error.message)
    }

    @Test
    fun seedBoostDoesNotStackOnCorpusCounts() {
        val counts = Counts(
            unigrams = mapOf("có" to 100L, "thể" to 90L, "gì" to 50L, "khi" to 40L),
            bigrams = mapOf(("có" to "thể") to 400L, ("có" to "gì") to 300L, ("có" to "khi") to 200L),
        )
        val merged = SeedBigrams.merge(counts, listOf("có" to "gì", "có" to "khi"), Limits.VI)
        // Cặp đầu lên gấp bốn cặp mạnh nhất nhưng không vượt cặp mạnh nhất của cả kho; cặp thứ hai đã đủ cao thì giữ.
        assertEquals(400L, merged.bigrams["có" to "gì"])
        assertEquals(200L, merged.bigrams["có" to "khi"])
        assertEquals(400L, merged.bigrams["có" to "thể"])
    }

    @Test
    fun englishDropsBareFormsOfApostropheWords() {
        val counts = Counts(
            unigrams = mapOf(
                "dont" to 10L, "don't" to 30L, "its" to 100L, "it's" to 250L, "cant" to 5L, "can't" to 14L, "go" to 50L,
                "thats" to 2L, "that's" to 40L, "fridays" to 5L, "friday's" to 40L, "id" to 5L, "i'd" to 40L,
                "lets" to 5L, "let's" to 40L,
            ),
            bigrams = mapOf(("dont" to "go") to 3L, ("don't" to "go") to 9L, ("its" to "go") to 4L),
        )
        val kept = ApostropheForms.dropBareForms(counts)
        // Đúng 3 lần thì bỏ; dưới 3 lần (its 2,5 lần, cant 2,8 lần) thì giữ. Sở hữu (friday's), 'd và let's không
        // tính: lets là động từ (it lets you).
        assertEquals(
            setOf("don't", "its", "it's", "cant", "can't", "go", "that's", "fridays", "friday's", "id", "i'd", "lets", "let's"),
            kept.unigrams.keys,
        )
        assertEquals(setOf("don't" to "go", "its" to "go"), kept.bigrams.keys)
    }

    @Test
    fun theBundledSeedFileIsValid() {
        // Thư mục làm việc của test là android/tools/dictbuilder.
        val pairs = SeedBigrams.read(File("seed/vi-bigrams.tsv"))
        assertTrue(pairs.size in 50..150, "${pairs.size} cặp")
        assertEquals(pairs.size, pairs.toSet().size)
    }
}
```

- [ ] **Step 3: Chạy test, xác nhận fail**

Run: `GW :tools:dictbuilder:test`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'Tokenizer'`.

- [ ] **Step 4: `Tokenizer.kt`**

```kotlin
package vn.projectb.dictbuilder

import java.text.Normalizer
import java.util.Locale
import vn.projectb.suggest.Language
import vn.projectb.vietnamese.VietnameseText

/**
 * Tách một câu thành các chuỗi từ liền nhau. Dấu câu, chữ số và từ bị loại đều cắt chuỗi để không đếm bigram vắt
 * qua dấu phẩy, con số, hay một từ nước ngoài đã bị bỏ.
 */
class Tokenizer(private val language: Language) {
    fun runs(sentence: String): List<List<String>> {
        val text = normalize(sentence)
        val runs = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        fun breakRun() {
            if (current.isNotEmpty()) {
                runs += current
                current = mutableListOf()
            }
        }
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c.isLetter() -> {
                    var j = i
                    while (j < text.length && (text[j].isLetter() || isInnerApostrophe(text, j))) j++
                    val token = if (gluedToDigit(text, i, j)) null else keep(text.substring(i, j))
                    if (token != null) current += token else breakRun()
                    i = j
                }
                c.isWhitespace() -> i++
                else -> {
                    breakRun()
                    i++
                }
            }
        }
        breakRun()
        return runs
    }

    private fun normalize(sentence: String): String {
        var text = Normalizer.normalize(sentence, Normalizer.Form.NFC).lowercase(Locale.ROOT)
        for (c in APOSTROPHES) text = text.replace(c, '\'')
        // Mảnh của địa chỉ web, tên miền và email (www, com, https, html) không phải từ; thay cả cụm bằng dấu cắt chuỗi.
        return URL_CHUNK.replace(text, " | ")
    }

    private fun isInnerApostrophe(text: String, j: Int): Boolean =
        language == Language.EN && text[j] == '\'' && j + 1 < text.length && text[j + 1].isLetter()

    // 4th, 1990s, 2024's, mp3: phần chữ dính vào số là hậu tố hay mã, không phải từ.
    private fun gluedToDigit(text: String, start: Int, end: Int): Boolean {
        fun digitAt(k: Int) = k in text.indices && text[k].isDigit()
        fun apostropheAt(k: Int) = k in text.indices && text[k] == '\''
        return digitAt(start - 1) || (apostropheAt(start - 1) && digitAt(start - 2)) ||
            digitAt(end) || (apostropheAt(end) && digitAt(end + 1))
    }

    /** Dạng ghi vào từ điển, hoặc null nếu bỏ. Tiếng Việt đưa về một kiểu đặt dấu (kiểu cũ) để hoà/hòa là một từ. */
    private fun keep(token: String): String? = when (language) {
        Language.VI -> when {
            !VietnameseText.isSyllable(token) -> null
            token.length == 1 && token !in VI_SINGLE_LETTERS -> null
            else -> VietnameseText.withToneStyle(token, newStyle = false)
        }
        Language.EN -> when {
            token.length > MAX_EN_LENGTH || !token.all { it in 'a'..'z' || it == '\'' } -> null
            // Chữ cái đơn lẻ (b, c, x) là ký hiệu hay mảnh của U.S., chỉ "a" và "i" là từ.
            token.length == 1 && token != "a" && token != "i" -> null
            // Đuôi số thứ tự (5 th) và viết tắt Rd., St.: không phải từ để gợi ý.
            token in EN_SUFFIXES -> null
            else -> token
        }
    }

    private companion object {
        const val MAX_EN_LENGTH = 24
        val APOSTROPHES = charArrayOf('`', '‘', '’', '‛', '´', 'ʼ')
        val URL_CHUNK = Regex("""\S*(?:://|www\.|@|[\p{L}\d]\.\p{L}{2,})\S*""")
        val EN_SUFFIXES = setOf("th", "st", "nd", "rd")

        // Âm tiết một chữ cái là từ thật (thán từ, đại từ, động từ); các chữ còn lại trong kho văn bản là ký hiệu
        // (phương án A, B), viết tắt hay mảnh chữ hỏng.
        val VI_SINGLE_LETTERS = setOf(
            "a", "à", "á", "ạ", "ả", "e", "ê", "ế", "o", "ô", "ồ", "ố", "ổ", "ơ", "ờ", "ở", "ợ",
            "u", "ủ", "ụ", "ừ", "ứ", "y", "ý", "ỷ",
        )
    }
}
```

- [ ] **Step 5: `CorpusCounter.kt`**

```kotlin
package vn.projectb.dictbuilder

import vn.projectb.suggest.Language

data class Limits(val maxWords: Int, val minCount: Long, val maxBigrams: Int, val minBigramCount: Int) {
    companion object {
        val VI = Limits(maxWords = 10_000, minCount = 3, maxBigrams = 300_000, minBigramCount = 2)
        val EN = Limits(maxWords = 50_000, minCount = 3, maxBigrams = 200_000, minBigramCount = 3)

        fun forLanguage(language: Language): Limits = if (language == Language.VI) VI else EN
    }
}

data class Counts(val unigrams: Map<String, Long>, val bigrams: Map<Pair<String, String>, Long>)

/** Đếm từ và cặp từ liền nhau. Cặp từ lưu theo khoá Long (id trước << 32 | id sau) cho đỡ tốn bộ nhớ. */
class CorpusCounter {
    private val ids = HashMap<String, Int>()
    private val words = ArrayList<String>()
    private var counts = LongArray(1024)
    private val bigrams = HashMap<Long, Int>()

    fun add(run: List<String>) {
        var prev = -1
        for (token in run) {
            val id = idOf(token)
            counts[id]++
            if (prev >= 0) bigrams.merge((prev.toLong() shl 32) or id.toLong(), 1, Int::plus)
            prev = id
        }
    }

    /** Giữ [Limits.maxWords] từ nhiều nhất và bigram giữa các từ đó; cùng số lần thì xếp theo chữ để kết quả ổn định. */
    fun prune(limits: Limits): Counts {
        val kept = words.indices
            .filter { counts[it] >= limits.minCount }
            .sortedWith(compareByDescending<Int> { counts[it] }.thenBy { words[it] })
            .take(limits.maxWords)
        val keptSet = kept.toHashSet()
        val unigrams = kept.associate { words[it] to counts[it] }
        val pairs = bigrams.entries
            .filter { it.value >= limits.minBigramCount && prevOf(it.key) in keptSet && nextOf(it.key) in keptSet }
            .sortedWith(compareByDescending<Map.Entry<Long, Int>> { it.value }.thenBy { it.key })
            .take(limits.maxBigrams)
            .associate { (words[prevOf(it.key)] to words[nextOf(it.key)]) to it.value.toLong() }
        return Counts(unigrams, pairs)
    }

    private fun idOf(token: String): Int = ids.getOrPut(token) {
        words += token
        if (words.size > counts.size) counts = counts.copyOf(counts.size * 2)
        words.size - 1
    }

    private fun prevOf(key: Long): Int = (key ushr 32).toInt()

    private fun nextOf(key: Long): Int = (key and 0xFFFFFFFFL).toInt()
}
```

- [ ] **Step 6: `Main.kt`, `SeedBigrams.kt`, `ApostropheForms.kt`, `seed/vi-bigrams.tsv`**

`Main.kt`:

```kotlin
package vn.projectb.dictbuilder

import java.io.File
import kotlin.system.exitProcess
import vn.projectb.suggest.DictionaryWriter
import vn.projectb.suggest.Language

fun main(args: Array<String>) {
    if (args.size !in 3..4) {
        System.err.println("Cách dùng: dictbuilder <vi|en> <file -sentences.txt> <file .dict đầu ra> [file cặp từ tự soạn .tsv]")
        exitProcess(2)
    }
    val language = when (args[0]) {
        "vi" -> Language.VI
        "en" -> Language.EN
        else -> {
            System.err.println("Ngôn ngữ phải là vi hoặc en")
            exitProcess(2)
        }
    }
    val input = File(args[1])
    val output = File(args[2])
    val seed = args.getOrNull(3)?.let { SeedBigrams.read(File(it)) }.orEmpty()
    val tokenizer = Tokenizer(language)
    val counter = CorpusCounter()
    var lines = 0
    input.bufferedReader(Charsets.UTF_8).useLines { sequence ->
        sequence.forEach { line ->
            // Mỗi dòng của Leipzig là "<số thứ tự>\t<câu>".
            tokenizer.runs(line.substringAfter('\t')).forEach(counter::add)
            lines++
        }
    }
    val limits = Limits.forLanguage(language)
    val merged = SeedBigrams.merge(counter.prune(limits), seed, limits)
    val counts = if (language == Language.EN) ApostropheForms.dropBareForms(merged) else merged
    val dropped = merged.unigrams.keys - counts.unigrams.keys
    if (dropped.isNotEmpty()) println("Bỏ ${dropped.size} chữ thiếu dấu nháy: ${dropped.sorted().joinToString(" ")}")
    output.absoluteFile.parentFile?.mkdirs()
    output.outputStream().use { DictionaryWriter.write(counts.unigrams, counts.bigrams, it) }
    println("Đã đọc $lines câu, ${seed.size} cặp tự soạn: ${counts.unigrams.size} từ, ${counts.bigrams.size} bigram, ${output.length()} byte -> ${output.path}")
}
```

`SeedBigrams.kt`:

```kotlin
package vn.projectb.dictbuilder

import java.io.File
import vn.projectb.suggest.Language

/**
 * Cặp từ hội thoại tự soạn (`seed/vi-bigrams.tsv`, mỗi dòng `từ trước<TAB>từ sau`, `#` là chú thích). Kho văn bản là
 * tin tức nên thiếu những cặp hay gõ khi nhắn tin (xin chào, cảm ơn, dạ vâng); các cặp này được cộng thêm lúc dựng.
 */
object SeedBigrams {
    /**
     * Ném [IllegalArgumentException] kèm số dòng nếu dòng sai dạng, có chữ không phải âm tiết tiếng Việt, hoặc một từ
     * trước có quá [MAX_PER_PREV] cặp: thanh gợi ý chỉ có ba ô, cặp tự soạn không được chiếm hết chỗ của kho văn bản.
     */
    fun read(file: File): List<Pair<String, String>> {
        val tokenizer = Tokenizer(Language.VI)
        val pairs = ArrayList<Pair<String, String>>()
        val perPrev = HashMap<String, Int>()
        file.readLines(Charsets.UTF_8).forEachIndexed { index, line ->
            val text = line.trim()
            if (text.isEmpty() || text.startsWith("#")) return@forEachIndexed
            val parts = text.split('\t')
            require(parts.size == 2) { "${file.name} dòng ${index + 1}: cần đúng hai từ cách nhau bằng tab" }
            val words = parts.map { part ->
                // Qua chính bộ tách từ của kho văn bản để cặp tự soạn rơi đúng vào mục đã đếm (cùng kiểu đặt dấu).
                tokenizer.runs(part).singleOrNull()?.singleOrNull()
                    ?: throw IllegalArgumentException("${file.name} dòng ${index + 1}: \"$part\" không phải âm tiết tiếng Việt")
            }
            val count = perPrev.merge(words[0], 1, Int::plus)!!
            require(count <= MAX_PER_PREV) { "${file.name} dòng ${index + 1}: \"${words[0]}\" đã có $MAX_PER_PREV cặp" }
            pairs += words[0] to words[1]
        }
        return pairs
    }

    /**
     * Nâng [pairs] trong [counts] theo thứ tự trong file: cặp đầu tiên của một từ trước lên [FIRST_FACTOR] lần cặp mạnh
     * nhất cùng từ trước trong kho văn bản, ít nhất [FLOOR] (đứng đầu, thắng cảm thấy so với cảm ơn); cặp thứ hai lên
     * [SECOND_FACTOR] lần (dưới cặp mạnh nhất của kho, để thanh gợi ý vẫn còn từ của kho văn bản). Không cộng dồn: cặp
     * kho văn bản đã đếm cao hơn thì giữ nguyên. Không cặp nào vượt cặp mạnh nhất của cả kho văn bản: thang điểm bigram
     * tính theo cặp lớn nhất, đẩy nó lên sẽ kéo điểm mọi cặp khác xuống. Từ chưa có trong từ điển được thêm với
     * [Limits.minCount] lần.
     */
    fun merge(counts: Counts, pairs: List<Pair<String, String>>, limits: Limits): Counts {
        val unigrams = counts.unigrams.toMutableMap()
        for ((prev, next) in pairs) {
            unigrams.putIfAbsent(prev, limits.minCount)
            unigrams.putIfAbsent(next, limits.minCount)
        }
        val strongest = HashMap<String, Long>()
        for ((pair, count) in counts.bigrams) strongest.merge(pair.first, count, ::maxOf)
        val cap = maxOf(counts.bigrams.values.maxOrNull() ?: 0L, FLOOR)
        val bigrams = counts.bigrams.toMutableMap()
        val rank = HashMap<String, Int>()
        for (pair in pairs) {
            val reference = strongest[pair.first] ?: 0L
            val target = if (rank.merge(pair.first, 1, Int::plus) == 1) {
                maxOf((FIRST_FACTOR * reference).toLong(), FLOOR)
            } else {
                // Không có sàn [FLOOR] ở đây: từ trước ít gặp thì sàn sẽ đẩy cặp thứ hai lên trên cặp của kho văn bản.
                maxOf((SECOND_FACTOR * (if (reference > 0) reference else FLOOR)).toLong(), 1L)
            }
            val existing = counts.bigrams[pair] ?: 0L
            bigrams[pair] = maxOf(existing, minOf(target, cap))
        }
        return Counts(unigrams, bigrams)
    }

    const val MAX_PER_PREV = 2
    private const val FIRST_FACTOR = 4.0
    private const val SECOND_FACTOR = 0.5
    private const val FLOOR = 100L
}
```

`ApostropheForms.kt`:

```kotlin
package vn.projectb.dictbuilder

/**
 * Tin tức tiếng Anh vẫn có "dont", "cant", "thats" (lỗi gõ, chữ trong tên riêng): để trong từ điển thì gõ thiếu dấu
 * nháy không được tự sửa thành "don't". Bỏ chữ không dấu nháy khi dạng rút gọn có dấu nháy gặp nhiều hơn hẳn; chữ thật
 * sự là một từ (its, were, well) gặp nhiều ngang hoặc hơn dạng có dấu nháy nên được giữ.
 */
object ApostropheForms {
    const val DEFAULT_RATIO = 3

    // Chỉ các dạng rút gọn. 's sau danh từ là sở hữu (friday's, america's): dạng bỏ dấu nháy là số nhiều có thật
    // (fridays, americas), nên 's chỉ xét sau đại từ. 'd bỏ qua vì id, wed, shed là từ có thật; let's cũng bỏ qua vì lets
    // là động từ (it lets you).
    private val SUFFIXES = listOf("n't", "'re", "'ve", "'ll", "'m")
    private val S_BASES = setOf(
        "that", "it", "he", "she", "what", "there", "here", "who", "where", "how", "when", "why", "this",
        "everyone", "someone", "somebody", "nobody",
    )

    /** [counts] bỏ mọi chữ không có dấu nháy mà dạng rút gọn gặp ít nhất [ratio] lần nhiều hơn, cùng các cặp chứa nó. */
    fun dropBareForms(counts: Counts, ratio: Int = DEFAULT_RATIO): Counts {
        val contracted = HashMap<String, Long>()
        for ((word, count) in counts.unigrams) {
            if (isContraction(word)) contracted.merge(word.replace("'", ""), count, ::maxOf)
        }
        val dropped = counts.unigrams.filter { (word, count) ->
            '\'' !in word && (contracted[word] ?: 0L) >= ratio * count
        }.keys
        if (dropped.isEmpty()) return counts
        return Counts(
            counts.unigrams - dropped,
            counts.bigrams.filterKeys { it.first !in dropped && it.second !in dropped },
        )
    }

    private fun isContraction(word: String): Boolean =
        SUFFIXES.any { word.endsWith(it) } || (word.endsWith("'s") && word.dropLast(2) in S_BASES)
}
```

`android/tools/dictbuilder/seed/vi-bigrams.tsv` (tự soạn, cột cách nhau bằng tab):

```text
# Cặp từ hội thoại tự soạn cho vi.dict (dữ liệu của ProjectB, không chép từ nguồn nào).
# Kho Leipzig là tin tức nên thiếu các cặp hay gõ khi nhắn tin. Lúc dựng, cặp đầu tiên của một từ trước được nâng
# lên trên cặp mạnh nhất của kho, cặp thứ hai xuống dưới nó (xem SeedBigrams.merge). Tối đa hai cặp mỗi từ trước,
# theo thứ tự ưu tiên trong file, để thanh gợi ý vẫn còn chỗ cho từ của kho văn bản.
# Mỗi dòng: từ trước<TAB>từ sau. Dấu đặt kiểu cũ (hòa, khỏe), như từ điển.

# Chào hỏi, cảm ơn, xin lỗi
xin	chào
xin	lỗi
chào	bạn
chào	anh
cả	nhà
buổi	sáng
cảm	ơn
ơn	bạn
ơn	nhiều
không	có
không	sao
tạm	biệt
hẹn	gặp
gặp	lại
chúc	mừng
chúc	ngủ
ngủ	ngon
ngon	miệng

# Dạ, vâng, ạ, nhé
dạ	vâng
vâng	ạ
ừ	nhé
nhé	bạn
mai	nhé
rồi	nhé
thôi	nhé
nha	bạn

# Gọi nhau
bạn	ơi
anh	ơi
em	ơi
anh	ạ
em	ạ
chị	ơi
mẹ	ơi
bố	ơi
trời	ơi

# Hỏi han
khỏe	không
ăn	cơm
ăn	chưa
đi	đâu
ở	đâu
làm	gì
gì	thế
gì	vậy
sao	vậy
thế	nào
bao	giờ
mấy	giờ
lúc	nào
được	không
được	nhé
đúng	không
phải	không
biết	không
thật	không
có	thể
có	gì
thể	nào

# Hẹn, chờ, báo tin
đợi	chút
chờ	chút
một	chút
tối	nay
ngày	mai
tuần	sau
xong	rồi
đến	rồi
về	rồi
đi	làm
về	nhà
nhắn	tin
gọi	điện
gọi	lại
nhắn	lại
giúp	mình
giúp	em
cố	lên
yêu	em
yêu	anh
nhớ	em
nhớ	anh
mình	cũng
cũng	được
vui	vẻ
vui	lòng
```

- [ ] **Step 7: Chạy test, xác nhận pass**

Run: `GW :tools:dictbuilder:test`
Expected: PASS (12 test `TokenizerTest`, 2 test `CorpusCounterTest`, 4 test `BuildDictionaryTest`).

- [ ] **Step 8: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/settings.gradle.kts android/tools/dictbuilder/build.gradle.kts android/tools/dictbuilder/src android/tools/dictbuilder/seed && git commit -m "feat(dictbuilder): công cụ đếm unigram/bigram từ câu Leipzig và ghi từ điển" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 10: Dựng `vi.dict`, `en.dict` và benchmark trên từ điển thật

**Files:**
- Modify: `.gitignore`
- Create: `android/keyboard/src/main/assets/dict/vi.dict`, `android/keyboard/src/main/assets/dict/en.dict` (file sinh ra)
- Create: `android/keyboard/src/main/assets/dict/NOTICE.txt`
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/DictionaryBenchmarkTest.kt`
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/RealDictionarySuggestionTest.kt`
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/EncodeKeysRoundTripTest.kt` (mọi từ trong vi.dict gõ lại bằng `encodeKeys` ra đúng từ)

**Phụ thuộc:** Task 6, 7, 9. Song song được với Task 16, 21. **Cần người dùng cho phép tải dữ liệu** (Step 2).

Nguồn: Leipzig Corpora Collection (https://wortschatz.uni-leipzig.de/en/download, điều khoản ở https://wortschatz.uni-leipzig.de/en/usage), hai gói 300 nghìn câu tin tức:

| Gói | URL | Dung lượng | File dùng |
|---|---|---|---|
| `vie_news_2022_300K` | `https://downloads.wortschatz-leipzig.de/corpora/vie_news_2022_300K.tar.gz` | 71 639 959 byte (~68 MB) | `vie_news_2022_300K/vie_news_2022_300K-sentences.txt` |
| `eng_news_2023_300K` | `https://downloads.wortschatz-leipzig.de/corpora/eng_news_2023_300K.tar.gz` | 87 302 432 byte (~83 MB) | `eng_news_2023_300K/eng_news_2023_300K-sentences.txt` |

- [ ] **Step 1: Bỏ thư mục dữ liệu thô khỏi git**

Thêm vào cuối `.gitignore` ở gốc repo:

```gitignore

# Dữ liệu Leipzig tải về để dựng từ điển (lớn, dựng lại được)
android/tools/dictbuilder/corpus/
```

- [ ] **Step 2: Hỏi người dùng trước khi tải**

Dừng lại và hỏi người dùng, nguyên văn ý sau: "Để dựng từ điển cần tải 2 file từ Leipzig Corpora Collection (downloads.wortschatz-leipzig.de): `vie_news_2022_300K.tar.gz` (~68 MB) và `eng_news_2023_300K.tar.gz` (~83 MB), giấy phép CC BY. File giải nén vào `android/tools/dictbuilder/corpus/` (không commit). Đồng ý tải không?" Chỉ làm tiếp khi người dùng đồng ý. Người dùng từ chối thì dừng Task 10 và báo lại (app vẫn chạy được, chỉ không có gợi ý từ điển).

- [ ] **Step 3: Kiểm tra giấy phép**

Mở https://wortschatz.uni-leipzig.de/en/usage bằng trình duyệt (trang có chặn bot nên công cụ tải trang có thể không đọc được; khi đó nhờ người dùng xác nhận). Ghi lại tên giấy phép đúng như trang ghi (ví dụ "CC BY 4.0"). Nếu trang ghi giấy phép có điều khoản NC (phi thương mại) hoặc ND thì dừng và báo người dùng trước khi làm tiếp.

- [ ] **Step 4: Tải và giải nén**

```bash
mkdir -p "/e/Personal Project/ProjectB/android/tools/dictbuilder/corpus" && cd "/e/Personal Project/ProjectB/android/tools/dictbuilder/corpus" && curl -fLO https://downloads.wortschatz-leipzig.de/corpora/vie_news_2022_300K.tar.gz && curl -fLO https://downloads.wortschatz-leipzig.de/corpora/eng_news_2023_300K.tar.gz && tar -xzf vie_news_2022_300K.tar.gz && tar -xzf eng_news_2023_300K.tar.gz && find . -name "*-sentences.txt"
```

Expected: in ra `./vie_news_2022_300K/vie_news_2022_300K-sentences.txt` và `./eng_news_2023_300K/eng_news_2023_300K-sentences.txt`. Nếu đường dẫn khác thì dùng đúng đường dẫn `find` in ra ở Step 5.

- [ ] **Step 5: Dựng từ điển**

```bash
cd "/e/Personal Project/ProjectB/android" && JAVA_HOME="/c/Program Files/Java/jdk-21.0.10" ./gradlew :tools:dictbuilder:run --args="vi corpus/vie_news_2022_300K/vie_news_2022_300K-sentences.txt ../../keyboard/src/main/assets/dict/vi.dict seed/vi-bigrams.tsv"
```

```bash
cd "/e/Personal Project/ProjectB/android" && JAVA_HOME="/c/Program Files/Java/jdk-21.0.10" ./gradlew :tools:dictbuilder:run --args="en corpus/eng_news_2023_300K/eng_news_2023_300K-sentences.txt ../../keyboard/src/main/assets/dict/en.dict"
```

(Đường dẫn trong `--args` tính từ `android/tools/dictbuilder`, thư mục làm việc của task `run`.)
Expected: mỗi lệnh in `Đã đọc 300000 câu, K cặp tự soạn: N từ, M bigram, S byte -> ...` với VI khoảng N = 10000, M ≤ 300000; EN khoảng N = 50000, M ≤ 200000.

> Kết quả thực tế (đã chạy): VI 5320 từ, 298339 bigram, 1605275 byte; EN 49622 từ, 200000 bigram, 2359476 byte. VI ít từ hơn dự đoán (~5,3 nghìn thay vì ~10 nghìn) vì chỉ giữ âm tiết hợp lệ. Giấy phép: không đọc được trang usage (chặn bot), `NOTICE.txt` ghi "CC BY (theo trang điều khoản ...)" theo tóm tắt tìm kiếm; cần người dùng xác nhận. Chữ tiếng Việt có thể hiện lỗi font trong terminal, không sao.
>
> Dựng lại sau khi lọc rác, gộp hai kiểu đặt dấu và thêm cặp tự soạn (Task 9): VI 98 cặp tự soạn, 5262 từ, 297664 bigram, 1600774 byte; EN 49503 từ, 200000 bigram, 2357241 byte. Dựng hai lần cho ra file giống hệt từng byte (`cmp`). Trang download của Leipzig trả HTTP 503 khi kiểm lại giấy phép, nên dòng giấy phép trong `NOTICE.txt` giữ nguyên "CC BY", chỉ bỏ URL lặp.
>
> Dựng lại sau khi giới hạn hai cặp tự soạn mỗi từ trước (nâng giảm dần, không cộng dồn) và bỏ dạng thiếu dấu nháy tiếng Anh: VI 83 cặp tự soạn, 5262 từ, 297659 bigram, 1600749 byte; EN bỏ 7 chữ (cant doesnt dont hes im thats wont; giữ lets vì là động từ), 49496 từ, 199998 bigram, 2357084 byte. Hai lần dựng giống hệt từng byte. Dòng giấy phép trong `NOTICE.txt` ghi "Creative Commons licence CC BY" kèm trang điều khoản https://wortschatz.uni-leipzig.de/en/usage.

- [ ] **Step 6: Kiểm tra dung lượng**

```bash
ls -l "/e/Personal Project/ProjectB/android/keyboard/src/main/assets/dict/"
```

Expected: `vi.dict` và `en.dict` mỗi file nhỏ hơn 4 194 304 byte (ước tính VI ~1,8 MB, EN ~2,5 MB). Lớn hơn thì giảm `maxBigrams` của ngôn ngữ đó trong `Limits` (Task 9) theo tỉ lệ, dựng lại, và ghi con số mới vào báo cáo.

- [ ] **Step 7: `NOTICE.txt`**

`android/keyboard/src/main/assets/dict/NOTICE.txt` (dòng giấy phép ghi đúng tên giấy phép đã ghi ở Step 3; trang không đọc được thì giữ "CC BY" và báo người dùng):

```text
Từ điển gợi ý vi.dict và en.dict được dựng từ dữ liệu của Leipzig Corpora Collection:
- vie_news_2022_300K (tiếng Việt, tin tức 2022)
- eng_news_2023_300K (tiếng Anh, tin tức 2023)

Nguồn: https://wortschatz.uni-leipzig.de/en/download
Giấy phép: Creative Commons licence CC BY, theo điều khoản sử dụng tại https://wortschatz.uni-leipzig.de/en/usage
Trích dẫn: D. Goldhahn, T. Eckart, U. Quasthoff. Building Large Monolingual Dictionaries at the
Leipzig Corpora Collection: From 100 to 200 Languages. Proceedings of LREC 2012.

Dữ liệu đã được biến đổi: chỉ giữ số lần xuất hiện của từ và của cặp từ liền nhau (đã cắt bớt),
không giữ câu gốc. Từ điển tiếng Việt chỉ gồm âm tiết viết đúng chính tả, dấu đặt theo một kiểu
(kiểu cũ: hòa, khỏe); từ tiếng Anh bỏ mảnh địa chỉ web, chữ dính vào số, chữ cái đơn lẻ trừ "a", "i",
và dạng rút gọn thiếu dấu nháy khi dạng có dấu nháy gặp nhiều hơn hẳn (dont, cant, thats).

Cặp từ hội thoại (xin chào, cảm ơn, dạ vâng...) trong vi.dict được cộng thêm từ danh sách do
ProjectB tự soạn (android/tools/dictbuilder/seed/vi-bigrams.tsv), không chép từ nguồn nào; đó là
dữ liệu của chúng tôi, không thuộc Leipzig Corpora Collection.
```

- [ ] **Step 8: Viết benchmark và test trên từ điển thật**

`DictionaryBenchmarkTest.kt` (bỏ qua khi chưa có file từ điển, để máy chưa dựng từ điển vẫn chạy test được):

```kotlin
package vn.projectb.suggest

import java.io.File
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DictionaryBenchmarkTest {
    // Thư mục làm việc của test là android/core/suggest.
    private val viFile = File("../../keyboard/src/main/assets/dict/vi.dict")
    private val enFile = File("../../keyboard/src/main/assets/dict/en.dict")

    private fun load(file: File) = file.inputStream().use { Dictionary.load(it) }

    @Test
    fun assetsStayUnderSizeBudget() {
        assumeTrue(viFile.exists() && enFile.exists())
        assertTrue(viFile.length() < MAX_ASSET_BYTES, "vi.dict ${viFile.length()} byte")
        assertTrue(enFile.length() < MAX_ASSET_BYTES, "en.dict ${enFile.length()} byte")
    }

    @Test
    fun realDictionariesGiveSensibleSuggestions() {
        assumeTrue(viFile.exists() && enFile.exists())
        val suggester = Suggester().apply {
            vietnamese = load(viFile)
            english = load(enFile)
        }
        assertEquals("không", suggester.suggest(null, "khong", Language.VI).first().text)
        assertEquals("nam", suggester.suggest("việt", "", Language.VI).first().text)
        assertEquals("the", suggester.autocorrect(null, "teh", Language.EN))
        assertEquals(null, suggester.autocorrect(null, "khong", Language.VI))
    }

    @Test
    fun englishHasNoLetterOrUrlJunk() {
        assumeTrue(enFile.exists())
        val en = load(enFile)
        val singles = (0 until en.size).map(en::word).filter { it.length == 1 }
        assertEquals(listOf("a", "i"), singles)
        for (junk in listOf("th", "st", "nd", "rd", "s", "m", "www", "https")) {
            assertEquals(-1, en.idOf(junk), junk)
        }
    }

    @Test
    fun vietnameseKeepsOneTonePlacement() {
        assumeTrue(viFile.exists())
        val vi = load(viFile)
        for (word in listOf("hòa", "khỏe", "thủy", "quý")) assertTrue(vi.idOf(word) >= 0, word)
        for (word in listOf("hoà", "khoẻ", "thuỷ", "qúy", "ã", "ĩ", "ỡ")) assertEquals(-1, vi.idOf(word), word)
    }

    @Test
    fun conversationalSeedPairsRankWell() {
        assumeTrue(viFile.exists() && enFile.exists())
        val suggester = Suggester().apply {
            vietnamese = load(viFile)
            english = load(enFile)
        }
        fun next(prev: String) = suggester.suggest(prev, "", Language.VI).map { it.text }
        assertEquals("ơn", next("cảm").first())
        assertTrue("chào" in next("xin"), next("xin").toString())
        assertTrue("vâng" in next("dạ"), next("dạ").toString())
        assertTrue("ơi" in next("anh"), next("anh").toString())
        assertTrue("ơi" in next("em"), next("em").toString())
        assertEquals("chào", suggester.suggest("xin", "ch", Language.VI).first().text)
    }

    @Test
    fun longVietnameseWordStaysFast() {
        assumeTrue(viFile.exists() && enFile.exists())
        val suggester = Suggester().apply {
            vietnamese = load(viFile)
            english = load(enFile)
        }
        // Từ dài nhất (7 chữ cái) sinh nhiều ứng viên sửa nhất: cả gợi ý lẫn tự sửa đều phải duyệt hết.
        val inputs = listOf("nghiêng", "nguyễnn", "khuyếch", "ngườii", "trường", "nghieng")
        val (meanMs, _) = time("Từ tiếng Việt dài, gợi ý + tự sửa", suggester, "của", inputs, includeEnglish = false)
        assertTrue(meanMs < 10.0, "trung bình $meanMs ms")
    }

    @Test
    fun suggestionTakesUnderFiveMilliseconds() {
        assumeTrue(viFile.exists() && enFile.exists())
        val suggester = Suggester().apply {
            vietnamese = load(viFile)
            english = load(enFile)
        }
        val (meanMs, p99Ms) = time("Gợi ý + tự sửa", suggester, "tôi", INPUTS)
        // Ngưỡng rộng: spec đòi dưới 5ms trên điện thoại tầm trung; máy tính chạy JVM nhanh hơn nhiều.
        assertTrue(meanMs < 5.0, "trung bình $meanMs ms")
        assertTrue(p99Ms < 20.0, "p99 $p99Ms ms")
    }

    @Test
    fun learnedDataKeepsTypingFast() {
        assumeTrue(viFile.exists() && enFile.exists())
        val vi = load(viFile)
        val en = load(enFile)
        val words = ((0 until vi.size).map(vi::word) + (0 until en.size).map(en::word)).take(LEARNED_WORDS)
        val learned = InMemoryUserStore().apply {
            load(UserSnapshot(unigrams = words.associateWith { 3 }, bigrams = words.zipWithNext().associateWith { 2 }))
        }
        fun suggester(store: UserStore) = Suggester(store).apply {
            vietnamese = vi
            english = en
        }
        // Chữ đầu tiên sau "của" có nhiều ứng viên nhất: mỗi ứng viên tra dữ liệu học một lần.
        time("t sau của, kho rỗng", suggester(InMemoryUserStore()), "của", listOf("t"))
        time("t sau của, $LEARNED_WORDS từ học", suggester(learned), "của", listOf("t"))
        val (meanMs, p99Ms) = time("Gợi ý + tự sửa, $LEARNED_WORDS từ học", suggester(learned), "tôi", INPUTS)
        assertTrue(meanMs < 5.0, "trung bình $meanMs ms")
        assertTrue(p99Ms < 20.0, "p99 $p99Ms ms")
    }

    /** Mỗi lần: gợi ý rồi tự sửa như khi chốt từ. Trả (trung bình, p99) theo ms và in ra. */
    private fun time(label: String, suggester: Suggester, prev: String, inputs: List<String>, includeEnglish: Boolean = true): Pair<Double, Double> {
        fun once(input: String) {
            suggester.suggest(prev, input, Language.VI, includeEnglish)
            suggester.autocorrect(prev, input, Language.VI)
        }
        repeat(WARMUP_ROUNDS) { inputs.forEach(::once) }
        val times = LongArray(ROUNDS * inputs.size)
        var n = 0
        repeat(ROUNDS) {
            inputs.forEach { input ->
                val start = System.nanoTime()
                once(input)
                times[n++] = System.nanoTime() - start
            }
        }
        times.sort()
        val meanMs = times.average() / 1e6
        val p99Ms = times[times.size * 99 / 100] / 1e6
        println("$label: trung bình %.3f ms, p99 %.3f ms".format(meanMs, p99Ms))
        return meanMs to p99Ms
    }

    private companion object {
        val INPUTS = listOf("k", "kh", "kho", "khong", "khôn", "ng", "nguoi", "đư", "được", "tôi", "viet", "khôg", "thanh", "win", "a")
        const val LEARNED_WORDS = 20_000
        const val MAX_ASSET_BYTES = 4L * 1024 * 1024
        const val WARMUP_ROUNDS = 200
        const val ROUNDS = 200
    }
}
```

`RealDictionarySuggestionTest.kt` (các ca lấy từ lần soát trên từ điển thật; `xin` + `ch` → `chào` nằm ở `DictionaryBenchmarkTest.conversationalSeedPairsRankWell` vì cần cặp tự soạn):

```kotlin
package vn.projectb.suggest

import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Các ca lấy từ lần soát trên từ điển thật; bỏ qua khi máy chưa dựng từ điển. */
class RealDictionarySuggestionTest {
    // Thư mục làm việc của test là android/core/suggest.
    private val viFile = File("../../keyboard/src/main/assets/dict/vi.dict")
    private val enFile = File("../../keyboard/src/main/assets/dict/en.dict")
    private lateinit var suggester: Suggester

    @Before
    fun load() {
        assumeTrue(viFile.exists() && enFile.exists())
        suggester = Suggester().apply {
            vietnamese = viFile.inputStream().use { Dictionary.load(it) }
            english = enFile.inputStream().use { Dictionary.load(it) }
        }
    }

    private fun top(prev: String?, typed: String, language: Language = Language.VI) =
        suggester.suggest(prev, typed, language).map { it.text }

    @Test
    fun bigramSuccessorsSurviveTheFrequencyCut() {
        assertEquals("tôi", top("chúng", "t").first())
        assertEquals("đá", top("bóng", "d").first())
    }

    @Test
    fun toneLastTypingStillFindsTheWord() {
        assertEquals("được", top(null, "đươ").first())
        assertEquals("người", top(null, "ngươ").first())
        assertTrue("việt" in top(null, "viê"))
        assertEquals("trường", top(null, "trươ").first())
        assertEquals("đường", top(null, "đươn").first())
        assertEquals("được", top(null, "đươc").first())
    }

    @Test
    fun asciiWordsAreNotRewrittenInVietnameseMode() {
        for (word in listOf("link", "team", "mail", "win", "baby", "hok", "thik", "lol", "omg", "nma", "adn", "ntn")) {
            assertNull(suggester.autocorrect(null, word, Language.VI), word)
        }
        assertEquals("cái", suggester.autocorrect(null, "kái", Language.VI))
        assertEquals("không", suggester.autocorrect(null, "khôg", Language.VI))
        assertEquals("tôi", suggester.autocorrect(null, "tôii", Language.VI))
        assertEquals("cảm", suggester.autocorrect(null, "cảmm", Language.VI))
        assertEquals("việt", suggester.autocorrect(null, "việtt", Language.VI))
        assertEquals("vậy", suggester.autocorrect(null, "zậy", Language.VI))
    }

    @Test
    fun completionsOutrankOneTypoCorrections() {
        assertNotEquals("for", top(null, "wor", Language.EN).first())
        assertNotEquals("he", top(null, "hel", Language.EN).first())
        assertNotEquals("the", top(null, "whe", Language.EN).first())
        assertNotEquals("cho", top(null, "cuo").first())
        assertNotEquals("đưa", top(null, "đươ").first())
        assertTrue("hoa" !in top(null, "hoc"))
        assertTrue("mặt" !in top(null, "mot"))
        assertEquals("the", top(null, "teh", Language.EN).first())
    }

    @Test
    fun englishModeLeavesVietnameseNamesAlone() {
        for (name in listOf("Anh", "Linh", "Duc", "Tuan", "Phong", "Thu")) {
            assertNull(suggester.autocorrect(null, name, Language.EN), name)
        }
        assertTrue(suggester.autocorrect(null, "youre", Language.EN) in setOf(null, "you're"))
        assertEquals("want", top(null, "wnat", Language.EN).first())
        assertNotEquals("what", suggester.autocorrect(null, "wnat", Language.EN))
        assertEquals("the", suggester.autocorrect(null, "teh", Language.EN))
    }

    @Test
    fun exactMatchLosesItsBonusToAFarMoreCommonAccentedWord() {
        // cảm gấp hơn 4 lần cam; năm chỉ gấp 1,4 lần nam nên nam vẫn đứng đầu.
        assertEquals("cảm", top(null, "cam").first())
        assertEquals("nam", top(null, "nam").first())
        assertTrue("cam" in top(null, "cam"))
    }

    @Test
    fun rendersInTheUserToneStyle() {
        assertEquals("khỏe", top(null, "khoe").first())
        suggester.newToneStyle = true
        val styled = top(null, "khoe")
        assertEquals("khoẻ", styled.first())
        assertTrue("khỏe" !in styled, styled.toString())
        assertEquals("hoà", top(null, "hoà").first())
        assertNull(suggester.autocorrect(null, "hoà", Language.VI))
    }

    private fun topWords(dict: Dictionary, n: Int) =
        (0 until dict.size).sortedByDescending(dict::frequency).take(n).map(dict::word)

    @Test
    fun autocorrectOnlyCommitsWhatTheStripShowsFirst() {
        val en = suggester.english!!
        val failures = ArrayList<String>()
        for (word in topWords(en, 3000)) {
            for (end in 3 until word.length) {
                val prefix = word.substring(0, end)
                val fixed = suggester.autocorrect(null, prefix, Language.EN) ?: continue
                val first = top(null, prefix, Language.EN).first()
                if (first != fixed) failures += "$prefix→$fixed (thanh gợi ý: $first)"
            }
        }
        assertEquals(emptyList(), failures.distinct().take(20), "${failures.distinct().size} tiền tố")
        for (prefix in listOf("wor", "whe", "onl", "wel", "beca", "sto")) {
            assertNull(suggester.autocorrect(null, prefix, Language.EN), prefix)
        }
    }

    @Test
    fun goodCorrectionsStillFire() {
        val en = mapOf("teh" to "the", "recieve" to "receive", "adn" to "and", "wiht" to "with", "thier" to "their")
        for ((typed, fixed) in en) assertEquals(fixed, suggester.autocorrect(null, typed, Language.EN), typed)
        val vi = mapOf(
            "khôg" to "không", "tôii" to "tôi", "cảmm" to "cảm", "việtt" to "việt", "zậy" to "vậy", "kái" to "cái",
            "đag" to "đang", "cũg" to "cũng",
        )
        for ((typed, fixed) in vi) assertEquals(fixed, suggester.autocorrect(null, typed, Language.VI), typed)
    }

    @Test
    fun halfTypedWordsAreNotAutocorrected() {
        val half = listOf("đươ", "ngươ", "trươ", "lươ", "điê", "cuô", "quyê", "khiê", "chươ", "nhươ", "biê", "nhiê")
        for (prefix in half) assertNull(suggester.autocorrect(null, prefix, Language.VI), prefix)
    }

    @Test
    fun autocorrectNeverDropsATypedVowelMark() {
        val vi = suggester.vietnamese!!
        val marked = "âăêôơưđ"
        val siblings = mapOf('ô' to "ôơ", 'ơ' to "ôơ", 'â' to "âă", 'ă' to "âă")
        val failures = ArrayList<String>()
        for (word in topWords(vi, 3000)) {
            val bare = Toneless.stripTones(word)
            for (end in 1..bare.length) {
                val prefix = bare.substring(0, end)
                if (prefix.none { it in marked }) continue
                val fixed = suggester.autocorrect(null, prefix, Language.VI) ?: continue
                val fixedBare = Toneless.stripTones(fixed.lowercase())
                val lost = prefix.filter { it in marked }.filter { m -> (siblings[m] ?: m.toString()).none { it in fixedBare } }
                if (lost.isNotEmpty()) failures += "$prefix→$fixed"
            }
        }
        assertEquals(emptyList(), failures.distinct().take(20), "${failures.distinct().size} tiền tố")
    }

    @Test
    fun newToneStyleCorrectsLikeTheOldStyle() {
        assertEquals("hòa", suggester.autocorrect(null, "hòaa", Language.VI))
        suggester.newToneStyle = true
        val cases = mapOf("hoàa" to "hoà", "toàa" to "toà", "khoẻe" to "khoẻ", "thuỷy" to "thuỷ", "tuỳy" to "tuỳ")
        for ((typed, fixed) in cases) assertEquals(fixed, suggester.autocorrect(null, typed, Language.VI), typed)
    }

    @Test
    fun wrongToneOrMarkGetsAlternatives() {
        val cases = mapOf("ngưới" to "người", "nguời" to "người", "đuợc" to "được", "cuả" to "của", "tòan" to "toàn")
        for ((typed, word) in cases) assertTrue(word in top(null, typed), "$typed: ${top(null, typed)}")
        assertEquals("được", suggester.autocorrect(null, "đuợc", Language.VI))
        assertEquals("của", suggester.autocorrect(null, "cuả", Language.VI))
        assertEquals("toàn", suggester.autocorrect(null, "tòan", Language.VI))
    }

    @Test
    fun missingApostropheIsRestored() {
        for (word in listOf("dont", "doesnt", "cant", "thats", "wont")) {
            assertTrue(suggester.english!!.idOf(word) < 0, word)
            assertTrue(top(null, word, Language.EN).first().contains('\''), "$word: ${top(null, word, Language.EN)}")
        }
        assertEquals("don't", suggester.autocorrect(null, "dont", Language.EN))
        assertEquals("can't", suggester.autocorrect(null, "cant", Language.EN))
        assertEquals("its", top(null, "its", Language.EN).first())
        // lets là động từ (it lets you), không phải let's viết thiếu.
        assertTrue(suggester.english!!.idOf("lets") >= 0)
        assertNull(suggester.autocorrect("it", "lets", Language.EN))
    }

    @Test
    fun englishSlangAndVietnameseNamesStayAsTyped() {
        for (slang in listOf("pls", "hehe", "hows")) assertNull(suggester.autocorrect(null, slang, Language.EN), slang)
        assertEquals("Anh", top(null, "Anh", Language.EN).first())
        assertEquals("Minh", top(null, "Minh", Language.EN).first())
    }

    @Test
    fun englishNameRuleNeedsACapital() {
        for (prefix in listOf("goi", "hom", "num", "mem", "lat", "phon", "phot", "tra", "thu")) {
            assertNotEquals(prefix, top(null, prefix, Language.EN).first(), prefix)
        }
        assertEquals("Thu", top(null, "Thu", Language.EN).first())
    }

    @Test
    fun capitalisedPluralsDoNotBecomePossessives() {
        // Tên riêng số nhiều (Bostons, Kennedys) cũng không bị sửa thành số ít.
        assertNull(suggester.autocorrect(null, "Bostons", Language.EN))
        assertNull(suggester.autocorrect(null, "Kennedys", Language.EN))
        assertTrue("Boston's" !in top(null, "Bostons", Language.EN), top(null, "Bostons", Language.EN).toString())
    }

    /** Dấu phụ đã gõ giữ nguyên (chỉ cho uơ → ươ): chữ bỏ dấu thanh của chữ sửa trùng với chữ gõ. */
    private fun sameMarks(typed: String, fixed: String): Boolean {
        val bare = Toneless.stripTones(typed.lowercase())
        val fixedBare = Toneless.stripTones(fixed.lowercase())
        return fixedBare == bare || fixedBare == bare.replace("uơ", "ươ")
    }

    @Test
    fun wrongToneFixKeepsTheTypedMarksExactly() {
        val wrong = mapOf(
            "dâù" to "đầu", "lôị" to "lợi", "đoí" to "đối", "gìo" to "giờ", "thoì" to "thời", "dựơc" to "được", "daọ" to "đạo",
        )
        for ((typed, notMeant) in wrong) {
            val fixed = suggester.autocorrect(null, typed, Language.VI)
            assertNotEquals(notMeant, fixed, typed)
            assertTrue(fixed == null || sameMarks(typed, fixed), "$typed → $fixed")
        }
        assertEquals("được", suggester.autocorrect(null, "đuợc", Language.VI))
    }

    @Test
    fun misplacedToneRanksTheSameToneFirst() {
        assertEquals("giá", top(null, "gía").first())
        assertEquals("quý", top(null, "qúy").first())
        assertEquals("mười", top(null, "mưòi").first())
        assertEquals("giá", suggester.autocorrect(null, "gía", Language.VI))
        assertEquals("quý", suggester.autocorrect(null, "qúy", Language.VI))
    }

    @Test
    fun misplacedToneSweepNeverPicksAnotherWord() {
        val (fixed, none, wrong) = misplacedToneSweep()
        assertEquals(emptyList(), wrong.take(20), "${wrong.size} sai từ, $fixed sửa đúng, $none không sửa")
        // Còn lại chỉ là chữ hai chữ cái (aó, uỉ): ngắn hơn MIN_CORRECT_LENGTH nên không bao giờ tự sửa.
        assertTrue(fixed * 100 >= (fixed + none) * 95, "$fixed sửa đúng, $none không sửa")
    }

    /** Từ trong 3000 từ đầu có dấu thanh, dời dấu sang nguyên âm khác (không thành âm tiết hợp lệ): (sửa đúng, không sửa, sai từ). */
    private fun misplacedToneSweep(): Triple<Int, Int, List<String>> {
        val vi = suggester.vietnamese!!
        var fixed = 0
        var none = 0
        val wrong = ArrayList<String>()
        for (word in topWords(vi, 3000)) {
            val tone = Toneless.toneOf(word) ?: continue
            val bare = Toneless.stripTones(word)
            for (i in bare.indices) {
                if (bare[i] !in "aăâeêioôơuưy") continue
                val variant = java.text.Normalizer.normalize(bare.substring(0, i + 1) + tone + bare.substring(i + 1), java.text.Normalizer.Form.NFC)
                if (variant == word || vi.idOf(variant) >= 0 || vn.projectb.vietnamese.VietnameseText.isSyllable(variant)) continue
                when (suggester.autocorrect(null, variant, Language.VI)) {
                    null -> none++
                    word -> fixed++
                    else -> wrong += "$variant → ${suggester.autocorrect(null, variant, Language.VI)} (đúng: $word)"
                }
            }
        }
        return Triple(fixed, none, wrong)
    }

    @Test
    fun toneLessUoIsReadAsUo() {
        val cases = mapOf("huơng" to "hương", "xuơng" to "xương", "tuơi" to "tươi", "luơn" to "lươn", "buơn" to "bươn", "nguơi" to "ngươi")
        for ((typed, word) in cases) {
            if (suggester.vietnamese!!.idOf(word) < 0) continue
            assertEquals(word, top(null, typed).first(), typed)
            assertEquals(word, suggester.autocorrect(null, typed, Language.VI), typed)
        }
        // Mọi từ không dấu thanh có ươ trong 3000 từ đầu: gõ thiếu móc của u (uơ) vẫn sửa đúng.
        val vi = suggester.vietnamese!!
        val failures = topWords(vi, 3000).filter { "ươ" in it && Toneless.toneOf(it) == null }.mapNotNull { word ->
            val typed = word.replace("ươ", "uơ")
            val fixed = suggester.autocorrect(null, typed, Language.VI)
            if (fixed == word) null else "$typed → $fixed"
        }
        assertEquals(emptyList(), failures)
    }

    @Test
    fun oldStylePrefixStillCompletesClosedSyllables() {
        for (style in listOf(false, true)) {
            suggester.newToneStyle = style
            val hoa = if (style) "hoà" else "hòa"
            val strip = top(null, hoa)
            assertTrue(hoa in strip && ("hoàn" in strip || "hoàng" in strip), "$hoa: $strip")
            val hoaSac = if (style) "hoá" else "hóa"
            val sac = top(null, hoaSac)
            assertTrue(hoaSac in sac && sac.any { it.startsWith("hoán") }, "$hoaSac: $sac")
        }
    }
}
```

`EncodeKeysRoundTripTest.kt` (gõ tắt so phím thô bằng `encodeKeys`, nên phím đó phải gõ lại ra đúng từ):

```kotlin
package vn.projectb.suggest

import java.io.File
import org.junit.Assume.assumeTrue
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine
import vn.projectb.vietnamese.VietnameseText
import kotlin.test.Test
import kotlin.test.assertEquals

/** Gõ tắt so phím thô bằng `encodeKeys`: phím đó gõ lại qua bộ gõ phải ra đúng từ, với mọi từ trong vi.dict. */
class EncodeKeysRoundTripTest {
    private val viFile = File("../../keyboard/src/main/assets/dict/vi.dict")

    @Test
    fun everyDictionaryWordRoundTripsThroughTheEngine() {
        assumeTrue(viFile.exists())
        val dict = viFile.inputStream().use { Dictionary.load(it) }
        for (method in InputMethod.entries) {
            for (newStyle in listOf(false, true)) {
                val engine = VietnameseEngine(EngineConfig(method = method, newToneStyle = newStyle))
                val failures = (0 until dict.size).map(dict::word).mapNotNull { stored ->
                    val word = VietnameseText.withToneStyle(stored, newStyle)
                    val keys = VietnameseText.encodeKeys(word, method)
                    engine.reset()
                    keys.forEach { engine.type(it) }
                    val typed = engine.finishWord()
                    if (typed == word) null else "$word ($keys → $typed)"
                }
                assertEquals(emptyList(), failures.take(20), "$method kiểu mới=$newStyle: ${failures.size} từ sai")
            }
        }
    }
}
```

- [ ] **Step 9: Chạy test**

Run: `GW :core:suggest:test --tests "vn.projectb.suggest.DictionaryBenchmarkTest" --tests "vn.projectb.suggest.RealDictionarySuggestionTest" -i`
Expected: PASS (7 test `DictionaryBenchmarkTest`, 7 test `RealDictionarySuggestionTest`, không bị bỏ qua), log có dòng `Gợi ý + tự sửa: trung bình ... ms, p99 ... ms` với trung bình dưới 5 và dòng `Từ tiếng Việt dài, gợi ý + tự sửa: ...` (đã chạy: 0,057 ms / p99 0,378 ms và 0,151 ms / p99 0,434 ms). Nếu `realDictionariesGiveSensibleSuggestions` fail vì dữ liệu thật khác dự đoán (ví dụ từ đứng đầu sau `việt` không phải `nam`), in 3 gợi ý thật ra, báo người dùng và chỉ sửa test khi kết quả thật vẫn hợp lý.

- [ ] **Step 10: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add .gitignore android/keyboard/src/main/assets/dict android/core/suggest/src/test/kotlin/vn/projectb/suggest/DictionaryBenchmarkTest.kt android/core/suggest/src/test/kotlin/vn/projectb/suggest/RealDictionarySuggestionTest.kt && git status --short && git commit -m "feat(suggest): từ điển VI/EN dựng từ Leipzig Corpora, kèm ghi nguồn và benchmark" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

Trước khi commit, `git status --short` không được có file nào dưới `android/tools/dictbuilder/corpus/`.

---

### Task 11: Lưu dữ liệu học bằng Room (`:core:data`)

**Files:**
- Modify: `android/gradle/libs.versions.toml`
- Modify: `android/build.gradle.kts`
- Modify: `android/core/data/build.gradle.kts` (thay toàn bộ)
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/KeyboardDatabase.kt`
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/LearningDao.kt`
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/ShortcutDao.kt`
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/RoomUserStore.kt`
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/RoomUserStoreTest.kt`
- Schema xuất ra: `android/core/data/schemas/` (commit file JSON; `ksp { arg("room.schemaLocation", ...) }`)

**Phụ thuộc:** Task 5. Song song được với Task 6, 9 (Task 13 cũng sửa `:core:data` nhưng khác file, làm song song được).

Phiên bản: Room 2.6.1 với KSP 2.1.10-1.0.31 (bản KSP cho đúng Kotlin 2.1.10, mặc định chạy KSP1 mà Room 2.6.1 hỗ trợ). Robolectric 4.14.1 chỉ dùng cho test Room, chạy với `sdk = 34`.

- [ ] **Step 1: Version catalog và plugin gốc**

`android/gradle/libs.versions.toml`: thêm vào cuối `[versions]`:

```toml
room = "2.6.1"
ksp = "2.1.10-1.0.31"
robolectric = "4.14.1"
androidxTestCore = "1.6.1"
```

thêm vào cuối `[libraries]`:

```toml
androidx-room-runtime = { group = "androidx.room", name = "room-runtime", version.ref = "room" }
androidx-room-ktx = { group = "androidx.room", name = "room-ktx", version.ref = "room" }
androidx-room-compiler = { group = "androidx.room", name = "room-compiler", version.ref = "room" }
robolectric = { group = "org.robolectric", name = "robolectric", version.ref = "robolectric" }
androidx-test-core = { group = "androidx.test", name = "core", version.ref = "androidxTestCore" }
```

thêm vào cuối `[plugins]`:

```toml
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
```

`android/build.gradle.kts`, thêm vào khối `plugins { ... }`:

```kotlin
    alias(libs.plugins.ksp) apply false
```

- [ ] **Step 2: `android/core/data/build.gradle.kts` (thay toàn bộ)**

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
}

android {
    namespace = "vn.projectb.data"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

// Xuất schema Room để kiểm thử migration v1→v2 sau này; file JSON được commit.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    api(project(":core:vietnamese"))
    api(project(":core:suggest"))
    api(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
```

- [ ] **Step 3: Viết test**

```kotlin
package vn.projectb.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomUserStoreTest {
    private lateinit var db: KeyboardDatabase

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    }

    @After
    fun close() = db.close()

    // Unconfined: lệnh ghi chạy ngay trong luồng test nên đọc lại thấy liền.
    private fun store() = RoomUserStore(db.learning(), CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)

    @Test
    fun recordPersistsAcrossReload() = runTest {
        val first = store()
        first.load()
        first.record(null, "Xin")
        first.record("xin", "chào")
        first.record("xin", "chào")
        val second = store()
        second.load()
        assertEquals(1, second.unigramCount("xin"))
        assertEquals(2, second.unigramCount("chào"))
        assertEquals(2, second.bigramCount("xin", "chào"))
    }

    @Test
    fun storesDecomposedInputComposed() = runTest {
        val first = store()
        first.load()
        first.record(null, "Việt")
        first.record("Việt", "Nam")
        first.addPersonal("phở")
        assertEquals(setOf("việt", "nam"), db.learning().unigrams().map { it.word }.toSet())
        assertEquals(listOf("việt" to "nam"), db.learning().bigrams().map { it.prev to it.word })
        assertEquals(listOf("phở"), db.learning().personalWords().map { it.word })
    }

    @Test
    fun personalAndRemovedWordsPersist() = runTest {
        val first = store()
        first.load()
        first.addPersonal("Grab")
        repeat(2) { first.record(null, "cơm") }
        first.removeWord("cơm")
        val second = store()
        second.load()
        assertTrue(second.isKnown("grab"))
        assertTrue(second.isBlocked("cơm"))
        assertEquals(0, second.unigramCount("cơm"))
    }

    @Test
    fun clearLearnedWipesEverything() = runTest {
        val first = store()
        first.load()
        first.record("a", "b")
        first.addPersonal("x")
        first.clearLearned()
        assertEquals(0, first.unigramCount("b"))
        val second = store()
        second.load()
        assertEquals(0, second.unigramCount("b"))
        assertEquals(0, second.bigramCount("a", "b"))
        assertFalse(second.isKnown("x"))
    }

    // Bộ điều phối tay: việc chỉ chạy khi test gọi, để dựng đúng thứ tự "đọc Room / ghi / xoá / nạp xong".
    private class ManualDispatcher : CoroutineDispatcher() {
        val queue = ArrayDeque<Runnable>()
        var dispatched = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queue.addLast(block)
            dispatched++
        }

        fun runNext() = queue.removeFirst().run()

        fun runAll() {
            while (queue.isNotEmpty()) runNext()
        }
    }

    private fun manualStore(manual: ManualDispatcher) =
        RoomUserStore(db.learning(), CoroutineScope(Dispatchers.Unconfined), manual)

    @Test
    fun wordsRecordedDuringLoadSurviveTheSnapshot() = runTest {
        db.learning().record(null, "cũ")
        val manual = ManualDispatcher()
        val store = manualStore(manual)
        launch { store.load() }
        runCurrent()
        manual.runNext() // đọc xong snapshot (chỉ có "cũ")
        store.record(null, "mới")
        store.record(null, "mới")
        runCurrent() // load nhận snapshot và nạp vào bộ nhớ
        manual.runAll()
        assertTrue(store.isLoaded)
        assertEquals(1, store.unigramCount("cũ"))
        assertEquals(2, store.unigramCount("mới"))
        assertEquals(2, db.learning().unigrams().first { it.word == "mới" }.uses)
    }

    @Test
    fun clearDuringLoadIsNotUndoneBySnapshot() = runTest {
        db.learning().record("a", "b")
        db.learning().putPersonal(PersonalWord("x", blocked = false))
        val manual = ManualDispatcher()
        val store = manualStore(manual)
        launch { store.load() }
        runCurrent()
        manual.runNext() // snapshot còn dữ liệu cũ
        store.clearLearned()
        store.record(null, "sau")
        runCurrent()
        manual.runAll()
        assertEquals(0, store.unigramCount("b"))
        assertFalse(store.isKnown("x"))
        assertEquals(1, store.unigramCount("sau"))
        assertEquals(listOf("sau"), db.learning().unigrams().map { it.word })
        assertEquals(emptyList(), db.learning().bigrams())
        assertEquals(emptyList(), db.learning().personalWords())
    }

    @Test
    fun concurrentLoadsReadRoomOnce() = runTest {
        val manual = ManualDispatcher()
        val store = manualStore(manual)
        launch { store.load() }
        launch { store.load() }
        runCurrent()
        manual.runAll()
        runCurrent()
        manual.runAll()
        assertTrue(store.isLoaded)
        assertEquals(1, manual.dispatched)
    }

    @Test
    fun loadPrunesRareRowsButKeepsPersonalWords() = runTest {
        val dao = db.learning()
        repeat(3) { dao.record("a", "hay") }
        repeat(2) { dao.record("a", "vừa") }
        dao.record("a", "typo")
        dao.record("b", "riêng")
        dao.putPersonal(PersonalWord("riêng", blocked = false))
        dao.putPersonal(PersonalWord("cấm", blocked = true))
        val store = RoomUserStore(dao, CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, maxUnigrams = 2, maxBigrams = 2)
        assertTrue(store.load())
        assertEquals(setOf("hay", "vừa", "riêng"), dao.unigrams().map { it.word }.toSet())
        assertEquals(setOf("a" to "hay", "a" to "vừa", "b" to "riêng"), dao.bigrams().map { it.prev to it.word }.toSet())
        assertEquals(0, store.unigramCount("typo"))
        assertTrue(store.isKnown("riêng"))
        assertTrue(store.isBlocked("cấm"))
    }

    /** Chuyển hết sang DAO thật, đếm số lần cắt bớt và giả lỗi đọc Room khi [broken]. */
    private class SpyDao(private val real: LearningDao) : LearningDao() {
        var broken = false
        var pruneCalls = 0

        override fun unigrams() = if (broken) throw android.database.sqlite.SQLiteException("khoá") else real.unigrams()
        override fun bigrams() = real.bigrams()
        override fun personalWords() = real.personalWords()
        override fun insertUnigram(row: LearnedUnigram) = real.insertUnigram(row)
        override fun bumpUnigram(word: String) = real.bumpUnigram(word)
        override fun insertBigram(row: LearnedBigram) = real.insertBigram(row)
        override fun bumpBigram(prev: String, word: String) = real.bumpBigram(prev, word)
        override fun putPersonal(row: PersonalWord) = real.putPersonal(row)
        override fun deleteUnigram(word: String) = real.deleteUnigram(word)
        override fun deleteBigramsWith(word: String) = real.deleteBigramsWith(word)
        override fun deleteAllUnigrams() = real.deleteAllUnigrams()
        override fun deleteAllBigrams() = real.deleteAllBigrams()
        override fun deleteAllPersonal() = real.deleteAllPersonal()
        override fun unigramCount() = real.unigramCount()
        override fun bigramCount() = real.bigramCount()

        override fun pruneUnigrams(keep: Int) {
            pruneCalls++
            real.pruneUnigrams(keep)
        }

        override fun pruneBigrams(keep: Int) {
            pruneCalls++
            real.pruneBigrams(keep)
        }
    }

    @Test
    fun loadReturnsFalseWhenRoomFailsAndCanRetry() = runTest {
        val real = db.learning()
        val dao = SpyDao(real).apply { broken = true }
        real.record(null, "cũ")
        val store = RoomUserStore(dao, CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)
        assertFalse(store.load())
        assertFalse(store.isLoaded)
        dao.broken = false
        assertTrue(store.load())
        assertEquals(1, store.unigramCount("cũ"))
    }

    @Test
    fun pruneSkipsTablesUnderTheCap() = runTest {
        val dao = SpyDao(db.learning())
        repeat(2) { dao.record("a", "hay") }
        dao.record("a", "vừa")
        val store = RoomUserStore(dao, CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, maxUnigrams = 2, maxBigrams = 2)
        assertTrue(store.load())
        assertEquals(0, dao.pruneCalls)
        dao.record(null, "thêm")
        assertTrue(RoomUserStore(dao, CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, maxUnigrams = 2, maxBigrams = 2).load())
        assertEquals(1, dao.pruneCalls) // 3 từ vượt trần 2, còn 2 cặp thì chưa
    }

    @Test
    fun loadChecksTheThreadAfterReadingRoom() = runTest {
        val manual = ManualDispatcher()
        var checks = 0
        val store = RoomUserStore(db.learning(), CoroutineScope(Dispatchers.Unconfined), manual, checkThread = { checks++ })
        launch { store.load() }
        runCurrent()
        assertEquals(0, checks)
        manual.runNext()
        runCurrent()
        assertEquals(1, checks)
        assertTrue(store.isLoaded)
    }

    @Test
    fun learnedWordsAreStoredInTheDictionaryToneStyle() = runTest {
        val dao = db.learning()
        // Dòng ghi trước khi chuẩn hoá kiểu dấu.
        dao.record(null, "hoà")
        dao.record("hoà", "bình")
        val first = store()
        first.load()
        first.record(null, "hoà")
        first.record("hòa", "bình")
        assertEquals(setOf("hoà", "hòa", "bình"), dao.unigrams().map { it.word }.toSet())
        val second = store()
        second.load()
        assertEquals(2, second.unigramCount("hòa"))
        assertEquals(2, second.unigramCount("hoà"))
        assertEquals(2, second.bigramCount("hoà", "bình"))
        second.removeWord("hoà")
        assertEquals(listOf("bình"), dao.unigrams().map { it.word })
        assertEquals(emptyList(), dao.bigrams())
        val third = store()
        third.load()
        assertEquals(0, third.unigramCount("hòa"))
        assertTrue(third.isBlocked("hoà"))
    }
}
```

- [ ] **Step 4: Chạy test, xác nhận fail**

Run: `GW :core:data:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'KeyboardDatabase'`.

- [ ] **Step 5: `KeyboardDatabase.kt`, `LearningDao.kt`, `ShortcutDao.kt`**

`KeyboardDatabase.kt`:

```kotlin
package vn.projectb.data

import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import vn.projectb.suggest.ShortcutExpander

@Entity(tableName = "learned_unigram")
data class LearnedUnigram(@PrimaryKey val word: String, val uses: Int)

// Chỉ mục theo word: DELETE ... OR word = :word và cắt dữ liệu không phải quét cả bảng (khoá chính bắt đầu bằng prev).
@Entity(tableName = "learned_bigram", primaryKeys = ["prev", "word"], indices = [Index("word")])
data class LearnedBigram(val prev: String, val word: String, val uses: Int)

/** [blocked] = true: người dùng đã bỏ từ này, không gợi ý nữa. */
@Entity(tableName = "personal_word")
data class PersonalWord(@PrimaryKey val word: String, val blocked: Boolean)

@Entity(tableName = "shortcut")
data class ShortcutEntity(@PrimaryKey val abbreviation: String, val expansion: String)

@Database(
    entities = [LearnedUnigram::class, LearnedBigram::class, PersonalWord::class, ShortcutEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class KeyboardDatabase : RoomDatabase() {
    abstract fun learning(): LearningDao

    abstract fun shortcuts(): ShortcutDao

    companion object {
        /** Lần đầu tạo CSDL thì chép danh sách gõ tắt mặc định; từ đó người dùng sửa, xoá tuỳ ý. */
        val seedDefaults = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                ShortcutExpander.DEFAULTS.forEach { (abbreviation, expansion) ->
                    db.execSQL("INSERT INTO shortcut(abbreviation, expansion) VALUES(?, ?)", arrayOf(abbreviation, expansion))
                }
            }
        }
    }
}
```

`LearningDao.kt`:

```kotlin
package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/** Hàm chặn (không suspend): RoomUserStore gọi tuần tự trên một luồng IO để giữ đúng thứ tự ghi. */
@Dao
abstract class LearningDao {
    @Query("SELECT * FROM learned_unigram")
    abstract fun unigrams(): List<LearnedUnigram>

    @Query("SELECT * FROM learned_bigram")
    abstract fun bigrams(): List<LearnedBigram>

    @Query("SELECT * FROM personal_word")
    abstract fun personalWords(): List<PersonalWord>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract fun insertUnigram(row: LearnedUnigram)

    @Query("UPDATE learned_unigram SET uses = uses + 1 WHERE word = :word")
    abstract fun bumpUnigram(word: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract fun insertBigram(row: LearnedBigram)

    @Query("UPDATE learned_bigram SET uses = uses + 1 WHERE prev = :prev AND word = :word")
    abstract fun bumpBigram(prev: String, word: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun putPersonal(row: PersonalWord)

    @Query("DELETE FROM learned_unigram WHERE word = :word")
    abstract fun deleteUnigram(word: String)

    @Query("DELETE FROM learned_bigram WHERE prev = :word OR word = :word")
    abstract fun deleteBigramsWith(word: String)

    @Query("DELETE FROM learned_unigram")
    abstract fun deleteAllUnigrams()

    @Query("DELETE FROM learned_bigram")
    abstract fun deleteAllBigrams()

    @Query("DELETE FROM personal_word")
    abstract fun deleteAllPersonal()

    // Giữ N dòng đếm nhiều nhất (hoà thì dòng thêm sau, rowid lớn hơn, được giữ: không có cột thời gian). Từ cá nhân và
    // các dòng chứa chúng không bao giờ bị cắt.
    @Query(
        "DELETE FROM learned_unigram WHERE word NOT IN " +
            "(SELECT word FROM learned_unigram ORDER BY uses DESC, rowid DESC LIMIT :keep) " +
            "AND word NOT IN (SELECT word FROM personal_word)",
    )
    abstract fun pruneUnigrams(keep: Int)

    @Query(
        "DELETE FROM learned_bigram WHERE rowid NOT IN " +
            "(SELECT rowid FROM learned_bigram ORDER BY uses DESC, rowid DESC LIMIT :keep) " +
            "AND prev NOT IN (SELECT word FROM personal_word) AND word NOT IN (SELECT word FROM personal_word)",
    )
    abstract fun pruneBigrams(keep: Int)

    @Query("SELECT COUNT(*) FROM learned_unigram")
    abstract fun unigramCount(): Int

    @Query("SELECT COUNT(*) FROM learned_bigram")
    abstract fun bigramCount(): Int

    // Lệnh xoá phải sắp xếp cả bảng (ORDER BY ... LIMIT) mỗi lần mở bàn phím: đếm trước, chưa vượt trần thì bỏ qua.
    @Transaction
    open fun prune(maxUnigrams: Int, maxBigrams: Int) {
        if (unigramCount() > maxUnigrams) pruneUnigrams(maxUnigrams)
        if (bigramCount() > maxBigrams) pruneBigrams(maxBigrams)
    }

    // minSdk 26 có SQLite 3.18, chưa có UPSERT (3.24): chèn bỏ qua nếu đã có rồi tăng đếm, gói trong một transaction.
    @Transaction
    open fun record(prev: String?, word: String) {
        insertUnigram(LearnedUnigram(word, 0))
        bumpUnigram(word)
        if (prev != null) {
            insertBigram(LearnedBigram(prev, word, 0))
            bumpBigram(prev, word)
        }
    }

    @Transaction
    open fun removeWord(word: String) {
        deleteUnigram(word)
        deleteBigramsWith(word)
        putPersonal(PersonalWord(word, blocked = true))
    }

    @Transaction
    open fun clearLearned() {
        deleteAllUnigrams()
        deleteAllBigrams()
        deleteAllPersonal()
    }
}
```

`ShortcutDao.kt`:

```kotlin
package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ShortcutDao {
    @Query("SELECT * FROM shortcut ORDER BY abbreviation")
    fun observeAll(): Flow<List<ShortcutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(shortcut: ShortcutEntity)

    @Query("DELETE FROM shortcut WHERE abbreviation = :abbreviation")
    suspend fun delete(abbreviation: String)
}
```

- [ ] **Step 6: `RoomUserStore.kt`**

```kotlin
package vn.projectb.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vn.projectb.suggest.InMemoryUserStore
import vn.projectb.suggest.UserSnapshot
import vn.projectb.suggest.UserStore
import vn.projectb.vietnamese.VietnameseText

/**
 * [UserStore] đọc từ bộ nhớ (mỗi phím, trên luồng chính) và ghi xuống Room ở [dispatcher]. [dispatcher] phải chạy tuần
 * tự (vd. `Dispatchers.IO.limitedParallelism(1)`), để "xoá dữ liệu đã học" rồi "ghi từ mới" không bị đảo thứ tự.
 * Mọi hàm của [UserStore] và [load] chỉ gọi từ một luồng (luồng chính).
 */
class RoomUserStore(
    private val dao: LearningDao,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val cache: InMemoryUserStore = InMemoryUserStore(),
    private val maxUnigrams: Int = MAX_UNIGRAMS,
    private val maxBigrams: Int = MAX_BIGRAMS,
    /**
     * Gọi ngay khi [load] quay lại sau lúc đọc Room, trước khi chạm bộ nhớ đệm; vd. kiểm tra đang ở luồng chính. Ném lỗi
     * thì [load] trả `false` và không nạp gì.
     */
    private val checkThread: () -> Unit = {},
) : UserStore by cache {
    var isLoaded: Boolean = false
        private set

    private val loadLock = Mutex()

    // Các thao tác xảy ra sau lúc xếp lệnh đọc Room: ảnh chụp không có chúng (cùng luồng tuần tự nên lệnh ghi của chúng
    // nằm sau lệnh đọc). Nạp ảnh chụp xong thì phát lại theo thứ tự, nên không mất từ mới và lệnh xoá không bị hoàn tác.
    private var replay: MutableList<(InMemoryUserStore) -> Unit>? = null

    /**
     * Nạp dữ liệu học vào bộ nhớ, tối đa một lần (gọi lại hoặc gọi đồng thời thì chờ lần đầu rồi trả về). Gọi từ luồng
     * chính. Trước khi đọc, cắt bớt dữ liệu học vượt [maxUnigrams]/[maxBigrams] (giữ dòng đếm nhiều nhất).
     *
     * Không ném lỗi Room (CSDL chưa mở được lúc Direct Boot chưa mở khoá, lỗi I/O...): trả `false`, [isLoaded] vẫn
     * `false` và gọi lại [load] sau (vd. khi người dùng mở khoá) được. Trong lúc chưa nạp, bộ nhớ chỉ có các từ gõ từ
     * lúc đó nên gợi ý từ dữ liệu học còn trống. Trả `true` khi đã nạp xong.
     *
     * Coroutine gọi [load] phải chạy trên luồng chính (vd. `Dispatchers.Main`): phần sau lúc đọc Room ghi vào bộ nhớ
     * đệm, vốn không khoá vì mọi lần đọc/ghi khác cũng ở luồng chính. Truyền [checkThread] để bắt lỗi gọi sai luồng.
     */
    suspend fun load(): Boolean = loadLock.withLock {
        if (isLoaded) return true
        val pending = ArrayList<(InMemoryUserStore) -> Unit>()
        replay = pending
        try {
            val snapshot = withContext(dispatcher) {
                dao.prune(maxUnigrams, maxBigrams)
                val personal = dao.personalWords()
                UserSnapshot(
                    unigrams = dao.unigrams().associate { it.word to it.uses },
                    bigrams = dao.bigrams().associate { (it.prev to it.word) to it.uses },
                    personal = personal.filterNot { it.blocked }.mapTo(HashSet()) { it.word },
                    blocked = personal.filter { it.blocked }.mapTo(HashSet()) { it.word },
                )
            }
            checkThread()
            cache.load(snapshot)
            pending.forEach { it(cache) }
            isLoaded = true
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        } finally {
            replay = null
        }
    }

    override fun record(prev: String?, word: String) {
        cache.record(prev, word)
        replay?.add { it.record(prev, word) }
        write { dao.record(prev?.let(::norm), norm(word)) }
    }

    override fun addPersonal(word: String) {
        cache.addPersonal(word)
        replay?.add { it.addPersonal(word) }
        write { dao.putPersonal(PersonalWord(norm(word), blocked = false)) }
    }

    override fun removeWord(word: String) {
        cache.removeWord(word)
        replay?.add { it.removeWord(word) }
        write {
            val w = norm(word)
            dao.removeWord(w)
            // Dữ liệu ghi trước khi chuẩn hoá kiểu dấu có thể còn dòng kiểu mới (hoà): xoá luôn để không sống lại khi nạp.
            val legacy = VietnameseText.withToneStyle(w, newStyle = true)
            if (legacy != w) {
                dao.deleteUnigram(legacy)
                dao.deleteBigramsWith(legacy)
            }
        }
    }

    override fun clearLearned() {
        cache.clearLearned()
        replay?.add { it.clearLearned() }
        write { dao.clearLearned() }
    }

    private fun write(block: () -> Unit) {
        scope.launch(dispatcher) { block() }
    }

    companion object {
        const val MAX_UNIGRAMS = 20_000
        const val MAX_BIGRAMS = 50_000
    }

    // Cùng cách chuẩn hoá với bộ nhớ đệm, để dữ liệu nạp lại từ Room khớp đúng từ đã ghi.
    private fun norm(word: String) = UserStore.normalize(word)
}
```

- [ ] **Step 7: Chạy test, xác nhận pass**

Run: `GW :core:data:testDebugUnitTest`
Expected: PASS (4 test mới trong `RoomUserStoreTest`, 3 test cũ của `SettingsRepositoryTest`). Lần đầu Robolectric tải `android-all` cho SDK 34 nên chạy lâu. Nếu KSP báo lỗi đọc metadata Kotlin (`kotlinx.metadata` / "metadata version") thì đổi `room = "2.7.0"` trong version catalog rồi chạy lại, ghi lại việc đổi này trong báo cáo.

- [ ] **Step 8: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/gradle/libs.versions.toml android/build.gradle.kts android/core/data && git commit -m "feat(data): lưu từ đã học, từ cá nhân và gõ tắt bằng Room, nạp vào bộ nhớ và ghi nền" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 12: Gõ tắt lưu trong Room, danh sách mặc định, `UserData`

**Files:**
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/KeyboardDatabase.kt` (thêm `companion object`)
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/ShortcutRepository.kt`
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/UserData.kt`
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/ShortcutRepositoryTest.kt`
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/UserDataTest.kt` (nạp dữ liệu học chỉ từ luồng chính)

**Phụ thuộc:** Task 8, 11. Song song được với Task 7.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.suggest.ShortcutExpander
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShortcutRepositoryTest {
    private lateinit var db: KeyboardDatabase

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), KeyboardDatabase::class.java)
            .addCallback(KeyboardDatabase.seedDefaults)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    }

    @After
    fun close() = db.close()

    @Test
    fun newDatabaseHasDefaultShortcuts() = runTest {
        assertEquals(ShortcutExpander.DEFAULTS, ShortcutRepository(db.shortcuts()).shortcuts.first())
    }

    @Test
    fun putNormalizesAndDeleteRemoves() = runTest {
        val repository = ShortcutRepository(db.shortcuts())
        repository.put(" HN ", " Hà Nội ")
        repository.delete("ko")
        val shortcuts = repository.shortcuts.first()
        assertEquals("Hà Nội", shortcuts["hn"])
        assertFalse("ko" in shortcuts)
    }

    @Test
    fun deleteNormalizesLikePut() = runTest {
        val repository = ShortcutRepository(db.shortcuts())
        repository.put("hn", "Hà Nội")
        repository.delete(" HN ")
        assertNull(repository.shortcuts.first()["hn"])
    }

    @Test
    fun rejectsBlankOrSpacedAbbreviation() = runTest {
        val repository = ShortcutRepository(db.shortcuts())
        assertFailsWith<IllegalArgumentException> { repository.put("  ", "x") }
        assertFailsWith<IllegalArgumentException> { repository.put("a b", "x") }
        assertFailsWith<IllegalArgumentException> { repository.put("a\tb", "x") }
        assertEquals(ShortcutExpander.DEFAULTS, repository.shortcuts.first())
    }

    @Test
    fun normalizesKeyAndValueToNfc() = runTest {
        val repository = ShortcutRepository(db.shortcuts())
        val decomposed = "Hà Nội".let { java.text.Normalizer.normalize(it, java.text.Normalizer.Form.NFD) }
        repository.put(java.text.Normalizer.normalize("việt", java.text.Normalizer.Form.NFD), decomposed)
        assertEquals("Hà Nội", repository.shortcuts.first()["việt"])
        repository.delete(java.text.Normalizer.normalize("VIỆT", java.text.Normalizer.Form.NFD))
        assertNull(repository.shortcuts.first()["việt"])
    }
}
```

Thêm `android/core/data/src/test/kotlin/vn/projectb/data/SeedOnceTest.kt` (CSDL dạng file tạm, mở lại vẫn chỉ nạp mặc định một lần):

```kotlin
package vn.projectb.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.suggest.ShortcutExpander
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SeedOnceTest {
    private fun open(file: File) = Room.databaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        KeyboardDatabase::class.java,
        file.path,
    )
        .addCallback(KeyboardDatabase.seedDefaults)
        .allowMainThreadQueries()
        .setQueryExecutor { it.run() }
        .setTransactionExecutor { it.run() }
        .build()

    @Test
    fun seedsOnlyOnceAcrossReopen() = runTest {
        val file = File.createTempFile("keyboard_seed", ".db")
        try {
            val first = open(file)
            val removed = ShortcutExpander.DEFAULTS.keys.first()
            ShortcutRepository(first.shortcuts()).apply {
                assertEquals(ShortcutExpander.DEFAULTS, shortcuts.first())
                delete(removed)
                put("zz", "tuỳ chỉnh")
            }
            first.close()

            val second = open(file)
            val shortcuts = ShortcutRepository(second.shortcuts()).shortcuts.first()
            second.close()
            assertFalse(removed in shortcuts, "mở lại không được nạp lại mặc định")
            assertEquals(ShortcutExpander.DEFAULTS.size, shortcuts.size)
            assertEquals("tuỳ chỉnh", shortcuts["zz"])
        } finally {
            file.delete()
            File(file.path + "-wal").delete()
            File(file.path + "-shm").delete()
            File(file.path + "-journal").delete()
        }
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:data:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'seedDefaults'`.

- [ ] **Step 3: Thêm `companion object` vào `KeyboardDatabase`**

Thêm import vào `KeyboardDatabase.kt`:

```kotlin
import androidx.sqlite.db.SupportSQLiteDatabase
import vn.projectb.suggest.ShortcutExpander
```

Thêm vào trong `abstract class KeyboardDatabase`, sau `abstract fun shortcuts(): ShortcutDao`:

```kotlin
    companion object {
        /** Lần đầu tạo CSDL thì chép danh sách gõ tắt mặc định; từ đó người dùng sửa, xoá tuỳ ý. */
        val seedDefaults = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                ShortcutExpander.DEFAULTS.forEach { (abbreviation, expansion) ->
                    db.execSQL("INSERT INTO shortcut(abbreviation, expansion) VALUES(?, ?)", arrayOf(abbreviation, expansion))
                }
            }
        }
    }
```

- [ ] **Step 4: `ShortcutRepository.kt`**

```kotlin
package vn.projectb.data

import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ShortcutRepository(private val dao: ShortcutDao) {
    /** Chữ tắt (chữ thường) → cụm từ thay thế. */
    val shortcuts: Flow<Map<String, String>> = dao.observeAll().map { rows -> rows.associate { it.abbreviation to it.expansion } }

    /** @throws IllegalArgumentException chữ tắt rỗng hoặc có khoảng trắng (không bao giờ khớp được khi gõ). */
    suspend fun put(abbreviation: String, expansion: String) {
        dao.put(ShortcutEntity(key(abbreviation), nfc(expansion).trim()))
    }

    suspend fun delete(abbreviation: String) {
        dao.delete(key(abbreviation))
    }

    private fun key(abbreviation: String): String {
        val key = nfc(abbreviation).trim().lowercase(Locale.ROOT)
        require(key.isNotEmpty() && key.none(Char::isWhitespace)) { "Chữ tắt không được rỗng hoặc chứa khoảng trắng" }
        return key
    }

    // Chữ tách dấu (NFD) khi dán vào phải khớp đúng chữ gõ ra.
    private fun nfc(text: String) = Normalizer.normalize(text, Normalizer.Form.NFC)
}
```

- [ ] **Step 5: `UserData.kt`**

```kotlin
package vn.projectb.data

import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.room.Room
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob

/**
 * Dữ liệu riêng của người dùng: từ đã học và gõ tắt. Một instance cho cả tiến trình (IME và app cài đặt chạy chung).
 * CSDL nằm ở vùng credential-protected mặc định: chỉ gọi [get] khi `UserManager.isUserUnlocked`, lúc Direct Boot
 * file chưa mở được.
 */
class UserData private constructor(val userStore: RoomUserStore, val shortcuts: ShortcutRepository) {
    companion object {
        private const val TAG = "UserData"

        @Volatile
        private var instance: UserData? = null

        fun get(context: Context): UserData = instance ?: synchronized(this) {
            instance ?: create(context.applicationContext).also { instance = it }
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        private fun create(context: Context): UserData {
            val db = Room.databaseBuilder(context, KeyboardDatabase::class.java, "keyboard_user.db")
                .addCallback(KeyboardDatabase.seedDefaults)
                .build()
            // Lỗi ghi (đầy bộ nhớ...) chỉ được ghi log: để lọt ra là sập bàn phím.
            val scope = CoroutineScope(
                SupervisorJob() + CoroutineExceptionHandler { _, e -> Log.e(TAG, "Không ghi được dữ liệu học", e) },
            )
            val writer = Dispatchers.IO.limitedParallelism(1)
            // load() nạp ảnh chụp vào bộ nhớ đệm không khoá: gọi từ luồng khác thì ném lỗi, load() trả false, không nạp.
            val store = RoomUserStore(db.learning(), scope, writer) {
                check(Looper.myLooper() == Looper.getMainLooper()) { "RoomUserStore.load() phải gọi từ luồng chính" }
            }
            return UserData(store, ShortcutRepository(db.shortcuts()))
        }
    }
}
```

`UserDataTest.kt` (`RoomUserStore.load()` ghi vào bộ nhớ đệm không khoá nên chỉ nhận lời gọi từ luồng chính):

```kotlin
package vn.projectb.data

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UserDataTest {
    @Test
    fun learnedDataLoadsOnlyOnTheMainThread() = runTest {
        val store = UserData.get(ApplicationProvider.getApplicationContext()).userStore
        // Nạp xong ở luồng khác sẽ ghi vào bộ nhớ đệm không khoá cùng lúc với luồng chính: phải từ chối.
        assertFalse(withContext(Dispatchers.Default) { store.load() })
        assertFalse(store.isLoaded)
        // Luồng test của Robolectric là luồng chính.
        assertTrue(store.load())
    }
}
```

- [ ] **Step 6: Chạy test, xác nhận pass**

Run: `GW :core:data:testDebugUnitTest`
Expected: PASS (2 test mới trong `ShortcutRepositoryTest`, các test cũ vẫn PASS).

- [ ] **Step 7: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/data && git commit -m "feat(data): gõ tắt trong Room có danh sách mặc định, UserData dùng chung cho IME và app" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 13: Công tắc gợi ý, tự sửa, học từ, gõ tắt trong cài đặt

**Files:**
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/KeyboardSettings.kt` (thay toàn bộ)
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/SettingsRepository.kt` (thay phần từ `private object Keys` tới hết file)
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/SettingsRepositoryTest.kt` (thêm một test)

**Phụ thuộc:** không. Song song được với Task 1, 2, 3, 14, 15 (và với Task 11 vì khác file).

- [ ] **Step 1: Viết test**

Thêm vào cuối lớp `SettingsRepositoryTest`:

```kotlin
    @Test
    fun suggestionSwitchesDefaultOnAndPersist() = runTest {
        val repository = SettingsRepository(store())
        val defaults = repository.settings.first()
        assertEquals(
            listOf(true, true, true, true),
            listOf(defaults.suggestionsEnabled, defaults.autocorrectEnabled, defaults.learningEnabled, defaults.shortcutsEnabled),
        )
        repository.update {
            it.copy(suggestionsEnabled = false, autocorrectEnabled = false, learningEnabled = false, shortcutsEnabled = false)
        }
        assertEquals(
            KeyboardSettings(suggestionsEnabled = false, autocorrectEnabled = false, learningEnabled = false, shortcutsEnabled = false),
            repository.settings.first(),
        )
    }
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:data:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'suggestionsEnabled'`.

- [ ] **Step 3: `KeyboardSettings.kt` (thay toàn bộ)**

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
    val suggestionsEnabled: Boolean = true,
    val autocorrectEnabled: Boolean = true,
    val learningEnabled: Boolean = true,
    val shortcutsEnabled: Boolean = true,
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

- [ ] **Step 4: `SettingsRepository.kt`, thay phần từ `private object Keys` tới hết file**

```kotlin
private object Keys {
    val VIETNAMESE = booleanPreferencesKey("vietnamese_enabled")
    val METHOD = stringPreferencesKey("input_method")
    val NEW_TONE_STYLE = booleanPreferencesKey("new_tone_style")
    val RESTORE_INVALID = booleanPreferencesKey("restore_invalid")
    val TELEX_W_AS_U = booleanPreferencesKey("telex_w_as_u")
    val TELEX_BRACKETS = booleanPreferencesKey("telex_brackets")
    val SUGGESTIONS = booleanPreferencesKey("suggestions_enabled")
    val AUTOCORRECT = booleanPreferencesKey("autocorrect_enabled")
    val LEARNING = booleanPreferencesKey("learning_enabled")
    val SHORTCUTS = booleanPreferencesKey("shortcuts_enabled")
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
        suggestionsEnabled = this[Keys.SUGGESTIONS] ?: defaults.suggestionsEnabled,
        autocorrectEnabled = this[Keys.AUTOCORRECT] ?: defaults.autocorrectEnabled,
        learningEnabled = this[Keys.LEARNING] ?: defaults.learningEnabled,
        shortcutsEnabled = this[Keys.SHORTCUTS] ?: defaults.shortcutsEnabled,
    )
}

private fun MutablePreferences.write(settings: KeyboardSettings) {
    this[Keys.VIETNAMESE] = settings.vietnameseEnabled
    this[Keys.METHOD] = settings.inputMethod.name
    this[Keys.NEW_TONE_STYLE] = settings.newToneStyle
    this[Keys.RESTORE_INVALID] = settings.restoreInvalid
    this[Keys.TELEX_W_AS_U] = settings.telexWAsU
    this[Keys.TELEX_BRACKETS] = settings.telexBrackets
    this[Keys.SUGGESTIONS] = settings.suggestionsEnabled
    this[Keys.AUTOCORRECT] = settings.autocorrectEnabled
    this[Keys.LEARNING] = settings.learningEnabled
    this[Keys.SHORTCUTS] = settings.shortcutsEnabled
}
```

- [ ] **Step 5: Chạy test, xác nhận pass**

Run: `GW :core:data:testDebugUnitTest`
Expected: PASS (4 test trong `SettingsRepositoryTest`).

- [ ] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/core/data/src/main/kotlin/vn/projectb/data/KeyboardSettings.kt android/core/data/src/main/kotlin/vn/projectb/data/SettingsRepository.kt android/core/data/src/test/kotlin/vn/projectb/data/SettingsRepositoryTest.kt && git commit -m "feat(data): cài đặt bật tắt gợi ý, tự sửa, học từ và gõ tắt" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 14: Chính sách gợi ý, tự sửa, học từ theo ô nhập (`FieldPolicy`)

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/FieldPolicy.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FieldPolicyTest.kt` (thêm ba test)

**Phụ thuộc:** không. Song song được với Task 1, 2, 3, 13, 15 (Task 15 cũng ở `:keyboard` nhưng khác file).

- [ ] **Step 1: Viết test**

Thêm vào cuối lớp `FieldPolicyTest`:

```kotlin
    @Test
    fun suggestionsAndAutocorrectFollowFieldFlags() {
        assertTrue(FieldPolicy.allowsSuggestions(text))
        assertTrue(FieldPolicy.allowsAutocorrect(text or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE))
        assertFalse(FieldPolicy.allowsSuggestions(text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS))
        assertFalse(FieldPolicy.allowsAutocorrect(text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS))
        listOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_URI,
        ).forEach { variation ->
            assertFalse(FieldPolicy.allowsSuggestions(text or variation), "variation=$variation")
            assertFalse(FieldPolicy.allowsAutocorrect(text or variation), "variation=$variation")
        }
        // Tên người chỉ gợi ý, không tự sửa.
        assertTrue(FieldPolicy.allowsSuggestions(text or InputType.TYPE_TEXT_VARIATION_PERSON_NAME))
        assertFalse(FieldPolicy.allowsAutocorrect(text or InputType.TYPE_TEXT_VARIATION_PERSON_NAME))
        assertFalse(FieldPolicy.allowsSuggestions(InputType.TYPE_CLASS_NUMBER))
    }

    @Test
    fun learningOffForPasswordsAndIncognito() {
        assertTrue(FieldPolicy.allowsLearning(text, EditorInfo.IME_ACTION_SEND))
        assertFalse(FieldPolicy.allowsLearning(text or InputType.TYPE_TEXT_VARIATION_PASSWORD, 0))
        assertFalse(FieldPolicy.allowsLearning(text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, 0))
        assertFalse(FieldPolicy.allowsLearning(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, 0))
        assertFalse(FieldPolicy.allowsLearning(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, 0))
        assertFalse(FieldPolicy.allowsLearning(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
    }

    @Test
    fun webPageWithoutAutocorrectFlagOptedOut() {
        val web = text or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT
        // Chrome bỏ cờ AUTO_CORRECT khi trang đặt autocorrect="off".
        assertFalse(FieldPolicy.allowsAutocorrect(web))
        assertTrue(FieldPolicy.allowsSuggestions(web))
        assertTrue(FieldPolicy.allowsAutocorrect(web or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT))
        // Ô thường (không phải trang web) thì thiếu cờ không có nghĩa là từ chối.
        assertTrue(FieldPolicy.allowsAutocorrect(text))
    }
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'allowsSuggestions'`.

- [ ] **Step 3: Thêm vào `object FieldPolicy`, ngay sau hàm `allowsVietnamese`**

```kotlin
    /** Ô mật khẩu, email, địa chỉ web không có chữ để gợi ý; ô tự xin `NO_SUGGESTIONS` thì tôn trọng. */
    fun allowsSuggestions(inputType: Int): Boolean =
        allowsVietnamese(inputType) && (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0

    // Tên người hay bị "sửa" thành từ thông dụng, nên ô tên chỉ gợi ý chứ không tự sửa.
    // Ô trên trang web thiếu cờ AUTO_CORRECT là trang đã đặt autocorrect="off" (Chrome bỏ cờ đó đi);
    // ở ô thường thiếu cờ không có nghĩa gì vì phần lớn app không đặt.
    fun allowsAutocorrect(inputType: Int): Boolean {
        if (!allowsSuggestions(inputType)) return false
        return when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_PERSON_NAME -> false
            InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT -> (inputType and InputType.TYPE_TEXT_FLAG_AUTO_CORRECT) != 0
            else -> true
        }
    }

    /** Không học trong ô mật khẩu (kể cả mật khẩu số) và khi app xin chế độ ẩn danh. */
    fun allowsLearning(inputType: Int, imeOptions: Int): Boolean =
        (imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) == 0 && allowsSuggestions(inputType)
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS (7 test trong `FieldPolicyTest`).

- [ ] **Step 5: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/FieldPolicy.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FieldPolicyTest.kt && git commit -m "feat(keyboard): chính sách gợi ý, tự sửa và học từ theo loại ô nhập" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 15: Đọc chữ quanh con trỏ, vùng soạn trên chữ đã có (`EditorPort`, `CursorTracker`)

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/EditorPort.kt` (thay toàn bộ)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/CursorTracker.kt` (thêm hai hàm)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt` (thêm 5 hàm vào `ImeEditor`)
- Create: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FakeEditor.kt`
- Create: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FakeEditorTest.kt`
- Modify: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/InputControllerTest.kt` (bỏ `FakeEditor` riêng)
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/CursorTrackerTest.kt` (thêm bốn test)

**Phụ thuộc:** không. Song song được với Task 1, 2, 3, 13, 14.

- [ ] **Step 1: Viết test cho `CursorTracker`**

Thêm `import kotlin.test.assertEquals` và `import kotlin.test.assertNull` vào đầu `CursorTrackerTest.kt`, rồi thêm vào cuối lớp:

```kotlin
    @Test
    fun positionIsKnownOnlyAfterReference() {
        val tracker = tracker()
        tracker.reset(-1, -1)
        assertNull(tracker.position())
        tracker.isExternalMove(4, 4, -1, -1)
        assertEquals(4, tracker.position())
        tracker.onCommit("ab")
        assertEquals(6, tracker.position())
        tracker.isExternalMove(1, 3, -1, -1)
        assertNull(tracker.position())
    }

    @Test
    fun reopeningWordIsNotExternal() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("xin ")
        tracker.onDeleteBackward(1)
        tracker.onSetComposingRegion(0, 3)
        tracker.onSetComposing("xinh")
        assertFalse(tracker.isExternalMove(4, 4, -1, -1))
        assertFalse(tracker.isExternalMove(3, 3, -1, -1))
        assertFalse(tracker.isExternalMove(3, 3, 0, 3))
        assertFalse(tracker.isExternalMove(4, 4, 0, 4))
    }

    @Test
    fun replaceBeforeCursorIsNotExternalEvenWhenBatched() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("the ")
        tracker.onDeleteBackward(4)
        tracker.onCommit("teh")
        // Ô nhập gộp batch edit nên chỉ báo vị trí cuối.
        assertFalse(tracker.isExternalMove(3, 3, -1, -1))
        assertEquals(3, tracker.position())
    }

    @Test
    fun composingRegionIsNormalisedLikeTheEditor() {
        val tracker = tracker()
        tracker.reset(3, 3)
        // Ô nhập đảo đầu cuối bị ngược.
        tracker.onSetComposingRegion(3, 0)
        assertFalse(tracker.isExternalMove(3, 3, 0, 3))
        // Vùng rỗng là bỏ vùng soạn.
        tracker.onSetComposingRegion(2, 2)
        assertFalse(tracker.isExternalMove(3, 3, -1, -1))
        // Đầu âm bị kẹp về 0.
        tracker.onSetComposingRegion(-2, 3)
        assertFalse(tracker.isExternalMove(3, 3, 0, 3))
    }
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'position'`.

- [ ] **Step 3: Thêm vào `CursorTracker`, ngay sau hàm `onFinishComposing`**

```kotlin
    /** Vị trí con trỏ theo thao tác gần nhất; null khi chưa biết (chưa có mốc) hoặc đang có vùng chọn. */
    fun position(): Int? = current()?.takeIf { it.selStart == it.selEnd }?.selStart

    /**
     * Đã biến đoạn [start, end) có sẵn thành vùng soạn: con trỏ không đổi, ô nhập báo vùng soạn mới.
     * Chuẩn hoá như `BaseInputConnection` để khớp bản báo: đảo đầu cuối bị ngược, kẹp về 0, vùng rỗng là bỏ vùng soạn.
     * Không kẹp đầu trên vì tracker không biết độ dài chữ trong ô nhập.
     */
    fun onSetComposingRegion(start: Int, end: Int) {
        val now = current() ?: return
        val from = max(0, min(start, end))
        val to = max(0, max(start, end))
        val empty = from == to
        push(now.copy(composeStart = if (empty) NONE else from, composeEnd = if (empty) NONE else to))
    }
```

- [ ] **Step 4: `EditorPort.kt` (thay toàn bộ)**

```kotlin
package vn.projectb.keyboard.input

/** Phần của ô nhập mà bộ soạn từ cần. Tách khỏi `InputConnection` để test được trên JVM. */
interface EditorPort {
    fun setComposing(text: String)

    fun finishComposing()

    fun commit(text: String)

    fun deleteBackward()

    fun performEnter()

    /** Tối đa [n] ký tự ngay trước con trỏ; null khi không đọc được (mất kết nối, ô nhập trả lời không kịp). */
    fun textBeforeCursor(n: Int): String?

    /** Tối đa [n] ký tự ngay sau con trỏ; null khi không đọc được. Null là không biết, khác với rỗng là hết chữ. */
    fun textAfterCursor(n: Int): String?

    /** Vị trí con trỏ nếu bàn phím biết chắc (không có vùng chọn); null nếu chưa biết. */
    fun cursorPosition(): Int?

    /** Biến đoạn [start, end) đã có trong ô nhập thành vùng soạn, không đổi chữ. False khi ô nhập từ chối. */
    fun setComposingRegion(start: Int, end: Int): Boolean

    /**
     * Thay [length] ký tự ngay trước con trỏ bằng [text] (hoàn tác tự sửa, gõ tắt).
     * Chỉ gọi khi không có vùng soạn (gọi [finishComposing] trước): ô nhập thật commit vào chỗ vùng soạn
     * chứ không phải ở con trỏ, và `CursorTracker` cũng tính phần xoá như không còn vùng soạn.
     */
    fun replaceBeforeCursor(length: Int, text: String)
}
```

- [ ] **Step 5: Thêm 5 hàm vào `inner class ImeEditor` trong `ProjectBImeService.kt`, sau `performEnter`**

```kotlin
        override fun textBeforeCursor(n: Int): String? =
            currentInputConnection?.getTextBeforeCursor(n, 0)?.toString()

        override fun textAfterCursor(n: Int): String? =
            currentInputConnection?.getTextAfterCursor(n, 0)?.toString()

        override fun cursorPosition(): Int? = cursor.position()

        // Ô nhập từ chối thì không có vùng soạn: ghi vào tracker sẽ làm nó đoán setComposing kế tiếp thay từ cũ.
        override fun setComposingRegion(start: Int, end: Int): Boolean {
            val ic = currentInputConnection ?: return false
            if (!ic.setComposingRegion(start, end)) return false
            cursor.onSetComposingRegion(start, end)
            return true
        }

        // Gộp thành một lần sửa để ô nhập chỉ báo vị trí cuối; tracker vẫn ghi cả bước giữa phòng khi ô nhập không gộp.
        // Người gọi phải finishComposing trước (xem EditorPort): còn vùng soạn thì commitText thay vùng soạn.
        override fun replaceBeforeCursor(length: Int, text: String) {
            val ic = currentInputConnection ?: return
            ic.beginBatchEdit()
            ic.deleteSurroundingText(length, 0)
            cursor.onDeleteBackward(length)
            if (text.isNotEmpty()) {
                ic.commitText(text, 1)
                cursor.onCommit(text)
            }
            ic.endBatchEdit()
        }
```

- [ ] **Step 6: `FakeEditor.kt` (dùng chung cho các test của `InputController`)**

```kotlin
package vn.projectb.keyboard.input

import kotlin.math.max
import kotlin.math.min

/**
 * Mô phỏng ô nhập có con trỏ và vùng soạn như `InputConnection` thật: `commit`/`setComposing` thay vùng soạn nếu có,
 * không thì chèn ở con trỏ. [positionKnown] = false giống lúc CursorTracker chưa biết vị trí con trỏ.
 */
internal class FakeEditor(initial: String = "", var positionKnown: Boolean = false) : EditorPort {
    private val buffer = StringBuilder(initial)
    private var cursor = initial.length
    private var composeStart = -1
    private var composeEnd = -1

    var enterCount = 0
        private set

    /** False giống ô nhập từ chối `setComposingRegion` (mất kết nối, InputConnection tự viết trả false). */
    var acceptsComposingRegion = true

    /** False giống `getTextBeforeCursor`/`getTextAfterCursor` trả null (ô nhập trả lời không kịp). */
    var textBeforeReadable = true
    var textAfterReadable = true

    val text: String get() = buffer.toString()

    val composing: String get() = if (composeStart < 0) "" else buffer.substring(composeStart, composeEnd)

    /** Phần chữ nằm ngoài vùng soạn. */
    val committed: String get() = if (composeStart < 0) text else buffer.removeRange(composeStart, composeEnd).toString()

    /** Người dùng chạm vào chỗ khác trong ô nhập. */
    fun moveCursor(position: Int) {
        cursor = position
        composeStart = -1
        composeEnd = -1
    }

    override fun setComposing(text: String) {
        val start = replaceComposing(text)
        if (text.isEmpty()) {
            composeStart = -1
            composeEnd = -1
        } else {
            composeStart = start
            composeEnd = start + text.length
        }
    }

    override fun finishComposing() {
        composeStart = -1
        composeEnd = -1
    }

    override fun commit(text: String) {
        replaceComposing(text)
        composeStart = -1
        composeEnd = -1
    }

    override fun deleteBackward() {
        if (cursor == 0) return
        buffer.deleteCharAt(cursor - 1)
        cursor--
    }

    override fun performEnter() {
        enterCount++
    }

    override fun textBeforeCursor(n: Int): String? =
        if (textBeforeReadable) buffer.substring(maxOf(0, cursor - n), cursor) else null

    override fun textAfterCursor(n: Int): String? =
        if (textAfterReadable) buffer.substring(cursor, minOf(buffer.length, cursor + n)) else null

    override fun cursorPosition(): Int? = if (positionKnown) cursor else null

    // Chuẩn hoá như BaseInputConnection: đảo đầu cuối bị ngược, kẹp trong chữ, vùng rỗng là bỏ vùng soạn.
    override fun setComposingRegion(start: Int, end: Int): Boolean {
        if (!acceptsComposingRegion) return false
        val from = min(start, end).coerceIn(0, buffer.length)
        val to = max(start, end).coerceIn(0, buffer.length)
        composeStart = if (from == to) -1 else from
        composeEnd = if (from == to) -1 else to
        return true
    }

    // Ô nhập thật commit vào chỗ vùng soạn, còn ở đây chèn ở con trỏ: không chặn thì test sẽ che lỗi quên finishComposing.
    override fun replaceBeforeCursor(length: Int, text: String) {
        check(composeStart < 0) { "replaceBeforeCursor khi còn vùng soạn '$composing'" }
        buffer.replace(cursor - length, cursor, text)
        cursor = cursor - length + text.length
    }

    /** Thay vùng soạn (hoặc chèn ở con trỏ), đưa con trỏ về cuối chữ mới; trả về vị trí đầu chữ mới. */
    private fun replaceComposing(text: String): Int {
        val start = if (composeStart >= 0) composeStart else cursor
        val end = if (composeStart >= 0) composeEnd else cursor
        buffer.replace(start, end, text)
        cursor = start + text.length
        return start
    }
}
```

Và `FakeEditorTest.kt`: các test của `InputController` dựa vào `FakeEditor` cư xử như ô nhập thật ở các chỗ dễ sai.

```kotlin
package vn.projectb.keyboard.input

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Các test của InputController dựa vào FakeEditor cư xử như InputConnection thật ở những chỗ dễ sai này. */
class FakeEditorTest {
    @Test
    fun refusedRecomposeLeavesTextAndNothingComposing() {
        val editor = FakeEditor("viêt").apply { acceptsRecompose = false }
        assertFalse(editor.recomposeBeforeCursor(4, "viêt"))
        assertEquals("", editor.composing)
        // Không có vùng soạn nên setComposing chèn ở con trỏ chứ không thay từ cũ.
        editor.setComposing("việt")
        assertEquals("viêtviệt", editor.text)
    }

    @Test
    fun recomposeWorksAtRealCursorEvenWhenPositionIsStale() {
        val editor = FakeEditor("viet nam ", positionKnown = true)
        editor.moveCursorUnreported(4)
        assertEquals(9, editor.cursorPosition())
        assertTrue(editor.recomposeBeforeCursor(4, "viet"))
        assertEquals("viet", editor.composing)
        editor.setComposing("việt")
        assertEquals("việt nam ", editor.text)
    }

    @Test
    fun recomposeCanDropTrailingSpace() {
        val editor = FakeEditor("xin chao ")
        assertTrue(editor.recomposeBeforeCursor(5, "chao"))
        assertEquals("xin chao", editor.text)
        assertEquals("chao", editor.composing)
        assertFailsWith<IllegalStateException> { editor.recomposeBeforeCursor(4, "chao") }
    }

    @Test
    fun unreadableTextIsNullNotEmpty() {
        val editor = FakeEditor("ab").apply { moveCursor(1) }
        assertEquals("a", editor.textBeforeCursor(5))
        assertEquals("b", editor.textAfterCursor(5))
        editor.textBeforeReadable = false
        editor.textAfterReadable = false
        assertNull(editor.textBeforeCursor(5))
        assertNull(editor.textAfterCursor(5))
    }

    @Test
    fun replaceBeforeCursorRequiresNoComposing() {
        val editor = FakeEditor("the ")
        editor.setComposing("x")
        assertFailsWith<IllegalStateException> { editor.replaceBeforeCursor(1, "y") }
        editor.finishComposing()
        editor.replaceBeforeCursor(1, "")
        assertEquals("the ", editor.text)
    }
}
```

- [ ] **Step 7: Bỏ `FakeEditor` cũ trong `InputControllerTest.kt`**

Xoá khối `/** Mô phỏng ô nhập: ... */ private class FakeEditor : EditorPort { ... }` (từ dòng comment đó tới dấu `}` đóng lớp, ngay trước `class InputControllerTest`). Các test giữ nguyên: `FakeEditor` mới có cùng `text`, `composing`, `committed` (giờ là `String`, `.toString()` vẫn dùng được) và `enterCount`.

- [ ] **Step 8: Chạy test và build**

Run: `GW :keyboard:testDebugUnitTest :keyboard:assembleDebug`
Expected: `BUILD SUCCESSFUL`, 4 test mới của `CursorTrackerTest` và 5 test của `FakeEditorTest` PASS, mọi test cũ (gồm cả `InputControllerTest`) vẫn PASS.

- [ ] **Step 9: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard && git commit -m "feat(keyboard): EditorPort đọc chữ quanh con trỏ, đặt vùng soạn và thay chữ trước con trỏ" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 16: `InputController` gợi ý, đoán từ tiếp theo, học từ

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/InputController.kt` (thay toàn bộ)
- Create: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/TestDictionaries.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/InputControllerSuggestionTest.kt`
- Modify: `android/core/vietnamese/src/main/kotlin/vn/projectb/vietnamese/VietnameseEngine.kt` (thêm `finalWord`)
- Test: `android/core/vietnamese/src/test/kotlin/vn/projectb/vietnamese/EngineEditingTest.kt` (thêm một test)

**Phụ thuộc:** Task 6, 15. Song song được với Task 10, 21.

Hành vi:
- Chế độ tiếng Việt: từ đang soạn là chữ của bộ gõ như M1. Chế độ tiếng Anh (hoặc ô không cho gõ tiếng Việt) mà có bật ít nhất một trong gợi ý/tự sửa/gõ tắt/học từ: chữ cái (và dấu nháy giữa từ) được giữ làm vùng soạn nguyên văn để có gợi ý; không bật gì thì gõ thẳng như M1.
- Dấu cách và `.,!?;:` chốt từ (và từ Task 17 mới áp gõ tắt, tự sửa). Chỉ chốt bằng dấu cách/dấu câu mới học từ, kèm từ trước nếu từ trước được chốt bằng dấu cách.
- Gợi ý được tính lại sau mỗi lần từ đang soạn đổi, sau khi chốt (đoán từ tiếp theo), sau khi chọn gợi ý, sau khi đổi kiểu gõ. Lỗi khi tính gợi ý chỉ làm mất gợi ý của lần đó.
- Chọn gợi ý thì thêm một dấu cách "tự thêm". Gõ dấu cách ngay sau đó thì nuốt (không thành hai dấu cách, vẫn đoán từ tiếp theo); gõ `.,!?;:` hay dấu đóng `)` `]` `}` `”` `’` `»` thì dấu đó vào trước dấu cách (`không. `, `không) `; dấu cách sau nó vẫn là tự thêm nên `?!`, `:)` liền nhau), dấu mở `(` thì giữ dấu cách trước nó. Dấu cách tự thêm bị ô nhập đổi thành NBSP (Chrome) vẫn được nhận. Enter thì bỏ dấu cách tự thêm rồi mới xuống dòng/gửi. Đổi tiếng Việt/tiếng Anh vẫn giữ nó. Phím khác, xoá lùi, con trỏ bị dời thì dấu cách đó thành dấu cách thường.
- Chip chữ đang gõ (`TYPED`) hiện đúng chữ dấu cách sẽ chốt (`two` chứ không phải `tươ`), lấy từ `VietnameseEngine.finalWord` (xem mà không chốt). Chọn chip đó là muốn giữ chữ đó: thêm vào từ cá nhân (nếu cho học) để tự sửa (Task 17) không đổi nó nữa.
- Học từ: dấu nháy giữa từ là một phần của từ, kể cả ở chế độ tiếng Việt nơi bộ gõ không nhận dấu nháy nên `don't` bị cắt làm hai (học `don't`, không học `t`); dấu nháy đầu, cuối từ bị bỏ (`students'` học `students`). Dấu nháy gồm `'`, `’` (U+2019), `ʼ` (U+02BC).
- Đổi kiểu gõ (`updateConfig`) chốt từ đang soạn nguyên trạng, quên từ trước và dấu cách tự thêm rồi tính lại gợi ý.

- [ ] **Step 1: `TestDictionaries.kt`**

```kotlin
package vn.projectb.keyboard.input

import java.io.ByteArrayOutputStream
import vn.projectb.suggest.Dictionary
import vn.projectb.suggest.DictionaryWriter

internal fun dict(unigrams: Map<String, Long>, bigrams: Map<Pair<String, String>, Long> = emptyMap()): Dictionary {
    val out = ByteArrayOutputStream()
    DictionaryWriter.write(unigrams, bigrams, out)
    return Dictionary.load(out.toByteArray())
}
```

- [ ] **Step 2: `VietnameseEngine.finalWord`**

Thêm vào `EngineEditingTest`:

```kotlin
    @Test
    fun finalWordPeeksWithoutFinishing() {
        val two = engineWith("two")
        assertEquals("two", two.finalWord)
        assertEquals("tươ", two.composing)
        assertEquals("two", two.rawKeys)
        assertEquals("two", two.finishWord())
        val thuo = engineWith("thuow")
        assertEquals("thuơ", thuo.finalWord)
        assertEquals("thươ", thuo.composing)
        val frozen = engineWith("thuowr").apply { backspace(); backspace() }
        assertEquals(frozen.composing, frozen.finalWord)
        assertEquals("", VietnameseEngine().finalWord)
    }
```

Trong `VietnameseEngine`, thay `finishWord` bằng (giữ nguyên KDoc phía trên):

```kotlin
    fun finishWord(): String = finalWord.also { reset() }

    /** Chữ [finishWord] sẽ trả về lúc này, nhưng không chốt: từ vẫn đang soạn. Rỗng khi không soạn gì. */
    val finalWord: String
        get() {
            if (frozen || keys.isEmpty()) return composing
            val result = Composer.compose(keys, config)
            return when {
                result.finished != null -> result.finished
                config.restoreInvalid && result.transformed && !edited -> keys.joinToString("")
                else -> composing
            }
        }
```

Run: `GW :core:vietnamese:test`
Expected: PASS (trước khi sửa: lỗi biên dịch `Unresolved reference 'finalWord'`).

- [ ] **Step 3: Viết test**

```kotlin
package vn.projectb.keyboard.input

import vn.projectb.suggest.InMemoryUserStore
import vn.projectb.suggest.Suggester
import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
import vn.projectb.suggest.UserStore
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InputControllerSuggestionTest {
    private val user = InMemoryUserStore()
    private val suggester = Suggester(user).apply {
        vietnamese = dict(
            mapOf("không" to 5000L, "khống" to 40L, "có" to 4000L, "là" to 3000L, "chào" to 800L, "bạn" to 1500L, "xin" to 900L),
            mapOf(("không" to "có") to 900L, ("không" to "là") to 300L, ("xin" to "chào") to 500L, ("chào" to "bạn") to 400L),
        )
        english = dict(mapOf("the" to 90_000L, "they" to 5_000L, "window" to 400L, "windows" to 300L, "hello" to 3_000L))
    }
    private val editor = FakeEditor()
    private val shown = mutableListOf<List<Suggestion>>()
    private val controller = InputController(VietnameseEngine(), editor, suggester).apply {
        flags = SuggestionFlags(suggestions = true, learning = true)
        suggestionListener = SuggestionListener { shown += it }
    }

    private fun typeAll(text: String) = text.forEach { controller.onCharacter(it.toString()) }

    private val latest: List<String> get() = shown.last().map { it.text }

    @Test
    fun suggestsWhileComposing() {
        typeAll("khong")
        assertEquals(listOf("không", "khống", "khong"), latest)
    }

    @Test
    fun spaceCommitsAndPredictsNextWord() {
        typeAll("khoong ")
        assertEquals("không ", editor.text)
        assertEquals(listOf("có", "là"), latest)
        assertTrue(shown.last().all { it.kind == SuggestionKind.NEXT })
    }

    @Test
    fun pickingSuggestionReplacesWordAddsSpaceAndPredicts() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        assertEquals("không ", editor.text)
        assertEquals("", editor.composing)
        assertEquals(listOf("có", "là"), latest)
        controller.onSuggestionPicked(shown.last().first())
        assertEquals("không có ", editor.text)
    }

    @Test
    fun learningRecordsCommittedWordsWithPreviousWord() {
        typeAll("xin chaof ")
        assertEquals(1, user.unigramCount("chào"))
        assertEquals(1, user.bigramCount("xin", "chào"))
    }

    @Test
    fun noLearningWhenFlagOff() {
        controller.flags = SuggestionFlags(suggestions = true, learning = false)
        typeAll("xin chaof ")
        assertEquals(0, user.unigramCount("chào"))
    }

    @Test
    fun englishModeComposesPlainWordsForSuggestions() {
        controller.vietnameseEnabled = false
        typeAll("win")
        assertEquals("win", editor.composing)
        assertEquals(listOf("window", "windows", "win"), latest)
        controller.onBackspace()
        assertEquals("wi", editor.composing)
        typeAll("n ")
        assertEquals("win ", editor.text)
    }

    @Test
    fun foreignWordInVietnameseModeAlsoGetsEnglish() {
        typeAll("win")
        assertEquals("win", editor.composing)
        assertTrue("window" in latest)
    }

    @Test
    fun noSuggestionsWhenDisabled() {
        controller.flags = SuggestionFlags()
        typeAll("khong")
        assertEquals(emptyList(), shown.last())
    }

    @Test
    fun enterClearsPrediction() {
        typeAll("khoong ")
        controller.onEnter()
        assertEquals(emptyList(), shown.last())
    }

    @Test
    fun spaceRightAfterPickIsSwallowed() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        typeAll(" ")
        assertEquals("không ", editor.text)
        // Vẫn đoán từ sau "không".
        assertEquals(listOf("có", "là"), latest)
        controller.onSuggestionPicked(shown.last().first())
        assertEquals("không có ", editor.text)
        assertEquals(1, user.bigramCount("không", "có"))
        // Chỉ nuốt một dấu cách.
        typeAll("  ")
        assertEquals("không có  ", editor.text)
    }

    @Test
    fun punctuationRightAfterPickGoesBeforeTheSpace() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        typeAll(".")
        assertEquals("không. ", editor.text)
        typeAll("xin")
        assertEquals("không. xin", editor.text)

        val other = FakeEditor()
        val controller2 = InputController(VietnameseEngine(), other, suggester).apply {
            flags = SuggestionFlags(suggestions = true)
        }
        "khong".forEach { controller2.onCharacter(it.toString()) }
        controller2.onSuggestionPicked(Suggestion("không", SuggestionKind.COMPLETION, 1.0))
        "?! ".forEach { controller2.onCharacter(it.toString()) }
        assertEquals("không?! ", other.text)
    }

    @Test
    fun phantomSpaceTurnedIntoNoBreakSpaceStillMoves() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        // Chrome đổi dấu cách cuối thành NBSP.
        editor.replaceBeforeCursor(1, " ")
        typeAll(",")
        assertEquals("không, ", editor.text)
        typeAll(" ")
        assertEquals("không, ", editor.text)
    }

    @Test
    fun closingPunctuationGoesBeforePhantomSpaceButOpeningDoesNot() {
        for ((typed, expected) in listOf(")" to "không) ", ":)" to "không:) ", "”" to "không” ", "»" to "không» ", "’" to "không’ ", "(" to "không (")) {
            val editor = FakeEditor()
            val controller = InputController(VietnameseEngine(), editor, suggester).apply {
                flags = SuggestionFlags(suggestions = true)
            }
            controller.onSuggestionPicked(Suggestion("không", SuggestionKind.COMPLETION, 1.0))
            typed.forEach { controller.onCharacter(it.toString()) }
            assertEquals(expected, editor.text, "gõ '$typed'")
        }
    }

    @Test
    fun enterAfterPickDropsPhantomSpace() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        controller.onEnter()
        assertEquals("không", editor.text)
        assertEquals(1, editor.enterCount)
    }

    @Test
    fun switchingLanguageAfterPickKeepsPhantomSpace() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        controller.vietnameseEnabled = false
        typeAll(" ")
        assertEquals("không ", editor.text)
    }

    @Test
    fun otherInputAfterPickEndsPhantomSpace() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        controller.onBackspace()
        typeAll(".")
        assertEquals("không.", editor.text)

        controller.onSuggestionPicked(Suggestion("có", SuggestionKind.NEXT, 1.0))
        controller.commitAsShown()
        typeAll(" ")
        assertEquals("không.có  ", editor.text)

        controller.onSuggestionPicked(Suggestion("là", SuggestionKind.NEXT, 1.0))
        typeAll("1 ")
        assertEquals("không.có  là 1 ", editor.text)
    }

    @Test
    fun configChangeRefreshesStripAndForgetsContext() {
        typeAll("khoong ")
        assertEquals(listOf("có", "là"), latest)
        controller.updateConfig(EngineConfig(method = InputMethod.VNI))
        assertEquals(emptyList(), latest)

        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        controller.updateConfig(EngineConfig())
        typeAll(" ")
        assertEquals("không không  ", editor.text)
    }

    @Test
    fun typedChipShowsWhatSpaceWouldCommit() {
        typeAll("two")
        assertEquals("tươ", editor.composing)
        val typed = shown.last().filter { it.kind == SuggestionKind.TYPED }
        assertEquals(listOf("two"), typed.map { it.text })
        controller.onSuggestionPicked(typed.single())
        assertEquals("two ", editor.text)
    }

    @Test
    fun pickingTypedChipProtectsWordFromAutocorrect() {
        controller.flags = SuggestionFlags(suggestions = true, autocorrect = true, learning = true)
        controller.vietnameseEnabled = false
        typeAll("teh")
        controller.onSuggestionPicked(shown.last().single { it.kind == SuggestionKind.TYPED })
        assertEquals("teh ", editor.text)
        assertTrue(user.isKnown("teh"))
        typeAll("teh ")
        assertEquals("teh teh ", editor.text)
    }

    @Test
    fun learningKeepsApostrophesInsideWords() {
        typeAll("don't it's ")
        assertEquals("don't it's ", editor.text)
        assertEquals(0, user.unigramCount("t"))
        assertEquals(0, user.unigramCount("s"))
        assertEquals(1, user.unigramCount("don't"))
        assertEquals(1, user.bigramCount("don't", "it's"))

        controller.vietnameseEnabled = false
        typeAll("students' ")
        assertEquals(1, user.unigramCount("students"))
        assertEquals(0, user.unigramCount("students'"))
    }

    @Test
    fun suggestionErrorsAreSwallowed() {
        // Gợi ý cho chữ đang soạn luôn tra từ đã học theo tiền tố: kho hỏng ở đó thì mỗi phím đều ném lỗi.
        suggester.user = object : UserStore by InMemoryUserStore() {
            override fun completions(prefix: String, limit: Int): List<String> = throw IllegalStateException("hỏng")
        }
        val errors = mutableListOf<RuntimeException>()
        controller.onSuggestionError = { errors += it }
        typeAll("kh")
        assertEquals("kh", editor.composing)
        assertEquals(emptyList(), shown.last())
        assertEquals(2, errors.size)
    }

    // Mẩu sau dấu nháy (t của don't) hay sau số (x của a1x) không phải từ đứng riêng: chỉ hiện chính chữ đó, không học.
    @Test
    fun fragmentShowsOnlyTypedChipAndIsNotLearnedOnPick() {
        typeAll("don't")
        assertEquals(listOf("t"), latest)
        controller.onSuggestionPicked(shown.last().single())
        assertEquals("don't ", editor.text)
        assertEquals(0, user.unigramCount("t"))
        assertEquals(0, user.unigramCount("don't"))

        val digits = FakeEditor()
        val other = InputController(VietnameseEngine(), digits, suggester).apply {
            flags = SuggestionFlags(suggestions = true, learning = true)
            suggestionListener = SuggestionListener { shown += it }
        }
        "a1x".forEach { other.onCharacter(it.toString()) }
        assertEquals(listOf("x"), latest)
    }

    // Enter gửi tin: từ cuối vẫn được học (kèm từ đứng trước), nhưng không tự sửa, không bung gõ tắt.
    @Test
    fun enterLearnsLastWordWithoutChangingIt() {
        typeAll("xin chaof")
        controller.onEnter()
        assertEquals("xin chào", editor.text)
        assertEquals(1, user.unigramCount("chào"))
        assertEquals(1, user.bigramCount("xin", "chào"))

        val plain = FakeEditor()
        val literal = InputController(VietnameseEngine(), plain, suggester).apply {
            flags = SuggestionFlags(autocorrect = true, shortcuts = true, learning = true)
        }
        "ko".forEach { literal.onCharacter(it.toString()) }
        literal.onEnter()
        assertEquals("ko", plain.text)
        assertEquals(1, plain.enterCount)
    }

    @Test
    fun enterDoesNotLearnWhenLearningOffOrFragment() {
        controller.flags = SuggestionFlags(suggestions = true)
        typeAll("chaof")
        controller.onEnter()
        assertEquals(0, user.unigramCount("chào"))

        controller.flags = SuggestionFlags(suggestions = true, learning = true)
        typeAll("a1x")
        controller.onEnter()
        assertEquals(0, user.unigramCount("x"))
    }
}
```

- [ ] **Step 4: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'SuggestionFlags'`.

- [ ] **Step 5: `InputController.kt` (thay toàn bộ)**

```kotlin
package vn.projectb.keyboard.input

import vn.projectb.suggest.Language
import vn.projectb.suggest.Suggester
import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.VietnameseEngine

/** Những gì được bật ở ô nhập hiện tại: đã gộp cài đặt, chính sách ô nhập và trạng thái khoá máy. */
data class SuggestionFlags(
    val suggestions: Boolean = false,
    val autocorrect: Boolean = false,
    val shortcuts: Boolean = false,
    val learning: Boolean = false,
) {
    val any: Boolean get() = suggestions || autocorrect || shortcuts || learning
}

fun interface SuggestionListener {
    fun onSuggestions(suggestions: List<Suggestion>)
}

class InputController(
    private val engine: VietnameseEngine,
    private val editor: EditorPort,
    private val suggester: Suggester = Suggester(),
) {
    /** Phần đầu đã ghi của một từ có dấu nháy (`don'` trong don't) và từ đứng trước nó. */
    private data class Joined(val prefix: String, val previous: String?)

    var vietnameseEnabled: Boolean = true
        set(value) {
            if (field == value) return
            commitPending()
            field = value
            // Giữ dấu cách tự thêm: đổi ngôn ngữ ngay sau khi chọn gợi ý rồi gõ dấu cách không được ra hai dấu cách.
            dropPendingEdits()
            refreshSuggestions()
        }

    var fieldAllowsVietnamese: Boolean = true

    var flags: SuggestionFlags = SuggestionFlags()
        set(value) {
            if (field == value) return
            field = value
            dropPendingEdits()
            refreshSuggestions()
        }

    var suggestionListener: SuggestionListener? = null

    /** Lỗi khi tính gợi ý chỉ làm mất gợi ý của lần đó, không được làm hỏng chữ đang gõ. */
    var onSuggestionError: (RuntimeException) -> Unit = {}

    val isVietnameseActive: Boolean get() = vietnameseEnabled && fieldAllowsVietnamese

    val isComposing: Boolean get() = engine.composing.isNotEmpty() || plain.isNotEmpty()

    // Từ đang soạn khi không gõ tiếng Việt: chữ giữ nguyên như phím bấm, soạn chỉ để có gợi ý và tự sửa.
    private val plain = StringBuilder()

    /** Từ vừa chốt bằng dấu cách: ngữ cảnh để gợi ý và đoán từ tiếp theo. Null khi không chắc từ trước là gì. */
    private var previousWord: String? = null

    private var joined: Joined? = null

    /** Dấu cách vừa tự thêm sau khi chọn gợi ý: dấu cách hay dấu câu gõ ngay sau đó phải tính tới nó. */
    private var phantomSpace = false

    private val composingText: String get() = if (plain.isNotEmpty()) plain.toString() else engine.composing

    private val language: Language get() = if (isVietnameseActive) Language.VI else Language.EN

    fun onCharacter(text: String) {
        val afterPick = phantomSpace
        phantomSpace = false
        val c = text.singleOrNull()
        when {
            c != null && isVietnameseActive && engine.accepts(c) -> {
                editor.setComposing(engine.type(c))
                refreshSuggestions()
            }
            c != null && composesPlain(c) -> {
                plain.append(c)
                editor.setComposing(plain.toString())
                refreshSuggestions()
            }
            // Gợi ý đã kèm dấu cách: dấu cách thứ hai là thừa, và giữ nguyên đoán từ tiếp theo.
            c == ' ' && afterPick -> Unit
            c != null && (c in SEPARATORS || c in CLOSERS) && afterPick -> punctuateAfterPick(text)
            c != null && (c == ' ' || c in SEPARATORS) -> commitWord(text)
            else -> {
                val prefix = joined?.prefix.orEmpty()
                val prev = joined?.previous ?: previousWord
                val word = commitPendingWord()
                editor.commit(text)
                // Bộ gõ tiếng Việt không nhận dấu nháy nên don't bị cắt làm hai: nhớ phần trước để học cả từ, không học mẩu "t".
                joined = if (word != null && c != null && c in APOSTROPHES) Joined(prefix + word + text, prev) else null
                previousWord = null
                refreshSuggestions()
            }
        }
    }

    fun onBackspace() {
        phantomSpace = false
        if (!isComposing) {
            editor.deleteBackward()
            previousWord = null
            joined = null
            refreshSuggestions()
            return
        }
        val rest = if (plain.isNotEmpty()) {
            plain.setLength(plain.length - 1)
            plain.toString()
        } else {
            engine.backspace()
        }
        editor.setComposing(rest)
        if (rest.isEmpty()) {
            editor.finishComposing()
            endWord()
        }
        refreshSuggestions()
    }

    fun onEnter() {
        // Dấu cách tự thêm sau gợi ý thành dấu cách thừa ở cuối dòng (hoặc cuối tin nhắn vừa gửi).
        if (phantomSpace && isSpace(editor.textBeforeCursor(1)?.lastOrNull())) editor.replaceBeforeCursor(1, "")
        phantomSpace = false
        commitPending()
        editor.performEnter()
        previousWord = null
        joined = null
        refreshSuggestions()
    }

    /** Chọn gợi ý: thay từ đang soạn (nếu có) bằng gợi ý, thêm dấu cách rồi đoán từ tiếp theo. */
    fun onSuggestionPicked(suggestion: Suggestion) {
        val prefix = joined?.prefix.orEmpty()
        val prev = joined?.previous ?: previousWord
        if (isComposing) {
            editor.setComposing(suggestion.text)
            editor.finishComposing()
            endWord()
        } else {
            editor.commit(suggestion.text)
            joined = null
        }
        editor.commit(" ")
        phantomSpace = true
        val word = prefix + suggestion.text
        learn(prev, word)
        // Chọn chip chữ đang gõ là muốn giữ đúng chữ đó: thêm vào từ cá nhân để lần sau không bị tự sửa.
        if (suggestion.kind == SuggestionKind.TYPED && flags.learning) {
            learnable(word)?.let { guarded(Unit) { suggester.user.addPersonal(it) } }
        }
        previousWord = learnable(word) ?: word
        refreshSuggestions()
    }

    /** Chốt từ đang soạn. Chữ chốt có thể khác chữ đang hiện (two hiện tươ, chốt thành two). */
    fun commitPending() {
        commitPendingWord()
    }

    /**
     * Chốt từ đang soạn nguyên chữ đang hiện, không sửa ô nhập. Dùng khi người dùng/app đã dời con trỏ:
     * lúc đó setComposing sẽ kéo con trỏ về từ cũ, hoặc chèn lại chữ vào ô nhập app vừa xoá.
     */
    fun commitAsShown() {
        if (isComposing) editor.finishComposing()
        forgetWordState()
        refreshSuggestions()
    }

    /** Sang ô nhập mới: bỏ trạng thái của từ cũ mà không đụng tới ô nhập. */
    fun resetForNewField() {
        forgetWordState()
        refreshSuggestions()
    }

    fun updateConfig(config: EngineConfig) {
        if (engine.config == config) return
        // Chốt từ cũ nguyên trạng: dựng lại từ đang soạn bằng kiểu gõ khác sẽ ra chữ sai (phím Telex thành VNI).
        commitPending()
        engine.config = config
        forgetWordState()
        refreshSuggestions()
    }

    /** Tính lại gợi ý cho trạng thái hiện tại và báo cho thanh gợi ý (cả khi từ điển vừa nạp xong). */
    fun refreshSuggestions() {
        val listener = suggestionListener ?: return
        val suggestions = if (!flags.suggestions) {
            emptyList()
        } else {
            guarded(emptyList()) {
                val includeEnglish = isVietnameseActive && engine.looksForeign
                val composing = if (isComposing) composingText else ""
                withTypedAsCommitted(suggester.suggest(previousWord, composing, language, includeEnglish))
            }
        }
        listener.onSuggestions(suggestions)
    }

    // Chip chữ đang gõ phải là chữ dấu cách sẽ chốt (two hiện tươ nhưng chốt two), không phải chữ đang hiện.
    private fun withTypedAsCommitted(suggestions: List<Suggestion>): List<Suggestion> {
        if (!isComposing) return suggestions
        val committed = if (plain.isNotEmpty()) plain.toString() else engine.finalWord
        if (committed == composingText) return suggestions
        return suggestions.map { if (it.kind == SuggestionKind.TYPED) it.copy(text = committed) else it }.distinctBy { it.text }
    }

    /** Chốt từ bằng dấu cách hoặc dấu câu: chỗ duy nhất học từ. */
    private fun commitWord(separator: String) {
        if (!isComposing) {
            editor.commit(separator)
            previousWord = null
            joined = null
            refreshSuggestions()
            return
        }
        val join = joined
        val prev = join?.previous ?: previousWord
        val shown = composingText
        val word = takeFinalWord()
        if (word != shown) editor.setComposing(word)
        editor.finishComposing()
        editor.commit(separator)
        val whole = join?.prefix.orEmpty() + word
        learn(prev, whole)
        previousWord = if (separator == " ") learnable(whole) else null
        refreshSuggestions()
    }

    /** Dấu câu ngay sau khi chọn gợi ý: đặt dấu câu vào trước dấu cách tự thêm (không. chứ không phải không .). */
    private fun punctuateAfterPick(punctuation: String) {
        // App có thể đã sửa ô nhập từ lúc chọn gợi ý: chỉ dời khi ngay trước con trỏ đúng là dấu cách đó.
        if (!isSpace(editor.textBeforeCursor(1)?.lastOrNull())) {
            commitWord(punctuation)
            return
        }
        editor.replaceBeforeCursor(1, "$punctuation ")
        // Dấu cách mới cũng tự thêm: gõ tiếp dấu câu (?!) hay dấu cách vẫn không tách rời.
        phantomSpace = true
        previousWord = null
        joined = null
        refreshSuggestions()
    }

    // App web (Chrome) hay đổi dấu cách cuối thành NBSP để nó không bị gộp.
    private fun isSpace(c: Char?): Boolean = c == ' ' || c == '\u00A0'

    private fun commitPendingWord(): String? {
        if (!isComposing) return null
        val shown = composingText
        val final = takeFinalWord()
        // Thay qua vùng soạn chứ không commit thẳng để CursorTracker ghi nhận đúng thao tác ô nhập sẽ báo lại.
        if (final != shown) editor.setComposing(final)
        editor.finishComposing()
        return final
    }

    /** Lấy chữ chốt của từ đang soạn và bỏ trạng thái soạn, chưa ghi gì vào ô nhập. */
    private fun takeFinalWord(): String {
        val final = if (plain.isNotEmpty()) plain.toString() else engine.finishWord()
        endWord()
        return final
    }

    private fun endWord() {
        engine.reset()
        plain.clear()
        joined = null
    }

    /** Những thao tác chỉ còn ý nghĩa ngay sau lần gõ vừa rồi: phần đầu của từ có dấu nháy. */
    private fun dropPendingEdits() {
        joined = null
    }

    private fun forgetWordState() {
        endWord()
        dropPendingEdits()
        phantomSpace = false
        previousWord = null
    }

    private fun composesPlain(c: Char): Boolean =
        !isVietnameseActive && flags.any && (c.isLetter() || (c in APOSTROPHES && plain.isNotEmpty()))

    private fun learn(prev: String?, word: String) {
        if (!flags.learning) return
        val learned = learnable(word) ?: return
        guarded(Unit) { suggester.user.record(prev, learned) }
    }

    /**
     * Dạng để học của [word], hoặc null nếu không học được. Cụm từ của gõ tắt (như thế nào) có dấu cách nên tự bị bỏ
     * qua: chỉ học từ đơn. Dấu nháy đầu, cuối (students') là dấu câu chứ không thuộc từ.
     */
    private fun learnable(word: String): String? {
        val trimmed = word.trim { it in APOSTROPHES }
        return trimmed.takeIf { it.isNotEmpty() && it.all { c -> c.isLetter() || c in APOSTROPHES } }
    }

    private fun <T> guarded(fallback: T, block: () -> T): T = try {
        block()
    } catch (e: RuntimeException) {
        onSuggestionError(e)
        fallback
    }

    private companion object {
        const val SEPARATORS = ".,!?;:"

        // Dấu đóng ngoặc, đóng nháy: gõ ngay sau gợi ý thì dính vào từ như dấu câu. Dấu mở thì giữ dấu cách trước nó.
        const val CLOSERS = ")]}\u201D\u2019\u00BB"

        // Dấu nháy thẳng, dấu nháy cong (don’t) và dấu nháy dạng chữ (ʼ): đều nằm trong từ.
        const val APOSTROPHES = "'’ʼ"
    }
}
```

- [ ] **Step 6: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest :keyboard:assembleDebug`
Expected: `BUILD SUCCESSFUL`, 21 test mới của `InputControllerSuggestionTest` PASS, `InputControllerTest` (M1) vẫn PASS.

- [ ] **Step 7: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard android/core/vietnamese && git commit -m "feat(keyboard): InputController tính gợi ý, đoán từ tiếp theo và học từ khi chốt" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 17: Gõ tắt và tự sửa khi chốt từ, xoá lùi để hoàn tác

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/InputController.kt` (thay toàn bộ)
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/InputControllerReplaceTest.kt`

**Phụ thuộc:** Task 7, 8, 16.

Hành vi:
- Chốt từ bằng dấu cách hoặc dấu câu thì xét theo thứ tự: gõ tắt trước (nếu bật), không khớp thì tới tự sửa (nếu bật). Gõ tắt so cả phím thô để bắt được `ddc`, `sdt` (Task 8).
- Gõ tắt chỉ chạy khi đang gõ tiếng Việt: chữ tắt mặc định (`dc`, `vs`, `mn`, `bn`) là tiếng Việt, bung ra trong câu tiếng Anh là phá chữ.
- Trước `replaceBeforeCursor` luôn chốt vùng soạn: `ImeEditor` ghi phần xoá qua `CursorTracker.onDeleteBackward`, vốn coi như không còn vùng soạn.
- Xoá lùi **ngay sau** lần thay đó thì trả lại chữ gốc và bỏ luôn dấu cách/dấu câu vừa gõ: `ko␣` → `không␣` → ⌫ → `ko`. Bất kỳ phím nào khác, chọn gợi ý, con trỏ bị dời, hay sang ô nhập khác đều làm mất quyền hoàn tác.
- Chỉ hoàn tác khi chữ ngay trước con trỏ đúng là chữ đã ghi, vì app có thể đã sửa ô nhập từ lúc đó. Không đọc được chữ trước con trỏ (`null`) cũng không hoàn tác. Vị trí con trỏ lúc xoá lùi phải biết chắc và đúng bằng vị trí ngay sau lần thay: chạm sang một `không␣` khác thì không hoàn tác, không biết vị trí (chưa có mốc, hoặc đang có vùng chọn: xoá lùi phải xoá vùng chọn) cũng không. Lần chạm ô nhập chưa kịp báo về vẫn có thể lọt qua; chấp nhận, vì chữ trước con trỏ vẫn phải khớp.
- Đổi tiếng Việt/tiếng Anh, đổi `flags`, đổi kiểu gõ cũng làm mất quyền hoàn tác.
- Mẩu sau dấu nháy (`t` trong `don't` ở chế độ tiếng Việt, Task 16) không phải từ đứng riêng: không bung gõ tắt, không tự sửa.
- Hoàn tác một lần tự sửa thì từ gốc được thêm vào từ cá nhân (nếu đang cho học), để lần sau không bị sửa nữa. Hoàn tác gõ tắt thì không.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.keyboard.input

import vn.projectb.suggest.InMemoryUserStore
import vn.projectb.suggest.ShortcutExpander
import vn.projectb.suggest.Suggester
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InputControllerReplaceTest {
    private val user = InMemoryUserStore()
    private val suggester = Suggester(user).apply {
        vietnamese = dict(mapOf("không" to 5000L, "có" to 4000L, "được" to 2000L))
        english = dict(mapOf("the" to 90_000L, "they" to 5_000L, "hello" to 3_000L))
    }
    // Hoàn tác chỉ chạy khi biết chắc vị trí con trỏ.
    private val editor = FakeEditor(positionKnown = true)
    private val controller = InputController(VietnameseEngine(), editor, suggester, ShortcutExpander()).apply {
        flags = SuggestionFlags(autocorrect = true, shortcuts = true, learning = true)
    }

    private fun typeAll(text: String) = text.forEach { controller.onCharacter(it.toString()) }

    @Test
    fun shortcutExpandsOnSpace() {
        typeAll("ko ")
        assertEquals("không ", editor.text)
    }

    @Test
    fun backspaceRightAfterShortcutRestoresAbbreviation() {
        typeAll("ko ")
        controller.onBackspace()
        assertEquals("ko", editor.text)
        assertEquals("", editor.composing)
        assertFalse(user.isKnown("ko"))
        // Chỉ hoàn tác một lần: xoá lùi tiếp là xoá bình thường.
        controller.onBackspace()
        assertEquals("k", editor.text)
    }

    @Test
    fun punctuationAlsoExpandsAndReverts() {
        typeAll("ko,")
        assertEquals("không,", editor.text)
        controller.onBackspace()
        assertEquals("ko", editor.text)
    }

    @Test
    fun shortcutKeepsCase() {
        typeAll("Ko ")
        assertEquals("Không ", editor.text)
    }

    @Test
    fun strokeAbbreviationTypedInTelex() {
        typeAll("ddc ")
        assertEquals("được ", editor.text)
    }

    @Test
    fun noShortcutInEnglishMode() {
        // Chữ tắt mặc định là tiếng Việt: dc, vs trong câu tiếng Anh không được bung ra.
        controller.vietnameseEnabled = false
        typeAll("dc vs ntn ")
        assertEquals("dc vs ntn ", editor.text)
    }

    @Test
    fun noShortcutWhenFlagOff() {
        controller.flags = SuggestionFlags(autocorrect = true)
        typeAll("ko ")
        assertEquals("ko ", editor.text)
    }

    @Test
    fun englishTypoIsAutocorrected() {
        controller.vietnameseEnabled = false
        typeAll("teh ")
        assertEquals("the ", editor.text)
    }

    @Test
    fun backspaceRevertsAutocorrectAndRemembersWord() {
        controller.vietnameseEnabled = false
        typeAll("teh ")
        controller.onBackspace()
        assertEquals("teh", editor.text)
        assertTrue(user.isKnown("teh"))
        typeAll(" teh ")
        assertEquals("teh teh ", editor.text)
    }

    @Test
    fun noAutocorrectWhenFlagOff() {
        controller.vietnameseEnabled = false
        controller.flags = SuggestionFlags(shortcuts = true)
        typeAll("teh ")
        assertEquals("teh ", editor.text)
    }

    @Test
    fun revertSkippedWhenTextChangedUnderneath() {
        typeAll("ko ")
        // App tự chèn chữ vào ô nhập (vd. gắn tên người được nhắc tới).
        editor.commit("x")
        controller.onBackspace()
        assertEquals("không ", editor.text)
    }

    @Test
    fun settingChangesDropRevert() {
        val changes = listOf<(InputController) -> Unit>(
            { it.vietnameseEnabled = false },
            { it.flags = it.flags.copy(suggestions = true) },
            { it.updateConfig(EngineConfig(method = InputMethod.VNI)) },
        )
        for (change in changes) {
            val editor = FakeEditor(positionKnown = true)
            val controller = InputController(VietnameseEngine(), editor, suggester, ShortcutExpander()).apply {
                flags = SuggestionFlags(shortcuts = true)
            }
            "ko ".forEach { controller.onCharacter(it.toString()) }
            change(controller)
            controller.onBackspace()
            assertEquals("không", editor.text)
        }
    }

    @Test
    fun revertSkippedWhenCursorMovedToSameText() {
        val editor = FakeEditor(positionKnown = true)
        val controller = InputController(VietnameseEngine(), editor, suggester, ShortcutExpander()).apply {
            flags = SuggestionFlags(shortcuts = true)
        }
        "ko ko ".forEach { controller.onCharacter(it.toString()) }
        assertEquals("không không ", editor.text)
        // Chữ trước chỗ mới cũng là "không " nhưng không phải chỗ vừa bung gõ tắt.
        editor.moveCursor(6)
        controller.onBackspace()
        assertEquals("khôngkhông ", editor.text)
    }

    @Test
    fun revertSkippedWhenPositionUnknownOrSelectionActive() {
        typeAll("ko ")
        // Tracker trả null khi có vùng chọn (chạm đúp chọn chữ phía sau) hoặc chưa có mốc.
        editor.positionKnown = false
        controller.onBackspace()
        assertEquals("không", editor.text)
    }

    @Test
    fun revertSkippedWhenTextBeforeCursorUnknown() {
        typeAll("ko ")
        editor.textBeforeReadable = false
        controller.onBackspace()
        assertEquals("không", editor.text)
    }

    @Test
    fun vietnameseTypoIsCorrectedWhenWordIsNotRawRestored() {
        controller.updateConfig(EngineConfig(restoreInvalid = false))
        typeAll("khoog ")
        assertEquals("không ", editor.text)
        controller.onBackspace()
        assertEquals("khôg", editor.text)
    }

    @Test
    fun revertReplacesOnlyAfterComposingIsFinished() {
        val checked = ComposeCheckingEditor(editor)
        val controller = InputController(VietnameseEngine(), checked, suggester, ShortcutExpander()).apply {
            flags = SuggestionFlags(shortcuts = true)
        }
        "ko ".forEach { controller.onCharacter(it.toString()) }
        controller.onBackspace()
        assertEquals("ko", editor.text)
        assertEquals(1, checked.replaceCount)
    }

    /** replaceBeforeCursor của IME ghi phần xoá qua CursorTracker.onDeleteBackward, vốn coi như không còn vùng soạn. */
    private class ComposeCheckingEditor(private val inner: FakeEditor) : EditorPort by inner {
        var replaceCount = 0
            private set

        override fun replaceBeforeCursor(length: Int, text: String) {
            check(inner.composing.isEmpty()) { "replaceBeforeCursor khi còn vùng soạn '${inner.composing}'" }
            replaceCount++
            inner.replaceBeforeCursor(length, text)
        }
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Too many arguments for public constructor InputController(...)`.

- [ ] **Step 3: `InputController.kt` (thay toàn bộ)**

So với Task 16: thêm tham số `shortcuts`, lớp `Revert` (nhớ cả vị trí con trỏ sau lần thay), biến `pendingRevert` (xoá ở đầu `onCharacter`, `onEnter`, `onSuggestionPicked`, trong `commitAsShown`, `resetForNewField`, `updateConfig` và khi đổi `vietnameseEnabled`, `flags`), `commitWord` mới và `revertReplacement`.

```kotlin
package vn.projectb.keyboard.input

import vn.projectb.suggest.Language
import vn.projectb.suggest.ShortcutExpander
import vn.projectb.suggest.Suggester
import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.VietnameseEngine

/** Những gì được bật ở ô nhập hiện tại: đã gộp cài đặt, chính sách ô nhập và trạng thái khoá máy. */
data class SuggestionFlags(
    val suggestions: Boolean = false,
    val autocorrect: Boolean = false,
    val shortcuts: Boolean = false,
    val learning: Boolean = false,
) {
    val any: Boolean get() = suggestions || autocorrect || shortcuts || learning
}

fun interface SuggestionListener {
    fun onSuggestions(suggestions: List<Suggestion>)
}

class InputController(
    private val engine: VietnameseEngine,
    private val editor: EditorPort,
    private val suggester: Suggester = Suggester(),
    private val shortcuts: ShortcutExpander = ShortcutExpander(emptyMap()),
) {
    /** Lần thay chữ khi chốt (gõ tắt, tự sửa) còn hoàn tác được bằng một lần xoá lùi. */
    private data class Revert(
        val original: String,
        val replacement: String,
        val separator: String,
        val learnOriginal: Boolean,
        /** Vị trí con trỏ ngay sau lần thay, null nếu không biết. */
        val position: Int?,
    ) {
        val written: String get() = replacement + separator
    }

    /** Phần đầu đã ghi của một từ có dấu nháy (`don'` trong don't) và từ đứng trước nó. */
    private data class Joined(val prefix: String, val previous: String?)

    var vietnameseEnabled: Boolean = true
        set(value) {
            if (field == value) return
            commitPending()
            field = value
            // Giữ dấu cách tự thêm: đổi ngôn ngữ ngay sau khi chọn gợi ý rồi gõ dấu cách không được ra hai dấu cách.
            dropPendingEdits()
            refreshSuggestions()
        }

    var fieldAllowsVietnamese: Boolean = true

    var flags: SuggestionFlags = SuggestionFlags()
        set(value) {
            if (field == value) return
            field = value
            dropPendingEdits()
            refreshSuggestions()
        }

    var suggestionListener: SuggestionListener? = null

    /** Lỗi khi tính gợi ý chỉ làm mất gợi ý của lần đó, không được làm hỏng chữ đang gõ. */
    var onSuggestionError: (RuntimeException) -> Unit = {}

    val isVietnameseActive: Boolean get() = vietnameseEnabled && fieldAllowsVietnamese

    val isComposing: Boolean get() = engine.composing.isNotEmpty() || plain.isNotEmpty()

    // Từ đang soạn khi không gõ tiếng Việt: chữ giữ nguyên như phím bấm, soạn chỉ để có gợi ý và tự sửa.
    private val plain = StringBuilder()

    /** Từ vừa chốt bằng dấu cách: ngữ cảnh để gợi ý và đoán từ tiếp theo. Null khi không chắc từ trước là gì. */
    private var previousWord: String? = null

    private var pendingRevert: Revert? = null

    private var joined: Joined? = null

    /** Dấu cách vừa tự thêm sau khi chọn gợi ý: dấu cách hay dấu câu gõ ngay sau đó phải tính tới nó. */
    private var phantomSpace = false

    private val composingText: String get() = if (plain.isNotEmpty()) plain.toString() else engine.composing

    private val language: Language get() = if (isVietnameseActive) Language.VI else Language.EN

    fun onCharacter(text: String) {
        pendingRevert = null
        val afterPick = phantomSpace
        phantomSpace = false
        val c = text.singleOrNull()
        when {
            c != null && isVietnameseActive && engine.accepts(c) -> {
                editor.setComposing(engine.type(c))
                refreshSuggestions()
            }
            c != null && composesPlain(c) -> {
                plain.append(c)
                editor.setComposing(plain.toString())
                refreshSuggestions()
            }
            // Gợi ý đã kèm dấu cách: dấu cách thứ hai là thừa, và giữ nguyên đoán từ tiếp theo.
            c == ' ' && afterPick -> Unit
            c != null && (c in SEPARATORS || c in CLOSERS) && afterPick -> punctuateAfterPick(text)
            c != null && (c == ' ' || c in SEPARATORS) -> commitWord(text)
            else -> {
                val prefix = joined?.prefix.orEmpty()
                val prev = joined?.previous ?: previousWord
                val word = commitPendingWord()
                editor.commit(text)
                // Bộ gõ tiếng Việt không nhận dấu nháy nên don't bị cắt làm hai: nhớ phần trước để học cả từ, không học mẩu "t".
                joined = if (word != null && c != null && c in APOSTROPHES) Joined(prefix + word + text, prev) else null
                previousWord = null
                refreshSuggestions()
            }
        }
    }

    fun onBackspace() {
        phantomSpace = false
        if (revertReplacement()) {
            refreshSuggestions()
            return
        }
        if (!isComposing) {
            editor.deleteBackward()
            previousWord = null
            joined = null
            refreshSuggestions()
            return
        }
        val rest = if (plain.isNotEmpty()) {
            plain.setLength(plain.length - 1)
            plain.toString()
        } else {
            engine.backspace()
        }
        editor.setComposing(rest)
        if (rest.isEmpty()) {
            editor.finishComposing()
            endWord()
        }
        refreshSuggestions()
    }

    fun onEnter() {
        pendingRevert = null
        // Dấu cách tự thêm sau gợi ý thành dấu cách thừa ở cuối dòng (hoặc cuối tin nhắn vừa gửi).
        if (phantomSpace && isSpace(editor.textBeforeCursor(1)?.lastOrNull())) editor.replaceBeforeCursor(1, "")
        phantomSpace = false
        commitPending()
        editor.performEnter()
        previousWord = null
        joined = null
        refreshSuggestions()
    }

    /** Chọn gợi ý: thay từ đang soạn (nếu có) bằng gợi ý, thêm dấu cách rồi đoán từ tiếp theo. */
    fun onSuggestionPicked(suggestion: Suggestion) {
        pendingRevert = null
        val prefix = joined?.prefix.orEmpty()
        val prev = joined?.previous ?: previousWord
        if (isComposing) {
            editor.setComposing(suggestion.text)
            editor.finishComposing()
            endWord()
        } else {
            editor.commit(suggestion.text)
            joined = null
        }
        editor.commit(" ")
        phantomSpace = true
        val word = prefix + suggestion.text
        learn(prev, word)
        // Chọn chip chữ đang gõ là muốn giữ đúng chữ đó: thêm vào từ cá nhân để lần sau không bị tự sửa.
        if (suggestion.kind == SuggestionKind.TYPED && flags.learning) {
            learnable(word)?.let { guarded(Unit) { suggester.user.addPersonal(it) } }
        }
        previousWord = learnable(word) ?: word
        refreshSuggestions()
    }

    /** Chốt từ đang soạn. Chữ chốt có thể khác chữ đang hiện (two hiện tươ, chốt thành two). */
    fun commitPending() {
        commitPendingWord()
    }

    /**
     * Chốt từ đang soạn nguyên chữ đang hiện, không sửa ô nhập. Dùng khi người dùng/app đã dời con trỏ:
     * lúc đó setComposing sẽ kéo con trỏ về từ cũ, hoặc chèn lại chữ vào ô nhập app vừa xoá.
     */
    fun commitAsShown() {
        if (isComposing) editor.finishComposing()
        forgetWordState()
        refreshSuggestions()
    }

    /** Sang ô nhập mới: bỏ trạng thái của từ cũ mà không đụng tới ô nhập. */
    fun resetForNewField() {
        forgetWordState()
        refreshSuggestions()
    }

    fun updateConfig(config: EngineConfig) {
        if (engine.config == config) return
        // Chốt từ cũ nguyên trạng: dựng lại từ đang soạn bằng kiểu gõ khác sẽ ra chữ sai (phím Telex thành VNI).
        commitPending()
        engine.config = config
        forgetWordState()
        refreshSuggestions()
    }

    /** Tính lại gợi ý cho trạng thái hiện tại và báo cho thanh gợi ý (cả khi từ điển vừa nạp xong). */
    fun refreshSuggestions() {
        val listener = suggestionListener ?: return
        val suggestions = if (!flags.suggestions) {
            emptyList()
        } else {
            guarded(emptyList()) {
                val includeEnglish = isVietnameseActive && engine.looksForeign
                val composing = if (isComposing) composingText else ""
                withTypedAsCommitted(suggester.suggest(previousWord, composing, language, includeEnglish))
            }
        }
        listener.onSuggestions(suggestions)
    }

    // Chip chữ đang gõ phải là chữ dấu cách sẽ chốt (two hiện tươ nhưng chốt two), không phải chữ đang hiện.
    private fun withTypedAsCommitted(suggestions: List<Suggestion>): List<Suggestion> {
        if (!isComposing) return suggestions
        val committed = if (plain.isNotEmpty()) plain.toString() else engine.finalWord
        if (committed == composingText) return suggestions
        return suggestions.map { if (it.kind == SuggestionKind.TYPED) it.copy(text = committed) else it }.distinctBy { it.text }
    }

    /** Chốt từ bằng dấu cách hoặc dấu câu: chỗ duy nhất áp gõ tắt, tự sửa và học từ. */
    private fun commitWord(separator: String) {
        if (!isComposing) {
            editor.commit(separator)
            previousWord = null
            joined = null
            refreshSuggestions()
            return
        }
        val join = joined
        val prev = join?.previous ?: previousWord
        val shown = composingText
        // Đọc phím thô và kiểu gõ trước khi chốt: chốt xong bộ gõ đã reset.
        val method = if (plain.isEmpty()) engine.config.method else null
        val raw = if (plain.isNotEmpty()) plain.toString() else engine.rawKeys
        val final = takeFinalWord()
        // Mẩu sau dấu nháy (t trong don't) không phải một từ đứng riêng.
        val transform = join == null
        // Chữ tắt là tiếng Việt: bung ra khi đang gõ tiếng Anh sẽ biến dc, vs trong câu tiếng Anh thành được, với.
        val expansion = if (transform && flags.shortcuts && isVietnameseActive) {
            guarded(null) { shortcuts.expand(final, raw, method) }
        } else {
            null
        }
        val correction = if (transform && expansion == null && flags.autocorrect) {
            guarded(null) { suggester.autocorrect(prev, final, language) }
        } else {
            null
        }
        val word = expansion ?: correction ?: final
        if (word != shown) editor.setComposing(word)
        editor.finishComposing()
        editor.commit(separator)
        if (word != final) {
            pendingRevert = Revert(final, word, separator, learnOriginal = correction != null, position = editor.cursorPosition())
        }
        val whole = join?.prefix.orEmpty() + word
        learn(prev, whole)
        previousWord = if (separator == " ") learnable(whole.substringAfterLast(' ')) else null
        refreshSuggestions()
    }

    /** Dấu câu ngay sau khi chọn gợi ý: đặt dấu câu vào trước dấu cách tự thêm (không. chứ không phải không .). */
    private fun punctuateAfterPick(punctuation: String) {
        // App có thể đã sửa ô nhập từ lúc chọn gợi ý: chỉ dời khi ngay trước con trỏ đúng là dấu cách đó.
        if (!isSpace(editor.textBeforeCursor(1)?.lastOrNull())) {
            commitWord(punctuation)
            return
        }
        editor.replaceBeforeCursor(1, "$punctuation ")
        // Dấu cách mới cũng tự thêm: gõ tiếp dấu câu (?!) hay dấu cách vẫn không tách rời.
        phantomSpace = true
        previousWord = null
        joined = null
        refreshSuggestions()
    }

    // App web (Chrome) hay đổi dấu cách cuối thành NBSP để nó không bị gộp.
    private fun isSpace(c: Char?): Boolean = c == ' ' || c == '\u00A0'

    /** Xoá lùi ngay sau lần thay chữ: trả lại chữ gốc, bỏ cả dấu cách/dấu câu. Trả về true nếu đã hoàn tác. */
    private fun revertReplacement(): Boolean {
        val revert = pendingRevert ?: return false
        pendingRevert = null
        // App có thể đã sửa ô nhập từ lúc đó: chỉ hoàn tác khi chữ trước con trỏ đúng là chữ đã ghi (đọc không được cũng thôi).
        if (editor.textBeforeCursor(revert.written.length) != revert.written) return false
        // Chỉ hoàn tác ở đúng chỗ vừa thay: chữ giống hệt ở chỗ khác (chạm sang một "không " khác) không phải chữ vừa thay,
        // còn không biết vị trí thì có thể đang có vùng chọn (xoá lùi phải xoá vùng chọn chứ không hoàn tác).
        // Lần chạm ô nhập chưa kịp báo về thì vẫn lọt qua được: chấp nhận, vì chữ trước con trỏ vẫn phải khớp.
        val now = editor.cursorPosition() ?: return false
        if (now != revert.position) return false
        // replaceBeforeCursor ghi phần xoá qua CursorTracker.onDeleteBackward, vốn coi như không còn vùng soạn.
        editor.finishComposing()
        editor.replaceBeforeCursor(revert.written.length, revert.original)
        if (revert.learnOriginal && flags.learning) guarded(Unit) { suggester.user.addPersonal(revert.original) }
        previousWord = null
        return true
    }

    private fun commitPendingWord(): String? {
        if (!isComposing) return null
        val shown = composingText
        val final = takeFinalWord()
        // Thay qua vùng soạn chứ không commit thẳng để CursorTracker ghi nhận đúng thao tác ô nhập sẽ báo lại.
        if (final != shown) editor.setComposing(final)
        editor.finishComposing()
        return final
    }

    /** Lấy chữ chốt của từ đang soạn và bỏ trạng thái soạn, chưa ghi gì vào ô nhập. */
    private fun takeFinalWord(): String {
        val final = if (plain.isNotEmpty()) plain.toString() else engine.finishWord()
        endWord()
        return final
    }

    private fun endWord() {
        engine.reset()
        plain.clear()
        joined = null
    }

    /** Những thao tác chỉ còn ý nghĩa ngay sau lần gõ vừa rồi: hoàn tác, phần đầu của từ có dấu nháy. */
    private fun dropPendingEdits() {
        pendingRevert = null
        joined = null
    }

    private fun forgetWordState() {
        endWord()
        dropPendingEdits()
        phantomSpace = false
        previousWord = null
    }

    private fun composesPlain(c: Char): Boolean =
        !isVietnameseActive && flags.any && (c.isLetter() || (c in APOSTROPHES && plain.isNotEmpty()))

    private fun learn(prev: String?, word: String) {
        if (!flags.learning) return
        val learned = learnable(word) ?: return
        guarded(Unit) { suggester.user.record(prev, learned) }
    }

    /**
     * Dạng để học của [word], hoặc null nếu không học được. Cụm từ của gõ tắt (như thế nào) có dấu cách nên tự bị bỏ
     * qua: chỉ học từ đơn. Dấu nháy đầu, cuối (students') là dấu câu chứ không thuộc từ.
     */
    private fun learnable(word: String): String? {
        val trimmed = word.trim { it in APOSTROPHES }
        return trimmed.takeIf { it.isNotEmpty() && it.all { c -> c.isLetter() || c in APOSTROPHES } }
    }

    private fun <T> guarded(fallback: T, block: () -> T): T = try {
        block()
    } catch (e: RuntimeException) {
        onSuggestionError(e)
        fallback
    }

    private companion object {
        const val SEPARATORS = ".,!?;:"

        // Dấu đóng ngoặc, đóng nháy: gõ ngay sau gợi ý thì dính vào từ như dấu câu. Dấu mở thì giữ dấu cách trước nó.
        const val CLOSERS = ")]}\u201D\u2019\u00BB"

        // Dấu nháy thẳng, dấu nháy cong (don’t) và dấu nháy dạng chữ (ʼ): đều nằm trong từ.
        const val APOSTROPHES = "'’ʼ"
    }
}
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS (17 test mới trong `InputControllerReplaceTest`; `InputControllerSuggestionTest`, `InputControllerTest` vẫn PASS).

- [ ] **Step 5: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/InputController.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/InputControllerReplaceTest.kt && git commit -m "feat(keyboard): gõ tắt và tự sửa khi chốt từ, xoá lùi ngay sau đó để hoàn tác" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 18: Mở lại từ đã chốt để soạn tiếp

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/InputController.kt` (thay toàn bộ)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/EditorPort.kt` (thay toàn bộ)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt` (`ImeEditor`)
- Modify: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FakeEditor.kt` (thay toàn bộ)
- Modify: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FakeEditorTest.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/CursorTracker.kt` (bỏ `onSetComposingRegion`)
- Modify: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/CursorTrackerTest.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/InputControllerReopenTest.kt`

**Phụ thuộc:** Task 2, 15, 17.

Hành vi (chỉ khi đang gõ tiếng Việt, không có từ đang soạn và biết chắc vị trí con trỏ):
- (a) Gõ chữ cái khi ngay trước con trỏ là một từ: từ đó thành vùng soạn và chữ cái gõ vào tiếp từ đó (`viêt` + `j` → `việt`).
- (b) Xoá lùi khi ngay trước con trỏ là dấu cách sau một từ: xoá dấu cách và từ đó thành vùng soạn (`chao␣` ⌫ `f` → `chào`).
- Không mở lại khi: ngay sau con trỏ là chữ cái, chữ số, dấu nháy hay dấu rời (đang ở giữa từ, cùng luật với ranh giới phía trước: `tam|003` + `s` ra `tams003`); từ dài quá 20 chữ cái; từ dính liền số, dấu nháy (`'`, `’`, `ʼ`: `don’t␣` ⌫ không mở lại mẩu `t`) hay dấu rời (chữ NFD) nên không biết từ bắt đầu ở đâu; gõ lại phím của từ không ra đúng từ đó (`thuở`, xem Task 2); không biết vị trí con trỏ (có thể đang có vùng chọn); không đọc được chữ trước hay sau con trỏ (`null` là không biết, nên coi như có thể đang ở giữa từ); ô nhập không nhận `recomposeBeforeCursor` (soạn tiếp sẽ chèn chữ mới cạnh từ cũ thành `viêtviệt`). Khi đó mọi thứ như M1.
- Ranh giới từ xét theo code point: chữ cái ngoài BMP (cặp surrogate) là chữ cái, không phải ranh giới. NBSP (U+00A0) cuối chữ tính như dấu cách (Chrome hay đổi dấu cách cuối thành NBSP).
- Soạn lại theo con trỏ **thật**: vị trí của `CursorTracker` có thể cũ (lần chạm chưa kịp báo về), còn chữ đọc bằng `textBeforeCursor` luôn ở con trỏ thật. Đặt vùng soạn bằng `setComposingRegion(vị trí tracker)` sẽ sai chỗ (`viet nam la␣`, chạm sau `viet`, gõ `j` trước khi bản báo tới → `viet namvietj`), nên `EditorPort` bỏ `setComposingRegion` và có `recomposeBeforeCursor(length, text)`: xoá `length` ký tự trước con trỏ thật rồi đặt vùng soạn `text`, trong một batch edit.
- Từ mở lại mà chốt y nguyên thì không học lại (đã học khi chốt lần đầu: `xin teh␣` ⌫ `.` chỉ đếm `teh` một lần, chọn gợi ý → ⌫ → `.` cũng vậy) và không bung gõ tắt, không tự sửa (`ko␣` ⌫ `␣` ⌫ `␣` vẫn là `ko␣` sau khi đã hoàn tác). Từ đổi đi thì học từ mới; từ cũ không bị trừ vì `UserStore` không có thao tác giảm đếm.
- Mỗi chữ cái đầu từ và mỗi lần xoá lùi trên chữ đã chốt đọc qua IPC tối đa hai lần: đọc chữ trước con trỏ trước, không khớp thì thôi; xoá lùi dùng chung lần đọc đó cho hoàn tác, mở lại và `deleteBackward(before)`.
- Không mở lại được (vị trí không rõ, đang ở giữa từ, ô nhập không nhận, từ không gõ lại được) mà chữ cái gõ vào vẫn dính liền chữ cái, số, dấu nháy ngay trước con trỏ: từ mới chỉ là mảnh của một từ dài hơn, chốt nguyên văn, không bung gõ tắt, không tự sửa, không học. Chế độ tiếng Anh (không mở lại) cũng vậy: `un␣` ⌫ `teh␣` ra `unteh␣` chứ không phải `unthe␣`, `hello␣` ⌫ `s␣` không học `s`.
- `recomposeBeforeCursor` trả false thì có thể ô nhập đã xoá một phần: xoá lùi dấu cách chỉ xoá tiếp khi đọc lại thấy chữ còn nguyên, không thì để yên.
- Chọn gợi ý mà ngay sau con trỏ đã là dấu cách (hay NBSP), như khi chạm vào giữa câu rồi sửa một từ: không chèn thêm dấu cách mà đi qua dấu cách đó (`EditorPort.deleteAfterCursor(1)` rồi ghi dấu cách, tính theo con trỏ thật), và đó là dấu cách tự thêm của Task 16.
- Soạn lại bằng cách xoá rồi ghi lại nên mất định dạng app gắn trên từ (link, nhắc tên, gạch chân chính tả): chấp nhận.
- Hoàn tác (Task 17) được xét trước mở lại.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.keyboard.input

import vn.projectb.suggest.InMemoryUserStore
import vn.projectb.suggest.ShortcutExpander
import vn.projectb.suggest.Suggester
import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
import vn.projectb.vietnamese.VietnameseEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InputControllerReopenTest {
    private val user = InMemoryUserStore()

    private fun controllerFor(editor: FakeEditor, flags: SuggestionFlags = SuggestionFlags()) =
        InputController(VietnameseEngine(), editor, Suggester(user), ShortcutExpander()).apply { this.flags = flags }

    private fun InputController.typeAll(text: String) = text.forEach { onCharacter(it.toString()) }

    @Test
    fun backspaceOverSpaceReopensWord() {
        val editor = FakeEditor(positionKnown = true)
        val controller = controllerFor(editor, SuggestionFlags(learning = true))
        controller.typeAll("xin chao ")
        controller.onBackspace()
        assertEquals("xin chao", editor.text)
        assertEquals("chao", editor.composing)
        controller.typeAll("f ")
        assertEquals("xin chào ", editor.text)
        // Từ mở lại vẫn biết từ đứng trước nó.
        assertEquals(1, user.bigramCount("xin", "chào"))
        // Từ cũ không bị trừ: UserStore không có thao tác giảm đếm.
        assertEquals(1, user.unigramCount("chao"))
    }

    @Test
    fun pickBeforeExistingSpaceDoesNotAddAnother() {
        val editor = FakeEditor(positionKnown = true)
        val controller = controllerFor(editor, SuggestionFlags(suggestions = true))
        controller.typeAll("xin chao ban ")
        // Chạm ngay sau "chao" nhưng onUpdateSelection chưa tới.
        editor.moveCursorUnreported(8)
        controller.onCharacter("f")
        assertEquals("chào", editor.composing)
        controller.onSuggestionPicked(Suggestion("chào", SuggestionKind.TYPED, 1.0))
        assertEquals("xin chào ban ", editor.text)
        // Con trỏ đã qua dấu cách có sẵn, và dấu cách đó là dấu cách tự thêm.
        controller.onCharacter(",")
        assertEquals("xin chào, ban ", editor.text)
    }

    @Test
    fun fragmentGluedToPreviousWordIsCommittedAsTyped() {
        val editor = FakeEditor(positionKnown = true)
        val suggester = Suggester(user).apply { english = dict(mapOf("the" to 90_000L, "hello" to 3_000L)) }
        val controller = InputController(VietnameseEngine(), editor, suggester, ShortcutExpander()).apply {
            flags = SuggestionFlags(autocorrect = true, learning = true)
            vietnameseEnabled = false
        }
        controller.typeAll("un ")
        controller.onBackspace()
        controller.typeAll("teh ")
        assertEquals("unteh ", editor.text)
        assertFalse(user.isKnown("teh"))
        assertEquals(0, user.unigramCount("teh"))

        controller.typeAll("hello ")
        controller.onBackspace()
        controller.typeAll("s ")
        assertEquals("unteh hellos ", editor.text)
        assertEquals(0, user.unigramCount("s"))
    }

    @Test
    fun fragmentInVietnameseModeWhenWordCannotBeReopened() {
        val editor = FakeEditor("a", positionKnown = false)
        val controller = controllerFor(editor, SuggestionFlags(autocorrect = true, shortcuts = true, learning = true))
        controller.typeAll("ko ")
        assertEquals("ako ", editor.text)
        assertEquals(0, user.unigramCount("ko"))
    }

    @Test
    fun recomposeThatStopsHalfwayDeletesNothingMore() {
        val editor = FakeEditor("xin chao ", positionKnown = true).apply { recomposeStopsAfterDelete = true }
        controllerFor(editor).onBackspace()
        // Ô nhập đã xoá "chao " mà không soạn lại được: không xoá thêm dấu cách trước đó.
        assertEquals("xin ", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun refusedReopenTypesFragmentWithoutLearning() {
        val editor = FakeEditor("viêt", positionKnown = true).apply { acceptsRecompose = false }
        val controller = controllerFor(editor, SuggestionFlags(learning = true, shortcuts = true))
        controller.typeAll("j ")
        assertEquals("viêtj ", editor.text)
        assertEquals(0, user.unigramCount("j"))
    }

    @Test
    fun reopenedWordCommittedUnchangedIsLearnedOnce() {
        val editor = FakeEditor(positionKnown = true)
        val controller = controllerFor(editor, SuggestionFlags(learning = true))
        controller.typeAll("xin teh ")
        controller.onBackspace()
        controller.typeAll(".")
        assertEquals("xin teh.", editor.text)
        assertEquals(1, user.unigramCount("teh"))
        assertEquals(1, user.bigramCount("xin", "teh"))
        assertFalse(user.isKnown("teh"))
    }

    @Test
    fun pickThenBackspaceThenPunctuationLearnsOnce() {
        val editor = FakeEditor(positionKnown = true)
        val controller = controllerFor(editor, SuggestionFlags(suggestions = true, learning = true))
        controller.typeAll("xin khong")
        controller.onSuggestionPicked(Suggestion("không", SuggestionKind.COMPLETION, 1.0))
        controller.onBackspace()
        assertEquals("không", editor.composing)
        controller.typeAll(".")
        assertEquals("xin không.", editor.text)
        assertEquals(1, user.unigramCount("không"))
        assertEquals(1, user.bigramCount("xin", "không"))
    }

    @Test
    fun reopenFollowsRealCursorWhenTapIsNotReportedYet() {
        val editor = FakeEditor(positionKnown = true)
        val controller = controllerFor(editor)
        controller.typeAll("vieet nam la ")
        // Chạm ngay sau "viêt" nhưng onUpdateSelection chưa tới: bàn phím vẫn tin con trỏ ở cuối.
        editor.moveCursorUnreported(4)
        controller.typeAll("j")
        assertEquals("việt nam la ", editor.text)
        assertEquals("việt", editor.composing)
    }

    @Test
    fun curlyApostropheIsInsideWord() {
        for (apostrophe in listOf("’", "ʼ")) {
            val editor = FakeEditor("don${apostrophe}t ", positionKnown = true)
            val controller = controllerFor(editor)
            controller.onBackspace()
            assertEquals("don${apostrophe}t", editor.text)
            assertEquals("", editor.composing)
            controller.typeAll("s")
            assertEquals("don${apostrophe}ts", editor.text)
            assertEquals("s", editor.composing)
        }
    }

    @Test
    fun noReopenWhenDigitApostropheOrMarkFollowsCursor() {
        for (after in listOf("003", "'s", "’s", "́")) {
            val editor = FakeEditor("tam$after", positionKnown = true).apply { moveCursor(3) }
            controllerFor(editor).typeAll("s")
            assertEquals("tams$after", editor.text)
            assertEquals("s", editor.composing)
        }
    }

    @Test
    fun surrogatePairsCountAsOneCharacterAtWordBoundaries() {
        // U+1D400 là chữ cái ngoài BMP (một cặp surrogate): "an" chỉ là mẩu cuối của một từ dài hơn.
        val letter = "𝐀"
        val before = FakeEditor("${letter}an", positionKnown = true)
        controllerFor(before).typeAll("s")
        assertEquals("${letter}ans", before.text)
        assertEquals("s", before.composing)
        val after = FakeEditor("an$letter", positionKnown = true).apply { moveCursor(2) }
        controllerFor(after).typeAll("s")
        assertEquals("ans$letter", after.text)
        assertEquals("s", after.composing)
    }

    @Test
    fun trailingNoBreakSpaceReopensLikeSpace() {
        val editor = FakeEditor("xin chao ", positionKnown = true)
        val controller = controllerFor(editor, SuggestionFlags(learning = true))
        controller.onBackspace()
        assertEquals("xin chao", editor.text)
        assertEquals("chao", editor.composing)
        controller.typeAll("f ")
        assertEquals(1, user.bigramCount("xin", "chào"))
    }

    @Test
    fun revertedShortcutStaysRevertedWhenRecommitted() {
        val editor = FakeEditor(positionKnown = true)
        val controller = controllerFor(editor, SuggestionFlags(shortcuts = true))
        controller.typeAll("ko ")
        controller.onBackspace()
        controller.typeAll(" ")
        controller.onBackspace()
        controller.typeAll(" ")
        assertEquals("ko ", editor.text)
        // Gõ lại từ đó ở chỗ khác thì vẫn bung như thường.
        controller.typeAll("ko ")
        assertEquals("ko không ", editor.text)
    }

    @Test
    fun firstLetterReadsAtMostTwice() {
        val editor = FakeEditor("xin ", positionKnown = true)
        val controller = controllerFor(editor)
        controller.typeAll("c")
        assertTrue(editor.reads <= 1, "đọc ${editor.reads} lần khi trước con trỏ không phải chữ cái")
        controller.typeAll("hao 1")
        editor.moveCursor(8)
        editor.reads = 0
        controller.typeAll("f")
        assertEquals("xin chào 1", editor.text)
        assertTrue(editor.reads <= 2, "đọc ${editor.reads} lần")
    }

    @Test
    fun committedTextBackspaceReadsAtMostTwice() {
        for (initial in listOf("xin chao", "xin chao ", "thuở ", "a1 ", "")) {
            val editor = FakeEditor(initial, positionKnown = true)
            controllerFor(editor).onBackspace()
            assertTrue(editor.reads <= 2, "'$initial': đọc ${editor.reads} lần")
        }
        val editor = FakeEditor(positionKnown = true)
        val controller = controllerFor(editor, SuggestionFlags(shortcuts = true))
        controller.typeAll("ko ")
        editor.commit("x")
        editor.reads = 0
        controller.onBackspace()
        assertTrue(editor.reads <= 2, "hoàn tác không khớp: đọc ${editor.reads} lần")
    }

    @Test
    fun letterRightAfterWordContinuesIt() {
        val editor = FakeEditor("viêt", positionKnown = true)
        controllerFor(editor).typeAll("j")
        assertEquals("việt", editor.text)
        assertEquals("việt", editor.composing)
    }

    @Test
    fun noReopenInsideWord() {
        val editor = FakeEditor("viêt nam", positionKnown = true).apply { moveCursor(2) }
        controllerFor(editor).typeAll("a")
        assertEquals("viaêt nam", editor.text)
        assertEquals("a", editor.composing)
    }

    @Test
    fun noReopenWhenCursorPositionUnknown() {
        val editor = FakeEditor("viêt", positionKnown = false)
        controllerFor(editor).typeAll("j")
        assertEquals("viêtj", editor.text)
    }

    @Test
    fun noReopenInEnglishMode() {
        val editor = FakeEditor("xin ", positionKnown = true)
        val controller = controllerFor(editor)
        controller.vietnameseEnabled = false
        controller.onBackspace()
        assertEquals("xin", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun wordThatDoesNotRecomposeOnlyLosesTheSpace() {
        val editor = FakeEditor("thuở ", positionKnown = true)
        controllerFor(editor).onBackspace()
        assertEquals("thuở", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun reopenedWordIsNotRawRestored() {
        val editor = FakeEditor("tươ ", positionKnown = true)
        val controller = controllerFor(editor)
        controller.onBackspace()
        assertEquals("tươ", editor.composing)
        controller.typeAll(" ")
        assertEquals("tươ ", editor.text)
    }

    @Test
    fun revertTakesPriorityOverReopen() {
        val editor = FakeEditor(positionKnown = true)
        val controller = controllerFor(editor, SuggestionFlags(shortcuts = true))
        controller.typeAll("ko ")
        controller.onBackspace()
        assertEquals("ko", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun longLetterRunIsNotReopened() {
        val editor = FakeEditor("a".repeat(25), positionKnown = true)
        controllerFor(editor).typeAll("s")
        assertEquals("a".repeat(25) + "s", editor.text)
        assertEquals("s", editor.composing)
    }

    @Test
    fun wordGluedToDigitIsNotReopened() {
        val editor = FakeEditor("a1b", positionKnown = true)
        controllerFor(editor).typeAll("s")
        assertEquals("a1bs", editor.text)
        assertEquals("s", editor.composing)
    }

    @Test
    fun noReopenWhenEditorRefusesRecompose() {
        val editor = FakeEditor("viêt", positionKnown = true).apply { acceptsRecompose = false }
        controllerFor(editor).typeAll("j")
        assertEquals("viêtj", editor.text)
        assertEquals("j", editor.composing)
    }

    @Test
    fun refusedRecomposeAfterSpaceIsPlainBackspace() {
        val editor = FakeEditor("chao ", positionKnown = true).apply { acceptsRecompose = false }
        controllerFor(editor).onBackspace()
        assertEquals("chao", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun failedReopenAfterSpaceForgetsPreviousWord() {
        val editor = FakeEditor(positionKnown = true)
        val controller = controllerFor(editor, SuggestionFlags(learning = true))
        controller.typeAll("chao ")
        editor.acceptsRecompose = false
        controller.onBackspace()
        controller.typeAll("a ")
        assertEquals("chaoa ", editor.text)
        assertEquals(0, user.bigramCount("chao", "a"))
    }

    @Test
    fun emojiBeforeWordDoesNotGlueToIt() {
        // ❤️ ☺️ ✌️ kết thúc bằng bộ chọn biến thể U+FE0F, 1️⃣ #️⃣ bằng dấu bao keycap U+20E3.
        for (emoji in listOf("❤️", "☺️", "✌️", "1️⃣", "#️⃣")) {
            val typed = FakeEditor(emoji, positionKnown = true)
            controllerFor(typed, SuggestionFlags(shortcuts = true, learning = true)).typeAll("ko ")
            assertEquals("${emoji}không ", typed.text, "sau $emoji")
            assertEquals(1, user.unigramCount("không"), "sau $emoji")
            user.clearLearned()

            val reopened = FakeEditor("${emoji}chao", positionKnown = true)
            controllerFor(reopened).typeAll("f")
            assertEquals("${emoji}chào", reopened.text, "sau $emoji")
            assertEquals("chào", reopened.composing, "sau $emoji")
        }
    }

    @Test
    fun variationSelectorOrEnclosingMarkAfterLetterStillGlues() {
        for (mark in listOf("︎", "⃝")) {
            val editor = FakeEditor("a$mark", positionKnown = true)
            controllerFor(editor, SuggestionFlags(shortcuts = true)).typeAll("ko ")
            assertEquals("a${mark}ko ", editor.text)
        }
    }

    @Test
    fun pickBeforePunctuationAddsNoSpace() {
        for (next in listOf(".", ",", "!", "?", ";", ":", ")", "]", "}", "”", "»", "…")) {
            val editor = FakeEditor("xin chao$next ban", positionKnown = true).apply { moveCursor(8) }
            val controller = controllerFor(editor, SuggestionFlags(suggestions = true))
            controller.typeAll("f")
            assertEquals("chào", editor.composing, "trước '$next'")
            controller.onSuggestionPicked(Suggestion("chào", SuggestionKind.TYPED, 1.0))
            assertEquals("xin chào$next ban", editor.text, "trước '$next'")
            // Không có dấu cách tự thêm nên dấu cách gõ sau đó không bị nuốt.
            controller.typeAll(" ")
            assertEquals("xin chào $next ban", editor.text, "trước '$next'")
        }
    }

    @Test
    fun pickBeforeLineBreakThenTypingStartsNewWord() {
        val editor = FakeEditor("xin chao\nban", positionKnown = true).apply { moveCursor(8) }
        val controller = controllerFor(editor, SuggestionFlags(suggestions = true))
        controller.typeAll("f")
        controller.onSuggestionPicked(Suggestion("chào", SuggestionKind.TYPED, 1.0))
        controller.typeAll("ban")
        assertEquals("xin chào ban\nban", editor.text)
        assertEquals("ban", editor.composing)
    }

    @Test
    fun pickBeforeLineBreakThenEnterLeavesNoTrailingSpace() {
        val editor = FakeEditor("xin chao\nban", positionKnown = true).apply { moveCursor(8) }
        val controller = controllerFor(editor, SuggestionFlags(suggestions = true))
        controller.typeAll("f")
        controller.onSuggestionPicked(Suggestion("chào", SuggestionKind.TYPED, 1.0))
        controller.onEnter()
        assertEquals("xin chào\nban", editor.text)
        assertEquals(1, editor.enterCount)
    }

    @Test
    fun pickBeforeStraightQuoteKeepsSpace() {
        // Dấu nháy thẳng có thể là nháy mở: giữ dấu cách như trước chữ thường.
        val editor = FakeEditor("noi chao\"", positionKnown = true).apply { moveCursor(8) }
        val controller = controllerFor(editor, SuggestionFlags(suggestions = true))
        controller.typeAll("f")
        controller.onSuggestionPicked(Suggestion("chào", SuggestionKind.TYPED, 1.0))
        assertEquals("noi chào \"", editor.text)
    }

    @Test
    fun ellipsisAfterPickGoesBeforeTheSpace() {
        val editor = FakeEditor(positionKnown = true)
        val controller = controllerFor(editor, SuggestionFlags(suggestions = true))
        controller.onSuggestionPicked(Suggestion("không", SuggestionKind.COMPLETION, 1.0))
        controller.typeAll("…")
        assertEquals("không… ", editor.text)
    }

    @Test
    fun steppingOverSpaceIsOneEdit() {
        val editor = FakeEditor("xin chao ban", positionKnown = true).apply { moveCursor(8) }
        val controller = controllerFor(editor, SuggestionFlags(suggestions = true))
        controller.typeAll("f")
        editor.visible.clear()
        controller.onSuggestionPicked(Suggestion("chào", SuggestionKind.TYPED, 1.0))
        assertEquals("xin chào ban", editor.text)
        assertTrue(editor.visible.none { "chàoban" in it }, "app thấy ${editor.visible}")
    }

    @Test
    fun letterAfterWordKeepsWordWhenRecomposeStopsHalfway() {
        val editor = FakeEditor("xin chao", positionKnown = true).apply { recomposeStopsAfterDelete = true }
        controllerFor(editor, SuggestionFlags(learning = true)).typeAll("f ")
        assertEquals("xin chaof ", editor.text)
        assertEquals(0, user.unigramCount("f"))
    }

    @Test
    fun noReopenWhenTextAfterCursorUnknown() {
        val editor = FakeEditor("viêt", positionKnown = true).apply { textAfterReadable = false }
        controllerFor(editor).typeAll("j")
        assertEquals("viêtj", editor.text)
        assertEquals("j", editor.composing)
    }

    // Mọi kiểu dấu nháy trong từ học như dấu nháy thẳng; chữ trong ô nhập giữ đúng kiểu người dùng gõ.
    @Test
    fun anyApostropheInsideWordIsLearnedAsStraight() {
        for (a in listOf("\u2019", "\u02BC", "\u2018", "\u201B", "\u00B4", "`")) {
            val store = InMemoryUserStore()
            val editor = FakeEditor(positionKnown = true)
            val controller = InputController(VietnameseEngine(), editor, Suggester(store), ShortcutExpander()).apply {
                flags = SuggestionFlags(learning = true)
            }
            controller.typeAll("don${a}t ")
            assertEquals("don${a}t ", editor.text, a)
            assertEquals(1, store.unigramCount("don't"), a)
            assertEquals(0, store.unigramCount("t"), a)
        }
    }

    // Dấu nháy đứng đầu là dấu mở ngoặc kép: chữ gõ sau nó là từ mới, vẫn bung gõ tắt và được học.
    @Test
    fun openingQuoteDoesNotGlueNextWord() {
        for (quote in listOf("\u2018", "'")) {
            val editor = FakeEditor(quote, positionKnown = true)
            controllerFor(editor, SuggestionFlags(shortcuts = true)).typeAll("ko ")
            assertEquals("${quote}không ", editor.text, quote)
        }
    }

    @Test
    fun commitWithReplacementIsOneEdit() {
        val editor = FakeEditor(positionKnown = true)
        val controller = controllerFor(editor, SuggestionFlags(shortcuts = true))
        controller.typeAll("ko")
        editor.visible.clear()
        controller.typeAll(" ")
        assertEquals(listOf("không "), editor.visible)
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'acceptsRecompose'` (`FakeEditor` có ở Step 3). Sau Step 3 mà chưa làm Step 4 thì FAIL ở các test mở lại (`backspaceOverSpaceReopensWord`, `letterRightAfterWordContinuesIt`, ...); các test không mở lại (ở giữa từ, không biết vị trí, không đọc được chữ, ô nhập không nhận, mở lại hỏng thì quên từ trước, hoàn tác được ưu tiên) đã PASS từ trước, đó là chủ ý: chúng giữ hành vi M1 và phải còn PASS sau khi sửa.

- [ ] **Step 3: `EditorPort`, `ImeEditor`, `FakeEditor`**

3a. `EditorPort.kt` (thay toàn bộ). `setComposingRegion` bị bỏ (cùng `CursorTracker.onSetComposingRegion`, xem 3e); thêm `deleteAfterCursor`, `recomposeBeforeCursor`.

```kotlin
package vn.projectb.keyboard.input

/** Phần của ô nhập mà bộ soạn từ cần. Tách khỏi `InputConnection` để test được trên JVM. */
interface EditorPort {
    fun setComposing(text: String)

    fun finishComposing()

    fun commit(text: String)

    /**
     * Xoá một cụm chữ (grapheme) trước con trỏ, hoặc vùng chọn nếu có.
     * [before]: chữ trước con trỏ người gọi vừa đọc (tối thiểu [DELETE_LOOKBACK] ký tự, ít hơn là đã tới đầu ô nhập),
     * để khỏi đọc lại qua IPC; null thì tự đọc.
     */
    fun deleteBackward(before: String? = null)

    /** Xoá [length] ký tự ngay sau con trỏ; con trỏ không đổi. Chỉ gọi khi không có vùng soạn. */
    fun deleteAfterCursor(length: Int)

    fun performEnter()

    /** Tối đa [n] ký tự ngay trước con trỏ; null khi không đọc được (mất kết nối, ô nhập trả lời không kịp). */
    fun textBeforeCursor(n: Int): String?

    /** Tối đa [n] ký tự ngay sau con trỏ; null khi không đọc được. Null là không biết, khác với rỗng là hết chữ. */
    fun textAfterCursor(n: Int): String?

    /** Vị trí con trỏ nếu bàn phím biết chắc (không có vùng chọn); null nếu chưa biết. */
    fun cursorPosition(): Int?

    /**
     * Thay [length] ký tự ngay trước con trỏ *thật* bằng vùng soạn [text], trong một lần sửa (mở lại từ đã chốt).
     * Tính theo con trỏ thật chứ không theo vị trí bàn phím đoán: lần chạm chưa kịp báo về sẽ làm vị trí đoán sai chỗ,
     * còn chữ người gọi vừa đọc thì luôn ở con trỏ thật. Chỉ gọi khi không có vùng soạn.
     * False khi không chắc đã soạn lại được; có thể ô nhập đã xoá mà chưa đặt vùng soạn, nên người gọi phải đọc lại
     * trước khi sửa tiếp.
     */
    fun recomposeBeforeCursor(length: Int, text: String): Boolean

    /**
     * Thay [length] ký tự ngay trước con trỏ bằng [text] (hoàn tác tự sửa, gõ tắt).
     * Chỉ gọi khi không có vùng soạn (gọi [finishComposing] trước): ô nhập thật commit vào chỗ vùng soạn
     * chứ không phải ở con trỏ, và `CursorTracker` cũng tính phần xoá như không còn vùng soạn.
     */
    fun replaceBeforeCursor(length: Int, text: String)

    /**
     * Chạy [block] như một lần sửa: ô nhập chỉ báo (và app chỉ thấy) trạng thái cuối, không thấy bước giữa.
     * Không đọc chữ quanh con trỏ trong [block]: có ô nhập (Chromium) trả chữ cũ khi đang gộp lệnh.
     */
    fun batchEdit(block: () -> Unit)

    companion object {
        // Đủ cho cụm emoji dài nhất hay gặp (gia đình nhiều người kèm màu da).
        const val DELETE_LOOKBACK = 64
    }
}
```

3b. Trong `inner class ImeEditor` của `ProjectBImeService.kt`: `deleteBackward` thành

```kotlin
        override fun deleteBackward(before: String?) {
            val ic = currentInputConnection ?: return
            // Ô TYPE_NULL (vd. terminal) chỉ hiểu phím thật.
            if ((currentInputEditorInfo?.inputType ?: InputType.TYPE_NULL) == InputType.TYPE_NULL) return deleteByKey()
            if (!ic.getSelectedText(0).isNullOrEmpty()) {
                ic.commitText("", 1)
                cursor.onCommit("")
                return
            }
            val text = before ?: ic.getTextBeforeCursor(EditorPort.DELETE_LOOKBACK, 0)?.toString() ?: return deleteByKey()
            val length = Graphemes.lastLength(text)
            if (length == 0) return deleteByKey()
            ic.deleteSurroundingText(length, 0)
            cursor.onDeleteBackward(length)
        }
```

thay `setComposingRegion` bằng hai hàm

```kotlin
        // Con trỏ và vùng soạn không đổi nên ô nhập không báo gì, tracker cũng không cần ghi.
        override fun deleteAfterCursor(length: Int) {
            currentInputConnection?.deleteSurroundingText(0, length)
        }

        // Xoá rồi soạn lại đúng chữ đó, tính từ con trỏ thật, thay cho setComposingRegion theo vị trí tracker đoán.
        // Tracker vẫn ghi vị trí dự đoán: thường là đúng, còn nếu có lần chạm chưa báo thì bản báo của lần chạm sẽ
        // bị coi là dời con trỏ từ bên ngoài và từ được chốt nguyên trạng, chữ trong ô nhập vẫn đúng.
        // Chữ được ghi lại nên mất định dạng app gắn trên từ đó (link, nhắc tên, gạch chân chính tả): chấp nhận được.
        override fun recomposeBeforeCursor(length: Int, text: String): Boolean {
            val ic = currentInputConnection ?: return false
            ic.beginBatchEdit()
            try {
                if (!ic.deleteSurroundingText(length, 0)) return false
                cursor.onDeleteBackward(length)
                if (!ic.setComposingText(text, 1)) return false
                cursor.onSetComposing(text)
                return true
            } finally {
                ic.endBatchEdit()
            }
        }
```

và bỏ hằng `GRAPHEME_LOOKBACK` (cùng comment của nó) khỏi `private companion object` của service.

3c. `FakeEditor.kt` (thay toàn bộ). `reads` đếm số lần đọc qua IPC mà `ImeEditor` thật sẽ làm, `moveCursorUnreported` giả lần chạm chưa kịp báo về, `recomposeStopsAfterDelete` giả ô nhập hỏng giữa chừng.

```kotlin
package vn.projectb.keyboard.input

/**
 * Mô phỏng ô nhập có con trỏ và vùng soạn như `InputConnection` thật: `commit`/`setComposing` thay vùng soạn nếu có,
 * không thì chèn ở con trỏ. [positionKnown] = false giống lúc CursorTracker chưa biết vị trí con trỏ.
 */
internal class FakeEditor(initial: String = "", var positionKnown: Boolean = false) : EditorPort {
    private val buffer = StringBuilder(initial)
    private var cursor = initial.length
    private var composeStart = -1
    private var composeEnd = -1

    // Độ lệch giữa vị trí bàn phím tin là con trỏ và con trỏ thật: lần chạm chưa kịp báo qua onUpdateSelection.
    private var unreportedShift = 0

    var enterCount = 0
        private set

    /** Số lần đọc qua IPC mà `ImeEditor` thật sẽ làm (đọc chữ quanh con trỏ, đọc vùng chọn khi xoá lùi). */
    var reads = 0

    /** False giống ô nhập không nhận `recomposeBeforeCursor` (mất kết nối trước khi sửa gì). */
    var acceptsRecompose = true

    /** True giống ô nhập đã xoá chữ nhưng không đặt được vùng soạn (mất kết nối giữa chừng). */
    var recomposeStopsAfterDelete = false

    /** False giống `getTextBeforeCursor`/`getTextAfterCursor` trả null (ô nhập trả lời không kịp). */
    var textBeforeReadable = true
    var textAfterReadable = true

    /** Các trạng thái app thấy được: sau mỗi thao tác sửa nằm ngoài [batchEdit], và một lần khi [batchEdit] kết thúc. */
    val visible = mutableListOf<String>()

    private var batchDepth = 0

    val text: String get() = buffer.toString()

    val composing: String get() = if (composeStart < 0) "" else buffer.substring(composeStart, composeEnd)

    /** Phần chữ nằm ngoài vùng soạn. */
    val committed: String get() = if (composeStart < 0) text else buffer.removeRange(composeStart, composeEnd).toString()

    /** Người dùng chạm vào chỗ khác trong ô nhập. */
    fun moveCursor(position: Int) {
        cursor = position
        composeStart = -1
        composeEnd = -1
        unreportedShift = 0
    }

    /** Như [moveCursor] nhưng ô nhập chưa kịp báo về: bàn phím vẫn tin con trỏ ở chỗ cũ. */
    fun moveCursorUnreported(position: Int) {
        val believed = cursor + unreportedShift
        moveCursor(position)
        unreportedShift = believed - position
    }

    override fun setComposing(text: String) {
        val start = replaceComposing(text)
        if (text.isEmpty()) {
            composeStart = -1
            composeEnd = -1
        } else {
            composeStart = start
            composeEnd = start + text.length
        }
        publish()
    }

    override fun finishComposing() {
        composeStart = -1
        composeEnd = -1
    }

    override fun commit(text: String) {
        replaceComposing(text)
        composeStart = -1
        composeEnd = -1
        publish()
    }

    // Như ImeEditor: luôn hỏi vùng chọn, còn chữ trước con trỏ thì chỉ đọc khi người gọi không đưa sẵn.
    override fun deleteBackward(before: String?) {
        reads += if (before == null) 2 else 1
        if (cursor == 0) return
        buffer.deleteCharAt(cursor - 1)
        cursor--
        publish()
    }

    override fun deleteAfterCursor(length: Int) {
        check(composeStart < 0) { "deleteAfterCursor khi còn vùng soạn '$composing'" }
        buffer.delete(cursor, minOf(buffer.length, cursor + length))
        publish()
    }

    override fun performEnter() {
        enterCount++
    }

    override fun textBeforeCursor(n: Int): String? {
        reads++
        return if (textBeforeReadable) buffer.substring(maxOf(0, cursor - n), cursor) else null
    }

    override fun textAfterCursor(n: Int): String? {
        reads++
        return if (textAfterReadable) buffer.substring(cursor, minOf(buffer.length, cursor + n)) else null
    }

    override fun cursorPosition(): Int? = if (positionKnown) cursor + unreportedShift else null

    override fun recomposeBeforeCursor(length: Int, text: String): Boolean {
        check(composeStart < 0) { "recomposeBeforeCursor khi còn vùng soạn '$composing'" }
        if (!acceptsRecompose) return false
        val start = cursor - length
        if (recomposeStopsAfterDelete) {
            buffer.delete(start, cursor)
            cursor = start
            publish()
            return false
        }
        buffer.replace(start, cursor, text)
        composeStart = start
        composeEnd = start + text.length
        cursor = composeEnd
        publish()
        return true
    }

    // Ô nhập thật commit vào chỗ vùng soạn, còn ở đây chèn ở con trỏ: không chặn thì test sẽ che lỗi quên finishComposing.
    override fun replaceBeforeCursor(length: Int, text: String) {
        check(composeStart < 0) { "replaceBeforeCursor khi còn vùng soạn '$composing'" }
        buffer.replace(cursor - length, cursor, text)
        cursor = cursor - length + text.length
        publish()
    }

    override fun batchEdit(block: () -> Unit) {
        batchDepth++
        try {
            block()
        } finally {
            batchDepth--
            publish()
        }
    }

    private fun publish() {
        if (batchDepth == 0) visible += text
    }

    /** Thay vùng soạn (hoặc chèn ở con trỏ), đưa con trỏ về cuối chữ mới; trả về vị trí đầu chữ mới. */
    private fun replaceComposing(text: String): Int {
        val start = if (composeStart >= 0) composeStart else cursor
        val end = if (composeStart >= 0) composeEnd else cursor
        buffer.replace(start, end, text)
        cursor = start + text.length
        return start
    }
}
```

3d. `FakeEditorTest.kt`: thay ba test `refusedComposingRegionLeavesNothingComposing`, `acceptedComposingRegionIsReplacedBySetComposing`, `composingRegionIsNormalisedLikeBaseInputConnection` bằng

```kotlin
    @Test
    fun refusedRecomposeLeavesTextAndNothingComposing() {
        val editor = FakeEditor("viêt").apply { acceptsRecompose = false }
        assertFalse(editor.recomposeBeforeCursor(4, "viêt"))
        assertEquals("", editor.composing)
        // Không có vùng soạn nên setComposing chèn ở con trỏ chứ không thay từ cũ.
        editor.setComposing("việt")
        assertEquals("viêtviệt", editor.text)
    }

    @Test
    fun recomposeWorksAtRealCursorEvenWhenPositionIsStale() {
        val editor = FakeEditor("viet nam ", positionKnown = true)
        editor.moveCursorUnreported(4)
        assertEquals(9, editor.cursorPosition())
        assertTrue(editor.recomposeBeforeCursor(4, "viet"))
        assertEquals("viet", editor.composing)
        editor.setComposing("việt")
        assertEquals("việt nam ", editor.text)
    }

    @Test
    fun recomposeCanDropTrailingSpace() {
        val editor = FakeEditor("xin chao ")
        assertTrue(editor.recomposeBeforeCursor(5, "chao"))
        assertEquals("xin chao", editor.text)
        assertEquals("chao", editor.composing)
        assertFailsWith<IllegalStateException> { editor.recomposeBeforeCursor(4, "chao") }
    }
```

3e. `CursorTracker.kt`: bỏ hàm `onSetComposingRegion` (cùng KDoc), không còn ai gọi. `CursorTrackerTest.kt`: bỏ test `composingRegionIsNormalisedLikeTheEditor`, và `reopeningWordIsNotExternal` thành

```kotlin
    @Test
    fun reopeningWordIsNotExternal() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("xin ")
        // recomposeBeforeCursor: xoá "xin " rồi soạn lại "xin" trong một batch edit.
        tracker.onDeleteBackward(4)
        tracker.onSetComposing("xin")
        tracker.onSetComposing("xinh")
        assertFalse(tracker.isExternalMove(4, 4, -1, -1))
        assertFalse(tracker.isExternalMove(3, 3, 0, 3))
        assertFalse(tracker.isExternalMove(4, 4, 0, 4))
    }
```

- [ ] **Step 4: `InputController.kt` (thay toàn bộ)**

So với Task 17: `onCharacter` gọi `startWord` khi bắt đầu từ (mở lại từ trước con trỏ, không được thì đánh dấu `fragment`); `onBackspace` đọc chữ trước con trỏ một lần cho hoàn tác, mở lại (xoá dấu cách sau một từ) và xoá thường; `reopenedWord` để từ mở lại chốt y nguyên không bị học lại, bung gõ tắt hay tự sửa; `onSuggestionPicked` đi qua dấu cách có sẵn sau con trỏ; các hàm `startWord`, `reopenWordBefore`, `reopenAfterSpace`, `reopen` (trả `Reopen`), `wordAtEnd`, `mayBeInsideWord`, `joinsWord`.

```kotlin
package vn.projectb.keyboard.input

import vn.projectb.suggest.Apostrophes
import vn.projectb.suggest.Language
import vn.projectb.suggest.ShortcutExpander
import vn.projectb.suggest.Suggester
import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.VietnameseEngine

/** Những gì được bật ở ô nhập hiện tại: đã gộp cài đặt, chính sách ô nhập và trạng thái khoá máy. */
data class SuggestionFlags(
    val suggestions: Boolean = false,
    val autocorrect: Boolean = false,
    val shortcuts: Boolean = false,
    val learning: Boolean = false,
) {
    val any: Boolean get() = suggestions || autocorrect || shortcuts || learning
}

fun interface SuggestionListener {
    fun onSuggestions(suggestions: List<Suggestion>)
}

class InputController(
    private val engine: VietnameseEngine,
    private val editor: EditorPort,
    private val suggester: Suggester = Suggester(),
    private val shortcuts: ShortcutExpander = ShortcutExpander(emptyMap()),
) {
    /** Lần thay chữ khi chốt (gõ tắt, tự sửa) còn hoàn tác được bằng một lần xoá lùi. */
    private data class Revert(
        val original: String,
        val replacement: String,
        val separator: String,
        val learnOriginal: Boolean,
        /** Vị trí con trỏ ngay sau lần thay, null nếu không biết. */
        val position: Int?,
    ) {
        val written: String get() = replacement + separator
    }

    /** Phần đầu đã ghi của một từ có dấu nháy (`don'` trong don't) và từ đứng trước nó. */
    private data class Joined(val prefix: String, val previous: String?)

    private enum class Reopen {
        DONE,

        /** Không mở lại được và chưa sửa gì trong ô nhập. */
        NOT_RESTORABLE,

        /** Ô nhập không soạn lại được; có thể đã xoá một phần nên phải đọc lại trước khi sửa tiếp. */
        EDITOR_FAILED,
    }

    var vietnameseEnabled: Boolean = true
        set(value) {
            if (field == value) return
            commitPending()
            field = value
            // Giữ dấu cách tự thêm: đổi ngôn ngữ ngay sau khi chọn gợi ý rồi gõ dấu cách không được ra hai dấu cách.
            dropPendingEdits()
            refreshSuggestions()
        }

    var fieldAllowsVietnamese: Boolean = true

    var flags: SuggestionFlags = SuggestionFlags()
        set(value) {
            if (field == value) return
            field = value
            dropPendingEdits()
            refreshSuggestions()
        }

    var suggestionListener: SuggestionListener? = null

    /** Lỗi khi tính gợi ý chỉ làm mất gợi ý của lần đó, không được làm hỏng chữ đang gõ. */
    var onSuggestionError: (RuntimeException) -> Unit = {}

    val isVietnameseActive: Boolean get() = vietnameseEnabled && fieldAllowsVietnamese

    val isComposing: Boolean get() = engine.composing.isNotEmpty() || plain.isNotEmpty()

    // Từ đang soạn khi không gõ tiếng Việt: chữ giữ nguyên như phím bấm, soạn chỉ để có gợi ý và tự sửa.
    private val plain = StringBuilder()

    /** Từ vừa chốt bằng dấu cách: ngữ cảnh để gợi ý và đoán từ tiếp theo. Null khi không chắc từ trước là gì. */
    private var previousWord: String? = null

    private var pendingRevert: Revert? = null

    /** Từ đã chốt đang được soạn lại (mở lại), đúng như lúc mở. Null khi từ đang soạn là từ mới. */
    private var reopenedWord: String? = null

    private var joined: Joined? = null

    /** Từ đang soạn dính liền chữ trước con trỏ mà không mở lại được: chỉ là mảnh của một từ dài hơn, chốt nguyên văn. */
    private var fragment = false

    /** Dấu cách vừa tự thêm sau khi chọn gợi ý: dấu cách hay dấu câu gõ ngay sau đó phải tính tới nó. */
    private var phantomSpace = false

    private val composingText: String get() = if (plain.isNotEmpty()) plain.toString() else engine.composing

    private val language: Language get() = if (isVietnameseActive) Language.VI else Language.EN

    fun onCharacter(text: String) {
        pendingRevert = null
        val afterPick = phantomSpace
        phantomSpace = false
        val c = text.singleOrNull()
        when {
            c != null && isVietnameseActive && engine.accepts(c) -> {
                if (!isComposing) startWord(allowReopen = c.isLetter())
                editor.setComposing(engine.type(c))
                refreshSuggestions()
            }
            c != null && composesPlain(c) -> {
                if (plain.isEmpty()) startWord(allowReopen = false)
                plain.append(c)
                editor.setComposing(plain.toString())
                refreshSuggestions()
            }
            // Gợi ý đã kèm dấu cách: dấu cách thứ hai là thừa, và giữ nguyên đoán từ tiếp theo.
            c == ' ' && afterPick -> Unit
            c != null && (c in SEPARATORS || c in CLOSERS) && afterPick -> punctuateAfterPick(text)
            c != null && (c == ' ' || c in SEPARATORS) -> commitWord(text)
            else -> {
                val prefix = joined?.prefix.orEmpty()
                val prev = joined?.previous ?: previousWord
                val word = commitPendingWord()
                editor.commit(text)
                // Bộ gõ tiếng Việt không nhận dấu nháy nên don't bị cắt làm hai: nhớ phần trước để học cả từ, không học mẩu "t".
                joined = if (word != null && c != null && Apostrophes.isApostrophe(c)) Joined(prefix + word + text, prev) else null
                previousWord = null
                refreshSuggestions()
            }
        }
    }

    fun onBackspace() {
        phantomSpace = false
        if (isComposing) {
            val rest = if (plain.isNotEmpty()) {
                plain.setLength(plain.length - 1)
                plain.toString()
            } else {
                engine.backspace()
            }
            editor.setComposing(rest)
            if (rest.isEmpty()) {
                editor.finishComposing()
                endWord()
            }
            refreshSuggestions()
            return
        }
        joined = null
        val revert = pendingRevert
        pendingRevert = null
        // Đọc một lần cho cả hoàn tác, mở lại và xoá thường: mỗi lần đọc là một lần IPC sang app.
        val before = editor.textBeforeCursor(maxOf(EditorPort.DELETE_LOOKBACK, revert?.written?.length ?: 0))
        if (revert != null && revertReplacement(revert, before)) {
            refreshSuggestions()
            return
        }
        if (reopenAfterSpace(before)) {
            refreshSuggestions()
            return
        }
        editor.deleteBackward(before)
        previousWord = null
        refreshSuggestions()
    }

    fun onEnter() {
        pendingRevert = null
        // Dấu cách tự thêm sau gợi ý thành dấu cách thừa ở cuối dòng (hoặc cuối tin nhắn vừa gửi).
        if (phantomSpace && isSpace(editor.textBeforeCursor(1)?.lastOrNull())) editor.replaceBeforeCursor(1, "")
        phantomSpace = false
        commitLiterally()
        editor.performEnter()
        previousWord = null
        joined = null
        refreshSuggestions()
    }

    /** Chọn gợi ý: thay từ đang soạn (nếu có) bằng gợi ý, thêm dấu cách rồi đoán từ tiếp theo. */
    fun onSuggestionPicked(suggestion: Suggestion) {
        pendingRevert = null
        val prefix = joined?.prefix.orEmpty()
        val prev = joined?.previous ?: previousWord
        val reopened = reopenedWord
        // Mẩu sau dấu nháy hay dính chữ trước: thanh gợi ý chỉ có chính mẩu đó, chọn nó không học gì.
        val glued = fragment || joined != null
        // Đọc trước khi sửa: thay từ đang soạn không đổi chữ sau con trỏ, còn đọc giữa batchEdit thì có ô nhập trả chữ cũ.
        val next = editor.textAfterCursor(1)?.firstOrNull()
        // Ngay sau là dấu câu, dấu đóng ngoặc/nháy: dấu cách sẽ tách từ khỏi dấu câu của nó (chào , bạn). Nháy thẳng (")
        // có thể là nháy mở nên vẫn thêm dấu cách. Xuống dòng coi như cuối ô nhập: vẫn thêm dấu cách tự thêm, vì không có
        // nó thì chữ gõ tiếp sẽ mở lại từ vừa chọn và dính vào đó; Enter ngay sau đó đã tự bỏ dấu cách này.
        val spaced = next == null || (next !in SEPARATORS && next !in CLOSERS)
        editor.batchEdit {
            if (isComposing) {
                editor.setComposing(suggestion.text)
                editor.finishComposing()
            } else {
                editor.commit(suggestion.text)
            }
            // Từ ở giữa câu đã có dấu cách ngay sau: đi qua dấu cách đó thay vì chèn thêm. Xoá nó rồi ghi dấu cách mới
            // để con trỏ nằm sau dấu cách mà không cần vị trí tuyệt đối (vị trí của tracker có thể cũ).
            if (spaced && isSpace(next)) editor.deleteAfterCursor(1)
            if (spaced) editor.commit(" ")
        }
        endWord()
        phantomSpace = spaced
        val word = prefix + suggestion.text
        if (!glued && suggestion.text != reopened) learn(prev, word)
        // Chọn chip chữ đang gõ là muốn giữ đúng chữ đó: thêm vào từ cá nhân để lần sau không bị tự sửa.
        if (suggestion.kind == SuggestionKind.TYPED && flags.learning && !glued) {
            learnable(word)?.let { guarded(Unit) { suggester.user.addPersonal(it) } }
        }
        // Dấu câu ngay sau ngắt ngữ cảnh như khi chốt bằng dấu câu.
        previousWord = if (spaced) learnable(word) ?: word else null
        refreshSuggestions()
    }

    /** Chốt từ đang soạn. Chữ chốt có thể khác chữ đang hiện (two hiện tươ, chốt thành two). */
    fun commitPending() {
        commitPendingWord()
    }

    /**
     * Chốt từ đang soạn bằng Enter: giữ đúng chữ (không gõ tắt, không tự sửa) nhưng vẫn học như chốt bằng dấu cách, để
     * từ cuối của mỗi tin nhắn không bị bỏ qua.
     */
    private fun commitLiterally() {
        if (!isComposing) return
        val join = joined
        val prev = join?.previous ?: previousWord
        val reopened = reopenedWord
        val glued = fragment
        val final = commitPendingWord() ?: return
        if (final != reopened && !glued) learn(prev, join?.prefix.orEmpty() + final)
    }

    /**
     * Chốt từ đang soạn nguyên chữ đang hiện, không sửa ô nhập. Dùng khi người dùng/app đã dời con trỏ:
     * lúc đó setComposing sẽ kéo con trỏ về từ cũ, hoặc chèn lại chữ vào ô nhập app vừa xoá.
     */
    fun commitAsShown() {
        if (isComposing) editor.finishComposing()
        forgetWordState()
        refreshSuggestions()
    }

    /** Sang ô nhập mới: bỏ trạng thái của từ cũ mà không đụng tới ô nhập. */
    fun resetForNewField() {
        forgetWordState()
        refreshSuggestions()
    }

    fun updateConfig(config: EngineConfig) {
        if (engine.config == config) return
        // Chốt từ cũ nguyên trạng: dựng lại từ đang soạn bằng kiểu gõ khác sẽ ra chữ sai (phím Telex thành VNI).
        commitPending()
        engine.config = config
        forgetWordState()
        refreshSuggestions()
    }

    /** Tính lại gợi ý cho trạng thái hiện tại và báo cho thanh gợi ý (cả khi từ điển vừa nạp xong). */
    fun refreshSuggestions() {
        val listener = suggestionListener ?: return
        val suggestions = if (!flags.suggestions) {
            emptyList()
        } else if (isComposing && (joined != null || fragment)) {
            // Mẩu sau dấu nháy (t của don't) hay dính chữ trước (x của a1x): gợi ý cho riêng mẩu đó sẽ ra từ rác (don'tôi).
            listOf(Suggestion(committedText(), SuggestionKind.TYPED, 0.0))
        } else {
            guarded(emptyList()) {
                val includeEnglish = isVietnameseActive && engine.looksForeign
                val composing = if (isComposing) composingText else ""
                withTypedAsCommitted(suggester.suggest(previousWord, composing, language, includeEnglish))
            }
        }
        listener.onSuggestions(suggestions)
    }

    // Chip chữ đang gõ phải là chữ dấu cách sẽ chốt (two hiện tươ nhưng chốt two), không phải chữ đang hiện.
    private fun withTypedAsCommitted(suggestions: List<Suggestion>): List<Suggestion> {
        if (!isComposing) return suggestions
        val committed = committedText()
        if (committed == composingText) return suggestions
        return suggestions.map { if (it.kind == SuggestionKind.TYPED) it.copy(text = committed) else it }.distinctBy { it.text }
    }

    private fun committedText(): String = if (plain.isNotEmpty()) plain.toString() else engine.finalWord

    /** Chốt từ bằng dấu cách hoặc dấu câu: chỗ duy nhất áp gõ tắt, tự sửa và học từ. */
    private fun commitWord(separator: String) {
        if (!isComposing) {
            editor.commit(separator)
            previousWord = null
            joined = null
            refreshSuggestions()
            return
        }
        val join = joined
        val prev = join?.previous ?: previousWord
        val reopened = reopenedWord
        val glued = fragment
        val shown = composingText
        // Đọc phím thô và kiểu gõ trước khi chốt: chốt xong bộ gõ đã reset.
        val method = if (plain.isEmpty()) engine.config.method else null
        val raw = if (plain.isNotEmpty()) plain.toString() else engine.rawKeys
        val final = takeFinalWord()
        // Từ mở lại chốt y nguyên là chữ người dùng đã thấy và giữ (kể cả vừa hoàn tác gõ tắt, tự sửa), đã học từ lần chốt trước.
        val unchanged = final == reopened
        // Mẩu sau dấu nháy (t trong don't) hay mảnh dính chữ trước (un + teh) không phải một từ đứng riêng.
        val transform = !unchanged && join == null && !glued
        // Chữ tắt là tiếng Việt: bung ra khi đang gõ tiếng Anh sẽ biến dc, vs trong câu tiếng Anh thành được, với.
        val expansion = if (transform && flags.shortcuts && isVietnameseActive) {
            guarded(null) { shortcuts.expand(final, raw, method) }
        } else {
            null
        }
        val correction = if (transform && expansion == null && flags.autocorrect) {
            guarded(null) { suggester.autocorrect(prev, final, language) }
        } else {
            null
        }
        val word = expansion ?: correction ?: final
        // Một lần sửa: app không thấy bước giữa (từ đã thay mà chưa có dấu cách).
        editor.batchEdit {
            if (word != shown) editor.setComposing(word)
            editor.finishComposing()
            editor.commit(separator)
        }
        if (word != final) {
            pendingRevert = Revert(final, word, separator, learnOriginal = correction != null, position = editor.cursorPosition())
        }
        val whole = join?.prefix.orEmpty() + word
        if (!unchanged && !glued) learn(prev, whole)
        previousWord = if (separator == " " && !glued) learnable(whole.substringAfterLast(' ')) else null
        refreshSuggestions()
    }

    /** Dấu câu ngay sau khi chọn gợi ý: đặt dấu câu vào trước dấu cách tự thêm (không. chứ không phải không .). */
    private fun punctuateAfterPick(punctuation: String) {
        // App có thể đã sửa ô nhập từ lúc chọn gợi ý: chỉ dời khi ngay trước con trỏ đúng là dấu cách đó.
        if (!isSpace(editor.textBeforeCursor(1)?.lastOrNull())) {
            commitWord(punctuation)
            return
        }
        editor.replaceBeforeCursor(1, "$punctuation ")
        // Dấu cách mới cũng tự thêm: gõ tiếp dấu câu (?!) hay dấu cách vẫn không tách rời.
        phantomSpace = true
        previousWord = null
        joined = null
        refreshSuggestions()
    }

    /** Xoá lùi ngay sau lần thay chữ: trả lại chữ gốc, bỏ cả dấu cách/dấu câu. Trả về true nếu đã hoàn tác. */
    private fun revertReplacement(revert: Revert, before: String?): Boolean {
        // App có thể đã sửa ô nhập từ lúc đó: chỉ hoàn tác khi chữ trước con trỏ đúng là chữ đã ghi (đọc không được cũng thôi).
        if (before == null || !before.endsWith(revert.written)) return false
        // Chỉ hoàn tác ở đúng chỗ vừa thay: chữ giống hệt ở chỗ khác (chạm sang một "không " khác) không phải chữ vừa thay,
        // còn không biết vị trí thì có thể đang có vùng chọn (xoá lùi phải xoá vùng chọn chứ không hoàn tác).
        // Lần chạm ô nhập chưa kịp báo về thì vẫn lọt qua được: chấp nhận, vì chữ trước con trỏ vẫn phải khớp.
        val now = editor.cursorPosition() ?: return false
        if (now != revert.position) return false
        // replaceBeforeCursor ghi phần xoá qua CursorTracker.onDeleteBackward, vốn coi như không còn vùng soạn.
        editor.finishComposing()
        editor.replaceBeforeCursor(revert.written.length, revert.original)
        if (revert.learnOriginal && flags.learning) guarded(Unit) { suggester.user.addPersonal(revert.original) }
        previousWord = null
        return true
    }

    /**
     * Bắt đầu từ mới. Ngay trước con trỏ là chữ (chạm về cuối từ, vừa hoàn tác, xoá lùi dấu cách ở chế độ tiếng Anh):
     * mở lại từ đó nếu được, không thì từ mới chỉ là mảnh dính vào từ trước nên chốt nguyên văn, không học, không sửa.
     */
    private fun startWord(allowReopen: Boolean) {
        fragment = false
        // Mảnh sau dấu nháy đã có joined lo.
        if (joined != null) return
        val before = editor.textBeforeCursor(REOPEN_LOOKBACK) ?: return
        if (!joinsWordBefore(before, before.length)) return
        if (allowReopen && reopenWordBefore(before)) return
        fragment = true
        previousWord = null
    }

    /** Gõ chữ cái ngay sau một từ: soạn tiếp từ đó thay vì từ mới. */
    private fun reopenWordBefore(before: String): Boolean {
        if (!isVietnameseActive) return false
        // Không biết vị trí là có thể đang có vùng chọn: chữ gõ vào phải thay vùng chọn chứ không mở lại từ.
        if (editor.cursorPosition() == null) return false
        val word = wordAtEnd(before) ?: return false
        if (mayBeInsideWord()) return false
        val result = reopen(word, before, extra = 0)
        if (result == Reopen.EDITOR_FAILED) restoreWordAfterFailedReopen(word, before)
        return result == Reopen.DONE
    }

    /**
     * Ô nhập soạn lại không chắc thành công: có thể đã xoá [word] mà chưa đặt vùng soạn, hoặc đã đặt vùng soạn mà báo
     * lỗi. Không xử lý thì chữ gõ tiếp sẽ thay mất từ (xin chao + f thành xin f).
     */
    private fun restoreWordAfterFailedReopen(word: String, before: String) {
        // Còn vùng soạn trên từ thì chốt lại, để chữ mới chèn sau từ chứ không ghi đè lên nó.
        editor.finishComposing()
        val now = editor.textBeforeCursor(before.length) ?: return
        if (now == before) return
        val rest = before.dropLast(word.length)
        // Đọc đủ REOPEN_LOOKBACK thì phía trước còn chữ cũ lọt vào khung đọc; ít hơn là đã tới đầu ô nhập.
        val gone = if (before.length < REOPEN_LOOKBACK) now == rest else now.endsWith(rest)
        if (gone) editor.commit(word)
    }

    /** Xoá lùi dấu cách ngay sau một từ: xoá dấu cách rồi soạn tiếp từ đó. Trả về true nếu đã xoá dấu cách. */
    private fun reopenAfterSpace(before: String?): Boolean {
        if (!isVietnameseActive || before == null || !isSpace(before.lastOrNull())) return false
        val text = before.dropLast(1)
        val word = wordAtEnd(text) ?: return false
        if (editor.cursorPosition() == null || mayBeInsideWord()) return false
        val result = reopen(word, text, extra = 1)
        if (result == Reopen.DONE) return true
        // Từ không gõ lại được (thuở) thì vẫn chỉ là một lần xoá lùi bình thường, kể cả bỏ ngữ cảnh từ trước.
        // Ô nhập soạn lại hỏng giữa chừng có thể đã xoá cả từ: chỉ xoá dấu cách khi chữ trước con trỏ còn nguyên.
        val original = before.takeLast(word.length + 1)
        if (result == Reopen.NOT_RESTORABLE || editor.textBeforeCursor(original.length) == original) {
            editor.replaceBeforeCursor(1, "")
        }
        previousWord = null
        return true
    }

    /** Biến [word] ở cuối [before] cùng [extra] ký tự sau nó (dấu cách) thành vùng soạn chỉ chứa [word]. */
    private fun reopen(word: String, before: String, extra: Int): Reopen {
        if (!engine.restore(word)) return Reopen.NOT_RESTORABLE
        // Tính theo con trỏ thật như chữ vừa đọc; ô nhập không nhận thì soạn tiếp sẽ chèn chữ mới cạnh từ cũ (viêtviệt).
        if (!editor.recomposeBeforeCursor(word.length + extra, word)) {
            engine.reset()
            return Reopen.EDITOR_FAILED
        }
        reopenedWord = word
        joined = null
        previousWord = previousWordBefore(before.dropLast(word.length))
        return Reopen.DONE
    }

    /** Từ ở cuối [text] nếu mở lại được: toàn chữ cái, không quá [MAX_REOPEN_LENGTH], biết chắc chỗ bắt đầu. */
    private fun wordAtEnd(text: String): String? {
        var start = text.length
        while (start > 0) {
            val cp = text.codePointBefore(start)
            if (!Character.isLetter(cp) || isApostrophe(cp)) break
            start -= Character.charCount(cp)
        }
        val word = text.substring(start)
        if (word.isEmpty() || word.length > MAX_REOPEN_LENGTH) return null
        // Dính liền số, dấu nháy hay dấu rời (chữ NFD): phần chữ cái chỉ là mẩu cuối của một từ dài hơn.
        if (joinsWordBefore(text, start)) return null
        return word
    }

    private fun previousWordBefore(text: String): String? =
        if (isSpace(text.lastOrNull())) wordAtEnd(text.dropLast(1)) else null

    // Không đọc được chữ sau con trỏ thì không biết có đang ở giữa từ không, nên coi như có.
    // Đọc hai ký tự để có trọn một cặp surrogate.
    private fun mayBeInsideWord(): Boolean {
        val after = editor.textAfterCursor(2) ?: return true
        return after.isNotEmpty() && joinsWord(after.codePointAt(0))
    }

    /** Ký tự ngay trước vị trí [end] của [text] có dính liền với chữ gõ tiếp thành một từ không. */
    private fun joinsWordBefore(text: String, end: Int): Boolean {
        var i = end
        while (i > 0) {
            val cp = text.codePointBefore(i)
            // Bộ chọn biến thể và dấu bao thuộc về ký tự đứng trước: sau chữ cái thì là một phần của từ, còn ❤️ ✌️ 1️⃣
            // là emoji, chữ gõ sau chúng là từ mới.
            // Dấu nháy đứng sau chữ cái là dấu nháy trong từ (don't); đứng đầu là dấu mở ngoặc kép, chữ sau nó là từ mới.
            if (i == end && isApostrophe(cp)) return i > 1 && Character.isLetter(text.codePointBefore(i - 1))
            if (!isEmojiMark(cp)) return if (i == end) joinsWord(cp) else Character.isLetter(cp)
            i -= Character.charCount(cp)
        }
        return false
    }

    private fun isEmojiMark(cp: Int): Boolean =
        cp in 0xFE00..0xFE0F || cp in 0xE0100..0xE01EF || Character.getType(cp) == Character.ENCLOSING_MARK.toInt()

    /** Ký tự dính liền với chữ cái thành một từ: dấu cách, dấu câu thì không. */
    private fun joinsWord(cp: Int): Boolean {
        val type = Character.getType(cp)
        return Character.isLetterOrDigit(cp) || isApostrophe(cp) ||
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }

    // App web (Chrome) hay đổi dấu cách cuối thành NBSP để nó không bị gộp.
    private fun isSpace(c: Char?): Boolean = c == ' ' || c == '\u00A0'

    private fun isApostrophe(cp: Int): Boolean =
        cp < Character.MIN_SUPPLEMENTARY_CODE_POINT && Apostrophes.isApostrophe(cp.toChar())

    private fun commitPendingWord(): String? {
        if (!isComposing) return null
        val shown = composingText
        val final = takeFinalWord()
        // Thay qua vùng soạn chứ không commit thẳng để CursorTracker ghi nhận đúng thao tác ô nhập sẽ báo lại.
        if (final != shown) editor.setComposing(final)
        editor.finishComposing()
        return final
    }

    /** Lấy chữ chốt của từ đang soạn và bỏ trạng thái soạn, chưa ghi gì vào ô nhập. */
    private fun takeFinalWord(): String {
        val final = if (plain.isNotEmpty()) plain.toString() else engine.finishWord()
        endWord()
        return final
    }

    private fun endWord() {
        engine.reset()
        plain.clear()
        reopenedWord = null
        joined = null
        fragment = false
    }

    /** Những thao tác chỉ còn ý nghĩa ngay sau lần gõ vừa rồi: hoàn tác, phần đầu của từ có dấu nháy. */
    private fun dropPendingEdits() {
        pendingRevert = null
        joined = null
    }

    private fun forgetWordState() {
        endWord()
        dropPendingEdits()
        phantomSpace = false
        previousWord = null
    }

    private fun composesPlain(c: Char): Boolean =
        !isVietnameseActive && flags.any && (c.isLetter() || (Apostrophes.isApostrophe(c) && plain.isNotEmpty()))

    private fun learn(prev: String?, word: String) {
        if (!flags.learning) return
        val learned = learnable(word) ?: return
        guarded(Unit) { suggester.user.record(prev, learned) }
    }

    /**
     * Dạng để học của [word], hoặc null nếu không học được. Cụm từ của gõ tắt (như thế nào) có dấu cách nên tự bị bỏ
     * qua: chỉ học từ đơn. Dấu nháy đầu, cuối (students') là dấu câu chứ không thuộc từ.
     */
    private fun learnable(word: String): String? {
        val trimmed = word.trim(Apostrophes::isApostrophe)
        return trimmed.takeIf { it.isNotEmpty() && it.all { c -> c.isLetter() || Apostrophes.isApostrophe(c) } }
    }

    private fun <T> guarded(fallback: T, block: () -> T): T = try {
        block()
    } catch (e: RuntimeException) {
        onSuggestionError(e)
        fallback
    }

    private companion object {
        const val SEPARATORS = ".,!?;:\u2026"

        // Dấu đóng ngoặc, đóng nháy: gõ ngay sau gợi ý thì dính vào từ như dấu câu. Dấu mở thì giữ dấu cách trước nó.
        const val CLOSERS = ")]}\u201D\u2019\u00BB"

        // Đủ cho từ dài nhất được mở lại cộng dấu cách và từ đứng trước nó.
        const val REOPEN_LOOKBACK = 48
        const val MAX_REOPEN_LENGTH = 20
    }
}
```

- [ ] **Step 5: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS (29 test mới trong `InputControllerReopenTest`, 5 test `FakeEditorTest`, 22 test `CursorTrackerTest`, mọi test `InputController*` khác vẫn PASS).

- [ ] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard && git commit -m "feat(keyboard): mở lại từ đã chốt khi gõ tiếp ngay sau nó hoặc xoá lùi dấu cách" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 19: Thanh gợi ý (`SuggestionStripView`)

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardPalette.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/SuggestionSlots.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/SuggestionStripView.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/SuggestionSlotsTest.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/KeyboardPaletteTest.kt`

**Phụ thuộc:** Task 3. Song song được với Task 4, 5, 8.

Thanh cao 40dp, 3 ô bằng nhau. Gợi ý tốt nhất ở ô giữa (chữ đậm), thứ hai bên trái, thứ ba bên phải. Chữ dài quá ô thì cắt bằng dấu `…`. Chạm xuống thì ô sáng lên và rung nhẹ; thả tay trong cùng ô mới chọn (xét lại toạ độ lúc thả), trượt ra khỏi ô là huỷ. Không có gợi ý thì không vẽ vạch ngăn. Màu lấy chung với bàn phím, vạch ngăn có màu riêng để thấy được trên nền tối.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.keyboard.view

import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SuggestionSlotsTest {
    private fun s(text: String) = Suggestion(text, SuggestionKind.COMPLETION, 1.0)

    @Test
    fun bestSuggestionGoesInTheMiddle() {
        assertEquals(listOf("b", "a", "c"), SuggestionSlots.arrange(listOf(s("a"), s("b"), s("c"))).map { it?.text })
        assertEquals(listOf("b", "a", null), SuggestionSlots.arrange(listOf(s("a"), s("b"))).map { it?.text })
        assertEquals(listOf(null, "a", null), SuggestionSlots.arrange(listOf(s("a"))).map { it?.text })
        assertEquals(listOf(null, null, null), SuggestionSlots.arrange(emptyList()).map { it?.text })
    }

    @Test
    fun slotFollowsTouchX() {
        assertEquals(0, SuggestionSlots.slotAt(0f, 300))
        assertEquals(1, SuggestionSlots.slotAt(150f, 300))
        assertEquals(2, SuggestionSlots.slotAt(299f, 300))
        assertEquals(2, SuggestionSlots.slotAt(400f, 300))
        assertEquals(0, SuggestionSlots.slotAt(-5f, 300))
        assertEquals(-1, SuggestionSlots.slotAt(10f, 0))
    }

    @Test
    fun releaseCountsOnlyInsideThePressedSlot() {
        assertTrue(SuggestionSlots.isInside(150f, 20f, slot = 1, width = 300, height = 40))
        assertFalse(SuggestionSlots.isInside(250f, 20f, slot = 1, width = 300, height = 40))
        // slotAt kẹp toạ độ ngoài thanh về ô ở mép, nhưng thả tay ngoài thanh thì không chọn.
        assertFalse(SuggestionSlots.isInside(400f, 20f, slot = 2, width = 300, height = 40))
        assertFalse(SuggestionSlots.isInside(-5f, 20f, slot = 0, width = 300, height = 40))
        assertFalse(SuggestionSlots.isInside(50f, -1f, slot = 0, width = 300, height = 40))
        assertFalse(SuggestionSlots.isInside(50f, 40f, slot = 0, width = 300, height = 40))
        assertFalse(SuggestionSlots.isInside(50f, 20f, slot = -1, width = 300, height = 40))
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'SuggestionSlots'`.

- [ ] **Step 3: `SuggestionSlots.kt`**

```kotlin
package vn.projectb.keyboard.view

import vn.projectb.suggest.Suggestion

object SuggestionSlots {
    const val COUNT = 3

    /** Gợi ý tốt nhất ở giữa (dễ chạm nhất bằng ngón cái nào cũng được), thứ hai bên trái, thứ ba bên phải. */
    fun arrange(ranked: List<Suggestion>): List<Suggestion?> =
        listOf(ranked.getOrNull(1), ranked.getOrNull(0), ranked.getOrNull(2))

    /** Ô dưới toạ độ [x] của thanh rộng [width]; -1 khi thanh chưa có kích thước. */
    fun slotAt(x: Float, width: Int): Int =
        if (width <= 0) -1 else (x / width * COUNT).toInt().coerceIn(0, COUNT - 1)

    /** Điểm ([x], [y]) có nằm trong ô [slot] của thanh [width] x [height] không. */
    fun isInside(x: Float, y: Float, slot: Int, width: Int, height: Int): Boolean =
        slot >= 0 && x >= 0f && x < width && y >= 0f && y < height && slotAt(x, width) == slot
}
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS (3 test trong `SuggestionSlotsTest`).

- [ ] **Step 5: `KeyboardPalette.kt` (tách từ `KeyboardView`)**

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.content.res.Configuration

internal data class KeyboardPalette(
    val background: Int,
    val key: Int,
    val functionKey: Int,
    val divider: Int,
    val pressed: Int,
    val text: Int,
    val accent: Int,
) {
    companion object {
        val LIGHT = KeyboardPalette(
            background = 0xFFE8EAED.toInt(),
            key = 0xFFFFFFFF.toInt(),
            functionKey = 0xFFC7CBD1.toInt(),
            divider = 0xFFC7CBD1.toInt(),
            pressed = 0xFFB0B5BC.toInt(),
            text = 0xFF202124.toInt(),
            accent = 0xFF8AB4F8.toInt(),
        )

        val DARK = KeyboardPalette(
            background = 0xFF202124.toInt(),
            key = 0xFF3C4043.toInt(),
            functionKey = 0xFF2D2F31.toInt(),
            // Màu phím chức năng gần như trùng nền tối nên vạch ngăn cần màu riêng.
            divider = 0xFF4A4D51.toInt(),
            pressed = 0xFF5F6368.toInt(),
            text = 0xFFE8EAED.toInt(),
            accent = 0xFF1A73E8.toInt(),
        )

        fun of(context: Context): KeyboardPalette {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return if (night == Configuration.UI_MODE_NIGHT_YES) DARK else LIGHT
        }
    }
}
```

Và `KeyboardPaletteTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertTrue

class KeyboardPaletteTest {
    @Test
    fun dividerIsVisibleOnBackground() {
        for ((name, palette) in listOf("LIGHT" to KeyboardPalette.LIGHT, "DARK" to KeyboardPalette.DARK)) {
            val ratio = contrast(palette.divider, palette.background)
            assertTrue(ratio >= 1.3, "$name: tỉ lệ tương phản $ratio")
        }
    }

    // Tỉ lệ tương phản theo WCAG.
    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((color shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
```

- [ ] **Step 6: Sửa `KeyboardView.kt` dùng `KeyboardPalette`**

- Xoá `import android.content.res.Configuration`.
- Xoá khối `private data class Palette(...)`.
- Đổi `private val palette = if (isNightMode()) DARK else LIGHT` thành `private val palette = KeyboardPalette.of(context)`.
- Xoá hàm `isNightMode()` và hai hằng `LIGHT`, `DARK` trong `private companion object` (chỉ còn `const val LONG_PRESS_MS = 400L`).

- [ ] **Step 7: `SuggestionStripView.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import vn.projectb.keyboard.R
import vn.projectb.suggest.Suggestion

/** Thanh gợi ý 3 ô phía trên bàn phím. Không có gợi ý thì để trống (thanh công cụ thuộc M2b). */
class SuggestionStripView(context: Context) : View(context) {
    fun interface Listener {
        fun onSuggestionPicked(suggestion: Suggestion)
    }

    var listener: Listener? = null

    private var slots: List<Suggestion?> = SuggestionSlots.arrange(emptyList())
    private var labels: List<String?> = List(SuggestionSlots.COUNT) { null }
    private var pressedSlot = -1

    private val density = resources.displayMetrics.density
    private val stripHeight = resources.getDimensionPixelSize(R.dimen.suggestion_strip_height)
    private val padding = 8f * density
    private val palette = KeyboardPalette.of(context)
    private val labelSize = 16f * density

    // Không viết 16f * density trong apply: TextPaint có trường density riêng (mặc định 1) nên chữ chỉ còn 16px.
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = labelSize
        color = palette.text
    }
    private val boldPaint = TextPaint(textPaint).apply { typeface = Typeface.DEFAULT_BOLD }

    @get:VisibleForTesting
    internal val labelTextSize: Float get() = textPaint.textSize
    private val fillPaint = Paint()

    fun setSuggestions(suggestions: List<Suggestion>) {
        val arranged = SuggestionSlots.arrange(suggestions)
        if (arranged == slots) return
        slots = arranged
        pressedSlot = -1
        updateLabels()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize(stripHeight, heightMeasureSpec),
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        updateLabels()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(palette.background)
        if (slots.all { it == null }) return
        val slotWidth = width / SuggestionSlots.COUNT.toFloat()
        val baseline = height / 2f - (textPaint.descent() + textPaint.ascent()) / 2
        for (i in slots.indices) {
            val left = i * slotWidth
            if (i == pressedSlot) {
                fillPaint.color = palette.pressed
                canvas.drawRect(left, 0f, left + slotWidth, height.toFloat(), fillPaint)
            }
            if (i > 0) {
                fillPaint.color = palette.divider
                canvas.drawRect(left - density / 2, height * 0.25f, left + density / 2, height * 0.75f, fillPaint)
            }
            val label = labels[i] ?: continue
            canvas.drawText(label, left + slotWidth / 2, baseline, paintFor(i))
        }
    }

    // Chọn khi thả tay trong cùng ô đã chạm, để lướt ngón qua thanh không chọn nhầm.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val slot = SuggestionSlots.slotAt(event.x, width)
                if (slots.getOrNull(slot) != null) {
                    pressedSlot = slot
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    invalidate()
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (pressedSlot >= 0 && !isInPressedSlot(event)) clearPressed()
            }
            MotionEvent.ACTION_UP -> {
                // ACTION_UP có thể tới mà không có ACTION_MOVE ở vị trí thả tay, nên phải xét lại ở đây.
                val picked = if (isInPressedSlot(event)) slots.getOrNull(pressedSlot) else null
                clearPressed()
                picked?.let { listener?.onSuggestionPicked(it) }
            }
            MotionEvent.ACTION_CANCEL -> clearPressed()
        }
        return true
    }

    private fun isInPressedSlot(event: MotionEvent): Boolean =
        SuggestionSlots.isInside(event.x, event.y, pressedSlot, width, height)

    private fun paintFor(slot: Int): TextPaint = if (slot == MIDDLE) boldPaint else textPaint

    // Cắt chữ sẵn khi gợi ý hoặc kích thước đổi, vì onDraw chạy lại mỗi lần nhấn/thả ô và không nên cấp phát.
    private fun updateLabels() {
        val available = width / SuggestionSlots.COUNT.toFloat() - 2 * padding
        labels = slots.mapIndexed { i, suggestion ->
            val text = suggestion?.text
            if (text == null || available <= 0f) {
                null
            } else {
                TextUtils.ellipsize(text, paintFor(i), available, TextUtils.TruncateAt.END).toString()
            }
        }
    }

    private fun clearPressed() {
        if (pressedSlot < 0) return
        pressedSlot = -1
        invalidate()
    }

    private companion object {
        const val MIDDLE = 1
    }
}
```

- [ ] **Step 8: Chạy test và build**

Run: `GW :keyboard:testDebugUnitTest :keyboard:assembleDebug`
Expected: `BUILD SUCCESSFUL`, mọi test của `:keyboard` PASS (gồm `KeyboardPaletteTest`).

- [ ] **Step 9: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard && git commit -m "feat(keyboard): thanh gợi ý 3 ô, gợi ý tốt nhất ở giữa, màu dùng chung với bàn phím" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 20: Gắn thanh gợi ý, từ điển và dữ liệu học vào IME

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt` (thay toàn bộ)
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/DictionaryCache.kt`, `RetryGate.kt`, `ShortcutSync.kt`
- Create: `android/keyboard/src/main/res/values/dimens.xml`, `values-land/dimens.xml`, `values-h480dp-land/dimens.xml`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt`, `SuggestionStripView.kt` (chiều cao lấy từ dimens)
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/SettingsRepository.kt` (lambda `produceFile` chỉ giữ application context)
- Modify: `android/keyboard/build.gradle.kts` (Robolectric cho test)
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/DictionaryCacheTest.kt`, `RetryGateTest.kt`, `ShortcutSyncTest.kt`, `ProjectBImeServiceTest.kt`; `android/core/data/src/test/kotlin/vn/projectb/data/SettingsRepositoryLeakTest.kt`

**Phụ thuộc:** Task 12, 13, 14, 18, 19 (và Task 10 nếu muốn có gợi ý thật; thiếu `assets/dict/*.dict` thì IME vẫn chạy, chỉ không có gợi ý từ từ điển).

Hành vi gõ của `InputMethodService` chỉ kiểm được trên emulator (spec mục 10), việc đó ở Task 22; logic đã được test ở `InputController`, `FieldPolicy`, `CursorTracker`, `Suggester`. Phần tách ra được thì có unit test: `DictionaryCache`, `RetryGate`, `syncShortcuts`; Robolectric kiểm service đã huỷ không bị giữ lại (`ProjectBImeServiceTest`, `SettingsRepositoryLeakTest`) và chiều cao lúc xoay ngang.

Điểm chính:
- View của IME là `LinearLayout` dọc: thanh gợi ý ở trên, bàn phím ở dưới (bàn phím vẫn tự chừa chỗ thanh điều hướng).
- Từ điển nạp lười ở lần đầu hiện bàn phím, đọc file trên `Dispatchers.IO`, và giữ chung cho cả tiến trình (`DictionaryCache.shared`, chỉ giữ AssetManager của Application): service tạo lại thì dùng lại, không đọc lại vài MB. Mỗi file nạp riêng, bắt mọi `Throwable` (trừ huỷ coroutine) nên `OutOfMemoryError` khi nạp từ điển Việt không chặn từ điển Anh. File lỗi thì không có gợi ý từ từ điển đó, thử lại thêm đúng một lần ở ô nhập sau.
- Không object sống suốt tiến trình nào được giữ service: `SettingsRepository.get` lấy `applicationContext` *ngoài* lambda `produceFile` (DataStore giữ lambda đó mãi), không thì service đầu tiên (cùng view, bộ gợi ý, từ điển) hay Activity gọi trước bị rò.
- Nạp dữ liệu học lỗi thì thử lại ở ô nhập sau nhưng tối đa một lần mỗi 30 giây (`RetryGate`), trừ khi vừa nhận tin mở khoá. Gõ tắt từ Room đọc lỗi hay áp lỗi thì quay về danh sách mặc định (`syncShortcuts`); đọc lỗi thì theo dõi lại đúng một lần sau 5 giây. Trước khi mở khoá, tự sửa chạy với dữ liệu học rỗng: chấp nhận.
- Xoay ngang: hàng phím 40dp (dọc 54dp), thanh gợi ý 32dp (dọc 40dp), đặt trong `values-land/dimens.xml`. Cửa sổ nằm ngang cao từ 480dp (máy tính bảng, máy gập mở ra) vẫn dùng cỡ thường (`values-h480dp-land`): xét chiều cao chứ không theo `sw600dp` vì thứ thiếu khi xoay ngang là chiều cao.
- `InputController` (sửa kèm): `…` là dấu câu như `.` (`SEPARATORS` thêm `\u2026`); chọn gợi ý ngay trước `.,!?;:…` hay dấu đóng ngoặc/nháy thì không thêm/bước qua dấu cách. Trước nháy thẳng `"` vẫn thêm vì có thể là nháy mở. Trước xuống dòng vẫn thêm dấu cách tự thêm như ở cuối ô nhập: không có nó thì chữ gõ tiếp mở lại từ vừa chọn và dính vào đó; Enter ngay sau đã tự bỏ dấu cách này.
- Dữ liệu học (Room) chỉ mở sau khi người dùng đã mở khoá máy (`UserManagerCompat.isUserUnlocked`): CSDL nằm ở vùng credential-protected. Trước đó (Direct Boot) học từ tắt, gõ tắt dùng danh sách mặc định, và IME đăng ký nhận `ACTION_USER_UNLOCKED` để nạp ngay khi mở khoá. Danh sách gõ tắt từ Room chỉ theo dõi sau khi dữ liệu học nạp xong.
- `Suggester.newToneStyle` theo `KeyboardSettings.newToneStyle`, cập nhật mỗi lần đổi cài đặt.
- `SuggestionFlags` = cài đặt ∧ `FieldPolicy` ∧ (học từ: dữ liệu học đã nạp). Tính lại mỗi khi sang ô nhập mới, đổi cài đặt, hay dữ liệu học nạp xong.
- Con trỏ bị dời từ bên ngoài thì luôn gọi `commitAsShown()`, kể cả khi không soạn: để bỏ từ trước (ngữ cảnh gợi ý), quyền hoàn tác và dấu cách tự thêm sau khi chọn gợi ý (Task 16). Không gọi thì dấu cách gõ sau khi chạm sang chỗ khác vẫn bị nuốt như ngay sau gợi ý.

- [ ] **Step 1: `ProjectBImeService.kt` (thay toàn bộ)**

```kotlin
package vn.projectb.keyboard.ime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.os.UserManagerCompat
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData
import vn.projectb.keyboard.input.CursorTracker
import vn.projectb.keyboard.input.EditorPort
import vn.projectb.keyboard.input.FieldPolicy
import vn.projectb.keyboard.input.Graphemes
import vn.projectb.keyboard.input.InputController
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.input.SuggestionFlags
import vn.projectb.keyboard.input.SuggestionListener
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutRepository
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.keyboard.view.SuggestionStripView
import vn.projectb.suggest.ShortcutExpander
import vn.projectb.suggest.Suggester
import vn.projectb.suggest.Suggestion
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine

class ProjectBImeService : InputMethodService(), KeyboardView.Listener, SuggestionStripView.Listener {
    private enum class Page { ALPHABET, SYMBOLS, SYMBOLS_SHIFT }

    // Lỗi lọt khỏi coroutine (đọc/ghi cài đặt) chỉ được ghi log: để nó lên luồng chính là sập cả bàn phím.
    // Main: RoomUserStore.load phải quay lại luồng chính, nơi mọi lần đọc/ghi bộ nhớ đệm của nó diễn ra.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, e -> Log.e(TAG, "Lỗi trong coroutine của bàn phím", e) },
    )
    private val cursor = CursorTracker(SystemClock::uptimeMillis)
    private val editor = ImeEditor()
    private val suggester = Suggester()
    private val shortcutExpander = ShortcutExpander()
    private val controller = InputController(VietnameseEngine(), editor, suggester, shortcutExpander)
    private val shift = ShiftState()
    private lateinit var repository: SettingsRepository
    private lateinit var layouts: LayoutRepository
    private var settings = KeyboardSettings()
    private var page = Page.ALPHABET
    private var keyboardView: KeyboardView? = null
    private var stripView: SuggestionStripView? = null
    private var userData: UserData? = null
    private var dictionaryJob: Job? = null
    private val learningRetry = RetryGate(SystemClock::elapsedRealtime, LEARNING_RETRY_MS)
    private var userDataJob: Job? = null
    private var unlockReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        repository = SettingsRepository.get(this)
        layouts = LayoutRepository(assets)
        controller.suggestionListener = SuggestionListener { stripView?.setSuggestions(it) }
        controller.onSuggestionError = { Log.w(TAG, "Lỗi khi tính gợi ý", it) }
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
        stopAwaitingUnlock()
        scope.cancel()
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        val strip = SuggestionStripView(this).also {
            it.listener = this
            stripView = it
        }
        val keyboard = KeyboardView(this).also {
            it.listener = this
            keyboardView = it
        }
        render()
        controller.refreshSuggestions()
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(keyboard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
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
        ensureDictionaries()
        ensureUserData()
        applyFlags(info)
        if (!restarting) {
            shift.reset()
            page = if (FieldPolicy.prefersSymbols(info.inputType)) Page.SYMBOLS else Page.ALPHABET
        }
        updateAutoCaps()
        render()
        keyboardView?.refreshInsets()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        keyboardView?.refreshInsets()
    }

    // Đổi kiểu điều hướng (cử chỉ ↔ 3 nút) đổi cấu hình qua resource overlay: đọc lại chiều cao thanh điều hướng.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        keyboardView?.refreshInsets()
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
        // Người dùng/app dời con trỏ (chạm chỗ khác, chọn chữ, app xoá ô nhập sau khi Gửi): chốt từ đang soạn tại chỗ cũ,
        // bỏ từ trước, quyền hoàn tác và dấu cách tự thêm sau gợi ý vì chúng thuộc về chỗ cũ (kể cả khi không soạn:
        // không thì dấu cách gõ ở chỗ mới bị nuốt như ngay sau gợi ý). Phải hỏi tracker mỗi lần để nó bỏ các vị trí
        // đã được báo.
        val external = cursor.isExternalMove(newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (external) controller.commitAsShown()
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

    override fun onSuggestionPicked(suggestion: Suggestion) {
        try {
            controller.onSuggestionPicked(suggestion)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Lỗi khi chọn gợi ý", e)
            controller.resetForNewField()
            editor.finishComposing()
        }
        updateAutoCaps()
        render()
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
        // Đặt trước updateConfig: đổi kiểu dấu thì updateConfig tính lại gợi ý, phải theo kiểu mới.
        val toneStyleChanged = suggester.newToneStyle != newSettings.newToneStyle
        suggester.newToneStyle = newSettings.newToneStyle
        controller.vietnameseEnabled = newSettings.vietnameseEnabled
        controller.updateConfig(newSettings.toEngineConfig())
        applyFlags(currentInputEditorInfo)
        if (toneStyleChanged) controller.refreshSuggestions()
        render()
    }

    private fun applyFlags(info: EditorInfo?) {
        val inputType = info?.inputType ?: InputType.TYPE_NULL
        val imeOptions = info?.imeOptions ?: 0
        val learningReady = userData?.userStore?.isLoaded == true
        controller.flags = SuggestionFlags(
            suggestions = settings.suggestionsEnabled && FieldPolicy.allowsSuggestions(inputType),
            // Trước khi mở khoá, tự sửa chạy với dữ liệu học rỗng (có thể sửa từ người dùng đã học): chấp nhận.
            autocorrect = settings.autocorrectEnabled && FieldPolicy.allowsAutocorrect(inputType),
            shortcuts = settings.shortcutsEnabled && FieldPolicy.allowsSuggestions(inputType),
            learning = settings.learningEnabled && learningReady && FieldPolicy.allowsLearning(inputType, imeOptions),
        )
    }

    private fun ensureDictionaries() {
        if (dictionaryJob?.isActive == true) return
        if (suggester.vietnamese != null && suggester.english != null) return
        val cache = DictionaryCache.shared(this)
        dictionaryJob = scope.launch {
            // Lấy cả hai trước khi chờ để hai file nạp song song; file đã nạp xong (service trước) thì trả ngay.
            val vietnamese = cache.get(VI_DICT)
            val english = cache.get(EN_DICT)
            suggester.vietnamese = vietnamese.await()
            suggester.english = english.await()
            controller.refreshSuggestions()
        }
    }

    /**
     * Nạp dữ liệu học và gõ tắt. CSDL nằm ở vùng chỉ mở được sau khi mở khoá máy: lúc Direct Boot thì gõ không học,
     * gõ tắt dùng danh sách mặc định, và chờ ACTION_USER_UNLOCKED để nạp. Nạp lỗi thì thử lại ở ô nhập sau, nhưng
     * không quá một lần mỗi [LEARNING_RETRY_MS]: mỗi lần thử là cắt bớt và đọc lại toàn bộ CSDL.
     */
    private fun ensureUserData() {
        if (userData != null || userDataJob?.isActive == true) return
        if (!UserManagerCompat.isUserUnlocked(this)) {
            awaitUnlock()
            // Máy có thể vừa mở khoá giữa lúc kiểm tra và lúc đăng ký nhận tin.
            if (!UserManagerCompat.isUserUnlocked(this)) return
        }
        stopAwaitingUnlock()
        if (!learningRetry.allows()) return
        val data = try {
            UserData.get(this)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Không mở được dữ liệu học, tắt học từ", e)
            learningRetry.onFailure()
            return
        }
        userDataJob = scope.launch {
            if (!data.userStore.load()) {
                Log.i(TAG, "nạp dữ liệu học lỗi, sẽ thử lại")
                learningRetry.onFailure()
                return@launch
            }
            Log.i(TAG, "nạp dữ liệu học xong")
            userData = data
            suggester.user = data.userStore
            applyFlags(currentInputEditorInfo)
            controller.refreshSuggestions()
            syncShortcuts(data.shortcuts.shortcuts, shortcutExpander::update) { message, e -> Log.w(TAG, message, e) }
        }
    }

    private fun awaitUnlock() {
        if (unlockReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                learningRetry.open()
                ensureUserData()
            }
        }
        // ACTION_USER_UNLOCKED là tin hệ thống được bảo vệ, chỉ hệ thống gửi được nên EXPORTED không mở thêm gì.
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_USER_UNLOCKED),
            ContextCompat.RECEIVER_EXPORTED,
        )
        unlockReceiver = receiver
    }

    private fun stopAwaitingUnlock() {
        val receiver = unlockReceiver ?: return
        unlockReceiver = null
        try {
            unregisterReceiver(receiver)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Bộ nhận tin mở khoá đã bị gỡ", e)
        }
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
        override fun deleteBackward(before: String?) {
            val ic = currentInputConnection ?: return
            // Ô TYPE_NULL (vd. terminal) chỉ hiểu phím thật.
            if ((currentInputEditorInfo?.inputType ?: InputType.TYPE_NULL) == InputType.TYPE_NULL) return deleteByKey()
            if (!ic.getSelectedText(0).isNullOrEmpty()) {
                ic.commitText("", 1)
                cursor.onCommit("")
                return
            }
            val text = before ?: ic.getTextBeforeCursor(EditorPort.DELETE_LOOKBACK, 0)?.toString() ?: return deleteByKey()
            val length = Graphemes.lastLength(text)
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

        override fun textBeforeCursor(n: Int): String? =
            currentInputConnection?.getTextBeforeCursor(n, 0)?.toString()

        override fun textAfterCursor(n: Int): String? =
            currentInputConnection?.getTextAfterCursor(n, 0)?.toString()

        override fun cursorPosition(): Int? = cursor.position()

        // Con trỏ và vùng soạn không đổi nên ô nhập không báo gì, tracker cũng không cần ghi.
        override fun deleteAfterCursor(length: Int) {
            currentInputConnection?.deleteSurroundingText(0, length)
        }

        // Xoá rồi soạn lại đúng chữ đó, tính từ con trỏ thật, thay cho setComposingRegion theo vị trí tracker đoán.
        // Tracker vẫn ghi vị trí dự đoán: thường là đúng, còn nếu có lần chạm chưa báo thì bản báo của lần chạm sẽ
        // bị coi là dời con trỏ từ bên ngoài và từ được chốt nguyên trạng, chữ trong ô nhập vẫn đúng.
        // Chữ được ghi lại nên mất định dạng app gắn trên từ đó (link, nhắc tên, gạch chân chính tả): chấp nhận được.
        override fun recomposeBeforeCursor(length: Int, text: String): Boolean {
            val ic = currentInputConnection ?: return false
            ic.beginBatchEdit()
            try {
                if (!ic.deleteSurroundingText(length, 0)) return false
                cursor.onDeleteBackward(length)
                if (!ic.setComposingText(text, 1)) return false
                cursor.onSetComposing(text)
                return true
            } finally {
                ic.endBatchEdit()
            }
        }

        // Gộp thành một lần sửa để ô nhập chỉ báo vị trí cuối; tracker vẫn ghi cả bước giữa phòng khi ô nhập không gộp.
        // Người gọi phải finishComposing trước (xem EditorPort): còn vùng soạn thì commitText thay vùng soạn.
        override fun replaceBeforeCursor(length: Int, text: String) {
            val ic = currentInputConnection ?: return
            ic.beginBatchEdit()
            ic.deleteSurroundingText(length, 0)
            cursor.onDeleteBackward(length)
            if (text.isNotEmpty()) {
                ic.commitText(text, 1)
                cursor.onCommit(text)
            }
            ic.endBatchEdit()
        }

        override fun batchEdit(block: () -> Unit) {
            val ic = currentInputConnection ?: return block()
            ic.beginBatchEdit()
            try {
                block()
            } finally {
                ic.endBatchEdit()
            }
        }
    }

    private companion object {
        const val TAG = "ProjectBIme"
        const val VI_DICT = "dict/vi.dict"
        const val EN_DICT = "dict/en.dict"
        const val LEARNING_RETRY_MS = 30_000L

        const val CAP_FLAGS = InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
            InputType.TYPE_TEXT_FLAG_CAP_WORDS or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }
}
```

`Dictionary.load` ném `IOException` khi file sai định dạng (Task 4), nhưng file hỏng kiểu khác hay thiếu bộ nhớ vẫn ném lỗi khác, nên `DictionaryCache` bắt mọi `Throwable` (trừ `CancellationException`): từ điển thiếu/hỏng chỉ làm mất gợi ý. `RoomUserStore.load()` tự bắt lỗi Room (CSDL bị khoá lúc Direct Boot, lỗi I/O) và trả `false`; `load()` phải chạy trong scope `Dispatchers.Main` vì nó ghi bộ nhớ đệm sau khi quay lại.

- [ ] **Step 1b: Lớp phụ, dimens, `SettingsRepository`**

`android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/DictionaryCache.kt`:

```kotlin
package vn.projectb.keyboard.ime

import android.content.Context
import android.util.Log
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import vn.projectb.suggest.Dictionary

/**
 * Từ điển nạp một lần cho cả tiến trình: service bị huỷ rồi tạo lại (đổi bàn phím, hệ thống thu hồi) dùng lại bản đã
 * nạp thay vì đọc lại vài MB từ assets. Mỗi file nạp riêng nên lỗi của file này (kể cả `OutOfMemoryError`) không chặn
 * file kia. File thiếu hay hỏng thì không có từ điển đó, và chỉ thử lại thêm một lần.
 */
internal class DictionaryCache(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val open: (String) -> InputStream,
    private val onError: (String, Throwable) -> Unit,
    private val onLoaded: (String, Long) -> Unit = { _, _ -> },
) {
    private class Entry(val load: Deferred<Dictionary?>, val attempts: Int)

    private val entries = HashMap<String, Entry>()

    @OptIn(ExperimentalCoroutinesApi::class)
    @Synchronized
    fun get(path: String): Deferred<Dictionary?> {
        val entry = entries[path]
        if (entry != null) {
            val failed = entry.load.isCompleted && entry.load.getCompleted() == null
            if (!failed || entry.attempts >= MAX_ATTEMPTS) return entry.load
        }
        val load = scope.async(dispatcher) { load(path) }
        entries[path] = Entry(load, (entry?.attempts ?: 0) + 1)
        return load
    }

    private fun load(path: String): Dictionary? = try {
        val started = System.nanoTime()
        open(path).use { Dictionary.load(it) }.also { onLoaded(path, (System.nanoTime() - started) / NANOS_PER_MS) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        onError(path, e)
        null
    }

    companion object {
        // Cùng tag với service để một lệnh logcat thấy cả việc nạp.
        private const val TAG = "ProjectBIme"
        private const val MAX_ATTEMPTS = 2
        private const val NANOS_PER_MS = 1_000_000L

        @Volatile
        private var shared: DictionaryCache? = null

        fun shared(context: Context): DictionaryCache = shared ?: synchronized(this) {
            // Chỉ giữ AssetManager của Application: cache sống suốt tiến trình, giữ service là giữ luôn view của nó.
            val assets = context.applicationContext.assets
            shared ?: DictionaryCache(
                CoroutineScope(SupervisorJob()),
                Dispatchers.IO,
                { path -> assets.open(path) },
                { path, e -> Log.w(TAG, "Không nạp được từ điển $path", e) },
                { path, ms -> Log.i(TAG, "nạp từ điển ${path.substringAfterLast('/').substringBefore('.')} xong trong $ms ms") },
            ).also { shared = it }
        }
    }
}
```

`android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/RetryGate.kt`:

```kotlin
package vn.projectb.keyboard.ime

/** Giãn các lần thử lại sau khi lỗi: tối đa một lần mỗi [intervalMs], trừ khi [open] (vd. vừa mở khoá máy). */
internal class RetryGate(private val clock: () -> Long, private val intervalMs: Long) {
    private var failedAt: Long? = null

    fun allows(): Boolean = failedAt.let { it == null || clock() - it >= intervalMs }

    fun onFailure() {
        failedAt = clock()
    }

    fun open() {
        failedAt = null
    }
}
```

`android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ShortcutSync.kt`:

```kotlin
package vn.projectb.keyboard.ime

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import vn.projectb.suggest.ShortcutExpander

/**
 * Áp danh sách gõ tắt từ [source] mỗi khi nó đổi. Áp lỗi một bản thì dùng danh sách mặc định và theo dõi tiếp.
 * Đọc lỗi thì luồng dừng: dùng danh sách mặc định, chờ [retryDelayMs] rồi theo dõi lại đúng một lần (lỗi thoáng qua
 * như CSDL bận); lỗi nữa thì giữ danh sách mặc định tới khi service được tạo lại.
 */
internal suspend fun syncShortcuts(
    source: Flow<Map<String, String>>,
    apply: (Map<String, String>) -> Unit,
    retryDelayMs: Long = SHORTCUT_RETRY_MS,
    onError: (String, Throwable) -> Unit,
) {
    repeat(READ_ATTEMPTS) { attempt ->
        var failed = false
        source
            .catch { e ->
                failed = true
                onError("Không đọc được danh sách gõ tắt, dùng mặc định", e)
                emit(ShortcutExpander.DEFAULTS)
            }
            .collect { shortcuts ->
                try {
                    apply(shortcuts)
                } catch (e: RuntimeException) {
                    onError("Không áp được danh sách gõ tắt, dùng mặc định", e)
                    apply(ShortcutExpander.DEFAULTS)
                }
            }
        if (!failed) return
        if (attempt < READ_ATTEMPTS - 1) delay(retryDelayMs)
    }
}

private const val READ_ATTEMPTS = 2
private const val SHORTCUT_RETRY_MS = 5_000L
```

`android/keyboard/src/main/res/values/dimens.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <dimen name="key_row_height">54dp</dimen>
    <dimen name="suggestion_strip_height">40dp</dimen>
</resources>
```

`android/keyboard/src/main/res/values-land/dimens.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Điện thoại xoay ngang chỉ cao khoảng 360dp: giữ chiều cao như lúc dọc thì bàn phím che gần hết ô nhập. -->
<resources>
    <dimen name="key_row_height">40dp</dimen>
    <dimen name="suggestion_strip_height">32dp</dimen>
</resources>
```

`android/keyboard/src/main/res/values-h480dp-land/dimens.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Xét theo chiều cao cửa sổ chứ không theo sw600dp: thứ thiếu khi xoay ngang là chiều cao. Điện thoại nằm ngang chỉ
     cao khoảng 330-430dp, còn máy tính bảng, máy gập mở ra (và cửa sổ đủ cao khi chia màn hình) từ 480dp trở lên vẫn
     dùng phím cỡ thường. -->
<resources>
    <dimen name="key_row_height">54dp</dimen>
    <dimen name="suggestion_strip_height">40dp</dimen>
</resources>
```

`KeyboardView`: `private val rowHeight = resources.getDimension(R.dimen.key_row_height)`. Khoảng đệm thanh điều hướng không còn là padding lấy một lần từ listener: lấy lại khi gắn vào cửa sổ, mỗi lần đo, và mỗi lần bàn phím hiện ra (service gọi `refreshInsets()` ở `onStartInputView` và `onWindowShown`), vì bản gửi insets có thể bị lỡ lúc bàn phím ẩn (mở khoá máy, xoay, đổi kiểu điều hướng). Từ API 30 chiều cao đọc từ `WindowMetrics` hiện tại của cửa sổ IME (`NavigationBarInset`, xem Step 1c): insets cửa sổ IME gửi tới view có thể vẫn là của kiểu điều hướng cũ qua nhiều lần hiện bàn phím. Service cũng đọc lại ở `onConfigurationChanged`. Phần thay khối `init` cũ và `onMeasure` (import `androidx.annotation.VisibleForTesting`):

```kotlin
    /** Inset thanh điều hướng hiện tại (xem [NavigationBarInset]), null nếu chưa biết; khi đó dùng bản insets gửi tới view. */
    @VisibleForTesting
    internal var currentNavInset: () -> Int? = { NavigationBarInset.current(this) }

    private val longPress = Runnable { onLongPressTimeout() }
    private var repeatStartedAt = 0L
    private val repeat = object : Runnable {
        override fun run() {
            val key = pressedKey ?: return
            listener?.onKey(key.spec)
            postDelayed(this, KeyRepeat.intervalMs(SystemClock.uptimeMillis() - repeatStartedAt))
        }
    }

    // Cửa sổ IME vẽ cả dưới thanh điều hướng (nút ẩn/đổi bàn phím nằm đè lên hàng dưới cùng), nên chừa phần inset đó
    // dưới hàng phím; nền vẫn tô kín vì onDraw tô cả vùng đó.
    private var navInset = 0

    init {
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            updateNavInset(insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom)
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
    }

    /**
     * Đọc lại inset thanh điều hướng và xin cửa sổ gửi lại insets. Gọi mỗi khi bàn phím hiện ra: insets có thể đã đổi
     * lúc bàn phím ẩn (mở khoá máy, xoay, đổi kiểu điều hướng) mà bản gửi tới view bị lỡ.
     */
    fun refreshInsets() {
        currentNavInset()?.let(::updateNavInset)
        ViewCompat.requestApplyInsets(this)
    }

    private fun updateNavInset(bottom: Int) {
        if (bottom == navInset) return
        navInset = bottom
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val rows = state?.layout?.rows?.size ?: 4
        // Lấy insets hiện tại của cửa sổ mỗi lần đo, không chỉ tin bản gửi gần nhất: bản gửi có thể bị lỡ.
        currentNavInset()?.let { navInset = it }
        val height = (rows * rowHeight).roundToInt() + navInset
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

```

Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/ViewMetricsTest.kt` (Robolectric, xxhdpi để lộ nhầm px/dp: cỡ chữ gợi ý 16dp, inset thêm dưới hàng phím và đổi theo, insets lỡ dispatch vẫn được lấy lại); `ProjectBImeServiceTest.navigationInsetReachesKeysOnceThroughInputView`.

`SuggestionStripView`: cỡ chữ gợi ý tính ngoài khối `apply` của `TextPaint` (xem Task 19), thêm `@get:VisibleForTesting internal val labelTextSize: Float get() = textPaint.textSize`.

Log INFO tag `ProjectBIme` để kiểm trên máy: `nạp từ điển vi xong trong N ms`, `nạp từ điển en xong trong N ms`, `nạp dữ liệu học xong`, `nạp dữ liệu học lỗi, sẽ thử lại`.

 `SuggestionStripView`: `private val stripHeight = resources.getDimensionPixelSize(R.dimen.suggestion_strip_height)` (import `vn.projectb.keyboard.R`).

`SettingsRepository.get`:

```kotlin
        fun get(context: Context): SettingsRepository = instance ?: synchronized(this) {
            // Lấy ngoài lambda: DataStore giữ produceFile suốt đời tiến trình, bắt `context` vào đó là giữ luôn service
            // (cùng view, từ điển) hay Activity gọi get đầu tiên sau khi chúng đã bị huỷ.
            val app = context.applicationContext
            instance ?: SettingsRepository(
                PreferenceDataStoreFactory.create(
                    // File hỏng thì quay về mặc định, không để ngoại lệ làm sập bàn phím.
                    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                ) {
                    app.createDeviceProtectedStorageContext().preferencesDataStoreFile("keyboard_settings")
                },
            ).also { instance = it }
        }
```

`keyboard/build.gradle.kts`: `testOptions { unitTests.isIncludeAndroidResources = true }`, `testImplementation(libs.robolectric)`, `testImplementation(libs.androidx.test.core)`. Test xem các file test liệt kê ở trên.

- [ ] **Step 1c: Sửa kèm sau review cuối nhánh**

Dấu nháy dùng chung (`:core:suggest`): `UserStore.normalizePrefix`, `Suggester` (tra cứu, tự sửa), `Edits`, `InputController` (ký tự trong từ, học từ) đều đưa mọi kiểu dấu nháy về dấu nháy thẳng; chữ trong ô nhập giữ nguyên. Dấu nháy đứng đầu (không sau chữ cái) là dấu mở ngoặc kép, chữ gõ sau nó là từ mới.

`android/core/suggest/src/main/kotlin/vn/projectb/suggest/Apostrophes.kt`:

```kotlin
package vn.projectb.suggest

/**
 * Dấu nháy nằm trong từ (don't, rock'n'roll). Bàn phím, app và chữ dán vào dùng nhiều ký tự cho cùng một dấu nháy:
 * ' ’ ʼ ‘ ‛ ´ `. Từ điển và dữ liệu học chỉ dùng dấu nháy thẳng, nên mọi chỗ so khớp, tra cứu, học từ đều đưa về nó.
 * Chữ người dùng đã gõ thì giữ nguyên.
 */
object Apostrophes {
    const val STRAIGHT = '\''

    private const val ALL = "'\u2019\u02BC\u2018\u201B\u00B4`"

    fun isApostrophe(c: Char): Boolean = c in ALL

    fun normalize(text: String): String {
        if (text.none(::isApostrophe)) return text
        return buildString(text.length) { for (c in text) append(if (isApostrophe(c)) STRAIGHT else c) }
    }
}
```

`android/core/suggest/src/test/kotlin/vn/projectb/suggest/ApostrophesTest.kt`:

```kotlin
package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApostrophesTest {
    // ’ ʼ ‘ ‛ ´ ` : bàn phím, app và chữ dán vào dùng đủ kiểu cho cùng một dấu nháy trong từ.
    private val variants = listOf("\u2019", "\u02BC", "\u2018", "\u201B", "\u00B4", "`")

    @Test
    fun everyVariantBecomesStraightApostrophe() {
        for (a in variants) {
            assertTrue(Apostrophes.isApostrophe(a[0]), a)
            assertEquals("don't", Apostrophes.normalize("don${a}t"), a)
        }
        assertTrue(Apostrophes.isApostrophe(Apostrophes.STRAIGHT))
        assertFalse(Apostrophes.isApostrophe('"'))
        assertEquals("không", Apostrophes.normalize("không"))
    }
}
```

`android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/NavigationBarInset.kt`:

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowMetrics
import androidx.annotation.RequiresApi
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Chiều cao thanh điều hướng mà bàn phím phải chừa dưới hàng phím. */
internal object NavigationBarInset {
    /**
     * Từ API 30 đọc từ WindowMetrics hiện tại của cửa sổ IME (context của service là WindowContext): sau khi đổi kiểu
     * điều hướng lúc bàn phím ẩn, insets mà cửa sổ IME gửi tới view (và rootWindowInsets) vẫn là của kiểu cũ qua nhiều
     * lần hiện bàn phím, còn WindowMetrics thì đúng. Dưới API 30, hoặc không đọc được, dùng insets của view.
     */
    fun current(view: View): Int? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fromWindowMetrics(view.context)?.let { return it }
        return ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun bottomOf(metrics: WindowMetrics): Int =
        metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom

    // Context không gắn với cửa sổ nào có thể bị từ chối (UnsupportedOperationException...): khi đó dùng insets của view.
    @RequiresApi(Build.VERSION_CODES.R)
    private fun fromWindowMetrics(context: Context): Int? = try {
        context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.let(::bottomOf)
    } catch (e: RuntimeException) {
        null
    }
}
```

`android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/NavigationBarInsetTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.graphics.Insets
import android.graphics.Rect
import android.view.WindowInsets
import android.view.WindowMetrics
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NavigationBarInsetTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun readsNavigationBarFromWindowMetrics() {
        val insets = WindowInsets.Builder()
            .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 126))
            .build()
        assertEquals(126, NavigationBarInset.bottomOf(WindowMetrics(Rect(0, 0, 1080, 2400), insets, 3f)))
    }

    // Từ API 30 đọc từ WindowMetrics hiện tại của cửa sổ, không từ insets đã gửi tới view (có thể là của lần trước).
    @Test
    fun defaultReadDoesNotDependOnViewInsets() {
        val keyboard = KeyboardView(context)
        assertNotNull(keyboard.currentNavInset(), "view chưa gắn vào cửa sổ vẫn phải đọc được từ WindowMetrics")
    }
}
```

Cũng trong lần sửa này (code ở các khối toàn file của `InputController`, `Suggester`, `ShortcutExpander`, `UserStore` đã cập nhật):
- Mẩu sau dấu nháy (`t` của `don't` ở chế độ tiếng Việt) hay dính chữ trước (`x` của `a1x`): thanh gợi ý chỉ có chính mẩu đó, chọn nó không học.
- Enter học từ cuối (kèm từ đứng trước) nhưng giữ đúng chữ: không gõ tắt, không tự sửa. Nút Gửi của app đi qua `commitAsShown` thì không học.
- Chốt từ có thay chữ (gõ tắt, tự sửa) là một `batchEdit`.
- `ShortcutExpander` so chữ tắt và chữ gõ ở kiểu dấu cũ, nên đổi kiểu dấu không làm chữ tắt `hoà`/`hòa` mất tác dụng.
- Ký tự vô hình trong mã (U+0080, NBSP, dấu kết hợp) viết bằng escape `\u`.

- [ ] **Step 2: Build và chạy toàn bộ test**

Run: `GW :keyboard:testDebugUnitTest :keyboard:lintDebug :core:data:testDebugUnitTest :app:assembleDebug assembleDebug test`
Expected: `BUILD SUCCESSFUL`, mọi test PASS.

- [ ] **Step 3: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/keyboard android/core/data/src/main/kotlin/vn/projectb/data/SettingsRepository.kt android/core/data/src/test/kotlin/vn/projectb/data/SettingsRepositoryLeakTest.kt && git commit -m "feat(keyboard): IME có thanh gợi ý, nạp từ điển lười, học từ sau khi mở khoá máy" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 21: App cài đặt: công tắc gợi ý, xoá dữ liệu đã học, màn hình gõ tắt

**Files:**
- Create: `android/app/src/main/kotlin/vn/projectb/app/ShortcutInput.kt`
- Create: `android/app/src/main/kotlin/vn/projectb/app/ShortcutScreen.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/SetupScreen.kt` (thay toàn bộ)
- Modify: `android/app/src/main/kotlin/vn/projectb/app/MainActivity.kt` (thay toàn bộ)
- Test: `android/app/src/test/kotlin/vn/projectb/app/ShortcutInputTest.kt`

**Phụ thuộc:** Task 12, 13. Song song được với Task 10, 16.

Chữ tắt chỉ gồm chữ cái vì bộ soạn từ chỉ gom chữ cái thành từ: chữ tắt có số hay ký hiệu sẽ không bao giờ khớp.

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShortcutInputTest {
    @Test
    fun acceptsLetterAbbreviations() {
        assertNull(ShortcutInput.validate("hn", "Hà Nội"))
        assertNull(ShortcutInput.validate(" sđt ", "số điện thoại"))
        assertNull(ShortcutInput.validate("a".repeat(16), "x"))
    }

    @Test
    fun rejectsWithReason() {
        assertEquals("Chưa nhập chữ tắt", ShortcutInput.validate("  ", "Hà Nội"))
        assertEquals("Chữ tắt không được có dấu cách", ShortcutInput.validate("h n", "Hà Nội"))
        assertEquals("Chữ tắt chỉ gồm chữ cái", ShortcutInput.validate("hn1", "Hà Nội"))
        assertEquals("Chữ tắt dài tối đa 16 ký tự", ShortcutInput.validate("a".repeat(17), "x"))
        assertEquals("Chưa nhập nội dung thay thế", ShortcutInput.validate("hn", "   "))
    }

    @Test
    fun decomposedInputIsNormalizedBeforeValidating() {
        val nfd = java.text.Normalizer.normalize("hà", java.text.Normalizer.Form.NFD)
        assertNull(ShortcutInput.validate(nfd, "x"))
        assertEquals("hà", ShortcutInput.normalizeAbbreviation(" $nfd "))
        assertEquals("Hà Nội", ShortcutInput.normalizeExpansion(java.text.Normalizer.normalize("Hà Nội", java.text.Normalizer.Form.NFD)))
    }

    @Test
    fun limitsExpansionLength() {
        assertNull(ShortcutInput.validate("hn", "a".repeat(200)))
        assertEquals("Nội dung thay thế dài tối đa 200 ký tự", ShortcutInput.validate("hn", "a".repeat(201)))
    }

    @Test
    fun detectsExistingKeyTheWayRepositoryStoresIt() {
        val nfd = java.text.Normalizer.normalize("Hà", java.text.Normalizer.Form.NFD)
        assertTrue(ShortcutInput.replacesExisting(" $nfd ", setOf("hà")))
        assertFalse(ShortcutInput.replacesExisting("hn", setOf("ko")))
        assertFalse(ShortcutInput.replacesExisting("", setOf("")))
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `GW :app:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'ShortcutInput'` (hoặc `normalizeAbbreviation`, `replacesExisting` nếu `ShortcutInput` đã có bản cũ).

- [ ] **Step 3: `ShortcutInput.kt`**

```kotlin
package vn.projectb.app

import java.text.Normalizer
import java.util.Locale

object ShortcutInput {
    const val MAX_LENGTH = 16
    const val MAX_EXPANSION_LENGTH = 200

    // Bàn phím gõ ra NFC; chữ dán vào hoặc gõ từ bàn phím khác có thể là NFD (a + dấu rời) và sẽ không khớp từ đang gõ.
    fun normalizeAbbreviation(abbreviation: String): String = Normalizer.normalize(abbreviation, Normalizer.Form.NFC).trim()

    fun normalizeExpansion(expansion: String): String = Normalizer.normalize(expansion, Normalizer.Form.NFC).trim()

    /** Có đang ghi đè một gõ tắt đã có không. Khoá so theo cách repository lưu: bỏ khoảng trắng hai đầu và hạ chữ thường. */
    fun replacesExisting(abbreviation: String, existingKeys: Set<String>): Boolean {
        val key = normalizeAbbreviation(abbreviation).lowercase(Locale.ROOT)
        return key.isNotEmpty() && key in existingKeys
    }

    /** Lý do không lưu được cặp gõ tắt này, hoặc null nếu hợp lệ. Cả hai ô được chuẩn hoá NFC trước khi xét. */
    fun validate(abbreviation: String, expansion: String): String? {
        val trimmed = normalizeAbbreviation(abbreviation)
        val body = normalizeExpansion(expansion)
        return when {
            trimmed.isEmpty() -> "Chưa nhập chữ tắt"
            trimmed.any { it.isWhitespace() } -> "Chữ tắt không được có dấu cách"
            !trimmed.all { it.isLetter() } -> "Chữ tắt chỉ gồm chữ cái"
            trimmed.length > MAX_LENGTH -> "Chữ tắt dài tối đa $MAX_LENGTH ký tự"
            body.isEmpty() -> "Chưa nhập nội dung thay thế"
            body.length > MAX_EXPANSION_LENGTH -> "Nội dung thay thế dài tối đa $MAX_EXPANSION_LENGTH ký tự"
            else -> null
        }
    }
}
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: `GW :app:testDebugUnitTest`
Expected: PASS (5 test trong `ShortcutInputTest`, `SetupStatusTest` vẫn PASS).

- [ ] **Step 5: `ShortcutScreen.kt`**

```kotlin
package vn.projectb.app

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.projectb.data.ShortcutRepository

private const val TAG = "ShortcutScreen"

@Composable
fun ShortcutScreen(repository: ShortcutRepository, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val shortcuts by repository.shortcuts.collectAsState(initial = emptyMap())
    val scope = rememberCoroutineScope()
    var abbreviation by rememberSaveable { mutableStateOf("") }
    var expansion by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun save() {
        error = ShortcutInput.validate(abbreviation, expansion)
        if (error != null) return
        val newAbbreviation = ShortcutInput.normalizeAbbreviation(abbreviation)
        val newExpansion = ShortcutInput.normalizeExpansion(expansion)
        scope.launch {
            try {
                repository.put(newAbbreviation, newExpansion)
                abbreviation = ""
                expansion = ""
            } catch (e: SQLiteException) {
                Log.w(TAG, "Không lưu được gõ tắt", e)
                error = "Không lưu được, thử lại sau"
            }
        }
    }

    fun delete(abbreviation: String) {
        scope.launch {
            try {
                repository.delete(abbreviation)
            } catch (e: SQLiteException) {
                Log.w(TAG, "Không xoá được gõ tắt", e)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                // Mũi tên chỉ để trang trí, TalkBack chỉ đọc "Quay lại".
                Text("←", Modifier.clearAndSetSemantics { })
                Text(" Quay lại")
            }
            Text("Gõ tắt", style = MaterialTheme.typography.headlineSmall)
        }
        Text("Gõ chữ tắt rồi dấu cách hoặc dấu câu để bung ra. Xoá lùi ngay sau đó để lấy lại chữ tắt. Gõ tắt chỉ hoạt động khi đang gõ tiếng Việt.")
        OutlinedTextField(
            value = abbreviation,
            onValueChange = {
                abbreviation = it
                error = null
            },
            label = { Text("Chữ tắt (vd. hn)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = expansion,
            onValueChange = {
                expansion = it
                error = null
            },
            label = { Text("Thay bằng (vd. Hà Nội)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (error == null && ShortcutInput.replacesExisting(abbreviation, shortcuts.keys)) {
            Text("Sẽ thay gõ tắt đã có", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        Button(onClick = ::save) { Text("Thêm hoặc sửa") }
        LazyColumn(Modifier.weight(1f)) {
            items(shortcuts.entries.sortedBy { it.key }, key = { it.key }) { (short, full) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(short, Modifier.width(96.dp), fontWeight = FontWeight.Bold)
                    Text(full, Modifier.weight(1f))
                    TextButton(
                        onClick = { delete(short) },
                        modifier = Modifier.semantics { contentDescription = "Xoá gõ tắt $short" },
                    ) { Text("Xoá") }
                }
            }
        }
    }
}
```

- [ ] **Step 6: `SetupScreen.kt` (thay toàn bộ)**

```kotlin
package vn.projectb.app

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData
import vn.projectb.vietnamese.InputMethod

private const val TAG = "SetupScreen"

@Composable
fun SetupScreen(
    step: SetupStep,
    repository: SettingsRepository,
    userData: UserData,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onOpenShortcuts: () -> Unit,
) {
    // null cho tới khi đọc xong, để các công tắc không hiện "bật" một khung hình theo giá trị mặc định.
    val loaded by repository.settings.collectAsState(initial = null)
    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var testText by rememberSaveable { mutableStateOf("") }
    var passwordText by rememberSaveable { mutableStateOf("") }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        scope.launch {
            try {
                repository.update(transform)
            } catch (e: IOException) {
                Log.w(TAG, "Không lưu được cài đặt", e)
            }
        }
    }

    val settings = loaded
    Box(Modifier.fillMaxSize()) {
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

            if (settings != null) {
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

                Text("Gợi ý và tự sửa", style = MaterialTheme.typography.titleMedium)
                SwitchRow("Hiện gợi ý từ", settings.suggestionsEnabled) { v -> update { it.copy(suggestionsEnabled = v) } }
                SwitchRow("Tự sửa lỗi gõ khi bấm dấu cách", settings.autocorrectEnabled) { v -> update { it.copy(autocorrectEnabled = v) } }
                SwitchRow("Học từ bạn hay gõ", settings.learningEnabled) { v -> update { it.copy(learningEnabled = v) } }
                SwitchRow("Gõ tắt (ko → không), chỉ khi gõ tiếng Việt", settings.shortcutsEnabled) { v -> update { it.copy(shortcutsEnabled = v) } }
                OutlinedButton(onClick = onOpenShortcuts, modifier = Modifier.fillMaxWidth()) { Text("Sửa danh sách gõ tắt") }
                OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth()) { Text("Xoá dữ liệu đã học") }
            }

            OutlinedTextField(
                value = testText,
                onValueChange = { testText = it },
                label = { Text("Gõ thử ở đây") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = passwordText,
                onValueChange = { passwordText = it },
                label = { Text("Gõ thử ô mật khẩu (không gợi ý, không học)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
        }
        SnackbarHost(snackbarHost, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Xoá dữ liệu đã học?") },
            text = { Text("Bàn phím sẽ quên mọi từ và cặp từ đã học, cả những từ bạn đã giữ lại khi hoàn tác tự sửa. Danh sách gõ tắt không bị xoá. Không khôi phục lại được.") },
            confirmButton = {
                TextButton(onClick = {
                    userData.userStore.clearLearned()
                    confirmClear = false
                    scope.launch { snackbarHost.showSnackbar("Đã xoá") }
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Huỷ") } },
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
    // toggleable ở cả hàng: TalkBack đọc nhãn cùng công tắc và chạm vào nhãn cũng bật/tắt được.
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

private fun methodLabel(method: InputMethod): String = when (method) {
    InputMethod.TELEX -> "Telex (aa → â, s → sắc)"
    InputMethod.VNI -> "VNI (a6 → â, a1 → á)"
    InputMethod.VIQR -> "VIQR (a^ → â, a' → á)"
}
```

`clearLearned()` xoá bộ nhớ đệm và ghi xoá xuống Room ở luồng nền (Task 11). App và IME cùng một tiến trình nên dùng chung `UserData`: IME quên ngay, không cần khởi động lại.

- [ ] **Step 7: `MainActivity.kt` (thay toàn bộ)**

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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData
import vn.projectb.keyboard.ime.ProjectBImeService

class MainActivity : ComponentActivity() {
    private var setupStep by mutableStateOf(SetupStep.ENABLE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = SettingsRepository.get(this)
        // Activity của app chỉ chạy sau khi máy đã mở khoá, nên mở CSDL học từ ở đây là an toàn.
        val userData = UserData.get(this)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    var showShortcuts by rememberSaveable { mutableStateOf(false) }
                    if (showShortcuts) {
                        ShortcutScreen(repository = userData.shortcuts, onBack = { showShortcuts = false })
                    } else {
                        SetupScreen(
                            step = setupStep,
                            repository = repository,
                            userData = userData,
                            onOpenImeSettings = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                            onShowImePicker = { getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() },
                            onOpenShortcuts = { showShortcuts = true },
                        )
                    }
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

- [ ] **Step 8: Chạy test và build**

Run: `GW :app:testDebugUnitTest :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`, mọi test của `:app` PASS.

- [ ] **Step 9: Commit**

```bash
cd "/e/Personal Project/ProjectB" && git add android/app && git commit -m "feat(app): công tắc gợi ý và tự sửa, xoá dữ liệu đã học, màn hình sửa gõ tắt" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 22: Kiểm tra trên emulator

**Files:** không sửa code (trừ khi phát hiện lỗi; lỗi thì quay lại task tương ứng, viết test tái hiện trước rồi mới sửa).

**Phụ thuộc:** mọi task trước, kể cả Task 10 (cần `vi.dict`, `en.dict` thật).

**Bắt buộc:** task này kết thúc bằng việc tắt emulator (Step 7). Dù các bước giữa chừng hỏng hay phải dừng sớm, vẫn chạy Step 7 trước khi báo cáo. Không để emulator chạy.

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
cd "/e/Personal Project/ProjectB/android" && JAVA_HOME="/c/Program Files/Java/jdk-21.0.10" ./gradlew :app:installDebug && adb shell ime enable vn.projectb.keyboard/.ime.ProjectBImeService && adb shell ime set vn.projectb.keyboard/.ime.ProjectBImeService && adb shell settings put secure show_ime_with_hard_keyboard 1 && adb shell am start -n vn.projectb.keyboard/vn.projectb.app.MainActivity
```

Expected: `Input method ... enabled`, `Input method ... selected`, app mở ra, hai thẻ hướng dẫn đều có dấu ✓, có mục "Gợi ý và tự sửa" với 4 công tắc đang bật và hai nút "Sửa danh sách gõ tắt", "Xoá dữ liệu đã học".
Lưu ý: `am force-stop` sẽ bỏ chọn bàn phím, nên chạy lại `ime enable` và `ime set` sau đó.

- [ ] **Step 3: Chạm vào ô "Gõ thử", chụp màn hình**

```bash
mkdir -p "/e/Personal Project/ProjectB/android/build/screens" && adb exec-out screencap -p > "/e/Personal Project/ProjectB/android/build/screens/m2a-setup.png"
```

Xem ảnh để lấy toạ độ ô "Gõ thử", `adb shell input tap <x> <y>`, rồi chụp lại thành `android/build/screens/m2a-keyboard.png`.
Expected: phía trên bàn phím có thanh gợi ý cao 40dp, cùng màu nền với bàn phím (đang trống). Từ ảnh này tính tâm các phím (hàng cao 54dp, bàn phím sát đáy) và tâm 3 ô gợi ý (mỗi ô rộng 1/3 màn hình) để dùng cho các bước sau.

- [ ] **Step 4: Gợi ý, đoán từ, gõ tắt, tự sửa, mở lại từ** (mỗi mục chụp một ảnh `m2a-<số>.png`; giữa các mục xoá sạch ô nhập bằng cách giữ ⌫)

1. Gõ `k h o n g` (chữ K tự viết hoa đầu câu): ô giữa thanh gợi ý là `Không` (chữ đậm). Chạm ô giữa: ô nhập thành `Không ` và thanh gợi ý hiện các từ hay đi sau "không" (không kiểm tên từ cụ thể, chỉ cần có ít nhất một từ).
2. Gõ `k o` rồi dấu cách: ra `Không `. Bấm ⌫ một lần: ra `Ko`, không còn dấu cách.
3. Gõ `d d c` rồi dấu cách: ra `Được `.
4. Bấm 🌐 sang English. Gõ `t e h` rồi dấu cách: ra `The `. Bấm ⌫: ra `Teh`. Gõ dấu cách rồi `t e h` và dấu cách lần nữa: lần này giữ nguyên `Teh teh ` (từ đã hoàn tác được nhớ). Bấm 🌐 về tiếng Việt.
5. Gõ `c h a o` rồi dấu cách, bấm ⌫, gõ `f`: ra `Chào` (từ được mở lại, dấu huyền đặt vào từ cũ).
6. Gõ `v i e e t` rồi chạm vào giữa chữ `iê` để dời con trỏ, gõ `a`: chữ `a` chèn vào giữa, từ không bị gộp hay mất chữ.

- [ ] **Step 5: Quyền riêng tư và cài đặt** (mỗi mục chụp một ảnh)

1. Chạm ô "Gõ thử ô mật khẩu": thanh gợi ý trống. Gõ `z a l o` dấu cách `z a l o` dấu cách: thanh gợi ý vẫn trống suốt lúc gõ, phím cách ghi "English" (ô mật khẩu không gõ tiếng Việt như M1).
2. Quay lại ô "Gõ thử", xoá sạch, gõ `z a`: thanh gợi ý **không** có `zalo` (chữ gõ ở ô mật khẩu không được học).
3. Vẫn ở ô "Gõ thử": gõ tiếp `l o` dấu cách `z a l o` dấu cách, rồi `z a`: lần này có `zalo` trong thanh gợi ý (gõ 2 lần ở ô thường thì được học).
4. Bấm "Xoá dữ liệu đã học", xác nhận "Xoá". Quay lại ô "Gõ thử", xoá sạch, gõ `z a`: không còn `zalo`.
5. Tắt "Hiện gợi ý từ": gõ `k h o n g` thì thanh gợi ý trống. Bật lại.
6. Bấm "Sửa danh sách gõ tắt", thêm `hn` → `Hà Nội`, bấm "← Quay lại". Trong ô "Gõ thử" gõ `h n` dấu cách: ra `Hà Nội `.

- [ ] **Step 6: Chạy lại toàn bộ test lần cuối**

Run: `GW test`
Expected: `BUILD SUCCESSFUL`, mọi test PASS (kể cả `DictionaryBenchmarkTest` vì đã có từ điển thật).

- [ ] **Step 7: Tắt emulator** (luôn chạy, kể cả khi các bước trên hỏng)

```bash
adb emu kill; sleep 5; adb devices
```

Expected: `adb devices` không còn dòng `emulator-5554`. Còn thì chạy lại `adb emu kill`; vẫn còn thì báo người dùng.

- [ ] **Step 8: Báo cáo**

Báo người dùng: những gì chạy được (kèm đường dẫn ảnh chụp trong `android/build/screens/`), những gì chưa kiểm được trên emulator (Zalo, Messenger, Chrome theo spec mục 10, và tốc độ gợi ý trên máy thật tầm trung), mọi lỗi đã gặp, và xác nhận emulator đã tắt.

---

## Tự rà soát (đối chiếu spec)

| Yêu cầu | Task |
|---|---|
| Quyết định 1: Leipzig `vie_news`/`eng_news` 300K, hỏi người dùng trước khi tải, `corpus/` bị gitignore, `NOTICE.txt`, mỗi file dưới ~4MB | 10 |
| Quyết định 2: `:tools:dictbuilder` (NFC, chữ thường, tách theo chữ cái, EN giữ dấu nháy, VI chỉ giữ âm tiết, cắt VI 10k/300k, EN 50k/200k) | 1 (`isSyllable`), 9 |
| Quyết định 3: định dạng nhị phân có header/version, từ sắp xếp + tần suất log 1 byte, chỉ mục không dấu, bảng bigram có offset; tra tiền tố có dấu, không dấu, từ tiếp theo; benchmark dưới 5ms, bỏ qua khi thiếu file | 4, 10 |
| Quyết định 4: `suggest(prev, composing, language)` tối đa 3 kết quả TYPED/COMPLETION/CORRECTION/NEXT; chế độ VI thêm gợi ý EN cho từ nước ngoài | 6, 16 |
| Quyết định 5: tự sửa thận trọng (từ lạ, Damerau 1, ưu tiên phím kề, ngưỡng tần suất, gấp 4 lần ứng viên thứ hai), khôi phục dấu VI chỉ là gợi ý, xoá lùi ngay sau để hoàn tác | 7, 17 |
| Quyết định 6: `UserStore` + bản trong bộ nhớ; Room 4 bảng, test Robolectric; IME nạp vào bộ nhớ, ghi nền; không học ở ô mật khẩu, `IME_FLAG_NO_PERSONALIZED_LEARNING`, máy chưa mở khoá, khi tắt cài đặt | 5, 11, 12, 14, 16, 20 |
| Quyết định 7: `ShortcutExpander` với 10 chữ tắt mặc định, giữ hoa thường, bắt được `ddc`, `sdt` | 8, 12, 17 |
| Quyết định 8: `VietnameseEngine.restore(word)` | 2 |
| Quyết định 9: mở lại từ khi gõ chữ cái hoặc xoá lùi dấu cách; `EditorPort` thêm đọc chữ trước con trỏ, đặt vùng soạn, thay chữ trước con trỏ; `CursorTracker` theo dõi các thao tác này | 15, 18 |
| Quyết định 10: thanh gợi ý ~40dp, 3 ô, tốt nhất ở giữa; chọn thì chốt từ + dấu cách rồi đoán từ tiếp; từ điển nạp lười | 16, 19, 20 |
| Quyết định 11: `SuggestionListener`, cờ bật tắt, `FieldPolicy.allowsSuggestions/allowsAutocorrect/allowsLearning` | 14, 16 |
| Quyết định 12: 4 công tắc, nút "Xoá dữ liệu đã học", màn hình "Gõ tắt" tối giản | 13, 21 |
| Quyết định 13: kiểm trên emulator, kết thúc bằng `adb emu kill` | 22 |
| Spec 4: từ điển VI (âm tiết, từ ghép, tần suất, bigram), EN theo tần suất, nguồn mở có giấy phép tương thích | 9, 10 (từ ghép phủ bằng bigram âm tiết, xem "Cấu trúc file"; giấy phép kiểm ở Task 10 trước khi tải) |
| Spec 4: "trie nhị phân dựng lúc build, đóng gói trong `assets`" | 4, 9, 10: mảng từ đã sắp xếp + tìm nhị phân thay cho trie (theo quyết định 3); dựng bằng công cụ rồi commit file, không chạy lúc Gradle build vì corpus vài trăm MB |
| Spec 4: gợi ý tiền tố có dấu, không dấu, đoán từ tiếp bằng bigram sau dấu cách | 3, 4, 6, 16 |
| Spec 4: tự sửa chỉ khi gõ dấu cách, độ tin cậy cao, xoá lùi ngay sau thì hoàn tác | 7, 17 (thêm cả dấu câu, như gõ tắt) |
| Spec 4: học unigram/bigram trong Room, nút xoá dữ liệu học | 5, 11, 16, 21 |
| Spec 4: từ điển cá nhân (thêm, xoá từ) | Dữ liệu và API ở 5, 11; tự thêm khi hoàn tác tự sửa ở 17; màn hình để M3 |
| Spec 4: gõ tắt khi dấu cách hoặc dấu câu, có danh sách mặc định, người dùng sửa được | 8, 12, 17, 21 |
| Spec 4: mỗi lần gợi ý dưới 5ms | 10 (benchmark JVM); máy thật kiểm ở Task 22 Step 8 |
| Spec 4 quyền riêng tư: không gửi nội dung gõ lên mạng; không học ở ô mật khẩu và `IME_FLAG_NO_PERSONALIZED_LEARNING` | Không task nào thêm quyền mạng; 14, 16, 20, 22 |
| Spec 5.2: thanh trên cùng hiện gợi ý khi đang gõ | 19, 20 (thanh công cụ khi không gõ: M2b) |
| Spec 5.3: nhóm "Gợi ý và tự sửa", "Gõ tắt"; DataStore, IME theo dõi qua Flow | 13, 20, 21 |
| Spec 9: IME không sập; lỗi từ điển, gợi ý, Room chỉ làm mất gợi ý hoặc mất học | 4 (`rejectsForeignFiles`), 16 (`suggestionErrorsAreSwallowed`), 20 |
| Spec 9: Direct Boot, tắt học từ tới khi mở khoá | 12 (CSDL ở vùng credential-protected), 20 (`isUserUnlocked`, `isLoaded`) |
| Spec 10: `:core:suggest` test thứ tự gợi ý, benchmark dưới 5ms | 6, 7, 10 |
| Spec 10: `:core:data` test Room | 11, 12 |
| Spec 10: `:keyboard` test trên JVM thuần qua `EditorPort`/`CursorTracker`, không Robolectric | 14–19 |
| Spec 10: thử thủ công trên emulator | 22 |
| Spec 11-M2: gợi ý, tự sửa, gõ tắt (nhấn giữ, cử chỉ, emoji, clipboard để M2b) | Toàn bộ kế hoạch |

