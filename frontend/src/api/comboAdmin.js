import { apiClient } from './client'

export async function fetchAdminCombos() {
  const { data } = await apiClient.get('/admin/combos')
  return data.data
}

export async function saveCombo(combo) {
  const path = combo.id ? `/admin/combos/${combo.id}` : '/admin/combos'
  const { data } = combo.id ? await apiClient.put(path, combo) : await apiClient.post(path, combo)
  return data.data
}
