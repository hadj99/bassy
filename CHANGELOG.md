# StudioRoom DSP — Release Notes

## 2.0 (versionCode 2)

### Removed / excluded (unwanted options)
These are **not** part of the app and stay out of the release:
- ❌ Head-tracked audio
- ❌ Auto-duck "when you sing"
- ❌ Light-driven sound
- ❌ Voice commands

### New: A/B/C/D loops
- Set **A, B, C and D** loop points at the playhead from the new **LOOPS** rack tab.
- **Cycling** plays A→B, then C→D, then A→B again — forever.
- Anything **outside the loop regions is skipped**: the intro before A, the gap between B and C, and everything after D wraps straight back to A.
- Loop regions are drawn on the transport scrubber (cyan = A/B, amber = C/D).
- Loop points reset automatically when the track changes.

### New: accurate BPM + musical-key identifier
- Every played track is decoded offline (up to ~90 s) and analyzed:
  - **BPM** from an onset-envelope autocorrelation with sub-frame interpolation, folded into the musical 70–180 range.
  - **Key** from a Hann-windowed FFT chroma scored against the Krumhansl–Schmuckler major/minor profiles (e.g. `128 BPM • Am`).
- Results show in the console status strip, the transport card and every library row, and are cached across restarts.

### New: working user presets
- **SAVE CURRENT** stores the full rack (EQ, room, tempo, FX) under a name.
- Tap a saved preset to **use** it — it is applied immediately, including speed/pitch.
- Long list scrolls horizontally; tap **×** to delete a preset.

### New: playlist cleanup option
- Tune button in the Playlists tab opens **Playlist Cleanup**.
- Optional toggle: skip tracks shorter than a customizable time (1 s – 10 min slider).
- Applies to playlist display, counts and playback; turn it off at any time.

### New: FX rack (more effects)
New **FX** tab with six real-time, zero-allocation effects (0% = off):
- **Drive / Saturation** — warm cubic soft-clip distortion with loudness-matched A/B.
- **Bit Crusher** — sample-rate hold + bit-depth quantization (lo-fi).
- **Tremolo** — depth + rate (0.5–14 Hz).
- **Phaser** — 4-stage swept all-pass network.
- **Flanger** — modulated delay with feedback.
- **Chorus** — dual-tap stereo shimmer.

All FX persist between sessions and are captured by user presets.

### Fixes
- Presets saved by the user can now actually be recalled/applied (previously there was no apply path).
- Rack tab labels shortened (ROOM / EQ / SPEED / FX / LOOPS) so five tabs fit small screens.
