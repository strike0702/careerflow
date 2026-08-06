import { COPILOT_SESSION_IDLE_TTL_MS } from '@/features/copilot/constants'
import { storageKeys } from '@/lib/storageKeys'
import { getUserSubject } from '@/services/clerkAuth'

export interface CopilotSessionEntry {
  conversationId: string
  lastActivityAt: number
}

function sessionKeyForUser(userSub: string): string {
  return `${storageKeys.copilotSessionPrefix}${userSub}`
}

function readRawEntry(): CopilotSessionEntry | null {
  const userSub = getUserSubject()
  if (!userSub || typeof window === 'undefined') {
    return null
  }

  const raw = sessionStorage.getItem(sessionKeyForUser(userSub))
  if (!raw) {
    return null
  }

  try {
    const parsed = JSON.parse(raw) as CopilotSessionEntry
    if (!parsed.conversationId || typeof parsed.lastActivityAt !== 'number') {
      return null
    }
    return parsed
  } catch {
    return null
  }
}

export function readActiveCopilotSession(): CopilotSessionEntry | null {
  const entry = readRawEntry()
  if (!entry) {
    return null
  }

  if (Date.now() - entry.lastActivityAt > COPILOT_SESSION_IDLE_TTL_MS) {
    clearActiveCopilotSession()
    return null
  }

  return entry
}

export function readActiveCopilotConversationId(): string | null {
  return readActiveCopilotSession()?.conversationId ?? null
}

export function writeActiveCopilotSession(conversationId: string): void {
  const userSub = getUserSubject()
  if (!userSub || typeof window === 'undefined') {
    return
  }

  const entry: CopilotSessionEntry = {
    conversationId,
    lastActivityAt: Date.now(),
  }
  sessionStorage.setItem(sessionKeyForUser(userSub), JSON.stringify(entry))
}

export function touchActiveCopilotSession(): void {
  const entry = readRawEntry()
  if (!entry) {
    return
  }
  writeActiveCopilotSession(entry.conversationId)
}

export function clearActiveCopilotSession(): void {
  const userSub = getUserSubject()
  if (!userSub || typeof window === 'undefined') {
    return
  }
  sessionStorage.removeItem(sessionKeyForUser(userSub))
}

export function migrateLegacyCopilotStorage(): void {
  if (typeof window === 'undefined') {
    return
  }
  localStorage.removeItem(storageKeys.copilotActiveConversationId)
}
