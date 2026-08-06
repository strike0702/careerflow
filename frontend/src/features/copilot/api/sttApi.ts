import { mapCopilotError } from '@/features/copilot/services/mapCopilotError'
import { ensureFreshToken } from '@/services/clerkAuth'
import type { TranscriptionResponse } from '@/types/copilot'

const apiBaseUrl = import.meta.env.VITE_API_BASE_URL ?? ''

export async function transcribeAudio(
  blob: Blob,
  mimeType: string,
  signal?: AbortSignal,
): Promise<TranscriptionResponse> {
  const extension = mimeType.includes('mp4') ? 'mp4' : mimeType.includes('ogg') ? 'ogg' : 'webm'
  const formData = new FormData()
  formData.append('audio', blob, `recording.${extension}`)

  const token = await ensureFreshToken()
  const response = await fetch(`${apiBaseUrl}/api/v1/copilot/stt`, {
    method: 'POST',
    headers: {
      Accept: 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      'X-Request-ID': crypto.randomUUID(),
    },
    body: formData,
    signal,
  })

  if (!response.ok) {
    const body = await response.text()
    const mapped = mapCopilotError(body, response.status)
    throw new Error(mapped.message)
  }

  return (await response.json()) as TranscriptionResponse
}
