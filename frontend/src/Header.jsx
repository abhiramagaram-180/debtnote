// The black area at the top of every screen.
export default function Header({ back, title, subtitle, action, big, children }) {
  return (
    <header className={big ? 'big' : ''}>
      <div className="bar">
        {back && (
          <a className="back" href={back} aria-label="Back">
            <svg viewBox="0 0 24 24"><path d="M19 12H5M11 6l-6 6 6 6" /></svg>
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
