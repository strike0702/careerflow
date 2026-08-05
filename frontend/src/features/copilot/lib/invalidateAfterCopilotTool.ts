import type { QueryClient } from '@tanstack/react-query'
import {
  invalidateApplicationDomainQueries,
  invalidateInterviewDomainQueries,
  invalidateProfileDomainQueries,
} from '@/lib/domainQueryInvalidation'
import { resumeKeys } from '@/lib/queryKeys'
import { COPILOT_TOOL_NAMES, isCopilotMutatingTool } from '@/features/copilot/constants'

function extractApplicationId(
  result: string,
  toolArguments?: Record<string, unknown>,
): string | undefined {
  if (toolArguments?.applicationId != null) {
    return String(toolArguments.applicationId)
  }

  try {
    const parsed = JSON.parse(result) as Record<string, unknown>
    if (parsed.error) {
      return undefined
    }

    const application = parsed.application as { id?: string } | undefined
    if (application?.id) {
      return application.id
    }
    if (typeof parsed.applicationId === 'string') {
      return parsed.applicationId
    }
    if (typeof parsed.id === 'string') {
      return parsed.id
    }
  } catch {
    // Plain-text tool results have no structured application id.
  }

  return undefined
}

function extractInterviewApplicationId(
  result: string,
  toolArguments?: Record<string, unknown>,
): string | undefined {
  const fromArgs = extractApplicationId(result, toolArguments)
  if (fromArgs) {
    return fromArgs
  }

  try {
    const parsed = JSON.parse(result) as Record<string, unknown>
    if (typeof parsed.applicationId === 'string') {
      return parsed.applicationId
    }
  } catch {
    // Ignore parse failures.
  }

  return undefined
}

function isSuccessfulToolResult(result: string): boolean {
  try {
    const parsed = JSON.parse(result) as { error?: string; status?: number }
    if (parsed.error) {
      return false
    }
    if (typeof parsed.status === 'number' && parsed.status >= 400) {
      return false
    }
  } catch {
    return true
  }

  return true
}

export function invalidateAfterCopilotTool(
  queryClient: QueryClient,
  toolName: string,
  result: string,
  toolArguments?: Record<string, unknown>,
): void {
  if (!isCopilotMutatingTool(toolName) || !isSuccessfulToolResult(result)) {
    return
  }

  const applicationId = extractApplicationId(result, toolArguments)
  const interviewApplicationId = extractInterviewApplicationId(result, toolArguments)

  switch (toolName) {
    case COPILOT_TOOL_NAMES.CREATE_APPLICATION:
    case COPILOT_TOOL_NAMES.UPDATE_APPLICATION_STATUS:
    case COPILOT_TOOL_NAMES.UPSERT_OFFER:
      invalidateApplicationDomainQueries(queryClient, applicationId)
      break
    case COPILOT_TOOL_NAMES.SCHEDULE_INTERVIEW:
    case COPILOT_TOOL_NAMES.UPDATE_INTERVIEW:
    case COPILOT_TOOL_NAMES.UPDATE_INTERVIEW_STATUS:
    case COPILOT_TOOL_NAMES.UPDATE_INTERVIEW_OUTCOME:
    case COPILOT_TOOL_NAMES.DELETE_INTERVIEW:
    case COPILOT_TOOL_NAMES.UPSERT_INTERVIEW_RETROSPECTIVE:
      invalidateInterviewDomainQueries(queryClient, interviewApplicationId ?? applicationId)
      invalidateApplicationDomainQueries(queryClient, interviewApplicationId ?? applicationId)
      break
    case COPILOT_TOOL_NAMES.UPDATE_RESUME:
    case COPILOT_TOOL_NAMES.SET_PRIMARY_RESUME:
      void queryClient.invalidateQueries({ queryKey: resumeKeys.all })
      break
    case COPILOT_TOOL_NAMES.UPDATE_CANDIDATE_PROFILE:
      invalidateProfileDomainQueries(queryClient)
      break
  }
}
