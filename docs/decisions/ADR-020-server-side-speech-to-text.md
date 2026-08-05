# ADR-020: Server-Side Speech-to-Text with Groq Whisper

**Status:** Accepted  
**Date:** 2026-08

## Context

ADR-012 shipped voice v1 using the browser Web Speech API (`SpeechRecognition` / `SpeechSynthesis`). That approach is fast to integrate but inconsistent across browsers (especially Firefox and Safari), cannot be tuned for CareerFlow domain vocabulary, and sends recognition to the browser vendor rather than a provider we control.

Users need reliable microphone input in the copilot dock that understands job-search terms (application statuses, company names in speech, interview stages) and feeds the existing chat/agent flow without bypassing write confirmations.

## Decision

Replace browser STT with a server-side pipeline:

1. **Frontend** — `MediaRecorder` captures microphone audio (`audio/webm;codecs=opus` preferred; `audio/mp4` on Safari). The mic button states are idle → recording → transcribing. The transcript fills the chat composer; the user presses Send (same as prior Web Speech behaviour). No auto-send into `AgentOrchestrator`.
2. **Backend** — `POST /api/v1/copilot/stt` accepts `multipart/form-data` part `audio`. `SpeechToTextService` validates size/type, then `GroqTranscriptionClient` calls Groq's OpenAI-compatible endpoint (`POST /v1/audio/transcriptions`) via `RestClient` with model `whisper-large-v3-turbo`, a job-tracking vocabulary prompt (224-token cap), and correct multipart filename per MIME type.
3. **Integration** — STT output does not call `AgentOrchestrator` directly. It reuses the existing `POST /api/v1/copilot/chat` SSE path after user review.
4. **Guardrails** — per-user rate limit (`RateLimiter`) applies to STT the same as chat. Groq audio quota is **not** charged against the chat `LlmQuota` Redis counters.
5. **Secrets** — `GROQ_API_KEY` is required for STT even when `COPILOT_LLM_PROVIDER=gemini`.
6. **Removal** — delete browser `SpeechRecognition` / `SpeechSynthesis` integration (`voiceProvider.ts`). Browser TTS is removed (was unused in UI).

Gateway route `/api/v1/copilot/**` already covers `/stt`; no gateway change.

## Consequences

- Adds `com.careerflow.copilotservice.stt` feature package (`web`, `service`, `dto`, `config`).
- Copilot per-user rate limit raised from 8 to 16 req/min (voice turn = STT + chat).
- Spring servlet multipart limit raised to 10 MB for recordings.
- `GROQ_API_KEY` becomes mandatory for voice input in all environments.
- Whisper hallucinations on silence are filtered server-side; empty transcripts return `{"text":"","durationMs":…}`.
- Per-user company names in the Whisper prompt are **deferred** (would require a Feign call per transcription and exceed the 224-token prompt budget for active job seekers).

## Alternatives Considered

- **Spring AI `OpenAiAudioTranscriptionModel`** — rejected; hardcodes multipart filename as `audio.webm`, breaking Safari `audio/mp4`, and risks auto-config bean clashes with chat LLM setup.
- **WebClient** — rejected; servlet service, single blocking outbound call; `RestClient` is sufficient.
- **Browser Web Speech fallback** — rejected; user chose full replacement for consistent accuracy.
- **Auto-send transcript to chat** — rejected; write-tool confirmations require user review of transcribed text.

## Follow-up

- Optional: enrich Whisper prompt with recent application company names (bounded list, cache per user).
- Optional: server-side TTS for assistant replies (not in scope; browser TTS removed).
