import { useState } from 'react'
import { api } from './api.js'
import { formatPaise, shares } from './money.js'
import { Confirm, Sheet } from './Sheet.jsx'

// The list of expenses, newest first. Tapping one opens its receipt.
export default function Expenses({ groupId, expenses, username, onChange }) {
  const [openId, setOpenId] = useState(null)
  const [asking, setAsking] = useState(null)
  const open = expenses.find((expense) => expense.id === openId)

  if (expenses.length === 0) {
    return (
      <div className="empty">
        <h2>No expenses yet</h2>
        <p>Add the first thing someone paid for.</p>
        <a className="button" href={`#${groupId}/add`}>Add an expense</a>
      </div>
    )
  }

  // Swaps the receipt for a question.
  function ask(question) {
    setOpenId(null)
    setAsking(question)
  }

  function askToDelete(expense) {
    ask({
      title: `Delete ${expense.description}?`,
      text: 'The balances will change, and this cannot be undone.',
      button: 'Delete',
      danger: true,
      method: 'DELETE',
      path: `/api/groups/${groupId}/expenses/${expense.id}`,
    })
  }

  function askToJoin(expense) {
    ask({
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
      <ul className="card">
        {expenses.map((expense) => (
          <li key={expense.id}>
            <button className="expense" onClick={() => setOpenId(expense.id)}>
              <span className={expense.paidBy === username ? 'initial you' : 'initial'} aria-hidden="true">{expense.paidBy[0].toUpperCase()}</span>
              <span className="what">
                {expense.description}
                <small>{summary(expense, username)}</small>
              </span>
              <strong>{formatPaise(expense.amountPaise)}</strong>
            </button>
          </li>
        ))}
      </ul>

      {open && (
        <Sheet title={open.description} className="printer" onClose={() => setOpenId(null)}>
          <Receipt expense={open} username={username} />
          <Actions groupId={groupId} expense={open} username={username} onJoin={askToJoin} onDelete={askToDelete} />
          <button className="quiet" onClick={() => setOpenId(null)}>Close</button>
        </Sheet>
      )}
      {asking && <Confirm {...asking} onConfirm={confirmed} onClose={() => setAsking(null)} />}
    </>
  )
}

function summary(expense, username) {
  if (expense.payback) return 'Payment'
  const payer = expense.paidBy === username ? 'You' : expense.paidBy
  return canJoin(expense, username) ? `${payer} paid, you are not in it` : `${payer} paid`
}

function canJoin(expense, username) {
  return !expense.payback && expense.paidBy !== username && !expense.splitBetween.includes(username)
}

// The expense as a paper receipt, with one line for each person's share.
function Receipt({ expense, username }) {
  const you = (name) => (name === username ? `${name} (you)` : name)
  const amounts = shares(expense.amountPaise, expense.splitBetween.length)

  return (
    <div className="slot">
      <div className="receipt">
        <dl>
          <div><dt>{expense.payback ? 'From' : 'Paid by'}</dt><dd>{you(expense.paidBy)}</dd></div>
          {expense.payback && <div><dt>To</dt><dd>{you(expense.splitBetween[0])}</dd></div>}
        </dl>
        {!expense.payback && (
          <dl>
            {expense.splitBetween.map((name, i) => (
              <div key={name}><dt>{you(name)}</dt><dd>{formatPaise(amounts[i])}</dd></div>
            ))}
          </dl>
        )}
        <dl className="total">
          <div><dt>Total</dt><dd>{formatPaise(expense.amountPaise)}</dd></div>
        </dl>
      </div>
    </div>
  )
}

// The person who paid can edit or delete. Others can only add themselves.
function Actions({ groupId, expense, username, onJoin, onDelete }) {
  const isPayer = expense.paidBy === username
  const canDelete = isPayer || (expense.payback && expense.splitBetween.includes(username))

  if (canJoin(expense, username)) return <button onClick={() => onJoin(expense)}>Add me to this</button>
  if (!canDelete) return <p className="muted center">Only {expense.paidBy} can change this.</p>
  return (
    <div className="actions">
      {!expense.payback && <a className="button" href={`#${groupId}/edit/${expense.id}`}>Edit</a>}
      <button className="soft warn" onClick={() => onDelete(expense)}>Delete</button>
    </div>
  )
}
