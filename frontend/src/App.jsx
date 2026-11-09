import { Routes, Route, Navigate } from 'react-router-dom';
import Layout from './components/Layout';
import DashboardOverview from './pages/DashboardOverview';
import SecurityNews from './pages/SecurityNews';
import CveTracker from './pages/CveTracker';
import CveDetail from './pages/CveDetail';
import Watchlist from './pages/Watchlist';
import Alerts from './pages/Alerts';

function App() {
  return (
    <Layout>
      <Routes>
        <Route path="/" element={<DashboardOverview />} />
        <Route path="/news" element={<SecurityNews />} />
        <Route path="/cves" element={<CveTracker />} />
        <Route path="/cves/:id" element={<CveDetail />} />
        <Route path="/watchlist" element={<Watchlist />} />
        <Route path="/alerts" element={<Alerts />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Layout>
  );
}

export default App;