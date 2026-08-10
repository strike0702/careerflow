export const storageKeys = {
  /** @deprecated Migrated to copilotDockOpen */
  copilotDockExpanded: 'copilot-dock-expanded',
  /** @deprecated Migrated to sessionStorage copilot.session:{sub} */
  copilotActiveConversationId: 'copilot-active-conversation-id',
  copilotDockWidth: 'copilot-dock-width',
  copilotDockOpen: 'copilot-dock-open',
  copilotSessionPrefix: 'copilot.session:',
  profileBannerDismissedPrefix: 'careerflow.profile-banner.dismissed:',
  portfolioDemoBannerDismissed: 'careerflow.portfolio-demo-banner.dismissed',
} as const
