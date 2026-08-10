import { storageKeys } from '@/lib/storageKeys'

export function isPortfolioDemoBannerDismissed(): boolean {
  return localStorage.getItem(storageKeys.portfolioDemoBannerDismissed) === 'true'
}

export function dismissPortfolioDemoBanner(): void {
  localStorage.setItem(storageKeys.portfolioDemoBannerDismissed, 'true')
}
