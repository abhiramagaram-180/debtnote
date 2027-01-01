import { useEffect, useState } from 'react'
import { formatPaise, rupeesToPaise } from './money.js'

const emptyForm = { description: '', amount: '', paidBy: '', splitBetween: '' }

async function getJson(path) {
  const response = await fetch(path)
  if (!response.ok) throw new Error(`${path} returned ${response.status}`)
  return response.json()
}

export default function App() {
  const [form, setForm] = useState(emptyForm)
  const [expenses, setExpenses] = useState([])
  const [balances, setBalances] = useState({})
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)

  async function load() {
    try {
      setExpenses(await getJson('/expenses'))
      setBalances(await getJson('/balances'))
      setError('')
    } catch {
      setError('Could not load everything. Is the backend running on port 8080?')
    }
  }

  // Runs once, when the page opens.
  useEffect(() => {
    load()
  }, [])

  function change(event) {
    setForm({ ...form, [event.target.name]: event.target.value })
  }

  async function addExpense(event) {
    event.preventDefault()

    const amountPaise = rupeesToPaise(form.amount)
    if (amountPaise === null) {
      setError('Enter an amount above zero, like 300 or 99.50.')
      return
    }

    // "Asha, Ravi, Asha" -> ["Asha", "Ravi"]
    const names = form.splitBetween.split(',').map((name) => name.trim())
    const splitBetween = [...new Set(names.filter((name) => name !== ''))]
    const description = form.description.trim()
    const paidBy = form.paidBy.trim()
    if (!description || !paidBy || splitBetween.length === 0) {
      setError('Fill in every box.')
      return
    }

    setSaving(true)
    try {
      const response = await fetch('/expenses', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ description, amountPaise, paidBy, splitBetween }),
      })
      if (!response.ok) throw new Error(`POST returned ${response.status}`)
      setForm(emptyForm)
      await load()
    } catch {
      setError('The expense was not saved. Is the backend running on port 8080?')
    } finally {
      setSaving(false)
    }
  }

  return (
    <main>
      <h1>Shared expenses</h1>

      <form onSubmit={addExpense}>
        <label>
          What was it for?
          <input name="description" value={form.description} onChange={change} placeholder="Dinner" required />
        </label>
        <label>
          Amount in rupees
          <input name="amount" value={form.amount} onChange={change} placeholder="300" inputMode="decimal" required />
        </label>
        <label>
          Who paid?
          <input name="paidBy" value={form.paidBy} onChange={change} placeholder="Asha" required />
        </label>
        <label>
          Split between (names with commas, including the payer if they shared it)
          <input name="splitBetween" value={form.splitBetween} onChange={change} placeholder="Asha, Ravi, Meera" required />
        </label>
        <button disabled={saving}>Add expense</button>
      </form>

      {error && <p className="error" role="alert">{error}</p>}

      <h2>Balances</h2>
      <Balances balances={balances} />

      <h2>Expenses</h2>
      {expenses.length === 0 && <p>No expenses to show.</p>}
      <ul>
        {expenses.map((expense, index) => (
          <li key={index}>
            <span>
              {expense.description}
              <small>{expense.paidBy} paid, split between {expense.splitBetween.join(', ')}</small>
            </span>
            <strong>{formatPaise(expense.amountPaise)}</strong>
          </li>
        ))}
      </ul>
    </main>
  )
}

// balances looks like { Asha: 20000, Ravi: -10000 }. Positive means the person is owed money.
function Balances({ balances }) {
  const people = Object.entries(balances).filter(([, paise]) => paise !== 0)
  if (people.length === 0) return <p>No balances to show.</p>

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
