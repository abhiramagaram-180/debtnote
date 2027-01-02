import { useEffect, useState } from 'react'
import { api } from './api.js'
import Header from './Header.jsx'
import { Sheet } from './Sheet.jsx'

// The first screen: your groups, a button to make one, and "Join group" for invite links.
export default function Groups({ username, onLogOut }) {
  const [groups, setGroups] = useState(null)
  const [name, setName] = useState('')
  const [creating, setCreating] = useState(false)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const inviteCode = new URLSearchParams(window.location.search).get('join')

  useEffect(() => {
    api('GET', '/api/groups').then(setGroups).catch((problem) => setError(problem.message))
  }, [])

  // Both creating and joining answer with the group, which we then open.
  async function openGroupFrom(path, body) {
    setBusy(true)
    try {
      const group = await api('POST', path, body)
      window.history.replaceState(null, '', '/') // drops ?join=... from the address
      window.location.hash = group.id
    } catch (problem) {
      setError(problem.message)
      setBusy(false)
    }
  }

  function createGroup(event) {
    event.preventDefault()
    openGroupFrom('/api/groups', { name })
  }

  const errorMessage = error && <p className="error" role="alert">{error}</p>

  return (
    <>
      <Header title="Your groups" subtitle={username} action={<button className="onBlack" onClick={onLogOut}>Log out</button>} />
      <main>
        {inviteCode && (
          <div className="note">
            <p>You have been invited to a group.</p>
            <button disabled={busy} onClick={() => openGroupFrom(`/api/join/${encodeURIComponent(inviteCode)}`)}>Join group</button>
          </div>
        )}
        {!creating && errorMessage}

        {groups?.length === 0 && (
          <div className="empty">
            <h2>No groups yet</h2>
            <p>Make one for your trip or hostel room, or open an invite link from a friend.</p>
          </div>
        )}
        {groups?.length > 0 && <ul className="card">
          {groups.map((group) => (
            <li key={group.id}>
              <a className="group" href={`#${group.id}`}>
                {group.name}
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 5l7 7-7 7" /></svg>
              </a>
            </li>
          ))}
        </ul>}
        <button onClick={() => { setError(''); setCreating(true) }}>New group</button>
      </main>

      {creating && (
        <Sheet title="New group" onClose={() => setCreating(false)}>
          <form onSubmit={createGroup}>
            <label>
              Group name
              <input value={name} onChange={(e) => setName(e.target.value)} placeholder="Goa trip" maxLength={100} required />
            </label>
            {errorMessage}
            <button disabled={busy}>Create group</button>
          </form>
        </Sheet>
      )}
    </>
  )
}
