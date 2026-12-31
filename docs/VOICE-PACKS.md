# Human-quality voice packs (design, 2026-12-31)

Goal: a much better human voice to read the Bible aloud, on-device and
offline after an optional user download. System TTS stays as fallback.
Scripture is read verbatim; no AI rewriting (covenant).

## Chosen direction: Kokoro-82M via sherpa-onnx

- **Kokoro-82M** (hexgrad): Apache-2.0 model, 54 voices, 8 languages,
  24 kHz. Model card: https://huggingface.co/hexgrad/Kokoro-82M
- **sherpa-onnx** (k2-fsa): Apache-2.0 runtime; publishes
  `kokoro-multi-lang-v1_0` ONNX packages (int8 ~132 MB class).
- **ONNX Runtime**: MIT.
- Licence-chain caveats found during verification (2026-12-31):
  - Some Kokoro voices carry CC BY credits (Japanese Koniwa voices
    `jf_gongitsune`, `jf_nezumi`, `jf_tebukuro`, `jm_kumo` — CC BY 3.0;
    French `ff_siwis` — CC BY 4.0 via SIWIS). If those voices ship, their
    attribution must ship in Settings → About. The curated first subset
    in `audio/VoicePack.kt` avoids them.
  - Kokoro is adapted from StyleTTS 2 (MIT code); the StyleTTS2-LJSpeech
    checkpoint repo declares no licence and its card asks users to inform
    listeners speech is synthesized. Emmaus already labels read-aloud as
    machine speech in the feature guide; keep that notice with the pack.
- **Piper avoided**: GPL engine plus per-voice dataset licence traps.

## Architecture (landed in this pass)

- `android/.../audio/VoicePack.kt`: `VoicePackManifest`,
  `VoicePackVoice`, `VoiceEngine` interface (verse-by-verse queue with
  `onVerseStarted` so highlighting stays in sync, mirroring
  `TtsManager.speakChapter`), curated voice subset, `ENGINE_AVAILABLE=false`.
- Pack format mirrors translation packs: manifest JSON (id, version, file,
  bytes, sha256, languages, voices) hosted with the pack catalogue;
  download only on user tap; SHA-256 verified; stored in app-private
  storage; deletable in Settings; fully offline after download.
- Voice picker UI: Settings → Listen → voice list (system voices plus
  pack voices when installed), preview sentence, download/delete with
  size shown up front. No nag screens; nothing unlocks.

## Remaining steps (next developer, needs a build machine)

1. Add sherpa-onnx Android AAR (Apache-2.0) or ONNX Runtime Mobile;
   implement `VoiceEngine` with the Kokoro int8 model + `voices.bin` +
   lexicon/espeak data for shipped languages.
2. Build and host the pack file + manifest entry; pin SHA-256 in the
   manifest; never commit model binaries to git.
3. Wire `TtsManager` to prefer the pack engine when installed and the
   selected voice is a pack voice; fall back to system TTS on any error.
4. Settings voice picker + download/delete UI; attribution notices.
5. macOS/desktop: sherpa-onnx has Swift/C++ builds; same pack format,
   `AVSpeechSynthesizer`/system voice remains fallback. Verify on a Mac.
6. Test: verse highlighting sync, speed control, stop/pause, long
   chapters, low-memory devices, airplane mode after download.
