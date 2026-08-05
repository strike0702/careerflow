import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { fetchProfile, updateProfile } from '@/features/profile/api/profileApi'
import type { ProfileUpdateRequest } from '@/types/user'
import { profileKeys } from '@/lib/queryKeys'

export function useProfile() {
  return useQuery({
    queryKey: profileKeys.all,
    queryFn: fetchProfile,
    staleTime: 2 * 60_000,
  })
}

export function useProfileMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (request: ProfileUpdateRequest) => updateProfile(request),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: profileKeys.all })
    },
  })
}
