import { Bot, Sparkles } from 'lucide-react'
import { cn } from '@/lib/utils'

interface SuggestedPromptsProps {
  prompts: string[]
  onSelect: (prompt: string) => void
  disabled?: boolean
}

/** Empty-state view offering example prompts to kick off a conversation. */
export function SuggestedPrompts({ prompts, onSelect, disabled }: SuggestedPromptsProps) {
  return (
    <div className="flex h-full flex-col items-center justify-center px-4 py-10 text-center">
      <span className="mb-4 flex h-14 w-14 items-center justify-center rounded-2xl bg-primary/10 text-primary">
        <Bot className="h-7 w-7" />
      </span>
      <h3 className="text-lg font-semibold">How can I help?</h3>
      <p className="mt-1 max-w-sm text-sm text-muted-foreground">
        Ask about your applications, interviews, and profile — or ask me to update them for you.
      </p>

      <div className="mt-6 grid w-full max-w-md gap-2">
        {prompts.map((prompt) => (
          <button
            key={prompt}
            type="button"
            disabled={disabled}
            onClick={() => onSelect(prompt)}
            className={cn(
              'group flex items-center gap-2 rounded-xl border border-border bg-card px-4 py-3 text-left text-sm transition-colors',
              'hover:border-primary/40 hover:bg-accent focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring',
              'disabled:cursor-not-allowed disabled:opacity-50',
            )}
          >
            <Sparkles className="h-4 w-4 shrink-0 text-primary/70 transition-colors group-hover:text-primary" />
            <span>{prompt}</span>
          </button>
        ))}
      </div>
    </div>
  )
}
