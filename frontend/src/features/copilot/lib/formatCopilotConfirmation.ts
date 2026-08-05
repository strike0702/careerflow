import {
  APPLICATION_SOURCE_LABELS,
  APPLICATION_STATUS_LABELS,
  OFFER_STATUS_LABELS,
} from '@/lib/constants'
import { COPILOT_TOOL_NAMES } from '@/features/copilot/constants'
import { formatCurrency, formatDate, formatDateTime, formatStatusLabel } from '@/lib/formatters'
import type { ApplicationStatus } from '@/types/application'

export interface CopilotConfirmationView {
  title: string
  description: string
  details: Array<{ label: string; value: string }>
}

const ROUND_TYPE_LABELS: Record<string, string> = {
  PHONE_SCREEN: 'Phone screen',
  TECHNICAL: 'Technical',
  SYSTEM_DESIGN: 'System design',
  BEHAVIORAL: 'Behavioral',
  HIRING_MANAGER: 'Hiring manager',
  HR: 'HR',
  ONSITE: 'Onsite',
}

const INTERVIEW_MODE_LABELS: Record<string, string> = {
  REMOTE: 'Remote',
  ONSITE: 'Onsite',
  PHONE: 'Phone',
}

function asString(value: unknown): string | undefined {
  if (value == null) {
    return undefined
  }
  const text = String(value).trim()
  return text.length > 0 ? text : undefined
}

function humanizeKey(key: string): string {
  return key
    .replace(/([A-Z])/g, ' $1')
    .replace(/_/g, ' ')
    .trim()
    .replace(/^\w/, (char) => char.toUpperCase())
}

function labelEnum(value: string, labels: Record<string, string>): string {
  return labels[value] ?? humanizeKey(value)
}

function applicationReference(applicationLabel: string | undefined): string {
  return applicationLabel ?? 'the selected application'
}

function statusLabel(raw: unknown): string | undefined {
  const status = asString(raw)
  if (!status) {
    return undefined
  }
  if (status in APPLICATION_STATUS_LABELS) {
    return formatStatusLabel(status as ApplicationStatus)
  }
  return labelEnum(status, APPLICATION_STATUS_LABELS)
}

function formatCreateApplication(args: Record<string, unknown>): CopilotConfirmationView {
  const companyName = asString(args.companyName) ?? 'Unknown company'
  const jobTitle = asString(args.jobTitle) ?? 'Unknown role'
  const details: Array<{ label: string; value: string }> = [
    { label: 'Company', value: companyName },
    { label: 'Role', value: jobTitle },
  ]

  const source = asString(args.source)
  if (source) {
    details.push({ label: 'Source', value: labelEnum(source, APPLICATION_SOURCE_LABELS) })
  }

  const status = statusLabel(args.status)
  if (status) {
    details.push({ label: 'Status', value: status })
  }

  const location = asString(args.location)
  if (location) {
    details.push({ label: 'Location', value: location })
  }

  const applicationDate = asString(args.applicationDate)
  if (applicationDate) {
    details.push({ label: 'Applied on', value: formatDate(applicationDate) })
  }

  const notes = asString(args.notes)
  if (notes) {
    details.push({ label: 'Notes', value: notes })
  }

  return {
    title: 'Add job application',
    description: `You're about to add ${jobTitle} at ${companyName}.`,
    details,
  }
}

function formatUpdateApplicationStatus(
  args: Record<string, unknown>,
  applicationLabel?: string,
): CopilotConfirmationView {
  const application = applicationReference(applicationLabel)
  const nextStatus = statusLabel(args.status) ?? 'a new status'

  return {
    title: 'Update application status',
    description: `You're about to change ${application} to ${nextStatus}.`,
    details: [
      { label: 'Application', value: application },
      { label: 'New status', value: nextStatus },
    ],
  }
}

function formatUpsertOffer(
  args: Record<string, unknown>,
  applicationLabel?: string,
): CopilotConfirmationView {
  const application = applicationReference(applicationLabel)
  const currency = asString(args.currency) ?? 'INR'
  const details: Array<{ label: string; value: string }> = [{ label: 'Application', value: application }]

  const salaryFields: Array<[string, string]> = [
    ['baseSalary', 'Base salary'],
    ['joiningBonus', 'Joining bonus'],
    ['annualBonus', 'Annual bonus'],
    ['stockValue', 'Stock value'],
  ]

  for (const [key, label] of salaryFields) {
    const raw = args[key]
    if (typeof raw === 'number') {
      details.push({ label, value: formatCurrency(raw, currency) })
    }
  }

  const offerStatus = asString(args.offerStatus)
  if (offerStatus) {
    details.push({ label: 'Offer status', value: labelEnum(offerStatus, OFFER_STATUS_LABELS) })
  }

  const joiningDate = asString(args.joiningDate)
  if (joiningDate) {
    details.push({ label: 'Joining date', value: formatDate(joiningDate) })
  }

  const notes = asString(args.notes)
  if (notes) {
    details.push({ label: 'Notes', value: notes })
  }

  return {
    title: 'Update offer details',
    description: `You're about to save offer details for ${application}.`,
    details,
  }
}

