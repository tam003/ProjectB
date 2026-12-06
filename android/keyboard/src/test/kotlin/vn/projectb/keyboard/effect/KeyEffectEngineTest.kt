package vn.projectb.keyboard.effect

import vn.projectb.data.KeyEffectType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeyEffectEngineTest {
    @Test
    fun ripplePoolOverwritesOldestWithoutOverflow() {
        val engine = KeyEffectEngine()
        repeat(25) { i ->
            engine.onKeyPress(
                effect = KeyEffectType.RIPPLE,
                cx = 10f + i,
                cy = 20f + i,
                left = 0f,
                top = 0f,
                right = 60f,
                bottom = 50f,
                nowMs = 1_000L + i,
            )
            // Đẩy nhẹ thời gian mỗi lần bấm để xác định rõ slot cũ nhất.
            engine.step(KeyEffectType.RIPPLE, 1_000L + i + 1L)
        }

        val active = engine.ripples.filter { it.active }
        assertEquals(KeyEffectEngine.RIPPLE_POOL_SIZE, active.size)
        // Các ripple mới nhất (từ i = 9..24) phải còn giữ lại, cũ hơn (0..8) bị ghi đè.
        assertTrue(active.any { it.cx == 10f + 24 })
        assertFalse(active.any { it.cx == 10f })
    }

    @Test
    fun particlePoolOverwritesOldestWithoutOverflow() {
        val engine = KeyEffectEngine()
        repeat(12) { i ->
            engine.onKeyPress(
                effect = KeyEffectType.STAR,
                cx = 50f + i,
                cy = 100f,
                left = 20f,
                top = 75f,
                right = 80f,
                bottom = 125f,
                nowMs = 2_000L + i * 5L,
            )
            engine.step(KeyEffectType.STAR, 2_000L + i * 5L + 2L)
        }

        val activeCount = engine.particles.count { it.active }
        assertEquals(KeyEffectEngine.PARTICLE_POOL_SIZE, activeCount)
    }

    @Test
    fun glowPoolOverwritesOldestWithoutOverflow() {
        val engine = KeyEffectEngine()
        repeat(18) { i ->
            engine.onKeyPress(
                effect = KeyEffectType.KEY_GLOW,
                cx = 50f,
                cy = 50f,
                left = i.toFloat(),
                top = 10f,
                right = i + 40f,
                bottom = 60f,
                nowMs = 3_000L + i,
            )
            engine.step(KeyEffectType.KEY_GLOW, 3_000L + i + 1L)
        }

        val active = engine.glows.filter { it.active }
        assertEquals(KeyEffectEngine.GLOW_POOL_SIZE, active.size)
        assertTrue(active.any { it.left == 17f })
        assertFalse(active.any { it.left == 0f })
    }

    @Test
    fun rippleAndGlowExpireCleanlyAndStepReturnsFalse() {
        val engine = KeyEffectEngine()
        engine.onKeyPress(KeyEffectType.RIPPLE, 50f, 50f, 10f, 20f, 90f, 80f, nowMs = 1_000L)
        assertTrue(engine.hasActiveEffects)

        var now = 1_000L
        repeat(19) {
            now += 16L
            assertTrue(engine.step(KeyEffectType.RIPPLE, now))
        }
        // Tổng 20 * 16 = 320ms -> đúng hạn tắt của RIPPLE.
        now += 16L
        assertFalse(engine.step(KeyEffectType.RIPPLE, now))
        assertFalse(engine.hasActiveEffects)

        engine.onKeyPress(KeyEffectType.KEY_GLOW, 50f, 50f, 10f, 20f, 90f, 80f, nowMs = 2_000L)
        assertTrue(engine.hasActiveEffects)
        now = 2_000L
        repeat(16) {
            now += 16L
            assertTrue(engine.step(KeyEffectType.KEY_GLOW, now))
        }
        // 17 * 16 = 272ms >= 260ms -> KEY_GLOW tắt hẳn.
        now += 16L
        assertFalse(engine.step(KeyEffectType.KEY_GLOW, now))
        assertFalse(engine.hasActiveEffects)
    }

    @Test
    fun starAndHeartBurstUpwardWhileSnowFloatsDownwardAndBothExpire() {
        for (effect in listOf(KeyEffectType.STAR, KeyEffectType.HEART)) {
            val engine = KeyEffectEngine()
            val startCy = 200f
            engine.onKeyPress(effect, 100f, startCy, 70f, 170f, 130f, 230f, nowMs = 500L)
            val initialY = engine.particles.filter { it.active }.map { it.y }
            assertEquals(6, initialY.size)
            assertTrue(engine.particles.filter { it.active }.all { it.vy < 0f }, "$effect phải bắn lên trên (vy < 0)")

            assertTrue(engine.step(effect, 516L))
            val movedY = engine.particles.filter { it.active }.map { it.y }
            for (idx in initialY.indices) {
                assertTrue(movedY[idx] < initialY[idx], "$effect hạt $idx phải bay lên khi mới chạm")
            }

            var t = 516L
            var stillActive = true
            repeat(60) {
                t += 16L
                stillActive = engine.step(effect, t)
            }
            assertFalse(stillActive, "$effect phải tắt sau thời gian sống")
            assertFalse(engine.hasActiveEffects)
        }

        val snow = KeyEffectEngine()
        snow.onKeyPress(KeyEffectType.SNOW, 100f, 200f, 70f, 170f, 130f, 230f, nowMs = 500L)
        val initialSnowY = snow.particles.filter { it.active }.map { it.y }
        assertEquals(6, initialSnowY.size)
        assertTrue(snow.particles.filter { it.active }.all { it.vy > 0f }, "SNOW phải rơi nhẹ xuống dưới (vy > 0)")

        assertTrue(snow.step(KeyEffectType.SNOW, 516L))
        val movedSnowY = snow.particles.filter { it.active }.map { it.y }
        for (idx in initialSnowY.indices) {
            assertTrue(movedSnowY[idx] > initialSnowY[idx], "SNOW hạt $idx phải rơi xuống")
        }

        var t = 516L
        var stillActive = true
        repeat(70) {
            t += 16L
            stillActive = snow.step(KeyEffectType.SNOW, t)
        }
        assertFalse(stillActive)
        assertFalse(snow.hasActiveEffects)
    }

    @Test
    fun stepClampsLargeClockJumpsAndHandlesBackwardClock() {
        val engine = KeyEffectEngine()
        engine.onKeyPress(KeyEffectType.STAR, 100f, 200f, 70f, 170f, 130f, 230f, nowMs = 1_000L)
        // Nhảy vọt 10 giây trong một khung hình: chỉ được tính tối đa 64ms để hạt không dịch chuyển tức thời.
        assertTrue(engine.step(KeyEffectType.STAR, 11_000L))
        val firstActive = engine.particles.first { it.active }
        assertEquals(64f, firstActive.ageMs)

        // Đồng hồ giật lùi không được làm âm ageMs hoặc hỏng trạng thái.
        assertTrue(engine.step(KeyEffectType.STAR, 10_500L))
        assertEquals(64f, firstActive.ageMs)
    }

    @Test
    fun rgbBorderReturnsTrueAdvancesPhaseAndWrapsAround360() {
        val engine = KeyEffectEngine()
        assertTrue(engine.step(KeyEffectType.RGB_BORDER, 1_000L))
        assertEquals(0f, engine.rgbPhase)

        // Bước từng 50ms trong 3000ms (= 60 bước): mỗi bước quay 6°, quay đủ 1 vòng sẽ xoay vòng về quanh 0°.
        var t = 1_000L
        repeat(59) {
            t += 50L
            assertTrue(engine.step(KeyEffectType.RGB_BORDER, t))
        }
        assertEquals(354f, engine.rgbPhase, 0.01f)

        t += 50L
        assertTrue(engine.step(KeyEffectType.RGB_BORDER, t))
        assertTrue(engine.rgbPhase < 1f, "Pha RGB phải quay vòng qua 360°, thực tế=${engine.rgbPhase}")
    }

    @Test
    fun clearAndNoneStopAnimationsImmediately() {
        val engine = KeyEffectEngine()
        engine.onKeyPress(KeyEffectType.NONE, 50f, 50f, 0f, 0f, 100f, 50f, nowMs = 100L)
        assertFalse(engine.hasActiveEffects)
        assertFalse(engine.step(KeyEffectType.NONE, 116L))

        engine.onKeyPress(KeyEffectType.RIPPLE, 50f, 50f, 0f, 0f, 100f, 50f, nowMs = 200L)
        engine.onKeyPress(KeyEffectType.STAR, 50f, 50f, 0f, 0f, 100f, 50f, nowMs = 200L)
        engine.onKeyPress(KeyEffectType.KEY_GLOW, 50f, 50f, 0f, 0f, 100f, 50f, nowMs = 200L)
        engine.step(KeyEffectType.RGB_BORDER, 250L)
        assertTrue(engine.hasActiveEffects)
        assertTrue(engine.rgbPhase > 0f)

        engine.clear()
        assertFalse(engine.hasActiveEffects)
        assertEquals(0f, engine.rgbPhase)
        assertTrue(engine.ripples.none { it.active })
        assertTrue(engine.particles.none { it.active })
        assertTrue(engine.glows.none { it.active })
        assertFalse(engine.step(KeyEffectType.NONE, 300L))
    }

    @Test
    fun seasonalAndNatureEffectsMoveInExpectedDirectionAndExpire() {
        for (falling in listOf(KeyEffectType.SAKURA, KeyEffectType.MAPLE_LEAF, KeyEffectType.RAIN)) {
            val engine = KeyEffectEngine()
            engine.onKeyPress(falling, 100f, 100f, 70f, 70f, 130f, 130f, nowMs = 500L)
            val active = engine.particles.filter { it.active }
            assertEquals(KeyEffectEngine.PARTICLES_PER_PRESS, active.size, "$falling")
            assertTrue(active.all { it.vy > 0f }, "$falling phải rơi xuống dưới")
            var t = 500L
            repeat(80) {
                t += 16L
                engine.step(falling, t)
            }
            assertFalse(engine.hasActiveEffects, "$falling phải tự tắt sau thời gian sống")
        }

        for (rising in listOf(KeyEffectType.FIREFLY, KeyEffectType.BUBBLE)) {
            val engine = KeyEffectEngine()
            engine.onKeyPress(rising, 100f, 200f, 70f, 170f, 130f, 230f, nowMs = 500L)
            val active = engine.particles.filter { it.active }
            assertEquals(KeyEffectEngine.PARTICLES_PER_PRESS, active.size, "$rising")
            assertTrue(active.all { it.vy < 0f }, "$rising phải bay lên trên")
            var t = 500L
            repeat(80) {
                t += 16L
                engine.step(rising, t)
            }
            assertFalse(engine.hasActiveEffects, "$rising phải tự tắt sau thời gian sống")
        }

        val sparkle = KeyEffectEngine()
        sparkle.onKeyPress(KeyEffectType.SPARKLE, 100f, 100f, 70f, 70f, 130f, 130f, nowMs = 500L)
        assertEquals(KeyEffectEngine.PARTICLES_PER_PRESS, sparkle.particles.count { it.active })
        var t = 500L
        repeat(60) {
            t += 16L
            sparkle.step(KeyEffectType.SPARKLE, t)
        }
        assertFalse(sparkle.hasActiveEffects)
    }

    @Test
    fun signatureLowBatteryEffectsSpawnMoveAndExpireCleanly() {
        val gold = KeyEffectEngine()
        gold.onKeyPress(KeyEffectType.GOLD_DUST, 100f, 180f, 70f, 150f, 130f, 210f, nowMs = 500L)
        val goldParticles = gold.particles.filter { it.active }
        assertEquals(KeyEffectEngine.PARTICLES_PER_PRESS, goldParticles.size)
        assertTrue(goldParticles.all { it.vy < 0f }, "GOLD_DUST phải trôi nhẹ lên trên")
        var t = 500L
        repeat(70) {
            t += 16L
            gold.step(KeyEffectType.GOLD_DUST, t)
        }
        assertFalse(gold.hasActiveEffects, "GOLD_DUST phải tắt hẳn khi không gõ")

        val ink = KeyEffectEngine()
        ink.onKeyPress(KeyEffectType.INK_BLOOM, 100f, 120f, 70f, 90f, 130f, 150f, nowMs = 500L)
        assertEquals(2, ink.ripples.count { it.active && it.kind == KeyEffectType.INK_BLOOM })
        t = 500L
        repeat(40) {
            t += 16L
            ink.step(KeyEffectType.INK_BLOOM, t)
        }
        assertFalse(ink.hasActiveEffects, "INK_BLOOM phải tắt hẳn khi hết vòng loang")

        val aurora = KeyEffectEngine()
        aurora.onKeyPress(KeyEffectType.AURORA_SILK, 100f, 120f, 70f, 90f, 130f, 150f, nowMs = 500L)
        assertEquals(1, aurora.glows.count { it.active && it.kind == KeyEffectType.AURORA_SILK })
        assertEquals(4, aurora.particles.count { it.active && it.kind == KeyEffectType.AURORA_SILK })
        t = 500L
        repeat(50) {
            t += 16L
            aurora.step(KeyEffectType.AURORA_SILK, t)
        }
        assertFalse(aurora.hasActiveEffects, "AURORA_SILK phải tắt hẳn khi không gõ")

        val meteor = KeyEffectEngine()
        meteor.onKeyPress(KeyEffectType.METEOR, 100f, 120f, 70f, 90f, 130f, 150f, nowMs = 500L)
        val streaks = meteor.particles.filter { it.active }
        assertEquals(KeyEffectEngine.METEORS_PER_PRESS, streaks.size)
        assertTrue(streaks.all { it.vx < 0f && it.vy > 0f }, "METEOR phải lướt chéo xuống-trái")
        t = 500L
        repeat(35) {
            t += 16L
            meteor.step(KeyEffectType.METEOR, t)
        }
        assertFalse(meteor.hasActiveEffects, "METEOR phải tắt hẳn sau khi lướt xong")
    }
}
