import { AlertTriangle, ArrowDown, RotateCcw } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { ChatMessage } from '@/features/copilot/components/ChatMessage'
import { ToolActivity } from '@/features/copilot/components/ToolActivity'
import { TypingIndicator } from '@/features/copilot/components/TypingIndicator'
import { SuggestedPrompts } from '@/features/copilot/components/SuggestedPrompts'
import { useAutoScroll } from '@/features/copilot/hooks/useAutoScroll'
import { copilotErrorTitle, type CopilotErrorCategory } from '@/features/copilot/services/mapCopilotError'
import type { CopilotPhase } from '@/features/copilot/hooks/useCopilotChat'
import type { CopilotMessage } from '@/types/copilot'

interface MessageListProps {
  messages: CopilotMessage[]
  draft: string
  phase: CopilotPhase
  error: string | null
  errorCategory?: CopilotErrorCategory | null
  canRetry: boolean
  suggestedPrompts: string[]
  onSelectPrompt: (prompt: string) => void
  onRetry: () => void
}

export function MessageList({
  messages,
  draft,
  phase,
  error,
  errorCategory,
  canRetry,
  suggestedPrompts,
  onSelectPrompt,
  onRetry,
}: MessageListProps) {
  const { containerRef, showJumpToLatest, handleScroll, scrollToBottom } = useAutoScroll<HTMLDivElement>(
    `${messages.length}:${draft.length}:${phase}`,
  )

  const isEmpty = messages.length === 0 && !draft && phase !== 'thinking'

  return (
    <div className="relative min-h-0 flex-1">
      <div
        ref={containerRef}
        onScroll={handleScroll}
        role="log"
        aria-live="polite"
        aria-busy={phase === 'thinking' || phase === 'streaming'}
        className="h-full space-y-5 overflow-y-auto scroll-smooth px-1 py-2"
      >
        {isEmpty ? (
          <SuggestedPrompts
            prompts={suggestedPrompts}
            onSelect={onSelectPrompt}
            disabled={phase === 'streaming' || phase === 'awaiting_confirmation'}
          />
        ) : (
          <>
            {messages.map((message) =>
              message.role === 'TOOL' ? (
                <ToolActivity key={message.id} message={message} />
              ) : (
                <div key={message.id} className="copilot-message-enter">
                  <ChatMessage message={message} />
                </div>
              ),
            )}

            {draft && (
              <ChatMessage message={{ id: 'draft', role: 'ASSISTANT', content: draft }} streaming />
            )}

            {phase === 'thinking' && !draft && <TypingIndicator />}

            {error && (
              <div className="flex items-start gap-3 rounded-lg border border-destructive/40 bg-destructive/5 p-3 text-sm">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-destructive" />
                <div className="min-w-0 flex-1">
                  <p className="font-medium text-destructive">{copilotErrorTitle(errorCategory ?? undefined)}</p>
                  <p className="mt-0.5 break-words text-muted-foreground">{error}</p>
                  {canRetry && (
                    <Button size="sm" variant="outline" className="mt-2" onClick={onRetry}>
                      <RotateCcw className="mr-1.5 h-3.5 w-3.5" />
                      Retry
                    </Button>
                  )}
                </div>
              </div>
            )}
          </>
        )}
      </div>

      {showJumpToLatest && (
        <Button
          type="button"
          size="icon"
          variant="secondary"
          onClick={() => scrollToBottom()}
          aria-label="Scroll to latest message"
          className="absolute bottom-3 left-1/2 h-9 w-9 -translate-x-1/2 rounded-full shadow-md"
        >
          <ArrowDown className="h-4 w-4" />
        </Button>
      )}
    </div>
  )
}