function formatScheduleInterview(
  args: Record<string, unknown>,
  applicationLabel?: string,
): CopilotConfirmationView {
  return formatInterviewAction('Schedule interview', 'schedule', args, applicationLabel)
}

function formatUpdateInterview(
  args: Record<string, unknown>,
  applicationLabel?: string,
): CopilotConfirmationView {
  return formatInterviewAction('Update interview', 'update', args, applicationLabel)
}

function formatDeleteInterview(args: Record<string, unknown>): CopilotConfirmationView {
  const roundType = asString(args.roundType)
  const roundLabel = roundType ? labelEnum(roundType, ROUND_TYPE_LABELS) : 'Interview'
  const scheduledAt = asString(args.scheduledAt)
  const when = scheduledAt ? formatDateTime(scheduledAt) : 'the selected time'
  const company = asString(args.companyName) ?? applicationReference(undefined)

  return {
    title: 'Delete interview',
    description: `You're about to delete the ${roundLabel.toLowerCase()} interview for ${company} scheduled for ${when}.`,
    details: [
      { label: 'Company', value: company },
      { label: 'Round', value: roundLabel },
      { label: 'When', value: when },
    ],
  }
}

function formatInterviewAction(
  title: string,
  verb: string,
  args: Record<string, unknown>,
  applicationLabel?: string,
): CopilotConfirmationView {
  const application = applicationReference(applicationLabel)
  const roundType = asString(args.roundType)
  const roundLabel = roundType ? labelEnum(roundType, ROUND_TYPE_LABELS) : 'Interview'
  const details: Array<{ label: string; value: string }> = [
    { label: 'Application', value: application },
    { label: 'Round', value: roundLabel },
  ]

  const mode = asString(args.mode)
  if (mode) {
    details.push({ label: 'Mode', value: labelEnum(mode, INTERVIEW_MODE_LABELS) })
  }

  const scheduledAt = asString(args.scheduledAt)
  if (scheduledAt) {
    details.push({ label: 'When', value: formatDateTime(scheduledAt) })
  }

  return {
    title,
    description: `You're about to ${verb} a ${roundLabel.toLowerCase()} interview for ${application}.`,
    details,
  }
}

function formatUpdateCandidateProfile(args: Record<string, unknown>): CopilotConfirmationView {
  const details: Array<{ label: string; value: string }> = []

  const targetRoles = asString(args.targetRoles)
  if (targetRoles) {
    details.push({ label: 'Target roles', value: targetRoles })
  }

  const min = args.targetSalaryMin
  const max = args.targetSalaryMax
  if (typeof min === 'number' || typeof max === 'number') {
    const minLabel = typeof min === 'number' ? formatCurrency(min) : '—'
    const maxLabel = typeof max === 'number' ? formatCurrency(max) : '—'
    details.push({ label: 'Target salary', value: `${minLabel} – ${maxLabel}` })
  }

  const skills = args.skills
  if (Array.isArray(skills) && skills.length > 0) {
    details.push({ label: 'Skills', value: skills.map(String).join(', ') })
  }

  return {
    title: 'Update profile',
    description: "You're about to update your candidate profile.",
    details,
  }
}

function formatGenericConfirmation(
  toolName: string,
  args: Record<string, unknown>,
  applicationLabel?: string,
): CopilotConfirmationView {
  const details = Object.entries(args)
    .filter(([, value]) => value != null && value !== '')
    .map(([key, value]) => {
      if (key === 'applicationId') {
        return {
          label: 'Application',
          value: applicationReference(applicationLabel),
        }
      }

      if (key === 'status') {
        return { label: 'Status', value: statusLabel(value) ?? String(value) }
      }

      if (Array.isArray(value)) {
        return { label: humanizeKey(key), value: value.map(String).join(', ') }
      }

      return { label: humanizeKey(key), value: String(value) }
    })

  return {
    title: humanizeKey(toolName),
    description: "You're about to make a change. Review the details below before confirming.",
    details,
  }
}

export function formatCopilotConfirmation(
  toolName: string,
  args: Record<string, unknown>,
  options?: { applicationLabel?: string },
): CopilotConfirmationView {
  switch (toolName) {
    case COPILOT_TOOL_NAMES.CREATE_APPLICATION:
      return formatCreateApplication(args)
    case COPILOT_TOOL_NAMES.UPDATE_APPLICATION_STATUS:
      return formatUpdateApplicationStatus(args, options?.applicationLabel)
    case COPILOT_TOOL_NAMES.UPSERT_OFFER:
      return formatUpsertOffer(args, options?.applicationLabel)
    case COPILOT_TOOL_NAMES.SCHEDULE_INTERVIEW:
      return formatScheduleInterview(args, options?.applicationLabel)
    case COPILOT_TOOL_NAMES.UPDATE_INTERVIEW:
      return formatUpdateInterview(args, options?.applicationLabel)
    case COPILOT_TOOL_NAMES.DELETE_INTERVIEW:
      return formatDeleteInterview(args)
    case COPILOT_TOOL_NAMES.UPDATE_CANDIDATE_PROFILE:
      return formatUpdateCandidateProfile(args)
    default:
      return formatGenericConfirmation(toolName, args, options?.applicationLabel)
  }
}
