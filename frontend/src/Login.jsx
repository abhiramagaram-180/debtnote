import { useState } from 'react'
import { api } from './api.js'
import Header from './Header.jsx'

export default function Login({ onLogin }) {
  const [isNew, setIsNew] = useState(false)
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const invited = new URLSearchParams(window.location.search).has('join')

  async function submit(event) {
    event.preventDefault()
    setBusy(true)
    try {
      if (isNew) {
        await api('POST', '/api/signup', { username: username.trim(), password })
        setIsNew(false) // the account exists now, so a retry should only log in
      }
      await api('POST', '/api/login', new URLSearchParams({ username, password }))
      await onLogin()
    } catch (problem) {
      setError(problem.status === 401 ? 'Wrong username or password.' : problem.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <Header big title="Debtnote" subtitle="Split trip and hostel bills with friends." />
      <main>
        {invited && <p className="note">You have been invited to a group. Log in or sign up to join it.</p>}
        <h2>{isNew ? 'Sign up' : 'Log in'}</h2>
      <form onSubmit={submit}>
        <label>
          Username
          <input value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="username" autoCapitalize="none" required />
        </label>
        <label>
          Password {isNew && '(at least 8 characters)'}
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete={isNew ? 'new-password' : 'current-password'} required />
        </label>
        <button disabled={busy}>{isNew ? 'Sign up' : 'Log in'}</button>
      </form>
      {error && <p className="error" role="alert">{error}</p>}
      <p>
        {isNew ? 'Already have an account? ' : 'New here? '}
        <button className="link" onClick={() => { setIsNew(!isNew); setError('') }}>{isNew ? 'Log in' : 'Sign up'}</button>
      </p>
      </main>
    </>
  )
}
