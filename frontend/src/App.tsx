import { Route, Routes } from 'react-router-dom'
import Layout from './components/Layout.tsx'
import DrillPlayPage from './pages/DrillPlayPage.tsx'
import DrillsPage from './pages/DrillsPage.tsx'
import GamesPage from './pages/GamesPage.tsx'
import InsightsPage from './pages/InsightsPage.tsx'
import OpeningsPage from './pages/OpeningsPage.tsx'
import PracticePage from './pages/PracticePage.tsx'
import PuzzlesPage from './pages/PuzzlesPage.tsx'
import ReviewPage from './pages/ReviewPage.tsx'
import SetupPage from './pages/SetupPage.tsx'
import SummaryPage from './pages/SummaryPage.tsx'
import TrainingPage from './pages/TrainingPage.tsx'
import WeaknessesPage from './pages/WeaknessesPage.tsx'

export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route path="/" element={<GamesPage />} />
        <Route path="/setup" element={<SetupPage />} />
        <Route path="/games/:id" element={<ReviewPage />} />
        <Route path="/summary" element={<SummaryPage />} />
        <Route path="/training" element={<TrainingPage />} />
        <Route path="/practice" element={<PracticePage />} />
        <Route path="/drills" element={<DrillsPage />} />
        <Route path="/puzzles" element={<PuzzlesPage />} />
        <Route path="/drills/:drillId" element={<DrillPlayPage />} />
        <Route path="/openings" element={<OpeningsPage />} />
        <Route path="/insights" element={<InsightsPage />} />
        <Route path="/weaknesses" element={<WeaknessesPage />} />
      </Route>
    </Routes>
  )
}
