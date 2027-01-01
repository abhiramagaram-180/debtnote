// Sends one request to the backend and returns its JSON answer.
// Throws an Error with a message we can show to the user.
export async function api(method, path, body) {
  const headers = {}

  // The backend puts this token in a cookie. Sending it back proves the request came from our page.
  const token = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)
  if (token) headers['X-XSRF-TOKEN'] = decodeURIComponent(token[1])

  // Login sends a form (URLSearchParams). Everything else sends JSON.
  if (body && !(body instanceof URLSearchParams)) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(body)
  }

  let response
  try {
    response = await fetch(path, { method, headers, body })
  } catch {
    throw new Error('Could not reach the server. Check your connection and try again.')
  }

  const text = await response.text()
  if (response.ok) return text ? JSON.parse(text) : null

  // The login has expired, so reload to show the login form.
  if (response.status === 401 && path !== '/api/me' && path !== '/api/login') window.location.reload()

  let message = 'Something went wrong. Please try again.'
  try {
    message = JSON.parse(text).detail || message
  } catch {
    // The answer was not JSON, so keep the general message.
  }
  const error = new Error(message)
  error.status = response.status
  throw error
}
