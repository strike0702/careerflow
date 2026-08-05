import type { CopilotMessage, ToolStatus } from '@/types/copilot'

export function resolveToolStatus(result: string): ToolStatus {
  try {
    const parsed = JSON.parse(result) as { error?: string; status?: number }
    if (parsed.error && (parsed.status === 401 || parsed.status === 403 || parsed.status === undefined)) {
      return 'error'
    }
  } catch {
    // Plain-text tool results are treated as successful.
  }
  return 'success'
}

export function mapPersistedCopilotMessages(messages: CopilotMessage[]): CopilotMessage[] {
  return messages.map((message) => {
    if (message.role !== 'TOOL' || message.toolStatus) {
      return message
    }

    return {
      ...message,
      toolStatus: message.content.trim() ? resolveToolStatus(message.content) : 'running',
    }
  })
}
