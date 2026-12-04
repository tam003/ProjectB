"""Bộ tổng hợp 12 tệp âm thanh gõ phím PCM WAV (mono, 16-bit, 22050 Hz) không dùng thư viện ngoài."""

from __future__ import annotations

import math
import random
import struct
import wave
from pathlib import Path

SAMPLE_RATE = 22050
CHANNELS = 1
SAMPLE_WIDTH = 2  # 16-bit signed PCM

REPO_ROOT = Path(__file__).resolve().parents[2]
OUTPUT_DIR = REPO_ROOT / "android" / "keyboard" / "src" / "main" / "res" / "raw"


def _cosine_attack(t: float, attack_s: float) -> float:
    """Làm mềm đầu âm để tránh tiếng nổ tách ở mẫu đầu tiên."""
    if attack_s <= 0.0 or t >= attack_s:
        return 1.0
    return 0.5 * (1.0 - math.cos(math.pi * (t / attack_s)))


def _apply_edge_fade(samples: list[float], fade_in_ms: float = 0.6, fade_out_ms: float = 4.0) -> list[float]:
    """Khử DC và vuốt mượt hai đầu về 0 để SoundPool không tạo tiếng lách tách khi kết thúc."""
    n = len(samples)
    if n == 0:
        return samples

    mean = sum(samples) / n
    out = [x - mean for x in samples]

    fade_in_n = min(n // 4, max(1, int(SAMPLE_RATE * fade_in_ms / 1000.0)))
    fade_out_n = min(n // 2, max(2, int(SAMPLE_RATE * fade_out_ms / 1000.0)))

    for i in range(fade_in_n):
        w = 0.5 * (1.0 - math.cos(math.pi * i / fade_in_n))
        out[i] *= w

    for i in range(fade_out_n):
        idx = n - 1 - i
        # Mẫu cuối cùng (i = 0) có hệ số 0 để biên độ chạm đúng 0.
        w = 0.5 * (1.0 - math.cos(math.pi * i / (fade_out_n - 1)))
        out[idx] *= w

    return out


def _filtered_noise(length: int, seed: int, hp_alpha: float = 0.72, lp_alpha: float = 0.45) -> list[float]:
    """Tạo nhiễu dải thông đơn giản mô phỏng tiếng va chạm cơ khí gọn gàng, không rè."""
    rng = random.Random(seed)
    prev_raw = 0.0
    prev_hp = 0.0
    prev_lp = 0.0
    result: list[float] = []
    for _ in range(length):
        raw = rng.uniform(-1.0, 1.0)
        hp = hp_alpha * (prev_hp + raw - prev_raw)
        prev_raw = raw
        prev_hp = hp
        lp = prev_lp + lp_alpha * (hp - prev_lp)
        prev_lp = lp
        result.append(lp)
    return result


def _synth_mechanical(
    duration_ms: float,
    f_start: float,
    f_end: float,
    click_freq: float,
    thock_tau: float,
    seed: int,
    dual_click_ms: float | None = None,
) -> list[float]:
    """Tổng hợp tiếng phím cơ: xung chạm giòn ở đầu cộng hưởng trầm ấm của thân phím."""
    n = int(SAMPLE_RATE * duration_ms / 1000.0)
    noise = _filtered_noise(n, seed=seed, hp_alpha=0.78, lp_alpha=0.55)
    samples = [0.0] * n
    body_phase = 0.0
    click_phase = 0.0

    for i in range(n):
        t = i / SAMPLE_RATE
        # Quét tần số xuống nhanh tạo cảm giác "thock" của phím cơ.
        f_body = f_end + (f_start - f_end) * math.exp(-t / 0.0065)
        body_phase += 2.0 * math.pi * f_body / SAMPLE_RATE
        click_phase += 2.0 * math.pi * click_freq / SAMPLE_RATE

        body = (
            math.sin(body_phase) * 0.82
            + math.sin(body_phase * 1.92) * 0.22 * math.exp(-t / 0.005)
        ) * math.exp(-t / thock_tau) * _cosine_attack(t, 0.0012)

        click_env = math.exp(-t / 0.0018) * _cosine_attack(t, 0.0003)
        click = (0.55 * noise[i] + 0.45 * math.sin(click_phase)) * click_env * 0.95

        # Thanh Space có thêm nhịp dội nhẹ của thanh cân bằng (stabilizer).
        sec_click = 0.0
        if dual_click_ms is not None:
            dt = t - (dual_click_ms / 1000.0)
            if dt >= 0.0:
                sec_click = 0.32 * noise[i] * math.exp(-dt / 0.0016) * _cosine_attack(dt, 0.0002)

        samples[i] = body * 0.72 + click + sec_click

    return _apply_edge_fade(samples, fade_in_ms=0.3, fade_out_ms=4.5)


def _synth_typewriter(
    duration_ms: float,
    partials: tuple[float, float, float],
    clack_start: float,
    clack_end: float,
    ring_tau: float,
    seed: int,
    rattle_ms: float | None = None,
) -> list[float]:
    """Tổng hợp tiếng máy đánh chữ: va chạm kim loại đanh kết hợp dội trục lăn."""
    n = int(SAMPLE_RATE * duration_ms / 1000.0)
    noise = _filtered_noise(n, seed=seed, hp_alpha=0.84, lp_alpha=0.68)
    samples = [0.0] * n
    clack_phase = 0.0
    p1, p2, p3 = partials

    for i in range(n):
        t = i / SAMPLE_RATE
        f_clack = clack_end + (clack_start - clack_end) * math.exp(-t / 0.004)
        clack_phase += 2.0 * math.pi * f_clack / SAMPLE_RATE

        # Các họa âm phi điều hòa mô phỏng tiếng gõ thanh chữ kim loại.
        metal = (
            0.55 * math.sin(2.0 * math.pi * p1 * t)
            + 0.32 * math.sin(2.0 * math.pi * p2 * t)
            + 0.18 * math.sin(2.0 * math.pi * p3 * t)
        ) * math.exp(-t / ring_tau) * _cosine_attack(t, 0.0004)

        strike = noise[i] * math.exp(-t / 0.0016) * _cosine_attack(t, 0.0002)
        clack = math.sin(clack_phase) * math.exp(-t / 0.0065) * _cosine_attack(t, 0.0005)

        rattle = 0.0
        if rattle_ms is not None:
            dt = t - (rattle_ms / 1000.0)
            if dt >= 0.0:
                rattle = 0.35 * noise[i] * math.exp(-dt / 0.0022)

        samples[i] = 0.58 * metal + 0.72 * strike + 0.45 * clack + rattle

    return _apply_edge_fade(samples, fade_in_ms=0.25, fade_out_ms=4.0)


def _synth_soft_pop(
    duration_ms: float,
    f_start: float,
    f_end: float,
    pitch_tau: float,
    amp_tau: float,
) -> list[float]:
    """Tổng hợp tiếng nổ bóng nhẹ: sóng sin tụt cao độ êm tai, không sắc cạnh."""
    n = int(SAMPLE_RATE * duration_ms / 1000.0)
    samples = [0.0] * n
    phase = 0.0

    for i in range(n):
        t = i / SAMPLE_RATE
        freq = f_end + (f_start - f_end) * math.exp(-t / pitch_tau)
        phase += 2.0 * math.pi * freq / SAMPLE_RATE

        env = _cosine_attack(t, 0.0022) * math.exp(-t / amp_tau)
        warmth = 0.10 * math.sin(phase * 2.0) * math.exp(-t / 0.003)
        samples[i] = (math.sin(phase) + warmth) * env

    return _apply_edge_fade(samples, fade_in_ms=0.8, fade_out_ms=4.5)


def _synth_water_drop(
    duration_ms: float,
    f_start: float,
    f_end: float,
    chirp_tau: float,
    amp_tau: float,
) -> list[float]:
    """Tổng hợp tiếng giọt nước (Minnaert): sóng sin trượt tần số lên tạo cảm giác giọt rơi."""
    n = int(SAMPLE_RATE * duration_ms / 1000.0)
    samples = [0.0] * n
    phase = 0.0

    for i in range(n):
        t = i / SAMPLE_RATE
        freq = f_start + (f_end - f_start) * (1.0 - math.exp(-t / chirp_tau))
        phase += 2.0 * math.pi * freq / SAMPLE_RATE

        # Đỉnh nhẹ sau 2.8 ms mô phỏng bóng khí tách khỏi mặt nước.
        env = _cosine_attack(t, 0.0028) * math.exp(-t / amp_tau)
        plop = 0.18 * math.sin(2.0 * math.pi * (f_start * 0.55) * t) * math.exp(-t / 0.002)
        samples[i] = math.sin(phase) * env + plop

    return _apply_edge_fade(samples, fade_in_ms=0.8, fade_out_ms=5.0)


def _write_wav(path: Path, samples: list[float], target_peak: float) -> None:
    """Chuẩn hóa biên độ an toàn rồi ghi tệp WAV PCM 16-bit mono."""
    peak = max((abs(s) for s in samples), default=0.0)
    if peak <= 0.0:
        raise ValueError(f"Mẫu âm rỗng cho {path.name}")

    scale = (target_peak * 32767.0) / peak
    pcm_bytes = bytearray()
    for s in samples:
        quantized = max(-32767, min(32767, int(round(s * scale))))
        pcm_bytes.extend(struct.pack("<h", quantized))

    path.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(path), "wb") as wf:
        wf.setnchannels(CHANNELS)
        wf.setsampwidth(SAMPLE_WIDTH)
        wf.setframerate(SAMPLE_RATE)
        wf.writeframes(bytes(pcm_bytes))


def generate_all(output_dir: Path = OUTPUT_DIR) -> list[Path]:
    """Sinh đủ 12 tệp WAV cho 4 bộ âm và trả về danh sách đường dẫn đã ghi."""
    specs: dict[str, tuple[list[float], float]] = {
        # Bộ 1: Phím cơ (mechanical)
        "snd_mech_key.wav": (
            _synth_mechanical(38.0, f_start=310.0, f_end=145.0, click_freq=2150.0, thock_tau=0.011, seed=101),
            0.78,
        ),
        "snd_mech_space.wav": (
            _synth_mechanical(
                54.0, f_start=205.0, f_end=92.0, click_freq=1550.0, thock_tau=0.016, seed=102, dual_click_ms=4.5
            ),
            0.80,
        ),
        "snd_mech_del.wav": (
            _synth_mechanical(34.0, f_start=420.0, f_end=210.0, click_freq=2650.0, thock_tau=0.009, seed=103),
            0.78,
        ),
        # Bộ 2: Máy đánh chữ (typewriter)
        "snd_type_key.wav": (
            _synth_typewriter(
                40.0, partials=(1380.0, 2390.0, 3560.0), clack_start=290.0, clack_end=150.0, ring_tau=0.0085, seed=201
            ),
            0.76,
        ),
        "snd_type_space.wav": (
            _synth_typewriter(
                52.0,
                partials=(790.0, 1360.0, 2120.0),
                clack_start=200.0,
                clack_end=105.0,
                ring_tau=0.011,
                seed=202,
                rattle_ms=6.0,
            ),
            0.80,
        ),
        "snd_type_del.wav": (
            _synth_typewriter(
                36.0, partials=(1760.0, 3040.0, 4280.0), clack_start=350.0, clack_end=185.0, ring_tau=0.0075, seed=203
            ),
            0.76,
        ),
        # Bộ 3: Nhẹ nhàng (soft_pop)
        "snd_pop_key.wav": (
            _synth_soft_pop(34.0, f_start=680.0, f_end=250.0, pitch_tau=0.008, amp_tau=0.009),
            0.72,
        ),
        "snd_pop_space.wav": (
            _synth_soft_pop(46.0, f_start=460.0, f_end=165.0, pitch_tau=0.011, amp_tau=0.013),
            0.74,
        ),
        "snd_pop_del.wav": (
            _synth_soft_pop(30.0, f_start=840.0, f_end=330.0, pitch_tau=0.007, amp_tau=0.008),
            0.72,
        ),
        # Bộ 4: Giọt nước (water_drop)
        "snd_drop_key.wav": (
            _synth_water_drop(44.0, f_start=560.0, f_end=1360.0, chirp_tau=0.014, amp_tau=0.012),
            0.72,
        ),
        "snd_drop_space.wav": (
            _synth_water_drop(56.0, f_start=390.0, f_end=960.0, chirp_tau=0.018, amp_tau=0.016),
            0.74,
        ),
        "snd_drop_del.wav": (
            _synth_water_drop(38.0, f_start=740.0, f_end=1740.0, chirp_tau=0.012, amp_tau=0.010),
            0.72,
        ),
    }

    written: list[Path] = []
    for filename, (samples, peak) in specs.items():
        path = output_dir / filename
        _write_wav(path, samples, peak)
        written.append(path)
    return written


def verify_wavs(paths: list[Path]) -> None:
    """Kiểm tra tiêu chuẩn RIFF/WAVE, thông số PCM, biên độ khác 0 và tổng dung lượng < 100 KB."""
    total_bytes = 0
    for p in paths:
        raw = p.read_bytes()
        total_bytes += len(raw)
        if raw[:4] != b"RIFF" or raw[8:12] != b"WAVE":
            raise AssertionError(f"{p.name} sai tiêu đề RIFF/WAVE")
        with wave.open(str(p), "rb") as wf:
            assert wf.getnchannels() == CHANNELS
            assert wf.getsampwidth() == SAMPLE_WIDTH
            assert wf.getframerate() == SAMPLE_RATE
            nframes = wf.getnframes()
            dur_ms = (nframes / SAMPLE_RATE) * 1000.0
            assert 20.0 <= dur_ms <= 60.0, f"{p.name} thời lượng {dur_ms:.1f} ms ngoài 20..60 ms"
            pcm = struct.unpack(f"<{nframes}h", wf.readframes(nframes))
            peak = max(abs(x) for x in pcm)
            assert peak > 1000, f"{p.name} biên độ quá nhỏ: {peak}"
            assert abs(pcm[-1]) <= 10, f"{p.name} mẫu cuối chưa chạm 0: {pcm[-1]}"

    assert total_bytes < 100 * 1024, f"Tổng dung lượng quá 100 KB: {total_bytes} bytes"
    print(f"Đã tạo và kiểm tra {len(paths)} tệp WAV, tổng {total_bytes} bytes ({total_bytes / 1024:.1f} KB).")


if __name__ == "__main__":
    files = generate_all()
    verify_wavs(files)
