import type { QueryClient } from '@tanstack/react-query'
import { COPILOT_TOOL_NAMES } from '@/features/copilot/constants'
import type { Page } from '@/types/api'
import type { Application, ApplicationSummary } from '@/types/application'
import type { CopilotMessage } from '@/types/copilot'
import { applicationKeys } from '@/lib/queryKeys'

interface ApplicationLike {
  id?: string
  companyName?: string
  jobTitle?: string
}

export function formatApplicationLabel(companyName: string, jobTitle: string): string {
  return `${companyName} — ${jobTitle}`
}

function labelFromRecord(record: ApplicationLike): string | undefined {
  const company = record.companyName?.trim()
  const title = record.jobTitle?.trim()
  if (company && title) {
    return formatApplicationLabel(company, title)
  }
  return undefined
}

function extractApplicationsFromToolResult(result: string): ApplicationLike[] {
  try {
    const parsed = JSON.parse(result) as unknown
    if (!parsed || typeof parsed !== 'object') {
      return []
    }

    const record = parsed as Record<string, unknown>
    if (record.application && typeof record.application === 'object') {
      return [record.application as ApplicationLike]
    }

    if (Array.isArray(record.content)) {
      return record.content.filter(
        (item): item is ApplicationLike => Boolean(item) && typeof item === 'object',
      )
    }

    if (typeof record.id === 'string' && typeof record.companyName === 'string') {
      return [record as ApplicationLike]
    }

    return []
  } catch {
    return []
  }
}

export function resolveApplicationLabelFromMessages(
  messages: CopilotMessage[],
  applicationId: string,
): string | undefined {
  for (let index = messages.length - 1; index >= 0; index -= 1) {
    const message = messages[index]
    if (message.role !== 'TOOL' || !message.content.trim()) {
      continue
    }
    if (
      message.toolName !== COPILOT_TOOL_NAMES.SEARCH_APPLICATIONS
      && message.toolName !== COPILOT_TOOL_NAMES.GET_APPLICATION
    ) {
      continue
    }

    const matches = extractApplicationsFromToolResult(message.content)
    const match = matches.find((application) => application.id === applicationId)
    if (match) {
      return labelFromRecord(match)
    }
  }

  return undefined
}

export function resolveApplicationLabelFromCache(
  queryClient: QueryClient,
  applicationId: string,
): string | undefined {
  const detail = queryClient.getQueryData<Application>(applicationKeys.detail(applicationId))
  if (detail) {
    return formatApplicationLabel(detail.companyName, detail.jobTitle)
  }

  const listQueries = queryClient.getQueriesData<Page<ApplicationSummary>>({
    queryKey: applicationKeys.all,
  })

  for (const [, data] of listQueries) {
    const match = data?.content.find((application) => application.id === applicationId)
    if (match) {
      return formatApplicationLabel(match.companyName, match.jobTitle)
    }
  }

  return undefined
}

export function resolveCopilotApplicationLabel(
  queryClient: QueryClient,
  applicationId: string | undefined,
  messages: CopilotMessage[] = [],
): string | undefined {
  if (!applicationId) {
    return undefined
  }

  return (
    resolveApplicationLabelFromCache(queryClient, applicationId) ??
    resolveApplicationLabelFromMessages(messages, applicationId)
  )
}
