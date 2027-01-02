import { useEffect, useState } from 'react'
import { api } from './api.js'
import { formatPaise, paiseToRupees, rupeesToPaise } from './money.js'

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
          <Guests groupId={id} guests={page.guests} onSaved={load} />

          <h3>Balances</h3>
          <Balances balances={page.balances} />
          <SettleUp groupId={id} payments={page.payments} onSaved={load} />

          <h3>Add an expense</h3>
          {/* The key starts a fresh form, with everyone ticked, when someone joins. */}
          <ExpenseForm key={page.members.join()} groupId={id} members={page.members} username={username} onSaved={load} />

          <h3>Expenses</h3>
          {page.expenses.length === 0 && <p>No expenses yet.</p>}
          <ul>
            {page.expenses.map((expense) => (
              <ExpenseRow key={expense.id} groupId={id} expense={expense} members={page.members} onSaved={load} />
            ))}
          </ul>
        </>
      )}
    </>
  )
}

// One expense in the list. "Edit" swaps it for the form.
function ExpenseRow({ groupId, expense, members, onSaved }) {
  const [editing, setEditing] = useState(false)
  const [error, setError] = useState('')

  async function remove() {
    if (!window.confirm(`Delete "${expense.description}"? This cannot be undone.`)) return
    try {
      await api('DELETE', `/api/groups/${groupId}/expenses/${expense.id}`)
      await onSaved()
    } catch (problem) {
      setError(problem.message)
    }
  }

  async function saved() {
    setEditing(false)
    await onSaved()
  }

  if (editing) {
    return (
      <li className="editing">
        <ExpenseForm groupId={groupId} members={members} expense={expense} onSaved={saved} onCancel={() => setEditing(false)} />
      </li>
    )
  }

  return (
    <li>
      <span>
        {expense.description}
        <small>{expense.paidBy} paid, split between {expense.splitBetween.join(', ')}</small>
        <button className="plain small" onClick={() => setEditing(true)}>Edit</button>
        <button className="plain small" onClick={remove}>Delete</button>
        {error && <small className="error" role="alert">{error}</small>}
      </span>
      <strong>{formatPaise(expense.amountPaise)}</strong>
    </li>
  )
}

// Friends who have not signed up. They can be in expenses, and take them over after joining.
function Guests({ groupId, guests, onSaved }) {
  const [name, setName] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function send(action, guestName) {
    setBusy(true)
    try {
      await api('POST', `/api/groups/${groupId}/guests${action}`, { name: guestName })
      setName('')
      setError('')
      await onSaved()
    } catch (problem) {
      setError(problem.message)
    } finally {
      setBusy(false)
    }
  }

  function add(event) {
    event.preventDefault()
    send('', name)
  }

  function claim(guest) {
    const question = `Are you ${guest}? Their expenses and balance will become yours. This cannot be undone.`
    if (window.confirm(question)) send('/claim', guest)
  }

  return (
    <>
      <h3>Friends who have not joined</h3>
      <ul>
        {guests.map((guest) => (
          <li key={guest}>
            <span>{guest}</span>
            <span>
              <button className="plain small" disabled={busy} onClick={() => claim(guest)}>This is me</button>
              <button className="plain small" disabled={busy} onClick={() => send('/remove', guest)}>Remove</button>
            </span>
          </li>
        ))}
      </ul>
      <form onSubmit={add}>
        <label>
          Add a friend by name, to split with them before they sign up
          <span className="row">
            <input value={name} onChange={(e) => setName(e.target.value)} placeholder="Meera" maxLength={30} required />
            <button disabled={busy}>Add</button>
          </span>
        </label>
      </form>
      {error && <p className="error" role="alert">{error}</p>}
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

// Adds a new expense, or changes the one it is given.
function ExpenseForm({ groupId, members, username, expense, onSaved, onCancel }) {
  const [description, setDescription] = useState(expense?.description ?? '')
  const [amount, setAmount] = useState(expense ? paiseToRupees(expense.amountPaise) : '')
  const [paidBy, setPaidBy] = useState(expense?.paidBy ?? username)
  const [splitBetween, setSplitBetween] = useState(expense?.splitBetween ?? members)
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
      const body = { description, amountPaise, paidBy, splitBetween }
      if (expense) {
        await api('PUT', `/api/groups/${groupId}/expenses/${expense.id}`, body)
      } else {
        await api('POST', `/api/groups/${groupId}/expenses`, body)
        setDescription('')
        setAmount('')
      }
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
      <button disabled={busy}>{expense ? 'Save changes' : 'Add expense'}</button>
      {expense && <button type="button" className="plain" onClick={onCancel}>Cancel</button>}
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
