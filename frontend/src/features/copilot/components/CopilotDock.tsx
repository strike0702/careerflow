import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { Bot, ExternalLink, X } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from '@/components/ui/sheet'
import { CopilotPanel } from '@/features/copilot/components/CopilotPanel'
import { CopilotResizeHandle } from '@/features/copilot/components/CopilotResizeHandle'
import {
  clampCopilotDockWidth,
  type CopilotDockLayoutState,
} from '@/features/copilot/hooks/useCopilotDockLayout'
import { useCopilotSession } from '@/features/copilot/hooks/useCopilotSession'
import { useMediaQuery } from '@/hooks/useMediaQuery'
import { ROUTES } from '@/routes/paths'
import { cn } from '@/lib/utils'
import type { CopilotMessage } from '@/types/copilot'

type CopilotDockProps = CopilotDockLayoutState

function CopilotPanelBody({
  panelSessionKey,
  conversationId,
  initialMessages,
  ensureConversation,
  onConversationActivity,
}: {
  panelSessionKey: string
  conversationId: string | null
  initialMessages: CopilotMessage[]
  ensureConversation: () => Promise<string>
  onConversationActivity: () => void
}) {
  return (
    <div className="min-h-0 flex-1">
      <CopilotPanel
        key={panelSessionKey}
        conversationId={conversationId}
        initialMessages={initialMessages}
        ensureConversation={ensureConversation}
        onConversationActivity={onConversationActivity}
      />
    </div>
  )
}

function CopilotDockContent({
  open,
  width,
  setOpen,
  setWidth,
  resetWidth,
  toggleButtonRef,
  minWidth,
}: CopilotDockProps) {
  const isDesktop = useMediaQuery('(min-width: 1024px)')
  const asideRef = useRef<HTMLElement>(null)
  const [isDragging, setIsDragging] = useState(false)
  const {
    activeConversationId,
    panelSessionKey,
    initialMessages,
    ensureConversation,
    handleConversationActivity,
  } = useCopilotSession()

  const [mobileOpen, setMobileOpen] = useState(false)

  const getMaxWidth = useCallback(() => clampCopilotDockWidth(Number.MAX_SAFE_INTEGER), [])

  const handleClose = useCallback(() => {
    setOpen(false)
  }, [setOpen])

  useEffect(() => {
    if (!isDesktop) {
      return
    }

    if (open) {
      requestAnimationFrame(() => {
        document.getElementById('copilot-composer')?.focus()
      })
      return
    }

    toggleButtonRef.current?.focus()
  }, [isDesktop, open, toggleButtonRef])

  const panelProps = {
    panelSessionKey,
    conversationId: activeConversationId,
    initialMessages,
    ensureConversation,
    onConversationActivity: handleConversationActivity,
  }

  const headerActions = (
    <div className="flex items-center gap-1">
      <Button variant="ghost" size="icon" className="h-8 w-8" asChild>
        <Link to={ROUTES.copilot} aria-label="Open full page copilot">
          <ExternalLink className="h-4 w-4" />
        </Link>
      </Button>
      {isDesktop && (
        <Button
          variant="ghost"
          size="icon"
          className="h-8 w-8"
          onClick={handleClose}
          aria-label="Close copilot"
        >
          <X className="h-4 w-4" />
        </Button>
      )}
    </div>
  )

  if (isDesktop) {
    const effectiveWidth = open ? width : 0

    return (
      <aside
        id="copilot-dock"
        ref={asideRef}
        aria-hidden={!open}
        inert={open ? undefined : true}
        data-dragging={isDragging ? 'true' : undefined}
        className={cn(
          'relative hidden shrink-0 flex-col overflow-hidden border-l border-border bg-card shadow-sm lg:flex',
          !isDragging && 'transition-[width] duration-200 ease-out motion-reduce:transition-none',
        )}
        style={{ width: effectiveWidth }}
      >
        {open && (
          <CopilotResizeHandle
            asideRef={asideRef}
            width={width}
            minWidth={minWidth}
            getMaxWidth={getMaxWidth}
            onWidthChange={setWidth}
            onDragStart={() => setIsDragging(true)}
            onDragEnd={() => setIsDragging(false)}
            onReset={resetWidth}
          />
        )}
        <Card className="flex h-full min-h-0 flex-col rounded-none border-0 shadow-none">
          <CardHeader className="flex shrink-0 flex-row items-center justify-between space-y-0 border-b px-4 py-3">
            <CardTitle className="flex items-center gap-2 text-base">
              <Bot className="h-5 w-5 text-primary" />
              CareerFlow Copilot
            </CardTitle>
            {headerActions}
          </CardHeader>
          <CardContent className="flex min-h-0 flex-1 flex-col p-4 pt-0">
            <CopilotPanelBody {...panelProps} />
          </CardContent>
        </Card>
      </aside>
    )
  }

  return (
    <Sheet open={mobileOpen} onOpenChange={setMobileOpen}>
      <SheetTrigger asChild>
        <Button
          className={cn('fixed bottom-6 right-6 z-50 h-12 rounded-full px-4 shadow-lg lg:hidden')}
          aria-label="Open copilot"
        >
          <Bot className="mr-2 h-5 w-5" />
          Copilot
        </Button>
      </SheetTrigger>
      <SheetContent side="right" className="flex w-full max-w-md flex-col p-0 sm:max-w-md">
        <SheetHeader className="shrink-0 border-b px-4 py-3">
          <div className="flex items-center justify-between pr-8">
            <SheetTitle className="flex items-center gap-2 text-base">
              <Bot className="h-5 w-5 text-primary" />
              CareerFlow Copilot
            </SheetTitle>
            <Button variant="ghost" size="icon" className="h-8 w-8" asChild>
              <Link to={ROUTES.copilot} aria-label="Open full page copilot">
                <ExternalLink className="h-4 w-4" />
              </Link>
            </Button>
          </div>
        </SheetHeader>
        <div className="flex min-h-0 flex-1 flex-col p-4">
          <CopilotPanelBody {...panelProps} />
        </div>
      </SheetContent>
    </Sheet>
  )
}

export function CopilotDock(props: CopilotDockProps) {
  const location = useLocation()

  if (location.pathname === ROUTES.copilot) {
    return null
  }

  return <CopilotDockContent {...props} />
}
