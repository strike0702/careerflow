import { Bot } from 'lucide-react'
import { MarkdownMessage } from '@/features/copilot/components/MarkdownMessage'
import { CopyButton } from '@/features/copilot/components/CopyButton'
import type { CopilotMessage } from '@/types/copilot'

interface ChatMessageProps {
  message: CopilotMessage
  /** True while the assistant is actively streaming this bubble. */
  streaming?: boolean
}

export function ChatMessage({ message, streaming = false }: ChatMessageProps) {
  if (message.role === 'USER') {
    return (
      <div className="flex justify-end">
        <div className="max-w-[85%] whitespace-pre-wrap break-words rounded-2xl rounded-tr-sm bg-primary px-4 py-2.5 text-sm text-primary-foreground shadow-sm">
          {message.content}
        </div>
      </div>
    )
  }

  return (
    <div className="group flex items-start gap-3">
      <span className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-primary/10 text-primary">
        <Bot className="h-4 w-4" />
      </span>
      <div className="min-w-0 flex-1">
        <div className="inline-block max-w-full rounded-2xl rounded-tl-sm border border-border bg-card px-4 py-2.5 text-sm text-card-foreground shadow-sm">
          <MarkdownMessage content={message.content} />
          {streaming && (
            <span className="ml-0.5 inline-block h-4 w-1.5 translate-y-0.5 animate-pulse rounded-full bg-foreground/70 align-middle" />
          )}
        </div>
        {!streaming && message.content.trim() && (
          <div className="mt-1 flex opacity-0 transition-opacity group-hover:opacity-100 focus-within:opacity-100">
            <CopyButton value={message.content} label="Copy" />
          </div>
        )}
      </div>
    </div>
  )
}
