import { api } from '@/shared/lib/api'
export const vantagensApi = {
  list: api.advantages,
  save: api.saveAdvantage,
  remove: api.deleteAdvantage,
  redeem: api.redeem,
  preview: api.redemptionPreview,
  uploadPhoto: api.uploadPhoto,
}
