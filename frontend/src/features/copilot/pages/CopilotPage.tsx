import { useCallback } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { Loader2, Plus, Trash2 } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { CopilotPanel } from '@/features/copilot/components/CopilotPanel'
import {
  prefetchCopilotConversation,
  useCopilotConversations,
  useDeleteCopilotConversation,
} from '@/features/copilot/hooks/useCopilotConversations'
import { useCopilotSession } from '@/features/copilot/hooks/useCopilotSession'
import { cn } from '@/lib/utils'

export function CopilotPage() {
  const queryClient = useQueryClient()
  const {
    activeConversationId,
    panelSessionKey,
    initialMessages,
    isLoadingDetail,
    ensureConversation,
    selectConversation,
    startNewConversation,
    handleConversationActivity,
  } = useCopilotSession()

  const { data: conversations, isLoading } = useCopilotConversations()
  const deleteConversation = useDeleteCopilotConversation()

  const handlePrefetchConversation = useCallback(
    (conversationId: string) => {
      void prefetchCopilotConversation(queryClient, conversationId)
    },
    [queryClient],
  )

  const handleDeleteConversation = useCallback(
    async (conversationId: string, title: string) => {
      if (!window.confirm(`Delete "${title}"? This cannot be undone.`)) {
        return
      }

      await deleteConversation.mutateAsync(conversationId)

      if (activeConversationId === conversationId) {
        startNewConversation()
      }
    },
    [activeConversationId, deleteConversation, startNewConversation],
  )

  return (
    <div className="grid h-[calc(100vh-8rem)] gap-6 lg:grid-cols-[280px_1fr]">
      <aside className="hidden min-h-0 flex-col rounded-xl border bg-card p-4 lg:flex">
        <div className="mb-4 flex items-center justify-between">
          <h2 className="font-semibold">Conversations</h2>
          <Button size="sm" variant="outline" onClick={startNewConversation}>
            <Plus className="mr-1 h-4 w-4" />
            New
          </Button>
        </div>
        {isLoading ? (
          <Loader2 className="h-5 w-5 animate-spin text-muted-foreground" />
        ) : (
          <div className="min-h-0 flex-1 space-y-1 overflow-y-auto">
            {conversations?.content.map((conversation) => (
              <div
                key={conversation.id}
                className={cn(
                  'group flex items-center gap-1 rounded-md transition-colors',
                  activeConversationId === conversation.id
                    ? 'border-r-2 border-primary bg-accent font-semibold text-accent-foreground'
                    : 'hover:bg-muted',
                )}
              >
                <button
                  type="button"
                  onClick={() => selectConversation(conversation.id)}
                  onMouseEnter={() => handlePrefetchConversation(conversation.id)}
                  className="min-w-0 flex-1 truncate px-3 py-2 text-left text-sm"
                >
                  {conversation.title}
                </button>
                <Button
                  type="button"
                  size="icon"
                  variant="ghost"
                  className={cn(
                    'mr-1 h-7 w-7 shrink-0 opacity-0 transition-opacity group-hover:opacity-100',
                    activeConversationId === conversation.id && 'hover:bg-accent/80',
                  )}
                  aria-label={`Delete ${conversation.title}`}
                  disabled={deleteConversation.isPending}
                  onClick={() => void handleDeleteConversation(conversation.id, conversation.title)}
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </Button>
              </div>
            ))}
            {!conversations?.content.length && (
              <p className="text-sm text-muted-foreground">No conversations yet.</p>
            )}
          </div>
        )}
      </aside>

      <section className="relative flex min-h-0 flex-col rounded-xl border bg-card p-4">
        {isLoadingDetail && (
          <div className="absolute inset-0 z-10 flex items-center justify-center rounded-xl bg-card/80">
            <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
          </div>
        )}
        <CopilotPanel
          key={panelSessionKey}
          conversationId={activeConversationId}
          initialMessages={initialMessages}
          ensureConversation={ensureConversation}
          onConversationActivity={handleConversationActivity}
        />
      </section>
    </div>
  )
}
