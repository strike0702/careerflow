export type CopilotErrorCategory =
  | 'PROVIDER_RATE_LIMIT'
  | 'PROVIDER_AUTH'
  | 'TOOL_VALIDATION'
  | 'CIRCUIT_OPEN'
  | 'NETWORK'
  | 'CONFIG'
  | 'VALIDATION'
  | 'RATE_LIMIT'
  | 'UNKNOWN'

export interface CopilotErrorDetails {
  message: string
  category?: CopilotErrorCategory
}

interface ErrorBody {
  message?: string
  category?: string
}

export function mapCopilotError(error: unknown, status?: number): CopilotErrorDetails {
  if (status === 429) {
    return {
      message: 'Rate limit reached. Wait a moment before sending another message.',
      category: 'PROVIDER_RATE_LIMIT',
    }
  }

  if (status === 401 || status === 403) {
    return {
      message: 'Your session expired or is unauthorized. Sign in again and retry.',
      category: 'PROVIDER_AUTH',
    }
  }

  if (error instanceof Error) {
    const parsed = tryParseErrorBody(error.message)
    if (parsed?.message) {
      return {
        message: parsed.message,
        category: normalizeCategory(parsed.category),
      }
    }

    if (error.message && !looksLikeJson(error.message)) {
      return { message: error.message, category: inferCategory(error.message) }
    }
  }

  if (status && status >= 500) {
    return {
      message: 'Copilot service error. Please try again shortly.',
      category: 'UNKNOWN',
    }
  }

  return {
    message: 'Could not reach the copilot. Please try again.',
    category: 'NETWORK',
  }
}

export function copilotErrorTitle(category?: CopilotErrorCategory): string {
  switch (category) {
    case 'PROVIDER_RATE_LIMIT':
    case 'RATE_LIMIT':
      return 'Rate limit reached'
    case 'PROVIDER_AUTH':
      return 'Authentication issue'
    case 'TOOL_VALIDATION':
      return 'Tool call failed'
    case 'CIRCUIT_OPEN':
      return 'Copilot temporarily paused'
    case 'NETWORK':
      return 'Connection problem'
    case 'CONFIG':
      return 'Configuration issue'
    case 'VALIDATION':
      return 'Invalid request'
    default:
      return 'Something went wrong'
  }
}

function tryParseErrorBody(raw: string): ErrorBody | null {
  try {
    return JSON.parse(raw) as ErrorBody
  } catch {
    return null
  }
}

function looksLikeJson(value: string): boolean {
  const trimmed = value.trim()
  return trimmed.startsWith('{') && trimmed.endsWith('}')
}

function normalizeCategory(raw?: string): CopilotErrorCategory | undefined {
  if (!raw) {
    return undefined
  }
  const allowed: CopilotErrorCategory[] = [
    'PROVIDER_RATE_LIMIT',
    'PROVIDER_AUTH',
    'TOOL_VALIDATION',
    'CIRCUIT_OPEN',
    'NETWORK',
    'CONFIG',
    'VALIDATION',
    'RATE_LIMIT',
    'UNKNOWN',
  ]
  return allowed.includes(raw as CopilotErrorCategory) ? (raw as CopilotErrorCategory) : 'UNKNOWN'
}

export function parseCopilotErrorCategory(raw?: string): CopilotErrorCategory | undefined {
  return normalizeCategory(raw)
}

function inferCategory(message: string): CopilotErrorCategory {
  const lower = message.toLowerCase()
  if (lower.includes('rate limit')) {
    return 'PROVIDER_RATE_LIMIT'
  }
  if (lower.includes('api key') || lower.includes('unauthorized') || lower.includes('sign in')) {
    return 'PROVIDER_AUTH'
  }
  if (lower.includes('tool')) {
    return 'TOOL_VALIDATION'
  }
  if (lower.includes('network') || lower.includes('reach')) {
    return 'NETWORK'
  }
  return 'UNKNOWN'
}
