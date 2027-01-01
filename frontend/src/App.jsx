import { useEffect, useState } from 'react'
import { api } from './api.js'
import GroupPage from './GroupPage.jsx'
import Groups from './Groups.jsx'
import Login from './Login.jsx'

// The open group is kept in the address, like /#12, so refresh and the back button work.
function groupInAddress() {
  return Number(window.location.hash.slice(1)) || null
}

export default function App() {
  // undefined: still checking, null: logged out, text: logged in
  const [username, setUsername] = useState(undefined)
  const [groupId, setGroupId] = useState(groupInAddress)
  const [error, setError] = useState('')

  async function checkLogin() {
    try {
      setUsername((await api('GET', '/api/me')).username)
      setError('')
    } catch (problem) {
      if (problem.status === 401) setUsername(null)
      else setError(problem.message)
    }
  }

  useEffect(() => {
    checkLogin()
    const onAddressChange = () => setGroupId(groupInAddress())
    window.addEventListener('hashchange', onAddressChange)
    return () => window.removeEventListener('hashchange', onAddressChange)
  }, [])

  async function logOut() {
    try {
      await api('POST', '/api/logout')
      window.location.hash = ''
    } catch (problem) {
      setError(problem.message)
      return
    }
    await checkLogin()
  }

  return (
    <main>
      <header>
        <h1><a href="#">Debtnote</a></h1>
        {username && <span>{username} <button className="plain" onClick={logOut}>Log out</button></span>}
      </header>

      {error && <p className="error" role="alert">{error}</p>}
      {username === null && <Login onLogin={checkLogin} />}
      {username && !groupId && <Groups />}
      {username && groupId && <GroupPage key={groupId} id={groupId} username={username} />}
    </main>
  )
}
