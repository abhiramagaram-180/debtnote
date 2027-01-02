import { useEffect, useState } from 'react'
import { api } from './api.js'
import ExpenseForm from './ExpenseForm.jsx'
import Expenses from './Expenses.jsx'
import Header from './Header.jsx'
import { formatPaise } from './money.js'
import { Confirm, Sheet } from './Sheet.jsx'

const tabs = [
  { id: 'expenses', name: 'Expenses', icon: 'M6 3h12v18l-3-2-3 2-3-2-3 2zM9 8h6M9 12h6' },
  { id: 'add', name: 'Add', icon: 'M12 5v14M5 12h14' },
  { id: 'balances', name: 'Balances', icon: 'M12 4v16M8 20h8M5 7h14M5 7l-3 7h6zM19 7l-3 7h6z' },
  { id: 'settle', name: 'Settle up', icon: 'M4 8h14l-4-4M20 16H6l4 4' },
]

// One group. The address picks the tab, see App.jsx.
export default function GroupPage({ id, tab, expenseId, username }) {
  const [page, setPage] = useState(null)
  const [error, setError] = useState('')
  const [inviting, setInviting] = useState(false)

  async function load() {
    try {
      setPage(await api('GET', `/api/groups/${id}`))
      setError('')
    } catch (problem) {
      setError(problem.message)
    }
  }

  // Also runs on every tab change, to pick up what friends have added.
  useEffect(() => {
    load()
  }, [tab])

  async function savedExpense() {
    await load()
    window.location.hash = `${id}/expenses`
  }

  const editing = tab === 'edit' && page?.expenses.find((expense) => expense.id === expenseId)

  return (
    <>
      <Header
        back={tab === 'edit' ? `#${id}/expenses` : '#'}
        title={page?.group.name}
        subtitle={page?.members.join(', ')}
        action={page && <button className="onBlack" onClick={() => setInviting(true)}>Invite</button>}
      >
        {page && tab === 'balances' && (
          <MyBalance paise={page.balances[username] ?? 0} hasDebts={page.debts.some(({ from, to }) => from === username || to === username)} />
        )}
      </Header>

      <main className="withTabs">
        {error && <p className="error" role="alert">{error}</p>}
        {page && tab === 'expenses' && <Expenses groupId={id} expenses={page.expenses} username={username} onChange={load} />}
        {/* The key starts a fresh form, with everyone picked, when someone joins. */}
        {page && tab === 'add' && (
          <ExpenseForm key={page.members.join()} groupId={id} members={page.members} username={username} onSaved={savedExpense} />
        )}
        {editing && <ExpenseForm groupId={id} members={page.members} username={username} expense={editing} onSaved={savedExpense} />}
        {page && tab === 'edit' && !editing && <p>This expense was deleted.</p>}
        {page && tab === 'balances' && <Balances members={page.members} debts={page.debts} username={username} />}
        {page && tab === 'settle' && <SettleUp groupId={id} payments={page.payments} username={username} onChange={load} />}
      </main>

      <nav>
        {tabs.map(({ id: tabId, name, icon }) => (
          <a key={tabId} href={`#${id}/${tabId}`} className={tabId === 'add' ? 'add' : ''} aria-current={tabId === tab ? 'page' : undefined}>
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d={icon} /></svg>
            {name}
          </a>
        ))}
      </nav>

      {inviting && <Invite code={page.group.inviteCode} name={page.group.name} onClose={() => setInviting(false)} />}
    </>
  )
}

// Someone who owes one person what another owes them is at zero overall, but not settled up.
function MyBalance({ paise, hasDebts }) {
  if (paise === 0 && !hasDebts) return <p className="mine">You are settled up</p>
  return (
    <p className="mine">
      {paise > 0 ? 'You get back' : paise < 0 ? 'You owe' : 'Overall'}
      <strong>{formatPaise(Math.abs(paise))}</strong>
    </p>
  )
}

