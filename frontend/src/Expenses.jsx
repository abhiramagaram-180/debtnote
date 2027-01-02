import { useState } from 'react'
import { api } from './api.js'
import { formatPaise } from './money.js'
import { Confirm } from './Sheet.jsx'

// The list of expenses, newest first. Tapping one shows its split and what you can do with it.
export default function Expenses({ groupId, expenses, username, onChange }) {
  const [asking, setAsking] = useState(null)

  if (expenses.length === 0) {
    return (
      <div className="empty">
        <h2>No expenses yet</h2>
        <p>Add the first thing someone paid for.</p>
        <a className="button" href={`#${groupId}/add`}>Add an expense</a>
      </div>
    )
  }

  const you = (name) => (name === username ? 'You' : name)

  function askToDelete(expense) {
    setAsking({
      title: `Delete ${expense.description}?`,
      text: 'The balances will change, and this cannot be undone.',
      button: 'Delete',
      danger: true,
      method: 'DELETE',
      path: `/api/groups/${groupId}/expenses/${expense.id}`,
    })
  }

  function askToJoin(expense) {
    setAsking({
      title: `Add yourself to ${expense.description}?`,
      text: `${formatPaise(expense.amountPaise)} will be split between ${expense.splitBetween.length + 1} people instead of ${expense.splitBetween.length}.`,
      button: 'Add me',
      method: 'POST',
      path: `/api/groups/${groupId}/expenses/${expense.id}/join`,
    })
  }

  async function confirmed() {
    await api(asking.method, asking.path)
    await onChange()
  }

  return (
    <>
      <ul>
        {expenses.map((expense) => {
          const isPayer = expense.paidBy === username
          const isInSplit = expense.splitBetween.includes(username)
          const canJoin = !expense.payback && !isPayer && !isInSplit
          const canDelete = isPayer || (expense.payback && isInSplit)
          return (
            <li key={expense.id}>
              <details name="expense">
                <summary>
                  <span>
                    {expense.description}
                    <small>{expense.payback ? 'Payment' : `${you(expense.paidBy)} paid`}{canJoin && ', without you in the split'}</small>
                  </span>
                  <strong>{formatPaise(expense.amountPaise)}</strong>
                  <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 9l7 7 7-7" /></svg>
                </summary>
                <div className="more">
                  <p>
                    {expense.payback
                      ? `From ${expense.paidBy} to ${expense.splitBetween[0]}.`
                      : `Split equally between ${expense.splitBetween.join(', ')}.`}
                  </p>
                  {!canDelete && !canJoin && <p className="muted">Only {expense.paidBy} can change this.</p>}
                  <div className="actions">
                    {/* The person who paid can edit. Others can only add themselves. */}
                    {canJoin && <button className="soft" onClick={() => askToJoin(expense)}>Add me to this</button>}
                    {isPayer && !expense.payback && <a className="button soft" href={`#${groupId}/edit/${expense.id}`}>Edit</a>}
                    {canDelete && <button className="soft warn" onClick={() => askToDelete(expense)}>Delete</button>}
                  </div>
                </div>
              </details>
            </li>
          )
        })}
      </ul>
      {asking && <Confirm {...asking} onConfirm={confirmed} onClose={() => setAsking(null)} />}
    </>
  )
}
