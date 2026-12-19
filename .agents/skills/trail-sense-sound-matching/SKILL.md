---
name: trail-sense-sound-matching
description: Research how a Trail Sense sleep sound is produced, build a real-time physical model for the White Noise tool, and validate it against recordings and the existing synthesis. Use for adding, tuning, reviewing, or optimizing sleep sounds.
---

# Model a sleep sound

Trail Sense generates audio live from Kotlin `SampleStream` implementations in `app/src/main/java/com/kylecorry/trail_sense/tools/whitenoise/infrastructure/streams/`.
The app ships no recordings.
Use a recording to test a model of the scene, with the user's listening judgment guiding the result.
A new sound can start from research alone.

## Research the mechanism

For a new sound or a change in character, search the web before choosing the synthesis method.
Read primary measurements, physical acoustics papers, standards, and real-time synthesis papers that explain the source.
Look for the specific species, material, operating speed, environment, and listening position in the request.
Search for the excitation mechanism, resonant modes, radiation, propagation, and distributions of event sizes and timing.
Read the equations and their assumptions in the source, including figures and tables when useful.
Cite the relevant paper or standard and section, equation, or figure alongside the modeling decision in the response.
Distinguish published measurements from estimates, extrapolations to another setting, and choices made by ear.
For a pure performance refactor, preserve the established model and research any physical assumptions you plan to change.

Build a short explanation of the path from cause to listener before coding.

1. **Source.** What supplies energy, how often, and over what area or population? Identify the independent variables and their plausible ranges in physical units.
2. **Response.** What vibrates or moves air? Derive pitch, bandwidth, amplitude, attack, decay, and their relationships from the same physical state where possible.
3. **Propagation.** Decide what the listener hears directly, what overlaps into a background, and what is delayed, absorbed, scattered, or shared between ears.
4. **Predictions.** State what a change in size, speed, temperature, distance, or another driver should do to the waveform and spectrum. Turn the most useful predictions into tests.

