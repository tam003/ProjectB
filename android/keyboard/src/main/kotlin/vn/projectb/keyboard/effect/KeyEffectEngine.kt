package vn.projectb.keyboard.effect

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import vn.projectb.data.KeyEffectType

/**
 * Bộ mô phỏng vật lý thuần JVM cho hiệu ứng chạm phím (gợn sóng, hạt sao/tim/tuyết, phím sáng, viền RGB).
 * Toàn bộ phần tử được cấp phát sẵn thành mảng cố định để tuyệt đối không cấp phát bộ nhớ khi gõ hay khi vẽ.
 */
class KeyEffectEngine {
    class Ripple {
        var cx: Float = 0f
        var cy: Float = 0f
        var maxRadius: Float = 0f
        var ageMs: Float = 0f
        var lifeMs: Float = RIPPLE_LIFE_MS
        var active: Boolean = false
        internal var kind: KeyEffectType = KeyEffectType.RIPPLE
        internal var secondary: Boolean = false
        internal var seq: Long = 0L
    }

    class Particle {
        var x: Float = 0f
        var y: Float = 0f
        var vx: Float = 0f
        var vy: Float = 0f
        var size: Float = 0f
        var rotation: Float = 0f
        var vRot: Float = 0f
        var ageMs: Float = 0f
        var lifeMs: Float = 0f
        var colorIndex: Int = 0
        var active: Boolean = false
        internal var kind: KeyEffectType = KeyEffectType.NONE
        internal var gravity: Float = 0f
        internal var swayAmp: Float = 0f
        internal var swayFreq: Float = 0f
        internal var swayPhase: Float = 0f
        internal var seq: Long = 0L
    }

    class Glow {
        var left: Float = 0f
        var top: Float = 0f
        var right: Float = 0f
        var bottom: Float = 0f
        var ageMs: Float = 0f
        var lifeMs: Float = GLOW_LIFE_MS
        var active: Boolean = false
        internal var kind: KeyEffectType = KeyEffectType.KEY_GLOW
        internal var seq: Long = 0L
    }

    val ripples: Array<Ripple> = Array(RIPPLE_POOL_SIZE) { Ripple() }
    val particles: Array<Particle> = Array(PARTICLE_POOL_SIZE) { Particle() }
    val glows: Array<Glow> = Array(GLOW_POOL_SIZE) { Glow() }

    var rgbPhase: Float = 0f
        private set

    private var lastStepMs: Long = NO_STEP
    private var seqCounter: Long = 0L
    private var pressCounter: Int = 0

    val hasActiveEffects: Boolean
        get() {
            for (i in ripples.indices) {
                if (ripples[i].active) return true
            }
            for (i in particles.indices) {
                if (particles[i].active) return true
            }
            for (i in glows.indices) {
                if (glows[i].active) return true
            }
            return false
        }

    fun onKeyPress(
        effect: KeyEffectType,
        cx: Float,
        cy: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        nowMs: Long,
    ) {
        if (effect == KeyEffectType.NONE || effect == KeyEffectType.RGB_BORDER) return

        // Nếu vừa nghỉ hoàn toàn trước cú chạm mới, đặt mốc thời gian để khung hình đầu không bị nhảy cóc 64ms.
        if (lastStepMs == NO_STEP || !hasActiveEffects) {
            lastStepMs = nowMs
        }
        pressCounter++

        val keyW = (right - left).coerceAtLeast(1f)
        val keyH = (bottom - top).coerceAtLeast(1f)
        val scale = (keyH / REFERENCE_KEY_HEIGHT_PX).coerceIn(0.45f, 4f)

        when (effect) {
            KeyEffectType.RIPPLE -> spawnRipple(cx, cy, keyW, keyH)
            KeyEffectType.STAR, KeyEffectType.HEART -> spawnBurstParticles(effect, cx, cy, keyW, keyH, scale)
            KeyEffectType.SNOW -> spawnSnowParticles(left, top, keyW, keyH, scale)
            KeyEffectType.SAKURA -> spawnFallingLeafParticles(effect, left, top, keyW, keyH, scale, isMaple = false)
            KeyEffectType.MAPLE_LEAF -> spawnFallingLeafParticles(effect, left, top, keyW, keyH, scale, isMaple = true)
            KeyEffectType.FIREFLY -> spawnFloatingUpParticles(effect, left, top, keyW, keyH, scale, isBubble = false)
            KeyEffectType.BUBBLE -> spawnFloatingUpParticles(effect, left, top, keyW, keyH, scale, isBubble = true)
            KeyEffectType.SPARKLE -> spawnSparkleParticles(cx, cy, keyW, keyH, scale)
            KeyEffectType.RAIN -> spawnRainParticles(left, top, keyW, keyH, scale)
            KeyEffectType.KEY_GLOW -> spawnGlow(left, top, right, bottom, KeyEffectType.KEY_GLOW, GLOW_LIFE_MS)
            KeyEffectType.GOLD_DUST -> spawnGoldDustParticles(left, top, keyW, keyH, scale)
            KeyEffectType.INK_BLOOM -> spawnInkBloom(cx, cy, keyW, keyH)
            KeyEffectType.AURORA_SILK -> spawnAuroraSilk(left, top, right, bottom, keyW, keyH, scale)
            KeyEffectType.METEOR -> spawnMeteorParticles(left, top, keyW, keyH, scale)
            KeyEffectType.NONE, KeyEffectType.RGB_BORDER -> Unit
        }
    }

