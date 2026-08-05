import { useCallback, useEffect, useMemo, useReducer, useRef } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { CopilotStreamError, streamCopilotChat } from '@/features/copilot/services/copilotClient'
import { withCopilotTimezone } from '@/features/copilot/lib/browserTimezone'
import { mapCopilotError, parseCopilotErrorCategory, type CopilotErrorCategory } from '@/features/copilot/services/mapCopilotError'
import { invalidateAfterCopilotTool } from '@/features/copilot/lib/invalidateAfterCopilotTool'
import { resolveToolStatus } from '@/features/copilot/lib/toolStatus'
import type { ChatRequest, CopilotMessage, PendingConfirmation } from '@/types/copilot'

/**
 * The copilot is modelled as an explicit state machine. Every transition goes
 * through the reducer, so the UI can never end up in a contradictory state
 * (e.g. "streaming" with a pending confirmation). This replaces the previous
 * cluster of independent `useState` values + refs that had to be kept in sync
 * by hand.
 */
export type CopilotPhase = 'idle' | 'thinking' | 'streaming' | 'awaiting_confirmation' | 'error'

interface CopilotState {
  messages: CopilotMessage[]
  /** In-flight assistant text for the current turn (not yet committed). */
  draft: string
  phase: CopilotPhase
  error: string | null
  errorCategory: CopilotErrorCategory | null
  pendingConfirmation: PendingConfirmation | null
  /** Last user prompt, retained so a failed turn can be retried. */
  lastUserMessage: string | null
}

type CopilotAction =
  | { type: 'reset'; messages: CopilotMessage[] }
  | { type: 'user_message'; id: string; content: string }
  | { type: 'prepare_retry' }
  | { type: 'token'; content: string }
  | { type: 'tool_call'; toolName: string; toolCallId: string }
  | { type: 'tool_result'; toolName: string; toolCallId: string; result: string }
  | { type: 'final_message'; content: string }
  | { type: 'confirmation_required'; pending: PendingConfirmation }
  | { type: 'confirm_pending' }
  | { type: 'commit' }
  | { type: 'stream_error'; message: string; category?: CopilotErrorCategory }
  | { type: 'cancel_confirmation' }
  | { type: 'clear_error' }

function createInitialState(messages: CopilotMessage[]): CopilotState {
  return {
    messages,
    draft: '',
    phase: 'idle',
    error: null,
    errorCategory: null,
    pendingConfirmation: null,
    lastUserMessage: null,
  }
}

function commitDraft(state: CopilotState): CopilotMessage[] {
  const content = state.draft.trim()
  if (!content) {
    return state.messages
  }
  return [...state.messages, { id: crypto.randomUUID(), role: 'ASSISTANT', content }]
}

function reducer(state: CopilotState, action: CopilotAction): CopilotState {
  switch (action.type) {
    case 'reset':
      return createInitialState(action.messages)

    case 'user_message':
      return {
        ...state,
        messages: [...state.messages, { id: action.id, role: 'USER', content: action.content }],
        draft: '',
        phase: 'thinking',
        error: null,
        errorCategory: null,
        pendingConfirmation: null,
        lastUserMessage: action.content,
      }

    case 'prepare_retry':
      return {
        ...state,
        // Drop the tool activity that failed so the retry starts clean.
        messages: state.messages.filter((message) => message.toolStatus !== 'error'),
        draft: '',
        phase: 'thinking',
        error: null,
        errorCategory: null,
      }

    case 'token':
      return { ...state, draft: state.draft + action.content, phase: 'streaming' }

    case 'tool_call': {
      if (state.messages.some((message) => message.toolCallId === action.toolCallId)) {
        return state
      }
      return {
        ...state,
        messages: [
          ...state.messages,
          {
            id: crypto.randomUUID(),
            role: 'TOOL',
            content: '',
            toolName: action.toolName,
            toolCallId: action.toolCallId,
            toolStatus: 'running',
          },
        ],
      }
    }

    case 'tool_result':
      return {
        ...state,
        messages: state.messages.map((message) =>
          message.toolCallId === action.toolCallId
            ? { ...message, content: action.result, toolStatus: resolveToolStatus(action.result) }
            : message,
        ),
      }

    case 'final_message':
      return { ...state, draft: action.content }

    case 'confirmation_required':
      return { ...state, pendingConfirmation: action.pending, phase: 'awaiting_confirmation', draft: '' }

    case 'confirm_pending':
      return { ...state, pendingConfirmation: null, phase: 'thinking', draft: '', error: null, errorCategory: null }

    case 'commit':
      return { ...state, messages: commitDraft(state), draft: '', phase: 'idle' }

    case 'stream_error':
      return {
        ...state,
        messages: commitDraft(state).map((message) =>
          message.toolStatus === 'running' ? { ...message, toolStatus: 'error' } : message,
        ),
        draft: '',
        error: action.message,
        errorCategory: action.category ?? null,
        phase: 'error',
        pendingConfirmation: null,
      }

    case 'cancel_confirmation':
      return { ...state, pendingConfirmation: null, phase: 'idle' }

    case 'clear_error':
      return { ...state, error: null, errorCategory: null, phase: state.phase === 'error' ? 'idle' : state.phase }

    default:
      return state
  }
}