For example, [van den Doel, section 3, equations 2–3](https://persianney.com/kvdoelcsubc/publications/tap05.pdf) relates bubble radius to both pitch and damping.
In `Bubbles.kt`, a 1 mm radius gives about 3.26 kHz and the damping formula takes the radius in meters.
Check that a larger bubble rings lower and longer.
[Deane and Stokes](https://pdodds.w3.uvm.edu/files/papers/others/2002/deane2002a.pdf) measured bubble populations in breaking waves.
Using their size distribution for a stream is an approximation whose parameters should reflect local turbulence.
Check the relevant medium too. Rain hitting a solid surface and drops trapping bubbles underwater excite different sources.

## Choose the closest implementation

Read the relevant stream and its helpers in the working tree before designing another one.

| Sound | Starting point |
| --- | --- |
| Stream | `Bubbles`, `BubbleSizes`, `StreamAudioStream` model clustered splashes and rising, damped bubbles nearby. The distant water sums the expected power of many rings over a strip. |
| Ocean waves | `OceanWavesAudioStream` combines swell and wind waves, breaking power, foam lifetime, and partly shared surf heard along a beach. |
| Rain | `Raindrops` and `RainAudioStream` use a diameter distribution, terminal speed, impact duration, individual nearby drops, and diffuse impacts over rings of ground. |
| Thunder | `ThunderAudioStream` traces a branching lightning channel and computes shock spectra, arrival intervals, atmospheric loss, and echoes. |
| Campfire | `CampfireAudioStream` links pocket size to burst energy, crack frequency, snap, and tail. Heat drives the event rate. |
| Crickets and katydids | `CricketChirp` models wing loading, strikes, and friction. `KatydidCall` excites wing modes with irregular tooth strikes and applies dipole and foliage losses. |
| Low and high insects | `NightInsectsAudioStream` combines species pitch distributions with independent calling and resting cycles. |
| Wind and fan | `WindSpeed` and `WindAudioStream` couple gusts to turbulence and whistles. `FanNoiseAudioStream` ties blade passage, harmonics, and turbulence to shaft speed. |
| White, pink, and brown noise | Check the power spectrum, low-frequency behavior, and loudness across sample rates. Inspect `WhiteNoiseSource`, the pink noise rows, and `LowPassNoise`. |

Use the simplest approximation that predicts the important audible behavior.
For sparse events, synthesize individual excitations with `RandomEvents`, `VoicePool`, `DecayEnvelope`, `Resonator`, or `SineOscillator`.
For dense independent sources, sum power over the population or space, then take the square root for amplitude.
Use time-domain filters for simple spectra and `SpectralSampleStream` when a changing spectrum needs many bands.
Derive those bands from the model.
Keep the near and distant regions consistent so an event's energy is counted once.
Use `Acoustics` for spreading and absorption, `Pan` for direction, and `PowerBlend` for shared and independent noise.
Check Sol and the existing math helpers before adding formulas.

Keep physical quantities and units clear in names.
Check radius versus diameter, hertz versus radians per second, pressure amplitude versus power, and amplitude decay versus energy decay.
Convert decibels using `decibelsToAmplitude` or `decibelsToPower` as appropriate.
Explain surprising assumptions with short `WHY:` comments following repository conventions.

## Measure and listen

Capture the original before changing an existing stream.
Use fixed seeds, equal durations, the same sample rate, and the same gains for comparisons.
Keep the full stereo render for listening and use a separate channel for analysis when needed.
If using a real recording, check its license and credit recordings used for tuning in the Sleep sounds entry of `settings/licenses/Licenses.kt`.
Identify other sources, clipping, automatic gain changes, and background noise before treating a feature as part of the target.

Run the helper from the repository root with Python 3, NumPy, SciPy, Matplotlib, and ffmpeg.
Ask before installing missing dependencies.
Load `verify-trail-sense` before rendering or interacting with the app.
The render command creates a temporary test and runs it through `tsctl`. Run renders serially with other builds and tests.

```bash
M=.agents/skills/trail-sense-sound-matching/scripts/soundmatch.py
W=$(mktemp -d)
python3 "$M" --help
python3 "$M" render 'KatydidAudioStream(0)' --seconds 60 --mono stereo --out "$W/before.wav"
```

Render again after editing, using a new filename.
For one panned source use `--mono unpan` for analysis. For diffuse stereo use `--mono left`.
Choose the frequency range from the actual signal. These examples assume a katydid recording at `$W/reference.wav` and a candidate at `$W/01.wav`.

```bash
python3 "$M" events "$W/reference.wav" --low 3000 --high 16000
python3 "$M" spectrogram "$W/reference.wav" "$W/01.wav" --low 3000 --high 16000 --out "$W/spec.png"
python3 "$M" envelope "$W/reference.wav" "$W/01.wav" --low 3000 --high 16000 --out "$W/envelope.png"
python3 "$M" bands "$W/reference.wav" "$W/01.wav" --low 3000 --high 16000 --out "$W/bands.png"
```

- For calls and impacts, align comparable events with `file.wav@N` (zero-based). Check onset, pitch motion, decay, pulse count, gaps, and variation across events. Adjust `--threshold`, `--join`, and `--min-period` if detection merges or splits events. Use `isolate --noise START END` only with a verified background interval.
- For continuous sounds, use `bands --continuous` for the totals plot. Compare Welch power spectra, octave power, short-window RMS over time, and stereo correlation. Render long enough to capture quiet intervals, swells, and rare peaks.
- Spectrograms and band plots normalize levels. Check absolute RMS, peaks, clipping, and active versus whole-clip loudness separately. The helper clips saved samples at ±0.99. Use raw stream samples for exact comparisons and clipping tests.
- Use `fit`, `synth`, or `equalize` as optional offline diagnostics. Trace differences back to a mechanism before changing the app. For example, a narrow peak could reflect damping, while a dull distant source could reflect atmospheric loss. Check one hypothesis at a time.
- Compare the final Kotlin stream through `SleepSoundFactory` at default and adjusted volumes. Keep existing balance and saved mixes meaningful. Share playable reference and numbered candidate clips, an overlaid comparison, and any uncertainty. When listening feedback and metrics disagree, find a measurement that captures the difference the user hears.

## Keep playback efficient and verify

Precompute invariant geometry, distributions, and filter coefficients. Retune sample-rate-dependent values when the rate changes.
Use `ControlClock` for slow changes and sample timing for strikes and oscillation.
Reuse bounded voices and primitive buffers. Avoid allocations in the audio loop.
Check long-running phase precision, inaudible tails, aliasing, and smooth gain changes across blocks.
Profile before adding complexity.

For shared changes, compare every affected stream and representative mixes before and after, including both channels.
For a refactor, compare fixed-seed samples directly. For a changed model, compare distributions, timing, loudness, and spectra over multiple seeds.
Measure CPU and allocations separately from the app's playback buffer and distinguish JVM results from emulator observations.

Run focused unit tests and lint, then follow `verify-trail-sense` to play the sound alone and in a mix through the White Noise UI.
Check for underruns during playback and crashes after stopping.

```bash
T=.agents/skills/verify-trail-sense/scripts/tsctl
"$T" test unit 'com.kylecorry.trail_sense.tools.whitenoise.*'
"$T" lint
"$T" perf audio --seconds 20
"$T" logs --crash
```