    fun step(effect: KeyEffectType, nowMs: Long): Boolean {
        val dtMs = if (lastStepMs == NO_STEP) {
            0f
        } else {
            // Chặn bước thời gian tối đa 64ms để hạt không bay vọt ra khỏi màn hình khi luồng UI khựng nhịp.
            (nowMs - lastStepMs).coerceIn(0L, MAX_STEP_MS).toFloat()
        }
        lastStepMs = nowMs

        val dtSec = dtMs / 1000f

        for (i in ripples.indices) {
            val r = ripples[i]
            if (!r.active) continue
            r.ageMs += dtMs
            if (r.ageMs >= r.lifeMs) {
                r.active = false
            }
        }

        for (i in particles.indices) {
            val p = particles[i]
            if (!p.active) continue
            p.ageMs += dtMs
            if (p.ageMs >= p.lifeMs) {
                p.active = false
                continue
            }
            if (dtMs > 0f) {
                val swayVx = if (p.swayAmp != 0f) {
                    cos((p.ageMs / 1000f * p.swayFreq + p.swayPhase).toDouble()).toFloat() * p.swayAmp
                } else {
                    0f
                }
                p.x += (p.vx + swayVx) * dtSec
                p.y += p.vy * dtSec
                p.vy += p.gravity * dtSec
                p.rotation += p.vRot * dtSec
            }
        }

        for (i in glows.indices) {
            val g = glows[i]
            if (!g.active) continue
            g.ageMs += dtMs
            if (g.ageMs >= g.lifeMs) {
                g.active = false
            }
        }

        if (effect == KeyEffectType.RGB_BORDER && dtMs > 0f) {
            rgbPhase = (rgbPhase + (dtMs / RGB_PERIOD_MS) * 360f) % 360f
        }

        return effect == KeyEffectType.RGB_BORDER || hasActiveEffects
    }

    fun clear() {
        for (i in ripples.indices) {
            val r = ripples[i]
            r.active = false
            r.ageMs = 0f
            r.kind = KeyEffectType.RIPPLE
            r.secondary = false
            r.seq = 0L
        }
        for (i in particles.indices) {
            val p = particles[i]
            p.active = false
            p.ageMs = 0f
            p.kind = KeyEffectType.NONE
            p.swayAmp = 0f
            p.swayFreq = 0f
            p.swayPhase = 0f
            p.seq = 0L
        }
        for (i in glows.indices) {
            val g = glows[i]
            g.active = false
            g.ageMs = 0f
            g.kind = KeyEffectType.KEY_GLOW
            g.seq = 0L
        }
        rgbPhase = 0f
        lastStepMs = NO_STEP
        seqCounter = 0L
        pressCounter = 0
    }

