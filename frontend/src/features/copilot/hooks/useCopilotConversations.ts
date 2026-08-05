import { useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query'
import {
  createConversation,
  deleteConversation,
  fetchConversation,
  fetchConversations,
} from '@/features/copilot/api/copilotApi'
import { copilotKeys } from '@/lib/queryKeys'

export const COPILOT_CONVERSATION_STALE_TIME = 5 * 60 * 1000

export function prefetchCopilotConversation(queryClient: QueryClient, id: string) {
  return queryClient.prefetchQuery({
    queryKey: copilotKeys.conversation(id),
    queryFn: () => fetchConversation(id),
    staleTime: COPILOT_CONVERSATION_STALE_TIME,
  })
}

export function useCopilotConversations() {
  return useQuery({
    queryKey: copilotKeys.conversations,
    queryFn: () => fetchConversations(),
  })
}

export function useCopilotConversation(id: string | null) {
  return useQuery({
    queryKey: copilotKeys.conversation(id ?? ''),
    queryFn: () => fetchConversation(id!),
    enabled: Boolean(id),
    staleTime: COPILOT_CONVERSATION_STALE_TIME,
  })
}

export function useCreateCopilotConversation() {
  const queryClient = useQueryClient()

  return async (title?: string) => {
    const conversation = await createConversation(title)
    await queryClient.invalidateQueries({ queryKey: copilotKeys.conversations })
    return conversation
  }
}

export function useDeleteCopilotConversation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (id: string) => deleteConversation(id),
    onSuccess: (_data, id) => {
      void queryClient.invalidateQueries({ queryKey: copilotKeys.conversations })
      void queryClient.removeQueries({ queryKey: copilotKeys.conversation(id) })
    },
  })
}
