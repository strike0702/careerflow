export const COPILOT_DOCK_DEFAULT_WIDTH = 380
export const COPILOT_DOCK_MIN_WIDTH = 320
export const COPILOT_DOCK_MAX_WIDTH = 640
export const COPILOT_DOCK_NAV_WIDTH = 256
export const COPILOT_DOCK_MAIN_MIN_WIDTH = 480
export const COPILOT_SESSION_IDLE_TTL_MS = 60 * 60 * 1000

export const COPILOT_TOOL_NAMES = {
  SEARCH_APPLICATIONS: 'search_applications',
  GET_APPLICATION: 'get_application',
  GET_DASHBOARD_METRICS: 'get_dashboard_metrics',
  GET_ACTIVITY_TIMELINE: 'get_activity_timeline',
  GET_CANDIDATE_PROFILE: 'get_candidate_profile',
  GET_CURRENT_USER: 'get_current_user',
  LIST_RESUMES: 'list_resumes',
  GET_RESUME: 'get_resume',
  UPDATE_RESUME: 'update_resume',
  SET_PRIMARY_RESUME: 'set_primary_resume',
  LIST_INTERVIEWS: 'list_interviews',
  GET_INTERVIEW: 'get_interview',
  GET_INTERVIEW_STATS: 'get_interview_stats',
  GET_INTERVIEW_RETROSPECTIVE: 'get_interview_retrospective',
  CREATE_APPLICATION: 'create_application',
  UPDATE_APPLICATION_STATUS: 'update_application_status',
  UPSERT_OFFER: 'upsert_offer',
  SCHEDULE_INTERVIEW: 'schedule_interview',
  UPDATE_INTERVIEW: 'update_interview',
  UPDATE_INTERVIEW_STATUS: 'update_interview_status',
  UPDATE_INTERVIEW_OUTCOME: 'update_interview_outcome',
  DELETE_INTERVIEW: 'delete_interview',
  UPSERT_INTERVIEW_RETROSPECTIVE: 'upsert_interview_retrospective',
  UPDATE_CANDIDATE_PROFILE: 'update_candidate_profile',
} as const

export type CopilotToolName = (typeof COPILOT_TOOL_NAMES)[keyof typeof COPILOT_TOOL_NAMES]

const COPILOT_MUTATING_TOOL_NAMES: readonly CopilotToolName[] = [
  COPILOT_TOOL_NAMES.CREATE_APPLICATION,
  COPILOT_TOOL_NAMES.UPDATE_APPLICATION_STATUS,
  COPILOT_TOOL_NAMES.UPSERT_OFFER,
  COPILOT_TOOL_NAMES.SCHEDULE_INTERVIEW,
  COPILOT_TOOL_NAMES.UPDATE_INTERVIEW,
  COPILOT_TOOL_NAMES.UPDATE_INTERVIEW_STATUS,
  COPILOT_TOOL_NAMES.UPDATE_INTERVIEW_OUTCOME,
  COPILOT_TOOL_NAMES.DELETE_INTERVIEW,
  COPILOT_TOOL_NAMES.UPSERT_INTERVIEW_RETROSPECTIVE,
  COPILOT_TOOL_NAMES.UPDATE_RESUME,
  COPILOT_TOOL_NAMES.SET_PRIMARY_RESUME,
  COPILOT_TOOL_NAMES.UPDATE_CANDIDATE_PROFILE,
]

export const COPILOT_MUTATING_TOOLS = new Set<string>(COPILOT_MUTATING_TOOL_NAMES)

export function isCopilotMutatingTool(toolName: string): boolean {
  return COPILOT_MUTATING_TOOLS.has(toolName)
}
