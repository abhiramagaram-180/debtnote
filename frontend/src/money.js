// The backend stores whole paise. People read and type rupees.

// "300" -> 30000, "99.5" -> 9950. Returns null if the text is not a valid amount.
// Works on the text itself, so there is no decimal arithmetic to go wrong.
export function rupeesToPaise(text) {
  const match = text.trim().match(/^(\d{1,9})(?:\.(\d{1,2}))?$/)
  if (!match) return null
  const [, rupees, paise = ''] = match
  const total = Number(rupees) * 100 + Number(paise.padEnd(2, '0'))
  return total > 0 ? total : null
}

// 30000 -> "₹300", 9950 -> "₹99.50"
export function formatPaise(paise) {
  const rupees = Math.floor(paise / 100).toLocaleString('en-IN')
  return paise % 100 === 0 ? `₹${rupees}` : `₹${rupees}.${String(paise % 100).padStart(2, '0')}`
}

// What each person pays, in the same order the backend uses: leftover paise go to the first people.
// 100 between 3 -> [34, 33, 33]
export function shares(paise, people) {
  return Array.from({ length: people }, (_, i) => Math.floor(paise / people) + (i < paise % people ? 1 : 0))
}

// 9950 -> "99.50", for putting a saved amount back in the form.
export function paiseToRupees(paise) {
  return `${Math.floor(paise / 100)}.${String(paise % 100).padStart(2, '0')}`
}
