import { apiClient } from './client'

export async function fetchMovies(params = {}, config = {}) {
  const { data } = await apiClient.get('/movies', { ...config, params })
  return data.data
}

export async function fetchMovie(movieId) {
  const { data } = await apiClient.get(`/movies/${movieId}`)
  return data.data
}

export async function fetchPromotions(config = {}) {
  const { data } = await apiClient.get('/promotions', config)
  return data.data
}

export async function fetchPromotion(promotionId) {
  const { data } = await apiClient.get(`/promotions/${promotionId}`)
  return data.data
}

export async function fetchTicketPrices() {
  const { data } = await apiClient.get('/ticket-prices')
  return data.data
}

export async function fetchShowtimes(movieId, date) {
  const { data } = await apiClient.get(`/movies/${movieId}/showtimes`, {
    params: { date },
  })
  return data.data
}
export async function fetchShowtimesByDate(date, config = {}) {
  const { data } = await apiClient.get('/showtimes', {
    ...config,
    params: { ...config.params, date },
  })

  return data.data
}
export async function fetchSeatMap(showtimeId, config = {}) {
  const { data } = await apiClient.get(`/showtimes/${showtimeId}/seat-map`, config)
  return data.data
}

export async function fetchCombos(config = {}) {
  const { data } = await apiClient.get('/combos', config)
  return data.data
}
