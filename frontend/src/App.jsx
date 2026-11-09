import { Routes, Route, Navigate } from 'react-router-dom';
import Layout from './components/Layout';
import DashboardOverview from './pages/DashboardOverview';
import SecurityNews from './pages/SecurityNews';
import CveTracker from './pages/CveTracker';
import CveDetail from './pages/CveDetail';
import PoCFeed from './pages/PoCFeed';

function App() {
  return (
    <Layout>
      <Routes>
        <Route path="/" element={<DashboardOverview />} />
        <Route path="/news" element={<SecurityNews />} />
        <Route path="/cves" element={<CveTracker />} />
        <Route path="/cves/:id" element={<CveDetail />} />
        <Route path="/pocs" element={<PoCFeed />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Layout>
  );
}

export default App;