    private fun spawnRipple(cx: Float, cy: Float, keyW: Float, keyH: Float) {
        val slot = acquireRippleSlot()
        slot.cx = cx
        slot.cy = cy
        slot.maxRadius = (hypot(keyW, keyH) * 0.85f).coerceAtLeast(MIN_RIPPLE_RADIUS)
        slot.ageMs = 0f
        slot.lifeMs = RIPPLE_LIFE_MS
        slot.kind = KeyEffectType.RIPPLE
        slot.secondary = false
        slot.active = true
        slot.seq = ++seqCounter
    }

    /** Vòng loang mực đồng tâm kép êm dịu kiểu thuỷ mặc (0% hao pin khi nghỉ). */
    private fun spawnInkBloom(cx: Float, cy: Float, keyW: Float, keyH: Float) {
        val baseR = (hypot(keyW, keyH) * 0.96f).coerceAtLeast(MIN_RIPPLE_RADIUS)
        val outer = acquireRippleSlot()
        outer.cx = cx
        outer.cy = cy
        outer.maxRadius = baseR
        outer.ageMs = 0f
        outer.lifeMs = INK_BLOOM_LIFE_MS
        outer.kind = KeyEffectType.INK_BLOOM
        outer.secondary = false
        outer.active = true
        outer.seq = ++seqCounter

        val inner = acquireRippleSlot()
        inner.cx = cx
        inner.cy = cy
        inner.maxRadius = baseR * 0.60f
        inner.ageMs = 0f
        inner.lifeMs = INK_BLOOM_INNER_LIFE_MS
        inner.kind = KeyEffectType.INK_BLOOM
        inner.secondary = true
        inner.active = true
        inner.seq = ++seqCounter
    }

    private fun spawnBurstParticles(
        effect: KeyEffectType,
        cx: Float,
        cy: Float,
        keyW: Float,
        keyH: Float,
        scale: Float,
    ) {
        val parityShiftDeg = ((pressCounter and 1) * 6f) - 3f
        val baseY = cy - keyH * 0.1f
        for (i in 0 until PARTICLES_PER_PRESS) {
            val p = acquireParticleSlot()
            val angleDeg = -150f + i * 24f + parityShiftDeg
            val rad = angleDeg * (PI / 180.0)
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val speed = (95f + (i % 3) * 24f) * scale

            p.x = cx + cosA * (keyW * 0.14f)
            p.y = baseY + sinA * (keyH * 0.12f)
            p.vx = cosA * speed
            p.vy = sinA * speed
            p.gravity = 220f * scale
            p.swayAmp = 0f
            p.swayFreq = 0f
            p.swayPhase = 0f
            p.size = (5.5f + (i % 3) * 1.4f) * scale
            p.rotation = if (effect == KeyEffectType.HEART) (i - 2.5f) * 8f else i * 18f
            p.vRot = when (effect) {
                KeyEffectType.STAR -> if (i % 2 == 0) 170f else -170f
                else -> if (i % 2 == 0) 45f else -45f
            }
            p.ageMs = 0f
            p.lifeMs = 480f + (i % 3) * 50f
            p.colorIndex = (pressCounter + i) % PALETTE_SIZE
            p.kind = effect
            p.active = true
            p.seq = ++seqCounter
        }
    }

    private fun spawnSnowParticles(
        left: Float,
        top: Float,
        keyW: Float,
        keyH: Float,
        scale: Float,
    ) {
        val parityDrift = if ((pressCounter and 1) == 0) 1f else -1f
        for (i in 0 until PARTICLES_PER_PRESS) {
            val p = acquireParticleSlot()
            p.x = left + keyW * (0.12f + i * 0.15f)
            p.y = top + keyH * (0.12f + (i % 2) * 0.22f)
            p.vx = ((i % 3) - 1) * 18f * scale * parityDrift
            p.vy = (38f + (i % 3) * 10f) * scale
            p.gravity = 12f * scale
            p.swayAmp = 0f
            p.swayFreq = 0f
            p.swayPhase = 0f
            p.size = (4.8f + (i % 3) * 1.2f) * scale
            p.rotation = i * 20f
            p.vRot = if (i % 2 == 0) 72f else -72f
            p.ageMs = 0f
            p.lifeMs = 640f + (i % 3) * 80f
            p.colorIndex = (pressCounter + i) % PALETTE_SIZE
            p.kind = KeyEffectType.SNOW
            p.active = true
            p.seq = ++seqCounter
        }
    }

