import { useState } from 'react'
import { AlertTriangle, CheckCircle2, ChevronDown, Loader2 } from 'lucide-react'
import { resolveToolStatus } from '@/features/copilot/lib/toolStatus'
import { cn } from '@/lib/utils'
import type { CopilotMessage } from '@/types/copilot'

interface ToolActivityProps {
  message: CopilotMessage
}

const STATUS_LABEL: Record<string, string> = {
  running: 'Running',
  success: 'Ran',
  error: 'Failed',
}

function humanizeToolName(name?: string): string {
  if (!name) {
    return 'tool'
  }
  return name.replace(/[_-]/g, ' ')
}

/**
 * Renders a single tool invocation as an inline status chip that transitions
 * running -> success/error in place. Successful results are collapsible so the
 * transcript stays readable.
 */
export function ToolActivity({ message }: ToolActivityProps) {
  const status =
    message.toolStatus ??
    (message.content.trim() ? resolveToolStatus(message.content) : 'running')
  const [expanded, setExpanded] = useState(false)
  const hasResult = status === 'success' && message.content.trim().length > 0

  return (
    <div className="flex justify-start">
      <div
        className={cn(
          'inline-flex max-w-full flex-col rounded-full border px-3 py-1.5 text-xs',
          status === 'error'
            ? 'border-destructive/40 bg-destructive/5 text-destructive'
            : 'border-border bg-muted text-muted-foreground',
        )}
      >
        <button
          type="button"
          onClick={() => hasResult && setExpanded((prev) => !prev)}
          className={cn(
            'flex items-center gap-2 text-left',
            hasResult ? 'cursor-pointer' : 'cursor-default',
          )}
          aria-expanded={hasResult ? expanded : undefined}
        >
          {status === 'running' && <Loader2 className="h-3.5 w-3.5 shrink-0 animate-spin text-primary" />}
          {status === 'success' && <CheckCircle2 className="h-3.5 w-3.5 shrink-0 text-green-600" />}
          {status === 'error' && <AlertTriangle className="h-3.5 w-3.5 shrink-0" />}
          <span className="font-medium">
            {STATUS_LABEL[status]}{' '}
            <span className="font-mono">{humanizeToolName(message.toolName)}</span>
          </span>
          {hasResult && (
            <ChevronDown
              className={cn('ml-1 h-3.5 w-3.5 shrink-0 transition-transform', expanded && 'rotate-180')}
            />
          )}
        </button>

        {expanded && hasResult && (
          <pre className="mt-2 max-h-48 overflow-auto whitespace-pre-wrap break-words rounded-lg border border-border bg-card p-2 font-mono text-[11px] text-muted-foreground">
            {message.content}
          </pre>
        )}
      </div>
    </div>
  )
}
