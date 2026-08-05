import { useMemo } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'
import { fetchApplication } from '@/features/applications/api/applicationsApi'
import { formatCopilotConfirmation } from '@/features/copilot/lib/formatCopilotConfirmation'
import {
  formatApplicationLabel,
  resolveCopilotApplicationLabel,
} from '@/features/copilot/lib/resolveCopilotApplicationLabel'
import { applicationKeys } from '@/lib/queryKeys'
import type { CopilotMessage, PendingConfirmation } from '@/types/copilot'

interface ConfirmActionDialogProps {
  confirmation: PendingConfirmation | null
  messages?: CopilotMessage[]
  isSubmitting?: boolean
  onConfirm: () => void
  onCancel: () => void
}

function asApplicationId(value: unknown): string | undefined {
  return typeof value === 'string' && value.trim().length > 0 ? value : undefined
}

export function ConfirmActionDialog({
  confirmation,
  messages = [],
  isSubmitting,
  onConfirm,
  onCancel,
}: ConfirmActionDialogProps) {
  const queryClient = useQueryClient()
  const applicationId = asApplicationId(confirmation?.arguments.applicationId)

  const cachedLabel = useMemo(() => {
    if (!applicationId) {
      return undefined
    }
    return resolveCopilotApplicationLabel(queryClient, applicationId, messages)
  }, [applicationId, messages, queryClient])

  const { data: fetchedApplication, isLoading: isLoadingApplication } = useQuery({
    queryKey: applicationKeys.detail(applicationId ?? ''),
    queryFn: async () => {
      const response = await fetchApplication(applicationId!)
      return response.application
    },
    enabled: Boolean(confirmation && applicationId && !cachedLabel),
    staleTime: 60_000,
  })

  const applicationLabel = useMemo(() => {
    if (cachedLabel) {
      return cachedLabel
    }
    if (fetchedApplication) {
      return formatApplicationLabel(fetchedApplication.companyName, fetchedApplication.jobTitle)
    }
    return undefined
  }, [cachedLabel, fetchedApplication])

  const view = useMemo(() => {
    if (!confirmation) {
      return null
    }

    return formatCopilotConfirmation(confirmation.toolName, confirmation.arguments, { applicationLabel })
  }, [applicationLabel, confirmation])

  return (
    <Dialog open={Boolean(confirmation)} onOpenChange={(open) => !open && onCancel()}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{view?.title ?? 'Confirm copilot action'}</DialogTitle>
          <DialogDescription>
            {view?.description ?? confirmation?.message ?? 'The copilot wants to modify your data.'}
          </DialogDescription>
        </DialogHeader>
        {view && view.details.length > 0 && (
          <dl className="space-y-3 rounded-md border bg-muted/40 p-4 text-sm">
            {view.details.map(({ label, value }) => (
              <div key={label} className="grid gap-1">
                <dt className="text-xs font-medium uppercase tracking-wide text-muted-foreground">{label}</dt>
                <dd className="break-words text-foreground">
                  {label === 'Application' && isLoadingApplication && !cachedLabel && !fetchedApplication
                    ? 'Loading application…'
                    : value}
                </dd>
              </div>
            ))}
          </dl>
        )}
        <DialogFooter>
          <Button variant="outline" onClick={onCancel} disabled={isSubmitting}>
            Cancel
          </Button>
          <Button onClick={onConfirm} disabled={isSubmitting || isLoadingApplication}>
            Confirm
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
