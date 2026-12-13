---
name: trail-sense-sound-matching
description: Make a synthesized Trail Sense sleep sound (White Noise tool) match a recording of the real thing, working with the user from spectrograms and per-band line graphs. Use when adding a sleep sound, or when a shipped one sounds unrealistic, off, or unlike the real thing.
---

# Sound matching

The app ships no audio. Each sleep sound is synthesized by a `SampleStream`, so the job is to find the
numbers that make the synthesis look and sound like a reference recording. The user provides the
reference files and is the judge. Ears alone and metrics alone both failed; what worked was the user
reading pictures and saying what was different, one property at a time.

```bash
M=.agents/skills/trail-sense-sound-matching/scripts/soundmatch.py
python3 $M --help          # isolate events spectrogram envelope bands equalize fit synth render loudness clip
python3 $M <command> --help
```

Needs `python3` with numpy, scipy, and matplotlib, and `ffmpeg`. Ask before installing anything.
`render` builds through `tsctl`, so don't run it while another session is running Gradle. Write outputs
to the scratchpad. Set `--low`/`--high` to the frequency range of the sound on every command (read it off
a first spectrogram).

## The loop with the user

Every round, send with `SendUserFile`: the reference, the new candidates, and one picture. Then ask one
question. Always include the reference, so nothing is judged from memory.

- Number variants and never reuse a number (`12`, `13`, ...), so "20 was better" stays meaningful.
- Offer one or two variants that differ in one stated way. Say what changed in plain words.
- Keep every picture on one color scale and one loudness (`spectrogram` does this).
- When the user's words and your metric disagree, believe the user and look for the property your metric
  missed.
- Teach the terms as they come up. See the vocabulary below.

## 0. Baseline

For a sound that already ships, render it before changing anything and compare it with the reference.

```bash
python3 $M render 'KatydidAudioStream()' --seconds 60 --out $W/shipped.wav
```

Use `--mono left` for a diffuse stereo sound (rain, wind) and the default `unpan` for one source placed
left or right.

## 1. Isolate the sound

```bash
python3 $M isolate ref.wav --low 6000 --high 16000 --noise 12 14 --out $W/isolated.wav
python3 $M events $W/isolated.wav --low 6000 --high 16000
```

- Listen for and ask about **other sources in the same frequencies**. In the katydid work a second insect
  made up 5 of the 12 loudest calls and silently spoiled a round of tuning. In `events`, a different
  `gap_ms`, `peakiness`, or centroid is the clue. Remove it with `--exclude 2.5-4.2`.
- Check the event list against the recording. Adjust `--threshold`, `--join`, or `--min-period` if it
  splits or misses events.
- Send the isolated clip and have the user confirm it is the sound they mean before fitting anything.
- "Background" for a comparison mix must come from stretches without the sound. Taking it from the wrong
  side of the event edges once put real calls behind the synthetic ones.

## 2. Match the spectrogram

```bash
python3 $M fit $W/isolated.wav --low 6000 --high 16000 --out $W/model.json
python3 $M synth $W/model.json $W/isolated.wav --low 6000 --high 16000 --out $W/12.wav
python3 $M spectrogram $W/isolated.wav $W/12.wav --low 6000 --high 16000 --out $W/spec.png
python3 $M envelope $W/isolated.wav $W/12.wav --low 6000 --high 16000 --out $W/envelope.png
```

The model is what worked for an insect: each pulse is **noise in narrow bands, and each band rises and
falls on a raised-cosine ramp**, `floor + (1 - floor) * cos^power`, with its own peak time and level.
`synth` renders it the same way the app will. Treat `fit` as a starting point, then follow the user.

| The user says | Change |
| --- | --- |
| "stronger ramp", "brighter in the middle" | `--sharpen` above 1 |
| "brighter/darker between pulses" | `--floor` |
| "steeper attack" or "decay" | `--attack`, `--decay` below 1 |
| one part of the spectrum differs (bottom edge, first pulse) | edit a copy of `render_event` for that band or pulse |

- When an envelope gets steeper, hold the peak level. Re-normalizing loudness raises the peaks and hides
  the change.
- `envelope` shows what a spectrogram hides: pulse spacing, an extra pulse, how a call ends.
- Failed for the katydid, so don't start there: resonant filters, clicks, pitch bend, ringing tones, and
  replaying fitted sine atoms. Start by looking at what one pulse is in the spectrogram.

A **tonal** call (a thin, steady line in the spectrogram, like a cricket) sounds wrong as noise bands.
Trace the loudness and pitch of each pulse instead and play it with a sine (`TracedTone`), then add back
what the sine lacks, one layer at a time: the lingering tail, the hiss, faint sounds between calls.

A **long swelling** sound (thunder) was matched without `fit`: first make noise whose level in each band
follows the recording over time, so the user can approve the sound itself. Then describe that with a few
surges plus a level, fade, and flutter per band, randomize the surges, and have them judge new rolls.
`ThunderAudioStream` is the worked example.

