import axios from 'axios'

export function getErrorMessage(error) {
  if (axios.isAxiosError(error)) {
    const message = error.response?.data?.message
    if (typeof message === 'string' && message.trim()) return message
    const status = error.response?.status
    if (status === 403) return 'Máy chủ từ chối yêu cầu (HTTP 403). Vui lòng thử lại hoặc liên hệ hỗ trợ.'
    if (status) return `Yêu cầu thất bại (HTTP ${status}). Vui lòng thử lại.`
    return 'Không thể kết nối tới máy chủ'
  }
  if (error instanceof Error) {
    return error.message
  }
  return 'Đã có lỗi xảy ra, vui lòng thử lại sau'
}
