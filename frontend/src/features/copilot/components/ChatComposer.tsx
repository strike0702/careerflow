import {
  type FormEvent,
  type KeyboardEvent,
  type ReactNode,
  useCallback,
  useLayoutEffect,
  useRef,
  useState,
} from 'react'
import { Send, Square } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

interface ChatComposerProps {
  onSend: (message: string) => void
  onStop: () => void
  isBusy: boolean
  disabled?: boolean
  placeholder?: string
  voiceButton?: ReactNode
  value?: string
  onChange?: (value: string) => void
}

const MAX_TEXTAREA_HEIGHT = 160

export function ChatComposer({
  onSend,
  onStop,
  isBusy,
  disabled = false,
  placeholder = 'Message CareerFlow Copilot…',
  voiceButton,
  value: controlledValue,
  onChange,
}: ChatComposerProps) {
  const [internalValue, setInternalValue] = useState('')
  const textareaRef = useRef<HTMLTextAreaElement>(null)
  const isControlled = controlledValue !== undefined
  const value = isControlled ? controlledValue : internalValue

  const setValue = useCallback(
    (next: string) => {
      if (isControlled) {
        onChange?.(next)
      } else {
        setInternalValue(next)
      }
    },
    [isControlled, onChange],
  )

  const resize = useCallback(() => {
    const el = textareaRef.current
    if (!el) {
      return
    }
    el.style.height = 'auto'
    el.style.height = `${Math.min(el.scrollHeight, MAX_TEXTAREA_HEIGHT)}px`
  }, [])

  useLayoutEffect(resize, [value, resize])

  const submit = useCallback(() => {
    const trimmed = value.trim()
    if (!trimmed || isBusy || disabled) {
      return
    }
    onSend(trimmed)
    setValue('')
  }, [value, isBusy, disabled, onSend, setValue])

  const handleSubmit = useCallback(
    (event: FormEvent) => {
      event.preventDefault()
      submit()
    },
    [submit],
  )

  const handleKeyDown = useCallback(
    (event: KeyboardEvent<HTMLTextAreaElement>) => {
      if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
        event.preventDefault()
        submit()
      }
    },
    [submit],
  )

  return (
    <form onSubmit={handleSubmit} className="border-t pt-3">
      <div
        className={cn(
          'flex items-end gap-2 rounded-2xl border border-input bg-card p-2 shadow-sm transition-colors focus-within:border-primary/50 focus-within:ring-2 focus-within:ring-ring/40',
          disabled && 'opacity-60',
        )}
      >
        {voiceButton}
        <label htmlFor="copilot-composer" className="sr-only">
          Message the copilot
        </label>
        <textarea
          id="copilot-composer"
          ref={textareaRef}
          value={value}
          onChange={(event) => setValue(event.target.value)}
          onKeyDown={handleKeyDown}
          rows={1}
          disabled={disabled}
          placeholder={placeholder}
          className="max-h-40 flex-1 resize-none bg-transparent px-2 py-1.5 text-sm outline-none placeholder:text-muted-foreground disabled:cursor-not-allowed"
        />
        {isBusy ? (
          <Button type="button" size="icon" variant="secondary" onClick={onStop} aria-label="Stop generating">
            <Square className="h-4 w-4" />
          </Button>
        ) : (
          <Button type="submit" size="icon" disabled={disabled || !value.trim()} aria-label="Send message">
            <Send className="h-4 w-4" />
          </Button>
        )}
      </div>
      <p className="mt-1.5 px-1 text-[11px] text-muted-foreground">
        Enter to send · Shift + Enter for a new line
      </p>
    </form>
  )
}
