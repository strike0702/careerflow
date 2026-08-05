import { useCallback, useEffect, useState } from 'react'
import { Loader2, Mic, Square } from 'lucide-react'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'
import { ChatComposer } from '@/features/copilot/components/ChatComposer'
import { ConfirmActionDialog } from '@/features/copilot/components/ConfirmActionDialog'
import { MessageList } from '@/features/copilot/components/MessageList'
import { useCopilotChat } from '@/features/copilot/hooks/useCopilotChat'
import { useVoiceSession } from '@/features/copilot/hooks/useVoiceSession'
import type { CopilotMessage } from '@/types/copilot'

interface CopilotPanelProps {
  conversationId: string | null
  initialMessages?: CopilotMessage[]
  ensureConversation?: () => Promise<string>
  onConversationActivity?: () => void
}

const SUGGESTED_PROMPTS = [
  'Summarize the status of my job applications',
  'What interviews do I have coming up?',
  'Move my Stripe application to Interviewing',
  'Which applications need follow-up this week?',
]

function formatElapsed(ms: number): string {
  const totalSeconds = Math.floor(ms / 1000)
  const minutes = Math.floor(totalSeconds / 60)
  const seconds = totalSeconds % 60
  return `${minutes}:${seconds.toString().padStart(2, '0')}`
}

export function CopilotPanel({
  conversationId,
  initialMessages = [],
  ensureConversation,
  onConversationActivity,
}: CopilotPanelProps) {
  const [composerValue, setComposerValue] = useState('')
  const {
    messages,
    draft,
    phase,
    error,
    errorCategory,
    pendingConfirmation,
    isBusy,
    canRetry,
    sendMessage,
    retry,
    confirmPendingAction,
    cancelPendingAction,
    stop,
  } = useCopilotChat({ conversationId, initialMessages, ensureConversation, onConversationActivity })

  const { supported, status, elapsedMs, error: voiceError, start, stop: stopRecording, cancel } =
    useVoiceSession({
      onFinalTranscript: (text) => {
        setComposerValue((prev) => {
          const base = prev.trim()
          return base ? `${base} ${text}` : text
        })
      },
    })

  useEffect(() => {
    if (voiceError) {
      toast.error(voiceError)
    }
  }, [voiceError])

  useEffect(() => {
    return () => cancel()
  }, [cancel])

  const handleSend = useCallback((text: string) => void sendMessage(text), [sendMessage])

  const handleMicClick = useCallback(async () => {
    if (status === 'recording') {
      await stopRecording()
      return
    }
    if (status === 'idle' && !isBusy) {
      await start()
    }
  }, [isBusy, start, status, stopRecording])

  const micButton = supported ? (
    <Button
      type="button"
      size="icon"
      variant={status === 'recording' ? 'destructive' : 'ghost'}
      onClick={() => void handleMicClick()}
      disabled={isBusy || status === 'transcribing'}
      aria-label={
        status === 'recording'
          ? 'Stop recording'
          : status === 'transcribing'
            ? 'Transcribing audio'
            : 'Start voice input'
      }
      className={cn('shrink-0 rounded-xl', status === 'recording' && 'animate-pulse')}
    >
      {status === 'transcribing' ? (
        <Loader2 className="h-4 w-4 animate-spin" />
      ) : status === 'recording' ? (
        <Square className="h-4 w-4" />
      ) : (
        <Mic className="h-4 w-4" />
      )}
    </Button>
  ) : null

  return (
    <div className="flex h-full min-h-[420px] flex-col">
      <MessageList
        messages={messages}
        draft={draft}
        phase={phase}
        error={error}
        errorCategory={errorCategory}
        canRetry={canRetry}
        suggestedPrompts={SUGGESTED_PROMPTS}
        onSelectPrompt={handleSend}
        onRetry={() => void retry()}
      />

      {status === 'recording' && (
        <p className="px-2 pt-2 text-xs text-muted-foreground">
          Recording {formatElapsed(elapsedMs)} · click stop when finished
        </p>
      )}

      {status === 'transcribing' && (
        <p className="px-2 pt-2 text-xs text-muted-foreground">Transcribing audio…</p>
      )}

      <ChatComposer
        onSend={handleSend}
        onStop={stop}
        isBusy={isBusy}
        disabled={status === 'recording'}
        placeholder="Message CareerFlow Copilot…"
        voiceButton={micButton}
        value={composerValue}
        onChange={setComposerValue}
      />

      <ConfirmActionDialog
        confirmation={pendingConfirmation}
        messages={messages}
        isSubmitting={isBusy}
        onConfirm={() => void confirmPendingAction()}
        onCancel={cancelPendingAction}
      />
    </div>
  )
}
