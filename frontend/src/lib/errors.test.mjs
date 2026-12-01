import assert from 'node:assert/strict'
import test from 'node:test'
import { AxiosError } from 'axios'
import { getErrorMessage } from './errors.js'

test('HTTP errors without API JSON are not described as connection failures', () => {
  const error = new AxiosError('Request failed', 'ERR_BAD_RESPONSE', {}, null, {
    status: 403,
    data: 'Invalid CORS request',
  })
  assert.match(getErrorMessage(error), /HTTP 403/)
})

test('API message is kept and transport failures remain connection failures', () => {
  const validationError = new AxiosError('Request failed', 'ERR_BAD_REQUEST', {}, null, {
    status: 400,
    data: { message: 'Tên đăng nhập đã tồn tại' },
  })
  assert.equal(getErrorMessage(validationError), 'Tên đăng nhập đã tồn tại')
  assert.equal(getErrorMessage(new AxiosError('Network Error', 'ERR_NETWORK')), 'Không thể kết nối tới máy chủ')
})
