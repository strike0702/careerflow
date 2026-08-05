import type { ApplicationListParams } from '@/types/application'
import type { InterviewListParams } from '@/types/interview'

export const applicationKeys = {
  all: ['applications'] as const,
  list: (params?: ApplicationListParams) => ['applications', params] as const,
  detail: (id: string) => ['application', id] as const,
}

export const dashboardKeys = {
  all: ['dashboard'] as const,
}

export const activityKeys = {
  list: (limit?: number) => ['activities', limit] as const,
}

export const interviewKeys = {
  all: ['interviews'] as const,
  list: (params?: InterviewListParams) => ['interviews', params] as const,
  stats: ['interview-stats'] as const,
}

export const profileKeys = {
  all: ['profile'] as const,
}

export const resumeKeys = {
  all: ['resumes'] as const,
}

export const userKeys = {
  me: ['user', 'me'] as const,
}

export const copilotKeys = {
  conversations: ['copilot', 'conversations'] as const,
  conversation: (id: string) => ['copilot', 'conversation', id] as const,
}