// Two parts: what is between you and each person, then who owes whom in the whole group.
// Both come straight from the bills, so they can name different people than the Settle up tab.
function Balances({ members, debts, username }) {
  const others = members.filter((name) => name !== username)
  if (others.length === 0) return <div className="empty"><h2>Only you so far</h2><p>Invite friends to start splitting.</p></div>

  // Above zero: they owe you. Below zero: you owe them.
  function betweenYouAnd(name) {
    const toYou = debts.find((debt) => debt.from === name && debt.to === username)
    const toThem = debts.find((debt) => debt.from === username && debt.to === name)
    return (toYou?.amountPaise ?? 0) - (toThem?.amountPaise ?? 0)
  }

  // People who owe you, then people you owe, then everyone at zero.
  const group = (paise) => (paise > 0 ? 0 : paise < 0 ? 1 : 2)
  const rows = others
    .map((name) => ({ name, paise: betweenYouAnd(name) }))
    .sort((a, b) => group(a.paise) - group(b.paise) || Math.abs(b.paise) - Math.abs(a.paise))

  const you = (name) => (name === username ? 'You' : name)

  return (
    <>
      <section>
        <h2>You and each person</h2>
        <table className="card">
          <thead>
            <tr><th scope="col">Name</th><th scope="col">Balance</th></tr>
          </thead>
          <tbody>
            {rows.map(({ name, paise }) => (
              <tr key={name}>
                <th scope="row">
                  {name}
                  <small>{paise > 0 ? 'owes you' : paise < 0 ? 'you owe' : 'nothing owed'}</small>
                </th>
                <td className={paise > 0 ? 'owed' : paise < 0 ? 'owes' : 'muted'}>
                  {paise > 0 && '+'}{paise < 0 && '−'}{formatPaise(Math.abs(paise))}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>

      <section>
        <h2>Whole group</h2>
        {debts.length === 0 && <p className="muted">Nobody owes anything.</p>}
        {debts.length > 0 && (
          <ul className="card">
            {debts.map(({ from, to, amountPaise }) => (
              <li key={`${from} ${to}`} className="line">
                <span>{you(from)} {from === username ? 'owe' : 'owes'} {to === username ? 'you' : to}</span>
                <strong>{formatPaise(amountPaise)}</strong>
              </li>
            ))}
          </ul>
        )}
        {debts.length > 0 && <p className="muted">Settle up may name different people, because it finds the fewest payments.</p>}
      </section>
    </>
  )
}

// The fewest payments that settle the group. The app only records them, it never moves money.
function SettleUp({ groupId, payments, username, onChange }) {
  const [paying, setPaying] = useState(null)

  if (payments.length === 0) {
    return <div className="empty"><h2>All settled up</h2><p>Nobody in this group owes anything.</p></div>
  }

  function describe({ from, to }) {
    if (from === username) return `You pay ${to}`
    return `${from} pays ${to === username ? 'you' : to}`
  }

  async function markPaid() {
    await api('POST', `/api/groups/${groupId}/payments`, paying)
    await onChange()
  }

  return (
    <>
      <p className="muted">The fewest payments to settle everyone.</p>
      <ul className="card">
        {payments.map((payment) => (
          <li key={`${payment.from} ${payment.to}`} className="line">
            <span>{describe(payment)}<strong className="amount">{formatPaise(payment.amountPaise)}</strong></span>
            <button className="soft" onClick={() => setPaying(payment)}>Mark as paid</button>
          </li>
        ))}
      </ul>
      {paying && (
        <Confirm
          title={`${describe(paying)} ${formatPaise(paying.amountPaise)}`}
          text="Mark this as paid once the money has changed hands. Debtnote only keeps the record."
          button="Mark as paid"
          onConfirm={markPaid}
          onClose={() => setPaying(null)}
        />
      )}
    </>
  )
}

function Invite({ code, name, onClose }) {
  const link = `${window.location.origin}/?join=${code}`
  const [copied, setCopied] = useState(false)

  async function copy() {
    try {
      await navigator.clipboard.writeText(link)
      setCopied(true)
    } catch {
      // Copying can be blocked. The link is in the box, so it can still be copied by hand.
    }
  }

  function share() {
    // Opens the phone's own share menu. Closing that menu counts as an error, which we ignore.
    navigator.share({ title: 'Debtnote', text: `Join ${name} on Debtnote`, url: link }).catch(() => {})
  }

  return (
    <Sheet title="Invite friends" onClose={onClose}>
      <p>Anyone with this link can join {name}.</p>
      <input value={link} readOnly aria-label="Invite link" onFocus={(e) => e.target.select()} />
      {navigator.share && <button onClick={share}>Share link</button>}
      <button className={navigator.share ? 'soft' : ''} onClick={copy}>{copied ? 'Copied' : 'Copy link'}</button>
      <button className="quiet" onClick={onClose}>Close</button>
    </Sheet>
  )
}
