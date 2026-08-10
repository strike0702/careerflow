import { useState } from 'react'
import { Info, X } from 'lucide-react'
import { Button } from '@/components/ui/button'
import {
  dismissPortfolioDemoBanner,
  isPortfolioDemoBannerDismissed,
} from '@/lib/portfolioDemoBannerDismiss'

const GITHUB_REPO_URL = 'https://github.com/strike0702/careerflow'

export function PortfolioDemoBanner() {
  const [dismissed, setDismissed] = useState(() => isPortfolioDemoBannerDismissed())

  if (!import.meta.env.PROD || dismissed) {
    return null
  }

  const handleDismiss = () => {
    dismissPortfolioDemoBanner()
    setDismissed(true)
  }

  return (
    <div
      role="status"
      className="flex shrink-0 items-start gap-3 border-b border-amber-200/80 bg-amber-50 px-4 py-3 dark:border-amber-900/50 dark:bg-amber-950/40"
    >
      <Info className="mt-0.5 h-4 w-4 shrink-0 text-amber-700 dark:text-amber-400" aria-hidden />
      <div className="min-w-0 flex-1 space-y-1">
        <p className="text-sm font-medium text-amber-950 dark:text-amber-100">Portfolio demo</p>
        <p className="text-sm text-amber-900/80 dark:text-amber-200/80">
          This cloud deployment runs on free-tier services with hybrid tunneling. Some features
          (resume, interviews, notifications, full copilot tool routing) may be limited or
          unavailable.{' '}
          <a
            href={GITHUB_REPO_URL}
            target="_blank"
            rel="noopener noreferrer"
            className="font-medium underline underline-offset-2 hover:text-amber-950 dark:hover:text-amber-50"
          >
            Run the full stack locally
          </a>
          .
        </p>
      </div>
      <Button
        variant="ghost"
        size="icon"
        className="h-8 w-8 shrink-0 text-amber-800 hover:bg-amber-100 hover:text-amber-950 dark:text-amber-300 dark:hover:bg-amber-900/50 dark:hover:text-amber-50"
        onClick={handleDismiss}
        aria-label="Dismiss portfolio demo notice"
      >
        <X className="h-4 w-4" />
      </Button>
    </div>
  )
}
