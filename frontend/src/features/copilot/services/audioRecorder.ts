const MIME_CANDIDATES = [
  'audio/webm;codecs=opus',
  'audio/webm',
  'audio/ogg;codecs=opus',
  'audio/mp4',
] as const

const MIN_RECORDING_MS = 500
const MAX_RECORDING_MS = 120_000
const MAX_FILE_BYTES = 10 * 1024 * 1024

export interface RecordedAudio {
  blob: Blob
  mimeType: string
  durationMs: number
}

export class AudioRecorderError extends Error {
  constructor(message: string) {
    super(message)
    this.name = 'AudioRecorderError'
  }
}

function resolveMimeType(): string | null {
  if (typeof MediaRecorder === 'undefined') {
    return null
  }

  for (const candidate of MIME_CANDIDATES) {
    if (MediaRecorder.isTypeSupported(candidate)) {
      return candidate
    }
  }

  return null
}

function stopTracks(stream: MediaStream | null): void {
  stream?.getTracks().forEach((track) => track.stop())
}

export function isAudioRecordingSupported(): boolean {
  return (
    typeof window !== 'undefined'
    && window.isSecureContext
    && typeof navigator !== 'undefined'
    && typeof navigator.mediaDevices?.getUserMedia === 'function'
    && resolveMimeType() !== null
  )
}

export class AudioRecorder {
  private stream: MediaStream | null = null
  private recorder: MediaRecorder | null = null
  private chunks: Blob[] = []
  private mimeType: string | null = null
  private startedAt = 0
  private maxDurationTimer: ReturnType<typeof setTimeout> | null = null
  private stopPromise: Promise<RecordedAudio> | null = null
  private stopResolve: ((value: RecordedAudio) => void) | null = null
  private stopReject: ((reason?: unknown) => void) | null = null

  async start(): Promise<void> {
    if (this.recorder?.state === 'recording') {
      return
    }

    this.mimeType = resolveMimeType()
    if (!this.mimeType) {
      throw new AudioRecorderError('This browser does not support audio recording.')
    }

    try {
      this.stream = await navigator.mediaDevices.getUserMedia({ audio: true })
    } catch (error) {
      stopTracks(this.stream)
      this.stream = null
      throw mapGetUserMediaError(error)
    }

    this.chunks = []
    this.startedAt = Date.now()
    this.recorder = new MediaRecorder(this.stream, { mimeType: this.mimeType })

    this.stopPromise = new Promise<RecordedAudio>((resolve, reject) => {
      this.stopResolve = resolve
      this.stopReject = reject
    })

    this.recorder.ondataavailable = (event) => {
      if (event.data.size > 0) {
        this.chunks.push(event.data)
      }
    }

    this.recorder.onerror = () => {
      this.cleanup()
      this.stopReject?.(new AudioRecorderError('Recording failed. Try again.'))
    }

    this.recorder.onstop = () => {
      const durationMs = Date.now() - this.startedAt
      const mimeType = this.mimeType ?? 'audio/webm'
      const blob = new Blob(this.chunks, { type: mimeType })
      this.cleanup()

      if (durationMs < MIN_RECORDING_MS) {
        this.stopReject?.(new AudioRecorderError('Recording too short. Hold the mic a little longer.'))
        return
      }

      if (blob.size > MAX_FILE_BYTES) {
        this.stopReject?.(new AudioRecorderError('Recording is too large. Try a shorter message.'))
        return
      }

      this.stopResolve?.({ blob, mimeType, durationMs })
    }

    this.recorder.start()
    this.maxDurationTimer = setTimeout(() => {
      if (this.recorder?.state === 'recording') {
        this.recorder.stop()
      }
    }, MAX_RECORDING_MS)
  }

  stop(): Promise<RecordedAudio> {
    if (!this.recorder || this.recorder.state !== 'recording') {
      return Promise.reject(new AudioRecorderError('No active recording.'))
    }

    this.recorder.stop()
    return this.stopPromise ?? Promise.reject(new AudioRecorderError('Recording unavailable.'))
  }

  cancel(): void {
    if (this.maxDurationTimer) {
      clearTimeout(this.maxDurationTimer)
      this.maxDurationTimer = null
    }

    if (this.recorder && this.recorder.state !== 'inactive') {
      this.recorder.onstop = () => this.cleanup()
      this.recorder.stop()
    } else {
      this.cleanup()
    }

    this.stopReject?.(new AudioRecorderError('Recording cancelled.'))
    this.stopPromise = null
    this.stopResolve = null
    this.stopReject = null
  }

  isRecording(): boolean {
    return this.recorder?.state === 'recording'
  }

  private cleanup(): void {
    if (this.maxDurationTimer) {
      clearTimeout(this.maxDurationTimer)
      this.maxDurationTimer = null
    }

    stopTracks(this.stream)
    this.stream = null
    this.recorder = null
    this.chunks = []
  }
}

function mapGetUserMediaError(error: unknown): AudioRecorderError {
  if (error instanceof DOMException) {
    if (error.name === 'NotAllowedError') {
      return new AudioRecorderError('Microphone permission denied.')
    }
    if (error.name === 'NotFoundError') {
      return new AudioRecorderError('No microphone found.')
    }
    if (error.name === 'NotReadableError') {
      return new AudioRecorderError('Microphone is in use by another app.')
    }
  }

  return new AudioRecorderError('Could not access the microphone.')
}
