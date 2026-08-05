import { useQuery } from '@tanstack/react-query'
import { fetchActivities, fetchDashboard } from '@/features/dashboard/api/dashboardApi'
import { activityKeys, dashboardKeys } from '@/lib/queryKeys'

export function useDashboard() {
  return useQuery({
    queryKey: dashboardKeys.all,
    queryFn: fetchDashboard,
  })
}

export function useRecentActivities(limit = 10) {
  return useQuery({
    queryKey: activityKeys.list(limit),
    queryFn: () => fetchActivities(limit),
  })
}