interface UseCopilotChatOptions {
  conversationId: string | null
  initialMessages: CopilotMessage[]
  ensureConversation?: () => Promise<string>
  onConversationActivity?: () => void
}

export function useCopilotChat({
  conversationId,
  initialMessages,
  ensureConversation,
  onConversationActivity,
}: UseCopilotChatOptions) {
  const queryClient = useQueryClient()
  // Server history is seeded ONCE via lazy init. The parent remounts this hook
  // (via `key`) when the conversation or its load state changes, so we never
  // mirror props into state on every render — that was the source of the loop.
  const [state, dispatch] = useReducer(reducer, initialMessages, createInitialState)

  const abortRef = useRef<AbortController | null>(null)
  const toolCallArgsRef = useRef<Map<string, Record<string, unknown>>>(new Map())
  const conversationIdRef = useRef(conversationId)
  const ensureConversationRef = useRef(ensureConversation)
  const onActivityRef = useRef(onConversationActivity)
  useEffect(() => {
    conversationIdRef.current = conversationId
  }, [conversationId])
  useEffect(() => {
    ensureConversationRef.current = ensureConversation
  }, [ensureConversation])
  useEffect(() => {
    onActivityRef.current = onConversationActivity
  }, [onConversationActivity])

  useEffect(() => {
    return () => abortRef.current?.abort()
  }, [])

  const runStream = useCallback(async (request: ChatRequest) => {
    abortRef.current?.abort()
    const controller = new AbortController()
    abortRef.current = controller

    let awaitingConfirmation = false
    let errored = false

    try {
      await streamCopilotChat(
        withCopilotTimezone(request),
        (event) => {
          switch (event.type) {
            case 'token':
              dispatch({ type: 'token', content: event.data.content })
              break
            case 'tool_call':
              if (event.data.arguments) {
                toolCallArgsRef.current.set(event.data.toolCallId, event.data.arguments)
              }
              dispatch({ type: 'tool_call', toolName: event.data.toolName, toolCallId: event.data.toolCallId })
              break
            case 'tool_result': {
              const toolArguments = toolCallArgsRef.current.get(event.data.toolCallId)
              toolCallArgsRef.current.delete(event.data.toolCallId)
              invalidateAfterCopilotTool(
                queryClient,
                event.data.toolName,
                event.data.result,
                toolArguments,
              )
              dispatch({
                type: 'tool_result',
                toolName: event.data.toolName,
                toolCallId: event.data.toolCallId,
                result: event.data.result,
              })
              break
            }
            case 'confirmation_required':
              awaitingConfirmation = true
              dispatch({
                type: 'confirmation_required',
                pending: {
                  confirmationToken: event.data.confirmationToken,
                  toolName: event.data.toolName,
                  toolCallId: event.data.toolCallId,
                  arguments: event.data.arguments ?? {},
                  message: event.data.message ?? 'Please confirm this action before I proceed.',
                },
              })
              break
            case 'message':
              dispatch({ type: 'final_message', content: event.data.content })
              break
            case 'error':
              errored = true
              dispatch({
                type: 'stream_error',
                message: event.data.message ?? 'The copilot ran into an error.',
                category: parseCopilotErrorCategory(event.data.category),
              })
              break
            case 'done':
              if (event.data.awaitingConfirmation) {
                awaitingConfirmation = true
              }
              break
          }
        },
        controller.signal,
      )

      if (!awaitingConfirmation && !errored) {
        dispatch({ type: 'commit' })
        onActivityRef.current?.()
      } else if (awaitingConfirmation) {
        onActivityRef.current?.()
      }
    } catch (err) {
      if ((err as Error)?.name === 'AbortError') {
        return
      }
      const mapped = mapCopilotError(err, err instanceof CopilotStreamError ? err.status : undefined)
      dispatch({
        type: 'stream_error',
        message: mapped.message,
        category: mapped.category,
      })
    }
  }, [queryClient])

  const resolveConversationId = useCallback(async (): Promise<string | null> => {
    if (conversationIdRef.current) {
      return conversationIdRef.current
    }
    const ensure = ensureConversationRef.current
    if (!ensure) {
      return null
    }
    const id = await ensure()
    conversationIdRef.current = id
    return id
  }, [])

  const sendMessage = useCallback(
    async (rawMessage: string) => {
      const message = rawMessage.trim()
      if (!message || state.phase === 'thinking' || state.phase === 'streaming') {
        return
      }
      const targetConversationId = await resolveConversationId()
      if (!targetConversationId) {
        return
      }
      dispatch({ type: 'user_message', id: crypto.randomUUID(), content: message })
      await runStream({ conversationId: targetConversationId, message, idempotencyKey: crypto.randomUUID() })
    },
    [resolveConversationId, runStream, state.phase],
  )

  const retry = useCallback(async () => {
    if (!state.lastUserMessage) {
      return
    }
    const targetConversationId = await resolveConversationId()
    if (!targetConversationId) {
      return
    }
    dispatch({ type: 'prepare_retry' })
    await runStream({
      conversationId: targetConversationId,
      message: state.lastUserMessage,
      idempotencyKey: crypto.randomUUID(),
    })
  }, [resolveConversationId, runStream, state.lastUserMessage])

  const confirmPendingAction = useCallback(async () => {
    if (!state.pendingConfirmation) {
      return
    }
    const targetConversationId = await resolveConversationId()
    if (!targetConversationId) {
      return
    }
    const { confirmationToken } = state.pendingConfirmation
    dispatch({ type: 'confirm_pending' })
    await runStream({ conversationId: targetConversationId, confirmationToken, idempotencyKey: crypto.randomUUID() })
  }, [resolveConversationId, runStream, state.pendingConfirmation])

  const cancelPendingAction = useCallback(() => {
    dispatch({ type: 'cancel_confirmation' })
  }, [])

  const stop = useCallback(() => {
    abortRef.current?.abort()
    dispatch({ type: 'commit' })
  }, [])

  const isBusy = state.phase === 'thinking' || state.phase === 'streaming'

  return useMemo(
    () => ({
      messages: state.messages,
      draft: state.draft,
      phase: state.phase,
      error: state.error,
      errorCategory: state.errorCategory,
      pendingConfirmation: state.pendingConfirmation,
      isBusy,
      canRetry: state.phase === 'error' && Boolean(state.lastUserMessage),
      sendMessage,
      retry,
      confirmPendingAction,
      cancelPendingAction,
      stop,
    }),
    [
      state.messages,
      state.draft,
      state.phase,
      state.error,
      state.errorCategory,
      state.pendingConfirmation,
      state.lastUserMessage,
      isBusy,
      sendMessage,
      retry,
      confirmPendingAction,
      cancelPendingAction,
      stop,
    ],
  )
}
