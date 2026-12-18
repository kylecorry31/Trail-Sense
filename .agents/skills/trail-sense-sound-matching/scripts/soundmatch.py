#!/usr/bin/env python3
"""Compare a synthesized sound with a recording of the real thing, and fit one to the other."""

import argparse
import json
import os
import subprocess
import sys
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
from scipy import signal
from scipy.ndimage import uniform_filter

SR = 44100
ROOT = Path(__file__).resolve().parents[4]
TSCTL = ROOT / ".agents/skills/verify-trail-sense/scripts/tsctl"
STREAMS = "com/kylecorry/trail_sense/tools/whitenoise/infrastructure/streams"
BLOCK = 256
HOP = BLOCK // 2


def load(path, channels=1):
    command = ["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-ac", str(channels), "-ar", str(SR), "-"]
    raw = subprocess.run(command, capture_output=True, check=True).stdout
    x = np.frombuffer(raw, "<f4").astype(float)
    return x if channels == 1 else x.reshape(-1, channels)


def save(path, x):
    x = np.clip(x, -0.99, 0.99).astype("<f4")
    Path(path).parent.mkdir(parents=True, exist_ok=True)
    channels = 1 if x.ndim == 1 else x.shape[1]
    codec = ["-c:a", "pcm_f32le"] if str(path).endswith(".wav") else ["-c:a", "aac", "-b:a", "192k"]
    command = ["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", str(channels), "-i", "-"]
    subprocess.run(command + codec + [str(path)], input=x.tobytes(), check=True)


def bandpass(x, low, high):
    high = min(high, SR / 2 - 100)
    sos = signal.butter(4, [low, high], "bandpass", fs=SR, output="sos")
    return signal.sosfiltfilt(sos, x)


def envelope(x, seconds):
    window = np.hanning(int(seconds * SR))
    return np.sqrt(np.maximum(signal.fftconvolve(x**2, window / window.sum(), "same"), 0))


def decibels(power):
    return 10 * np.log10(np.asarray(power) + 1e-15)


class Recording:
    """Events (calls, strikes, gusts) and the pulses inside each one"""

    def __init__(self, x, args):
        self.x = x
        filtered = bandpass(x, args.low, args.high)
        slow = envelope(filtered, 0.03)
        active = slow > np.percentile(slow, 99.5) * args.threshold
        edges = np.flatnonzero(np.diff(np.r_[False, active, False].astype(int)))
        spans = []
        for a, b in zip(edges[::2], edges[1::2]):
            if spans and a - spans[-1][1] < args.join * SR:
                spans[-1][1] = b
            else:
                spans.append([a, b])
        fast = envelope(filtered, 0.02)
        self.events = []
        for a, b in spans:
            if b - a < args.min_event * SR:
                continue
            segment = fast[a:b]
            peaks, _ = signal.find_peaks(
                segment, distance=max(int(args.min_period * SR), 1), height=segment.max() * 0.25
            )
            if len(peaks):
                self.events.append(
                    {"start": a, "end": b, "pulses": a + peaks, "levels": segment[peaks] / segment[peaks].max()}
                )
        if not self.events:
            sys.exit("No events found. Adjust --low/--high, --threshold, --join, or --min-event.")

    def middle_pulses(self):
        return [p for e in self.events for p in e["pulses"][1:-1]]


def read(spec, args):
    """path or path@N, where N is the event to line up on"""
    path, _, index = str(spec).partition("@")
    recording = Recording(load(path), args)
    recording.name = Path(path).stem
    recording.index = int(index or 0)
    return recording


