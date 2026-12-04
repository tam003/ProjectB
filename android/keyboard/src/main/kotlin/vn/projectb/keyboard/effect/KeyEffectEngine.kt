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
            KeyEffectType.KEY_GLOW -> spawnGlow(left, top, right, bottom)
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
                p.x += p.vx * dtSec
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
            r.seq = 0L
        }
        for (i in particles.indices) {
            val p = particles[i]
            p.active = false
            p.ageMs = 0f
            p.kind = KeyEffectType.NONE
            p.seq = 0L
        }
        for (i in glows.indices) {
            val g = glows[i]
            g.active = false
            g.ageMs = 0f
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
        slot.active = true
        slot.seq = ++seqCounter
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

    private fun spawnGlow(left: Float, top: Float, right: Float, bottom: Float) {
        val slot = acquireGlowSlot()
        slot.left = left
        slot.top = top
        slot.right = right
        slot.bottom = bottom
        slot.ageMs = 0f
        slot.lifeMs = GLOW_LIFE_MS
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
        const val PARTICLE_POOL_SIZE = 48
        const val GLOW_POOL_SIZE = 12
        const val PARTICLES_PER_PRESS = 6
        const val PALETTE_SIZE = 6
        const val RIPPLE_LIFE_MS = 320f
        const val GLOW_LIFE_MS = 260f
        const val RGB_PERIOD_MS = 3000f
        const val MAX_STEP_MS = 64L
        private const val REFERENCE_KEY_HEIGHT_PX = 54f
        private const val MIN_RIPPLE_RADIUS = 32f
        private const val NO_STEP = Long.MIN_VALUE
    }
}
