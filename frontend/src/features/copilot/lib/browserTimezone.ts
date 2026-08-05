export function getBrowserTimezone(): string {
  try {
    return Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC'
  } catch {
    return 'UTC'
  }
}

export function withCopilotTimezone<T extends { timezone?: string }>(request: T): T {
  return {
    ...request,
    timezone: getBrowserTimezone(),
  }
}
