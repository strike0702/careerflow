import { ensureFreshToken } from '@/services/clerkAuth'
import { mapCopilotError } from '@/features/copilot/services/mapCopilotError'
import type { ChatRequest, CopilotStreamEvent, CopilotStreamEventType } from '@/types/copilot'

const apiBaseUrl = import.meta.env.VITE_API_BASE_URL ?? ''

const KNOWN_EVENTS: ReadonlySet<CopilotStreamEventType> = new Set([
  'token',
  'tool_call',
  'confirmation_required',
  'tool_result',
  'message',
  'error',
  'done',
])

/**
 * Parses a single SSE block (the text between two `\n\n` separators) into a
 * typed event. Returns `null` for keep-alive comments (`: ...`) or malformed
 * blocks so the caller can safely ignore them.
 */
function parseSseBlock(block: string): CopilotStreamEvent | null {
  let eventName: string | null = null
  const dataLines: string[] = []

  for (const rawLine of block.split('\n')) {
    const line = rawLine.trimEnd()
    if (!line || line.startsWith(':')) {
      continue
    }
    if (line.startsWith('event:')) {
      eventName = line.slice('event:'.length).trim()
    } else if (line.startsWith('data:')) {
      // Per the SSE spec a single logical payload can span multiple data lines.
      dataLines.push(line.slice('data:'.length).replace(/^ /, ''))
    }
  }

  if (!eventName || !KNOWN_EVENTS.has(eventName as CopilotStreamEventType) || dataLines.length === 0) {
    return null
  }

  const payload = dataLines.join('\n')
  try {
    return { type: eventName as CopilotStreamEventType, data: JSON.parse(payload) } as CopilotStreamEvent
  } catch {
    // A token that happens to be a bare string still carries meaning.
    if (eventName === 'token' || eventName === 'message') {
      return { type: eventName, data: { content: payload } }
    }
    return null
  }
}

export class CopilotStreamError extends Error {
  readonly status?: number

  constructor(message: string, status?: number) {
    super(message)
    this.name = 'CopilotStreamError'
    this.status = status
  }
}

/**
 * Opens the copilot SSE stream and invokes `onEvent` for each parsed event.
 * This is a pure transport layer: it owns no UI state and performs no
 * orchestration — callers decide how to react to events.
 */
export async function streamCopilotChat(
  request: ChatRequest,
  onEvent: (event: CopilotStreamEvent) => void,
  signal?: AbortSignal,
): Promise<void> {
  const token = await ensureFreshToken()

  const response = await fetch(`${apiBaseUrl}/api/v1/copilot/chat`, {
    method: 'POST',
    headers: {
      Accept: 'text/event-stream',
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      'X-Request-ID': crypto.randomUUID(),
    },
    body: JSON.stringify(request),
    signal,
  })

  if (!response.ok) {
    const text = await response.text().catch(() => '')
    const mapped = mapCopilotError(text, response.status)
    throw new CopilotStreamError(mapped.message, response.status)
  }

  const reader = response.body?.getReader()
  if (!reader) {
    throw new CopilotStreamError('Streaming is not supported in this browser')
  }

  const decoder = new TextDecoder()
  let buffer = ''

  try {
    while (true) {
      const { done, value } = await reader.read()
      if (done) {
        break
      }

      buffer += decoder.decode(value, { stream: true })

      let separatorIndex = buffer.indexOf('\n\n')
      while (separatorIndex !== -1) {
        const block = buffer.slice(0, separatorIndex)
        buffer = buffer.slice(separatorIndex + 2)
        const event = parseSseBlock(block)
        if (event) {
          onEvent(event)
        }
        separatorIndex = buffer.indexOf('\n\n')
      }
    }

    const trailing = parseSseBlock(buffer)
    if (trailing) {
      onEvent(trailing)
    }
  } finally {
    reader.cancel().catch(() => undefined)
  }
}
