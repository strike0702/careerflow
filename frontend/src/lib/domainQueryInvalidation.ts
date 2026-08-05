import type { QueryClient } from '@tanstack/react-query'
import {
  activityKeys,
  applicationKeys,
  copilotKeys,
  dashboardKeys,
  interviewKeys,
  profileKeys,
} from '@/lib/queryKeys'

export function invalidateApplicationDomainQueries(queryClient: QueryClient, applicationId?: string) {
  void queryClient.invalidateQueries({ queryKey: applicationKeys.all })
  void queryClient.invalidateQueries({ queryKey: dashboardKeys.all })
  void queryClient.invalidateQueries({ queryKey: activityKeys.list() })
  if (applicationId) {
    void queryClient.invalidateQueries({ queryKey: applicationKeys.detail(applicationId) })
  }
}

export function invalidateInterviewDomainQueries(queryClient: QueryClient, applicationId?: string) {
  void queryClient.invalidateQueries({ queryKey: interviewKeys.all })
  void queryClient.invalidateQueries({ queryKey: interviewKeys.stats })
  void queryClient.invalidateQueries({ queryKey: dashboardKeys.all })
  if (applicationId) {
    void queryClient.invalidateQueries({ queryKey: interviewKeys.list({ applicationId }) })
  }
}

export function invalidateProfileDomainQueries(queryClient: QueryClient) {
  void queryClient.invalidateQueries({ queryKey: profileKeys.all })
}

export function invalidateCopilotConversationQueries(
  queryClient: QueryClient,
  conversationId?: string | null,
) {
  void queryClient.invalidateQueries({ queryKey: copilotKeys.conversations })
  if (conversationId) {
    void queryClient.invalidateQueries({ queryKey: copilotKeys.conversation(conversationId) })
  }
}
