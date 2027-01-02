import { useEffect, useState } from 'react'
import { api } from './api.js'
import { formatPaise, rupeesToPaise } from './money.js'

export default function GroupPage({ id, username }) {
  const [page, setPage] = useState(null)
  const [error, setError] = useState('')

  async function load() {
    try {
      setPage(await api('GET', `/api/groups/${id}`))
      setError('')
    } catch (problem) {
      setError(problem.message)
    }
  }

  useEffect(() => {
    load()
  }, [])

  return (
    <>
      <p><a href="#">← All groups</a></p>
      {error && <p className="error" role="alert">{error}</p>}
      {page && (
        <>
          <h2>{page.group.name}</h2>
          <p>{page.members.join(', ')}</p>
          <InviteLink code={page.group.inviteCode} />

          <h3>Balances</h3>
          <Balances balances={page.balances} />
          <SettleUp groupId={id} payments={page.payments} onSaved={load} />

          <h3>Add an expense</h3>
          {/* The key starts a fresh form, with everyone ticked, when someone joins. */}
          <ExpenseForm key={page.members.join()} groupId={id} members={page.members} username={username} onSaved={load} />

          <h3>Expenses</h3>
          {page.expenses.length === 0 && <p>No expenses yet.</p>}
          <ul>
            {page.expenses.map((expense, index) => (
              <li key={index}>
                <span>
                  {expense.description}
                  <small>{expense.paidBy} paid, split between {expense.splitBetween.join(', ')}</small>
                </span>
                <strong>{formatPaise(expense.amountPaise)}</strong>
              </li>
            ))}
          </ul>
        </>
      )}
    </>
  )
}

function InviteLink({ code }) {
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

  return (
    <label>
      Invite link (anyone with it can join)
      <span className="row">
        <input value={link} readOnly onFocus={(e) => e.target.select()} />
        <button type="button" onClick={copy}>{copied ? 'Copied' : 'Copy'}</button>
      </span>
    </label>
  )
}

// The fewest payments that settle the group. The app only records them, it never moves money.
function SettleUp({ groupId, payments, onSaved }) {
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  // A payment is saved as an expense paid by one person and shared only by the other.
  async function markPaid({ from, to, amountPaise }) {
    if (!window.confirm(`Has ${from} paid ${to} ${formatPaise(amountPaise)}? This only records it.`)) return
    setBusy(true)
    try {
      await api('POST', `/api/groups/${groupId}/expenses`, {
        description: `${from} paid ${to} back`, amountPaise, paidBy: from, splitBetween: [to],
      })
      setError('')
      await onSaved()
    } catch (problem) {
      setError(problem.message)
    } finally {
      setBusy(false)
    }
  }

  if (payments.length === 0) return null

  return (
    <>
      <h3>Settle up</h3>
      <ul>
        {payments.map((payment) => (
          <li key={`${payment.from} ${payment.to}`}>
            <span>{payment.from} pays {payment.to} <strong>{formatPaise(payment.amountPaise)}</strong></span>
            <button className="plain" disabled={busy} onClick={() => markPaid(payment)}>Mark as paid</button>
          </li>
        ))}
      </ul>
      {error && <p className="error" role="alert">{error}</p>}
    </>
  )
}

function ExpenseForm({ groupId, members, username, onSaved }) {
  const [description, setDescription] = useState('')
  const [amount, setAmount] = useState('')
  const [paidBy, setPaidBy] = useState(username)
  const [splitBetween, setSplitBetween] = useState(members)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  function toggle(name) {
    setSplitBetween(splitBetween.includes(name) ? splitBetween.filter((other) => other !== name) : [...splitBetween, name])
  }

  async function submit(event) {
    event.preventDefault()
    const amountPaise = rupeesToPaise(amount)
    if (amountPaise === null) {
      setError('Enter an amount above zero, like 300 or 99.50.')
      return
    }
    setBusy(true)
    try {
      await api('POST', `/api/groups/${groupId}/expenses`, { description, amountPaise, paidBy, splitBetween })
      setDescription('')
      setAmount('')
      setError('')
      await onSaved()
    } catch (problem) {
      setError(problem.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit}>
      <label>
        What was it for?
        <input value={description} onChange={(e) => setDescription(e.target.value)} placeholder="Dinner" maxLength={100} required />
      </label>
      <label>
        Amount in rupees
        <input value={amount} onChange={(e) => setAmount(e.target.value)} placeholder="300" inputMode="decimal" required />
      </label>
      <label>
        Who paid?
        <select value={paidBy} onChange={(e) => setPaidBy(e.target.value)}>
          {members.map((name) => <option key={name}>{name}</option>)}
        </select>
      </label>
      <fieldset>
        <legend>Split equally between</legend>
        {members.map((name) => (
          <label key={name} className="tick">
            <input type="checkbox" checked={splitBetween.includes(name)} onChange={() => toggle(name)} />
            {name}
          </label>
        ))}
      </fieldset>
      {error && <p className="error" role="alert">{error}</p>}
      <button disabled={busy}>Add expense</button>
    </form>
  )
}

// balances looks like { Asha: 20000, Ravi: -10000 }. Positive means the person is owed money.
function Balances({ balances }) {
  const people = Object.entries(balances).filter(([, paise]) => paise !== 0)
  if (people.length === 0) return <p>Everyone is settled up.</p>

  return (
    <ul>
      {people.map(([name, paise]) => (
        <li key={name}>
          <span>{name} {paise > 0 ? 'gets back' : 'owes'}</span>
          <strong className={paise > 0 ? 'owed' : 'owes'}>{formatPaise(Math.abs(paise))}</strong>
        </li>
      ))}
    </ul>
  )
}