    /** Cánh hoa đào / lá phong bay chao nhẹ theo sóng sin khi rơi xuống. */
    private fun spawnFallingLeafParticles(
        effect: KeyEffectType,
        left: Float,
        top: Float,
        keyW: Float,
        keyH: Float,
        scale: Float,
        isMaple: Boolean,
    ) {
        val windDir = if ((pressCounter and 1) == 0) 1f else -1f
        for (i in 0 until PARTICLES_PER_PRESS) {
            val p = acquireParticleSlot()
            p.x = left + keyW * (0.08f + i * 0.17f)
            p.y = top + keyH * (0.04f + (i % 3) * 0.16f)
            p.vx = (if (isMaple) 14f else 22f) * windDir * scale + ((i % 3) - 1) * 10f * scale
            p.vy = (if (isMaple) 46f else 32f) * scale + (i % 3) * 10f * scale
            p.gravity = (if (isMaple) 18f else 8f) * scale
            p.swayAmp = (if (isMaple) 34f else 42f) * scale
            p.swayFreq = if (isMaple) 4.6f else 5.8f
            p.swayPhase = i * 1.15f + (pressCounter % 5) * 0.6f
            p.size = ((if (isMaple) 7.4f else 6.4f) + (i % 3) * 1.5f) * scale
            p.rotation = i * 32f - 45f
            p.vRot = (if (i % 2 == 0) 1f else -1f) * (if (isMaple) 96f else 125f)
            p.ageMs = 0f
            p.lifeMs = (if (isMaple) 780f else 840f) + (i % 3) * 90f
            p.colorIndex = (pressCounter + i) % PALETTE_SIZE
            p.kind = effect
            p.active = true
            p.seq = ++seqCounter
        }
    }

    /** Đom đóm và bong bóng trôi nhẹ lên trên kèm dao động ngang êm. */
    private fun spawnFloatingUpParticles(
        effect: KeyEffectType,
        left: Float,
        top: Float,
        keyW: Float,
        keyH: Float,
        scale: Float,
        isBubble: Boolean,
    ) {
        val dir = if ((pressCounter and 1) == 0) 1f else -1f
        for (i in 0 until PARTICLES_PER_PRESS) {
            val p = acquireParticleSlot()
            p.x = left + keyW * (0.12f + i * 0.15f)
            p.y = top + keyH * (0.55f + (i % 2) * 0.25f)
            p.vx = ((i % 3) - 1) * 14f * dir * scale
            p.vy = -((if (isBubble) 56f else 38f) + (i % 3) * 14f) * scale
            p.gravity = (if (isBubble) -14f else -4f) * scale
            p.swayAmp = (if (isBubble) 26f else 32f) * scale
            p.swayFreq = if (isBubble) 6.2f else 4.2f
            p.swayPhase = i * 1.3f + (pressCounter % 4) * 0.8f
            p.size = ((if (isBubble) 5.2f else 4.4f) + (i % 3) * 1.5f) * scale
            p.rotation = 0f
            p.vRot = 0f
            p.ageMs = 0f
            p.lifeMs = (if (isBubble) 660f else 760f) + (i % 3) * 80f
            p.colorIndex = (pressCounter + i) % PALETTE_SIZE
            p.kind = effect
            p.active = true
            p.seq = ++seqCounter
        }
    }

    /** Tia sao lấp lánh 4 cánh bung nhẹ quanh tâm phím và nhấp nháy kích thước. */
    private fun spawnSparkleParticles(
        cx: Float,
        cy: Float,
        keyW: Float,
        keyH: Float,
        scale: Float,
    ) {
        val baseAngle = (pressCounter % 6) * 15f
        for (i in 0 until PARTICLES_PER_PRESS) {
            val p = acquireParticleSlot()
            val rad = (baseAngle + i * 60f) * (PI / 180.0)
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val speed = (52f + (i % 3) * 20f) * scale
            p.x = cx + cosA * (keyW * 0.20f)
            p.y = cy + sinA * (keyH * 0.18f)
            p.vx = cosA * speed
            p.vy = sinA * speed
            p.gravity = 0f
            p.swayAmp = 0f
            p.swayFreq = 0f
            p.swayPhase = 0f
            p.size = (6.0f + (i % 3) * 1.6f) * scale
            p.rotation = i * 15f
            p.vRot = if (i % 2 == 0) 90f else -90f
            p.ageMs = 0f
            p.lifeMs = 460f + (i % 3) * 65f
            p.colorIndex = (pressCounter + i) % PALETTE_SIZE
            p.kind = KeyEffectType.SPARKLE
            p.active = true
            p.seq = ++seqCounter
        }
    }

