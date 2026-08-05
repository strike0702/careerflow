export type CopilotMessageRole = 'USER' | 'ASSISTANT' | 'TOOL'

export type ToolStatus = 'running' | 'success' | 'error'

/**
 * A single item rendered in the transcript. Tool activity is modelled as its
 * own message (correlated by `toolCallId`) so the running -> success/error
 * lifecycle can be shown in place instead of as disconnected bubbles.
 */
export interface CopilotMessage {
  id: string
  role: CopilotMessageRole
  content: string
  createdAt?: string
  /** Only set while the message is being streamed from the assistant. */
  streaming?: boolean
  toolName?: string
  toolCallId?: string
  toolStatus?: ToolStatus
}

export interface ConversationSummary {
  id: string
  title: string
  createdAt: string
  updatedAt: string
}

export interface ConversationDetail extends ConversationSummary {
  messages: CopilotMessage[]
}

export interface ChatRequest {
  conversationId: string
  message?: string
  confirmationToken?: string
  idempotencyKey?: string
  timezone?: string
}

export interface TranscriptionResponse {
  text: string
  durationMs: number
}

export interface PendingConfirmation {
  confirmationToken: string
  toolName: string
  arguments: Record<string, unknown>
  toolCallId: string
  message: string
}

/**
 * Discriminated union of every server-sent event the copilot stream emits.
 * Keeping the payloads typed removes the `String(event.data.x)` casting that
 * the previous implementation scattered across the hook.
 */
export type CopilotStreamEvent =
  | { type: 'token'; data: { content: string } }
  | { type: 'tool_call'; data: { toolName: string; toolCallId: string; arguments?: Record<string, unknown> } }
  | {
      type: 'confirmation_required'
      data: {
        confirmationToken: string
        toolName: string
        toolCallId: string
        arguments?: Record<string, unknown>
        message?: string
      }
    }
  | { type: 'tool_result'; data: { toolName: string; toolCallId: string; result: string } }
  | { type: 'message'; data: { content: string } }
  | { type: 'error'; data: { message?: string; category?: string } }
  | { type: 'done'; data: { awaitingConfirmation?: boolean } }

export type CopilotStreamEventType = CopilotStreamEvent['type']
