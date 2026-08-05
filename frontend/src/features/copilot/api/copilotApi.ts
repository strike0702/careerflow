import { apiClient } from '@/services/apiClient'
import type { ConversationDetail, ConversationSummary } from '@/types/copilot'
import type { Page } from '@/types/api'

export async function createConversation(title?: string): Promise<ConversationSummary> {
  const body = title?.trim() ? { title: title.trim() } : {}
  const { data } = await apiClient.post<ConversationSummary>('/api/v1/copilot/conversations', body)
  return data
}

export async function fetchConversations(page = 0, size = 20): Promise<Page<ConversationSummary>> {
  const { data } = await apiClient.get<Page<ConversationSummary>>('/api/v1/copilot/conversations', {
    params: { page, size },
  })
  return data
}

export async function fetchConversation(id: string): Promise<ConversationDetail> {
  const { data } = await apiClient.get<ConversationDetail>(`/api/v1/copilot/conversations/${id}`)
  return data
}

export async function deleteConversation(id: string): Promise<void> {
  await apiClient.delete(`/api/v1/copilot/conversations/${id}`)
}