def isolate(args):
    x = bandpass(load(args.recording), args.low, args.high)
    size = 512
    _, times, Z = signal.stft(x, SR, nperseg=size, noverlap=size * 3 // 4)
    power = np.abs(Z) ** 2
    if args.noise:
        start, end = args.noise
    else:
        loudness = uniform_filter(power.sum(0), int(2 * SR / (size / 4)))
        middle = times[int(np.argmin(loudness))]
        start, end = middle - 1, middle + 1
    noise = power[:, (times >= start) & (times <= end)].mean(1, keepdims=True)
    gain = np.clip(1 - args.strength * noise / (uniform_filter(power, (3, 5)) + 1e-20), 0, 1)
    y = signal.istft(Z * uniform_filter(gain, (3, 3)), SR, nperseg=size, noverlap=size * 3 // 4)[1][: len(x)]
    for span in args.exclude:
        a, b = (int(float(t) * SR) for t in span.split("-"))
        y[a:b] = 0
    stretch = slice(int(max(start, 0) * SR), int(end * SR))
    removed = decibels((x[stretch] ** 2).mean()) - decibels((y[stretch] ** 2).mean())
    print(f"noise profile from {start:.1f} to {end:.1f} s, which dropped by {removed:.0f} dB")
    save(args.out, y)
    print(f"wrote {args.out}")


def events(args):
    recording = read(args.recording, args)
    x = recording.x
    print("event  start_s  length_s  pulses  gap_ms  peakiness  centroid_hz  levels")
    for i, e in enumerate(recording.events):
        segment = bandpass(x[e["start"] : e["end"]], args.low, args.high)
        frequencies, power = signal.welch(segment, SR, nperseg=1024)
        smooth = envelope(segment, 0.008)
        gaps = np.diff(e["pulses"]) / SR
        gap = f"{np.median(gaps) * 1000:.0f}" if len(gaps) else "-"
        levels = " ".join(f"{v:.2f}" for v in e["levels"])
        print(
            f"{i:5d}  {e['start'] / SR:7.2f}  {(e['end'] - e['start']) / SR:8.2f}  {len(e['pulses']):6d}  {gap:>6}"
            f"  {smooth.max() / np.median(smooth):9.1f}  {(frequencies * power).sum() / power.sum():11.0f}  {levels}"
        )

    def show(label, values, digits=3):
        if len(values):
            print(f"  {label:32s}", np.round(np.percentile(values, [10, 25, 50, 75, 90]), digits))

    print("\npercentiles 10, 25, 50, 75, 90 across events:")
    show("pulses per event", [len(e["pulses"]) for e in recording.events], 1)
    medians, wobble = [], []
    for e in recording.events:
        gaps = np.diff(e["pulses"]) / SR
        if len(gaps) >= 3:
            medians.append(np.median(gaps))
            wobble += list(gaps / np.median(gaps) - 1)
    show("gap of each event, s", medians)
    show("gap wobble within an event", wobble)
    long = [e["levels"] for e in recording.events if len(e["levels"]) >= 4]
    show("first pulse level", [v[0] for v in long], 2)
    show("middle pulse level", [w for v in long for w in v[1:-2]], 2)
    show("second to last pulse level", [v[-2] for v in long], 2)
    show("last pulse level", [v[-1] for v in long], 2)
    show("silence between events, s", [(b["start"] - a["end"]) / SR for a, b in zip(recording.events, recording.events[1:])], 2)


def cut(recording, seconds, lead=0.16):
    start = recording.events[recording.index]["pulses"][0] - int(lead * SR)
    piece = recording.x[max(start, 0) : start + int(seconds * SR)]
    return np.pad(piece, (max(-start, 0), int(seconds * SR) - len(piece) - max(-start, 0)))


def spectrogram(args):
    recordings = [read(spec, args) for spec in args.files]
    pieces = [cut(r, args.seconds) for r in recordings]
    reference = None
    fig, axes = plt.subplots(len(pieces), 1, figsize=(11, 3.7 * len(pieces)), squeeze=False)
    for axis, recording, piece in zip(axes[:, 0], recordings, pieces):
        piece = piece * np.sqrt((pieces[0] ** 2).mean() / ((piece**2).mean() + 1e-20))
        f, t, power = signal.spectrogram(piece, SR, nperseg=512, noverlap=448)
        reference = power.max() if reference is None else reference
        axis.pcolormesh(t, f / 1000, decibels(power / reference), vmin=-40, vmax=0, cmap="magma", shading="auto")
        axis.set_ylim(args.low / 1000 * 0.7, min(args.high / 1000 * 1.15, SR / 2000))
        axis.set_title(recording.name)
        axis.set_ylabel("kHz")
    axes[-1, 0].set_xlabel("seconds")
    fig.tight_layout()
    fig.savefig(args.out, dpi=100)
    print(f"wrote {args.out}")


def loudness_curve(args):
    fig, axis = plt.subplots(figsize=(12, 4.5))
    for spec, color in zip(args.files, ["black", "tab:green", "tab:blue", "tab:orange", "tab:red"]):
        recording = read(spec, args)
        event = recording.events[recording.index]
        piece = cut(recording, args.seconds)
        level = decibels(envelope(bandpass(piece, args.low, args.high), 0.025) ** 2)
        peaks = event["pulses"] - event["pulses"][0] + int(0.16 * SR)
        inside = [p for p in (peaks[1:-1] if len(peaks) > 2 else peaks) if p < len(level)]
        top = np.median([level[max(p - int(0.03 * SR), 0) : p + int(0.03 * SR)].max() for p in inside])
        axis.plot(np.arange(len(piece)) / SR - 0.16, level - top, color=color, label=recording.name)
    axis.set_ylim(-28, 4)
    axis.set_xlabel("seconds from the first pulse")
    axis.set_ylabel("dB relative to the middle pulses")
    axis.grid(alpha=0.3)
    axis.legend()
    fig.tight_layout()
    fig.savefig(args.out, dpi=90)
    print(f"wrote {args.out}")


def band_powers(x, edges, hop=64):
    f, t, Z = signal.stft(x, SR, nperseg=512, noverlap=512 - hop, boundary=None, padded=False)
    power = np.abs(Z) ** 2
    return np.array([power[(f >= lo) & (f < hi)].sum(0) for lo, hi in zip(edges[:-1], edges[1:])]), t


def band_edges(args):
    return np.arange(args.low, args.high + 1, args.step)


def active_totals(recording, edges):
    powers, times = band_powers(recording.x, edges)
    active = np.zeros(len(times), bool)
    for e in recording.events:
        active |= (times > e["start"] / SR - 0.05) & (times < e["end"] / SR + 0.05)
    return powers[:, active].mean(1)


def pulse_shape(recording, edges, half_seconds):
    powers, times = band_powers(recording.x, edges)
    half = int(half_seconds * SR / 64)
    centers = [int(np.searchsorted(times, p / SR)) for p in recording.middle_pulses()]
    cuts = [powers[:, c - half : c + half] for c in centers if c >= half and c + half <= len(times)]
    if not cuts:
        sys.exit(f"{recording.name} has no events with 3 or more pulses. Use --continuous.")
    return np.mean(cuts, 0)


def bands(args):
    edges = band_edges(args)
    recordings = [read(spec, args) for spec in args.files]
    colors = ["black", "tab:green", "tab:blue", "tab:orange", "tab:red"]
    totals = [active_totals(r, edges) for r in recordings]
    scaled = [total * totals[0].sum() / total.sum() for total in totals]

    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    fig, axis = plt.subplots(figsize=(11, 4.5))
    for recording, total, color in zip(recordings, scaled, colors):
        axis.plot(edges[:-1] / 1000 + args.step / 2000, decibels(total / totals[0].max()), "o-", color=color, label=recording.name)
    axis.set_xlabel("kHz")
    axis.set_ylabel("dB relative to the loudest reference band")
    axis.set_title("Energy in each band while the sound is active, at equal overall loudness")
    axis.grid(alpha=0.3)
    axis.legend()
    fig.tight_layout()
    fig.savefig(out.with_name(out.stem + "-totals" + out.suffix), dpi=90)

    print("band difference from the reference, dB:")
    for recording, total in zip(recordings[1:], scaled[1:]):
        print(f"  {recording.name}", np.round(decibels(total / scaled[0]), 1).tolist())
    if args.continuous:
        print(f"wrote {out.with_name(out.stem + '-totals' + out.suffix)}")
        return

    shapes = [pulse_shape(r, edges, args.window / 2) for r in recordings]
    shapes = [s * shapes[0].sum() / s.sum() for s in shapes]
    half = shapes[0].shape[1] // 2
    ms = (np.arange(2 * half) - half) * 64 / SR * 1000
    smooth = lambda v: np.convolve(v, np.hanning(9) / np.hanning(9).sum(), "same")
    columns = 4
    rows = int(np.ceil((len(edges) - 1) / columns))
    fig, axes = plt.subplots(rows, columns, figsize=(16, 3 * rows), sharex=True, sharey=True, squeeze=False)
    for i, axis in enumerate(axes.flat[: len(edges) - 1]):
        for recording, shape, color in zip(recordings, shapes, colors):
            axis.plot(ms, decibels(smooth(shape[i]) / shapes[0].max()), color=color, lw=2, label=recording.name)
        axis.set_title(f"{edges[i] / 1000:g} to {edges[i + 1] / 1000:g} kHz")
        axis.set_ylim(-32, 3)
        axis.set_xlim(ms[0] * 0.9, ms[-1] * 0.9)
        axis.grid(alpha=0.3)
    axes[0, 0].legend()
    fig.suptitle("Energy over one pulse in each band (average of the middle pulses)")
    fig.tight_layout()
    fig.savefig(out, dpi=80)
    print(f"wrote {out} and {out.with_name(out.stem + '-totals' + out.suffix)}")


def equalize(args):
    edges = band_edges(args)
    centers = (edges[:-1] + edges[1:]) / 2
    candidate = read(args.candidate, args)
    target = active_totals(read(args.reference, args), edges)
    original = active_totals(candidate, edges)
    target = target * original.sum() / target.sum()

    def apply(gains):
        f, _, Z = signal.stft(candidate.x, SR, nperseg=512, noverlap=384)
        Z = Z * 10 ** (np.interp(f, centers, gains) / 20)[:, None]
        return signal.istft(Z, SR, nperseg=512, noverlap=384)[1][: len(candidate.x)]

    gains = decibels(target / original)
    x = candidate.x
    for _ in range(4):
        candidate.x = x
        candidate.x, x = apply(gains), x
        gains = gains + decibels(target / active_totals(candidate, edges))
    candidate.x = x
    save(args.out, apply(gains))
    print("gain per band, dB (add to each band's level: amplitude *= 10^(dB/20)):")
    print("  " + " ".join(f"{c / 1000:g}k:{g:+.1f}" for c, g in zip(centers, gains)))
    print(f"wrote {args.out}")


def raised_cosine(t, width):
    return np.clip(np.cos(np.pi * np.clip(t / width, -0.5, 0.5)), 0, 1)


def fit(args):
    """Fit floor + (1 - floor) * cos^power to the average pulse of each band"""
    recording = read(args.reference, args)
    edges = band_edges(args)
    gaps = [g for e in recording.events for g in np.diff(e["pulses"]) / SR]
    if not gaps:
        sys.exit("The reference has no events with more than one pulse")
    period = float(np.median(gaps))
    shape = pulse_shape(recording, edges, period / 2)
    half = shape.shape[1] // 2
    t = (np.arange(2 * half) - half) * 64 / SR
    width = 1.08 * period
    model = {"low": args.low, "step": args.step, "width": width, "period": period}
    model.update(power=[], floor=[], shift=[], level=[])
    powers = [0.5, 1, 1.5, 2, 3, 4, 6, 8, 11, 15, 20, 28]
    floors = [0, 0.01, 0.02, 0.04, 0.07, 0.1, 0.15, 0.22, 0.3, 0.45, 0.6, 0.8]
    for band in shape:
        y = decibels(band)
        best = None
        for power in powers:
            for floor in floors:
                for shift in np.linspace(-period / 10, period / 10, 9):
                    m = decibels((1 - floor) * raised_cosine(t - shift, width) ** power + floor + 1e-4)
                    error = np.var(y - m)
                    if best is None or error < best[0]:
                        best = (error, power, floor, shift)
        model["power"].append(best[1])
        model["floor"].append(best[2])
        model["shift"].append(round(float(best[3]), 4))
        model["level"].append(float(np.sqrt(band.max())))
    top = max(model["level"])
    model["level"] = [round(v / top, 3) for v in model["level"]]
    Path(args.out).parent.mkdir(parents=True, exist_ok=True)
    Path(args.out).write_text(json.dumps(model, indent=1))
    print(json.dumps(model))
    print(f"wrote {args.out}")


def render_event(model, times, levels, args, random):
    """The same block synthesis as SpectralSampleStream.addBands, so the numbers carry over to Kotlin"""
    centers = model["low"] + model["step"] * (np.arange(len(model["level"])) + 0.5)
    frequencies = np.arange(BLOCK // 2 + 1) * SR / BLOCK
    weights = np.array([np.clip(1 - np.abs(frequencies - c) / model["step"], 0, 1) for c in centers])
    window = np.sin(np.pi * (np.arange(BLOCK) + 0.5) / BLOCK)
    power = np.array(model["power"]) * args.sharpen
    floor = np.minimum(np.array(model["floor"]) * args.floor, 0.95)
    lead = 0.75 * model["width"]
    frames = int((times[-1] + 2 * lead) * SR / HOP) + 2
    out = np.zeros(frames * HOP + BLOCK)
    for i in range(frames):
        t = -lead + i * HOP / SR
        body = np.zeros(len(centers))
        for start, level in zip(times, levels):
            offset = t - start - np.array(model["shift"])
            width = model["width"] * np.where(offset < 0, args.attack, args.decay)
            body += level**2 * raised_cosine(offset, width) ** power
        carried = np.interp(t, times, np.square(levels))
        carried *= np.clip((t + lead) / lead, 0, 1) ** 2 * np.clip((times[-1] + lead - t) / lead, 0, 1) ** 2
        amplitude = (np.array(model["level"]) * np.sqrt(floor * carried + (1 - floor) * body)) @ weights
        phase = random.random(BLOCK // 2 + 1) * 2 * np.pi
        out[i * HOP : i * HOP + BLOCK] += np.fft.irfft(amplitude * np.exp(1j * phase), BLOCK) * window
    return out, int(lead * SR) + BLOCK // 2


def synth(args):
    recording = read(args.reference, args)
    model = json.loads(Path(args.model).read_text())
    random = np.random.default_rng(args.seed)
    y = np.zeros(len(recording.x))
    for e in recording.events:
        times = (e["pulses"] - e["pulses"][0]) / SR
        segment, center = render_event(model, times, e["levels"], args, random)
        start = e["pulses"][0] - center
        a, b = max(start, 0), min(start + len(segment), len(y))
        piece = np.zeros(len(y))
        piece[a:b] = segment[a - start : b - start]
        inside = slice(e["start"], e["end"])
        y += piece * np.sqrt((recording.x[inside] ** 2).mean() / (piece[inside] ** 2).mean())
    save(args.out, y)
    print(f"wrote {args.out}")


def render(args):
    test_dir = ROOT / "app/src/test/java" / STREAMS
    test = test_dir / "SoundMatchRenderTest.kt"
    # WHY: Gradle skips a test it already ran with the same source, so each render needs a new file name
    raw = Path(args.out).resolve().with_suffix(f".{os.getpid()}.raw")
    raw.parent.mkdir(parents=True, exist_ok=True)
    frames = int(args.seconds * SR)
    test.write_text(f"""package {STREAMS.replace('/', '.')}

import org.junit.jupiter.api.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SoundMatchRenderTest {{
    @Test
    fun render() {{
        val stream = {args.stream}
        val samples = {frames} * stream.channelCount
        val buffer = ByteBuffer.allocate(samples * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(samples) {{ buffer.putFloat(stream.next({SR})) }}
        File("{raw}").writeBytes(buffer.array())
    }}
}}
""")
    try:
        name = f"{STREAMS.replace('/', '.')}.SoundMatchRenderTest"
        result = subprocess.run([str(TSCTL), "test", "unit", name], cwd=ROOT, capture_output=True, text=True)
        if result.returncode != 0 or not raw.exists():
            sys.exit(result.stdout[-3000:] + result.stderr[-3000:])
    finally:
        test.unlink(missing_ok=True)
    x = np.fromfile(raw, "<f4").astype(float)
    raw.unlink()
    if len(x) == 2 * frames:
        x = x.reshape(-1, 2)
        if args.mono == "unpan":
            x = np.sqrt((x**2).sum(1)) * np.sign(x.sum(1))
        elif args.mono == "left":
            x = x[:, 0]
    save(args.out, x)
    print(f"wrote {args.out}")


def loudness(args):
    for spec in args.files:
        recording = read(spec, args)
        active = np.concatenate([recording.x[e["start"] : e["end"]] for e in recording.events])
        print(f"{recording.name:24s} rms while active {np.sqrt((active**2).mean()):.4f}  peak {np.abs(recording.x).max():.3f}"
              f"  active {len(active) / len(recording.x):.0%}")
    print("multiply the second sound's gain by (first rms / second rms) to match them")


def clip(args):
    x = load(args.input)
    a = int(args.start * SR)
    b = a + int(args.seconds * SR) if args.seconds else len(x)
    x = x[a:b]
    if args.peak:
        x = x * args.peak / np.abs(x).max()
    save(args.out, x)
    print(f"wrote {args.out}")


def build_parser():
    shared = argparse.ArgumentParser(add_help=False)
    group = shared.add_argument_group("sound settings")
    group.add_argument("--low", type=float, default=100, help="lowest frequency of the sound, Hz")
    group.add_argument("--high", type=float, default=16000, help="highest frequency of the sound, Hz")
    group.add_argument("--threshold", type=float, default=0.08, help="activity level, as a share of the loud parts")
    group.add_argument("--join", type=float, default=0.25, help="silences shorter than this stay in one event, s")
    group.add_argument("--min-event", type=float, default=0.3, help="shortest event to keep, s")
    group.add_argument("--min-period", type=float, default=0.08, help="closest two pulses can be, s")

    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)

    def add(name, function, help):
        command = commands.add_parser(name, parents=[shared], help=help, description=help)
        command.set_defaults(function=function)
        return command

    c = add("isolate", isolate, "keep the sound's frequencies and remove steady background noise")
    c.add_argument("recording")
    c.add_argument("--out", required=True)
    c.add_argument("--noise", type=float, nargs=2, metavar=("START", "END"), help="seconds without the sound")
    c.add_argument("--strength", type=float, default=2.0)
    c.add_argument("--exclude", action="append", default=[], metavar="START-END", help="silence another source")

    c = add("events", events, "list each event and its pulses, with statistics")
    c.add_argument("recording")

    for name, function, help in [
        ("spectrogram", spectrogram, "stacked spectrograms on one color scale, the first file being the reference"),
        ("envelope", loudness_curve, "loudness over one event, lined up on the first pulse"),
    ]:
        c = add(name, function, help)
        c.add_argument("files", nargs="+", help="path, or path@N to show event N")
        c.add_argument("--out", required=True)
        c.add_argument("--seconds", type=float, default=1.3)

    c = add("bands", bands, "line graphs of energy in every band, over one pulse and in total")
    c.add_argument("files", nargs="+", help="reference first")
    c.add_argument("--out", required=True)
    c.add_argument("--step", type=float, default=500)
    c.add_argument("--window", type=float, default=0.14, help="seconds shown around each pulse")
    c.add_argument("--continuous", action="store_true", help="only compare totals, for sounds without pulses")

    c = add("equalize", equalize, "correct the level of each band without changing its envelope")
    c.add_argument("candidate")
    c.add_argument("reference")
    c.add_argument("--out", required=True)
    c.add_argument("--step", type=float, default=500)

    c = add("fit", fit, "fit an envelope per band to the reference's pulses, as a starting model")
    c.add_argument("reference")
    c.add_argument("--out", required=True)
    c.add_argument("--step", type=float, default=500)

    c = add("synth", synth, "render a fitted model at the reference's pulse times")
    c.add_argument("model")
    c.add_argument("reference")
    c.add_argument("--out", required=True)
    c.add_argument("--sharpen", type=float, default=1.0, help="above 1 makes every envelope steeper")
    c.add_argument("--floor", type=float, default=1.0, help="loudness between pulses")
    c.add_argument("--attack", type=float, default=1.0, help="below 1 makes pulses start faster")
    c.add_argument("--decay", type=float, default=1.0, help="below 1 makes pulses die faster")
    c.add_argument("--seed", type=int, default=7)

    c = add("render", render, "render a Kotlin SampleStream from the app's code")
    c.add_argument("stream", help="constructor expression, e.g. 'KatydidAudioStream()'")
    c.add_argument("--out", required=True)
    c.add_argument("--seconds", type=float, default=60)
    c.add_argument("--mono", choices=["unpan", "left", "stereo"], default="unpan",
                   help="unpan for one source placed left or right, left for a diffuse stereo sound")

    c = add("loudness", loudness, "compare how loud two sounds are while active")
    c.add_argument("files", nargs="+")

    c = add("clip", clip, "cut or convert a file, e.g. to m4a for listening")
    c.add_argument("input")
    c.add_argument("--out", required=True)
    c.add_argument("--start", type=float, default=0)
    c.add_argument("--seconds", type=float)
    c.add_argument("--peak", type=float, help="scale so the loudest sample has this value")
    return parser


if __name__ == "__main__":
    arguments = build_parser().parse_args()
    arguments.function(arguments)