    /** Hạt mưa chéo rơi nhanh, tạo cảm giác mát dịu trên nền đêm mưa. */
    private fun spawnRainParticles(
        left: Float,
        top: Float,
        keyW: Float,
        keyH: Float,
        scale: Float,
    ) {
        for (i in 0 until PARTICLES_PER_PRESS) {
            val p = acquireParticleSlot()
            p.x = left + keyW * (0.08f + i * 0.17f)
            p.y = top + keyH * ((i % 3) * 0.14f - 0.18f)
            p.vx = -38f * scale
            p.vy = (165f + (i % 3) * 32f) * scale
            p.gravity = 60f * scale
            p.swayAmp = 0f
            p.swayFreq = 0f
            p.swayPhase = 0f
            p.size = (9.5f + (i % 3) * 2.5f) * scale
            p.rotation = 13f
            p.vRot = 0f
            p.ageMs = 0f
            p.lifeMs = 360f + (i % 3) * 55f
            p.colorIndex = (pressCounter + i) % PALETTE_SIZE
            p.kind = KeyEffectType.RAIN
            p.active = true
            p.seq = ++seqCounter
        }
    }

    /** Hạt bụi vàng sâm-panh siêu mịn bay lơ lửng chậm, giữ độ rõ chữ tối đa. */
    private fun spawnGoldDustParticles(
        left: Float,
        top: Float,
        keyW: Float,
        keyH: Float,
        scale: Float,
    ) {
        val dir = if ((pressCounter and 1) == 0) 1f else -1f
        for (i in 0 until PARTICLES_PER_PRESS) {
            val p = acquireParticleSlot()
            p.x = left + keyW * (0.14f + i * 0.145f)
            p.y = top + keyH * (0.30f + (i % 3) * 0.22f)
            p.vx = ((i % 3) - 1) * 10f * dir * scale
            p.vy = -(24f + (i % 3) * 11f) * scale
            p.gravity = -5f * scale
            p.swayAmp = 14f * scale
            p.swayFreq = 3.6f
            p.swayPhase = i * 1.1f + (pressCounter % 5) * 0.7f
            p.size = (2.6f + (i % 3) * 0.9f) * scale
            p.rotation = i * 25f
            p.vRot = if (i % 2 == 0) 55f else -55f
            p.ageMs = 0f
            p.lifeMs = 600f + (i % 3) * 75f
            p.colorIndex = (pressCounter + i) % PALETTE_SIZE
            p.kind = KeyEffectType.GOLD_DUST
            p.active = true
            p.seq = ++seqCounter
        }
    }

    /** Dải lụa cực quang quét ngang thân phím kèm 4 hạt sương sáng nhỏ (chỉ chạy khi gõ). */
    private fun spawnAuroraSilk(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        keyW: Float,
        keyH: Float,
        scale: Float,
    ) {
        spawnGlow(left, top, right, bottom, KeyEffectType.AURORA_SILK, AURORA_SILK_LIFE_MS)
        for (i in 0 until 4) {
            val p = acquireParticleSlot()
            p.x = left + keyW * (0.18f + i * 0.21f)
            p.y = top + keyH * (0.28f + (i % 2) * 0.34f)
            p.vx = (14f + (i % 2) * 10f) * scale
            p.vy = -(18f + (i % 3) * 8f) * scale
            p.gravity = -2f * scale
            p.swayAmp = 10f * scale
            p.swayFreq = 3.2f
            p.swayPhase = i * 1.4f + (pressCounter % 4) * 0.5f
            p.size = (2.4f + (i % 2) * 0.9f) * scale
            p.rotation = 0f
            p.vRot = 0f
            p.ageMs = 0f
            p.lifeMs = 460f + (i % 2) * 90f
            p.colorIndex = (pressCounter + i) % PALETTE_SIZE
            p.kind = KeyEffectType.AURORA_SILK
            p.active = true
            p.seq = ++seqCounter
        }
    }

