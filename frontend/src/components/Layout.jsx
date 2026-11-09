import { useState, useEffect, useCallback } from 'react';
import { House, Newspaper, Crosshair, Shield, Bell } from '../lib/icons';
import Sidebar from './Sidebar';

const NAV_ITEMS = [
  { path: '/', label: 'Dashboard', icon: House },
  { path: '/news', label: 'Security News', icon: Newspaper },
  { path: '/cves', label: 'CVE Tracker', icon: Crosshair },
  { path: '/watchlist', label: 'Watchlist', icon: Shield },
  { path: '/alerts', label: 'Alerts', icon: Bell },
];

function Layout({ children }) {
  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);
  const [isMobile, setIsMobile] = useState(false);

  const handleResize = useCallback(() => {
    const mobile = window.innerWidth < 768;
    const tablet = window.innerWidth < 1024;
    setIsMobile(mobile);
    // Auto-collapse sidebar on smaller screens
    if (tablet) {
      setSidebarCollapsed(true);
    }
  }, []);

  useEffect(() => {
    handleResize();
    window.addEventListener('resize', handleResize);
    return () => window.removeEventListener('resize', handleResize);
  }, [handleResize]);

  const toggleSidebar = useCallback(() => {
    setSidebarCollapsed((prev) => !prev);
  }, []);

  return (
    <div className={`app-shell ${sidebarCollapsed ? 'collapsed' : ''}`}>
      <Sidebar
        items={NAV_ITEMS}
        collapsed={sidebarCollapsed}
        onToggle={toggleSidebar}
        isMobile={isMobile}
      />
      <header className="app-header" role="banner">
        <div className="app-header__title" aria-label="Ghost Cyber Threat Intelligence Dashboard">
          Ghost CTI
        </div>
        <div className="app-header__status" aria-live="polite" aria-atomic="true">
          <span className="app-header__status-text">LIVE</span>
          <span
            className="app-header__status-dot pulse"
            role="status"
            aria-label="System is live"
          />
        </div>
      </header>
      <main
        className="app-main"
        id="main-content"
        role="main"
        tabIndex={-1}
      >
        <div className="page-enter">
          {children}
        </div>
      </main>
    </div>
  );
}

export default Layout;