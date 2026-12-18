import { NavLink, Outlet } from 'react-router-dom'
import HealthBadge from './HealthBadge.tsx'

// Shared page frame: header with navigation, then the current page below it.
export default function Layout() {
  return (
    <>
      <header className="header">
        <span className="logo">Deepmove</span>
        <nav className="nav">
          <NavLink to="/" end>
            Games
          </NavLink>
          <NavLink to="/summary">Summary</NavLink>
        </nav>
        <HealthBadge />
      </header>
      <main className="main">
        <Outlet />
      </main>
    </>
  )
}
