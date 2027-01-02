import { useEffect, useState } from 'react'
import { api } from './api.js'
import GroupPage from './GroupPage.jsx'
import Groups from './Groups.jsx'
import Login from './Login.jsx'

// The address says which screen is open, so refresh and the back button work.
// /#12/balances is the balances of group 12, and /#12/edit/7 edits its expense 7.
function readAddress() {
  const [groupId, tab, expenseId] = window.location.hash.slice(1).split('/')
  return { groupId: Number(groupId) || null, tab: tab || 'expenses', expenseId: Number(expenseId) || null }
}

export default function App() {
  // undefined: still checking, null: logged out, text: logged in
  const [username, setUsername] = useState(undefined)
  const [address, setAddress] = useState(readAddress)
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
    const onAddressChange = () => {
      setAddress(readAddress())
      window.scrollTo(0, 0)
    }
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
    <div className="app">
      {error && <p className="error" role="alert">{error}</p>}
      {username === null && <Login onLogin={checkLogin} />}
      {username && !address.groupId && <Groups username={username} onLogOut={logOut} />}
      {username && address.groupId && (
        <GroupPage key={address.groupId} id={address.groupId} tab={address.tab} expenseId={address.expenseId} username={username} />
      )}
    </div>
  )
}