    /** 3 vệt sao băng mảnh lướt chéo gọn nhẹ quanh phím vừa chạm. */
    private fun spawnMeteorParticles(
        left: Float,
        top: Float,
        keyW: Float,
        keyH: Float,
        scale: Float,
    ) {
        for (i in 0 until METEORS_PER_PRESS) {
            val p = acquireParticleSlot()
            p.x = left + keyW * (0.55f + i * 0.20f)
            p.y = top + keyH * (0.04f + i * 0.22f)
            val speed = (155f + i * 28f) * scale
            p.vx = -speed * 0.848f // cos(32°)
            p.vy = speed * 0.530f  // sin(32°)
            p.gravity = 0f
            p.swayAmp = 0f
            p.swayFreq = 0f
            p.swayPhase = 0f
            p.size = (13f + i * 3.2f) * scale
            p.rotation = -32f
            p.vRot = 0f
            p.ageMs = 0f
            p.lifeMs = 270f + i * 42f
            p.colorIndex = (pressCounter + i) % PALETTE_SIZE
            p.kind = KeyEffectType.METEOR
            p.active = true
            p.seq = ++seqCounter
        }
    }

    private fun spawnGlow(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        kind: KeyEffectType = KeyEffectType.KEY_GLOW,
        lifeMs: Float = GLOW_LIFE_MS,
    ) {
        val slot = acquireGlowSlot()
        slot.left = left
        slot.top = top
        slot.right = right
        slot.bottom = bottom
        slot.ageMs = 0f
        slot.lifeMs = lifeMs
        slot.kind = kind
        slot.active = true
        slot.seq = ++seqCounter
    }

    private fun acquireRippleSlot(): Ripple {
        var oldest = ripples[0]
        for (i in ripples.indices) {
            val candidate = ripples[i]
            if (!candidate.active) return candidate
            if (candidate.ageMs > oldest.ageMs || (candidate.ageMs == oldest.ageMs && candidate.seq < oldest.seq)) {
                oldest = candidate
            }
        }
        return oldest
    }

    private fun acquireParticleSlot(): Particle {
        var oldest = particles[0]
        for (i in particles.indices) {
            val candidate = particles[i]
            if (!candidate.active) return candidate
            if (candidate.ageMs > oldest.ageMs || (candidate.ageMs == oldest.ageMs && candidate.seq < oldest.seq)) {
                oldest = candidate
            }
        }
        return oldest
    }

    private fun acquireGlowSlot(): Glow {
        var oldest = glows[0]
        for (i in glows.indices) {
            val candidate = glows[i]
            if (!candidate.active) return candidate
            if (candidate.ageMs > oldest.ageMs || (candidate.ageMs == oldest.ageMs && candidate.seq < oldest.seq)) {
                oldest = candidate
            }
        }
        return oldest
    }

    companion object {
        const val RIPPLE_POOL_SIZE = 16
        const val PARTICLE_POOL_SIZE = 60
        const val GLOW_POOL_SIZE = 12
        const val PARTICLES_PER_PRESS = 6
        const val METEORS_PER_PRESS = 3
        const val PALETTE_SIZE = 6
        const val RIPPLE_LIFE_MS = 320f
        const val INK_BLOOM_LIFE_MS = 460f
        const val INK_BLOOM_INNER_LIFE_MS = 330f
        const val GLOW_LIFE_MS = 260f
        const val AURORA_SILK_LIFE_MS = 380f
        const val RGB_PERIOD_MS = 3000f
        const val MAX_STEP_MS = 64L
        private const val REFERENCE_KEY_HEIGHT_PX = 54f
        private const val MIN_RIPPLE_RADIUS = 32f
        private const val NO_STEP = Long.MIN_VALUE
    }
}
