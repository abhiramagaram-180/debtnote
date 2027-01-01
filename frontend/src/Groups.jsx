import { useEffect, useState } from 'react'
import { api } from './api.js'

// The list of your groups, a form to make one, and the "Join" button for invite links.
export default function Groups() {
  const [groups, setGroups] = useState(null)
  const [name, setName] = useState('')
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

  return (
    <>
      {inviteCode && (
        <div className="note">
          <p>You have been invited to a group.</p>
          <button disabled={busy} onClick={() => openGroupFrom(`/api/join/${encodeURIComponent(inviteCode)}`)}>Join group</button>
        </div>
      )}
      {error && <p className="error" role="alert">{error}</p>}

      <h2>Your groups</h2>
      {groups?.length === 0 && <p>You are not in any groups yet. Make one below, or open an invite link from a friend.</p>}
      <ul>
        {groups?.map((group) => (
          <li key={group.id}><a href={`#${group.id}`}>{group.name}</a></li>
        ))}
      </ul>

      <h2>New group</h2>
      <form onSubmit={createGroup}>
        <label>
          Group name
          <input value={name} onChange={(e) => setName(e.target.value)} placeholder="Goa trip" maxLength={100} required />
        </label>
        <button disabled={busy}>Create group</button>
      </form>
    </>
  )
}
