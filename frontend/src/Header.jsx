// The marigold bar at the top of every screen, drawn like a banknote.
export default function Header({ back, title, subtitle, action, children }) {
  return (
    <header>
      <div className="bar">
        {back && (
          <a className="back" href={back} aria-label="Back">
            <svg viewBox="0 0 24 24"><path d="M15 5l-7 7 7 7" /></svg>
          </a>
        )}
        <div className="heading">
          <h1>{title}</h1>
          {subtitle && <p>{subtitle}</p>}
        </div>
        {action}
      </div>
      {children}
    </header>
  )
}
