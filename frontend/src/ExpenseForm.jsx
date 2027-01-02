import { useState } from 'react'
import { api } from './api.js'
import { formatPaise, paiseToRupees, rupeesToPaise } from './money.js'

// Adds a new expense, or changes the one it is given.
export default function ExpenseForm({ groupId, members, username, expense, onSaved }) {
  const [description, setDescription] = useState(expense?.description ?? '')
  const [amount, setAmount] = useState(expense ? paiseToRupees(expense.amountPaise) : '')
  const [paidBy, setPaidBy] = useState(expense?.paidBy ?? username)
  const [splitBetween, setSplitBetween] = useState(expense?.splitBetween ?? members)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const amountPaise = rupeesToPaise(amount)
  const people = splitBetween.length

  function toggle(name) {
    setSplitBetween(splitBetween.includes(name) ? splitBetween.filter((other) => other !== name) : [...splitBetween, name])
  }

  async function submit(event) {
    event.preventDefault()
    if (amountPaise === null) {
      setError('Enter an amount above zero, like 300 or 99.50.')
      return
    }
    setBusy(true)
    try {
      const body = { description, amountPaise, paidBy, splitBetween }
      if (expense) await api('PUT', `/api/groups/${groupId}/expenses/${expense.id}`, body)
      else await api('POST', `/api/groups/${groupId}/expenses`, body)
      await onSaved()
    } catch (problem) {
      setError(problem.message)
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit}>
      <div className="money">
        <label>
          How much was it?
          <span>
            ₹
            <input value={amount} onChange={(e) => setAmount(e.target.value)} placeholder="0" inputMode="decimal" autoComplete="off" required />
          </span>
        </label>
        <p aria-live="polite">
          {people === 0 && 'Pick at least one person'}
          {people > 0 && amountPaise !== null && (amountPaise % people === 0 ? '' : 'about ') + formatPaise(Math.floor(amountPaise / people)) + ' each'}
        </p>
      </div>
      <label>
        What was it for?
        <input value={description} onChange={(e) => setDescription(e.target.value)} placeholder="Dinner" maxLength={100} required />
      </label>
      <label>
        Who paid?
        <select value={paidBy} onChange={(e) => setPaidBy(e.target.value)}>
          {members.map((name) => <option key={name} value={name}>{name === username ? `${name} (you)` : name}</option>)}
        </select>
      </label>
      <fieldset>
        <legend>Split equally between</legend>
        {members.map((name) => (
          <label key={name} className="chip">
            <input type="checkbox" checked={splitBetween.includes(name)} onChange={() => toggle(name)} />
            {name}
          </label>
        ))}
      </fieldset>
      {error && <p className="error" role="alert">{error}</p>}
      <button disabled={busy || people === 0}>{expense ? 'Save changes' : 'Add expense'}</button>
    </form>
  )
}