For **running water** and **rain**, don't draw bubbles or drops: single tones sounded like whining, and noise bursts like stock
wet effects. What worked was copying the texture: split the recording into bands
spaced for the ear, measure how widely and quickly each band's loudness moves and which bands move
together, and drive noise in the same bands with random lines that do the same. `BandTextureStream` is the
shared engine; `StreamAudioStream` and `RainAudioStream` hold their numbers. The bands are
too smooth for sharp ticks, so rain adds a `Clicks` layer on top. First correct a whole clip
offline until it measures like the recording and get the user to approve that sound, then build the live
version toward it.

`fit` and `synth` only fit sounds made of pulses. For a continuous sound (rain, wind, fan), compare with
`spectrogram` and `bands --continuous`; this path has not been tried on a real sound yet.

## 3. Equalize

Once the shapes look right, compare the energy in every 0.5 kHz band.

```bash
python3 $M bands $W/isolated.wav $W/28.wav --low 6000 --high 16000 --out $W/bands.png
python3 $M equalize $W/28.wav $W/isolated.wav --low 6000 --high 16000 --out $W/29.wav
```

`bands` draws the average pulse per band and the totals. A curve that is **offset** needs a level change,
which `equalize` computes without touching the envelopes. A curve with a **different shape** needs an
envelope change (step 2). Send both graphs and ask before adopting the equalized version; it can change
the character a lot.

## 4. Port to the app

Streams live in `tools/whitenoise/infrastructure/streams/`. `KatydidAudioStream` and `KatydidCall` are
the worked example for a noisy call, `CricketsAudioStream` and `CricketChirp` for a tonal one.

- Credit every recording the sound was measured or tuned against in the `Sleep sounds` entry of
  `settings/licenses/Licenses.kt`, and check its license first. Don't use a non-commercial one.
- **Check Sol before writing math**: `Interpolation.lerp`/`norm`/`map`, `Arithmetic.square`/`clamp`,
  `Statistics.quantile`. Its source is usually checked out at `../sol`.
- `SpectralSampleStream(seed, size)` with `addBands(...)` turns band amplitudes into noise (size 256 is
  about 6 ms, short enough for a pulse attack); `nextMono` and `setPanned` place one source.
- Build a stream from the shared blocks, so it reads as a description of the sound:

  | File | Blocks |
  | --- | --- |
  | `Sources.kt` | `WhiteNoiseSource`, `Clicks` (sharp random hits), `SineOscillator`, `SineTable` (`bump` for per-sample pulse shapes), `TracedTone` (a tonal call traced from a recording), `ToneBurst` (a distant peep) |
  | `Filters.kt` | `LowPass`, `HighPass`, `BandPass`, `ResonantFilter` (whistle, whoosh) |
  | `Envelopes.kt` | `DecayEnvelope` (ring of a strike), `AttackDecayEnvelope` (rumble), `BreakpointEnvelope` (straight lines between points) |
  | `ToneTail.kt` | `ToneTail` (a tone which lingers and fades) |
  | `Modulators.kt` | `SmoothRandom` (slow wander), `Smoother`, `Flutter`, `Autoregression` (wander at a measured speed) |
  | `Timing.kt` | `ControlClock.onStep`, `Countdown` |
  | `VoicePool.kt` | reused short sounds (drops, crackles, waves) |
  | `StereoSampleStream` | `setPanned`, `addPanned`, `silence` |
  | `SpectralSampleStream` | `addBands` (even), `addUnevenBands`, `binFrequency` |
  | `SynthUtils.kt` | `PowerBlend` (shared and own noise per ear), `softLimit`, `cosineBump`, `interpolate`, `scaleToPower`, decibels, `Random.nextBetween`, `nextGain`, `nextEvent`, `nextMostlySmall`, `nextFromPercentiles` |
- Fold equalizer gains into each band's level: `level *= 10^(dB/20)`. No runtime filter is needed.
- Take the variation (pulses per call, gap, pulse levels, silences) from `events`. Within one call the gap
  was steady (about 5%); drawing every gap from the spread across calls made calls sound slow.
- The call the user has been looking at may not be typical. The katydid's tapering ending came from one
  call. Say so and let them choose between matching it and varying.
- Match loudness to the shipped sound (`loudness`), so the balancing gain in `SleepSoundFactory` and users'
  saved volumes still mean the same thing.

**Then compare again using `render`.** A prototype is not the app: the last pulse, the tempo, and an extra
pulse were all only caught in the app's own output. When comparing one event, pick a rendered one with the
same number of full pulses (`render.wav@3` selects event 3).

## 5. Verify

`tsctl test unit 'com.kylecorry.trail_sense.tools.whitenoise.*'`, `tsctl lint`, then follow
`verify-trail-sense`: play the sound on the emulator, check `tsctl perf audio` for underruns, and check
`tsctl logs --crash`. When refactoring shared stream code, render every stream before and after and
compare the samples.

## Vocabulary

| Term | Meaning |
| --- | --- |
| pulse | one strike or scrape; a row of bright bars in a call |
| call (event) | a group of pulses with silence around it |
| envelope | how loudness rises and falls over time |
| attack, decay | the rise, and the fall |
| steep, peaky | rising and falling quickly around the center |
| floor | the sound left between pulses |
| band edges | the lowest and highest frequencies with energy |
| band-limited noise | noise containing only a range of frequencies |
| grainy, smeared | speckled texture, and blurred outlines |
| energy, level | "louder in this band"; prefer it to "brighter" |
