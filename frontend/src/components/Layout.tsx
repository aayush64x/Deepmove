import { Link, NavLink, Outlet } from 'react-router-dom'
import HealthBadge from './HealthBadge.tsx'

// Shared page frame: header with navigation, then the current page below it.
export default function Layout() {
  return (
    <>
      <header className="header">
        <div className="header-inner">
          <Link to="/" className="logo" aria-label="Deepmove home">
            <img src="/favicon.svg" alt="" />
            Deepmove
          </Link>
          <nav className="nav" aria-label="Main">
            <NavLink to="/" end>
              Games
            </NavLink>
            <NavLink to="/summary">Summary</NavLink>
            <NavLink to="/training">Training</NavLink>
            <NavLink to="/practice">Practice</NavLink>
            <NavLink to="/drills">Drills</NavLink>
            <NavLink to="/puzzles">Puzzles</NavLink>
            <NavLink to="/openings">Openings</NavLink>
            <NavLink to="/insights">Insights</NavLink>
            <NavLink to="/weaknesses">Weaknesses</NavLink>
          </nav>
          <HealthBadge />
        </div>
      </header>
      <main className="main">
        <Outlet />
      </main>
    </>
  )
}
