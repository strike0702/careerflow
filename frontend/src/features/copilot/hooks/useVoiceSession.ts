import { useCallback, useEffect, useRef, useState } from 'react'
import { transcribeAudio } from '@/features/copilot/api/sttApi'
import {
  AudioRecorder,
  AudioRecorderError,
  isAudioRecordingSupported,
} from '@/features/copilot/services/audioRecorder'

interface UseVoiceSessionOptions {
  onFinalTranscript: (text: string) => void
}

export type VoiceSessionStatus = 'idle' | 'recording' | 'transcribing'

export function useVoiceSession({ onFinalTranscript }: UseVoiceSessionOptions) {
  const [status, setStatus] = useState<VoiceSessionStatus>('idle')
  const [elapsedMs, setElapsedMs] = useState(0)
  const [error, setError] = useState<string | null>(null)
  const recorderRef = useRef<AudioRecorder | null>(null)
  const abortRef = useRef<AbortController | null>(null)
  const timerRef = useRef<ReturnType<typeof setInterval> | null>(null)
  const supported = isAudioRecordingSupported()

  const clearTimer = useCallback(() => {
    if (timerRef.current) {
      clearInterval(timerRef.current)
      timerRef.current = null
    }
  }, [])

  const reset = useCallback(() => {
    clearTimer()
    setElapsedMs(0)
    setStatus('idle')
  }, [clearTimer])

  useEffect(() => {
    return () => {
      clearTimer()
      abortRef.current?.abort()
      recorderRef.current?.cancel()
    }
  }, [clearTimer])

  const start = useCallback(async () => {
    if (!supported || status !== 'idle') {
      return
    }

    setError(null)
    const recorder = new AudioRecorder()
    recorderRef.current = recorder

    try {
      await recorder.start()
      setStatus('recording')
      setElapsedMs(0)
      timerRef.current = setInterval(() => {
        setElapsedMs((current) => current + 250)
      }, 250)
    } catch (startError) {
      recorderRef.current = null
      const message =
        startError instanceof AudioRecorderError
          ? startError.message
          : 'Could not start recording.'
      setError(message)
      reset()
    }
  }, [reset, status, supported])

  const stop = useCallback(async () => {
    const recorder = recorderRef.current
    if (!recorder || status !== 'recording') {
      return
    }

    clearTimer()
    setStatus('transcribing')

    const controller = new AbortController()
    abortRef.current = controller

    try {
      const recorded = await recorder.stop()
      recorderRef.current = null

      const response = await transcribeAudio(recorded.blob, recorded.mimeType, controller.signal)
      if (response.text.trim()) {
        onFinalTranscript(response.text.trim())
      }
      reset()
    } catch (stopError) {
      if (controller.signal.aborted) {
        reset()
        return
      }

      const message =
        stopError instanceof AudioRecorderError
          ? stopError.message
          : stopError instanceof Error
            ? stopError.message
            : 'Could not transcribe audio.'
      setError(message)
      reset()
    } finally {
      abortRef.current = null
    }
  }, [clearTimer, onFinalTranscript, reset, status])

  const cancel = useCallback(() => {
    abortRef.current?.abort()
    abortRef.current = null
    recorderRef.current?.cancel()
    recorderRef.current = null
    reset()
  }, [reset])

  return {
    supported,
    status,
    elapsedMs,
    error,
    start,
    stop,
    cancel,
  }
}
