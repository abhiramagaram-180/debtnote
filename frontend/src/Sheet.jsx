import { useEffect, useRef, useState } from 'react'

// A panel that slides up over the screen. Tapping outside it or pressing Escape closes it.
export function Sheet({ title, className = '', onClose, children }) {
  const dialog = useRef(null)

  useEffect(() => {
    dialog.current.showModal()
  }, [])

  return (
    <dialog ref={dialog} onClose={onClose} onClick={(e) => e.target === dialog.current && onClose()}>
      <div className={`sheet ${className}`}>
        <h2>{title}</h2>
        {children}
      </div>
    </dialog>
  )
}

// Asks before doing something. Stays open and shows the reason if it fails.
export function Confirm({ title, text, button, danger, onConfirm, onClose }) {
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function confirm() {
    setBusy(true)
    try {
      await onConfirm()
      onClose()
    } catch (problem) {
      setError(problem.message)
      setBusy(false)
    }
  }

  return (
    <Sheet title={title} onClose={onClose}>
      <p>{text}</p>
      {error && <p className="error" role="alert">{error}</p>}
      <button className={danger ? 'danger' : ''} disabled={busy} onClick={confirm}>{button}</button>
      <button className="quiet" onClick={onClose}>Cancel</button>
    </Sheet>
  )
}
