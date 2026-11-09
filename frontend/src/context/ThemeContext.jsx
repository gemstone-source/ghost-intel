import { createContext, useContext, useEffect, useState, useCallback } from 'react';

const STORAGE_KEY = 'ghost-theme';

export const THEMES = [
  { id: 'cyberpunk', label: 'Cyberpunk', description: 'Matrix green on black' },
  { id: 'dark', label: 'Dark', description: 'Red on dark' },
  { id: 'light', label: 'Light', description: 'Red on white' },
];

const DEFAULT_THEME = 'cyberpunk';

const ThemeContext = createContext({
  theme: DEFAULT_THEME,
  setTheme: () => {},
  themes: THEMES,
});

export function ThemeProvider({ children }) {
  const [theme, setThemeState] = useState(() => {
    try {
      return localStorage.getItem(STORAGE_KEY) || DEFAULT_THEME;
    } catch {
      return DEFAULT_THEME;
    }
  });

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    try {
      localStorage.setItem(STORAGE_KEY, theme);
    } catch {
      // ignore
    }
  }, [theme]);

  const setTheme = useCallback((id) => {
    setThemeState(id);
  }, []);

  return (
    <ThemeContext.Provider value={{ theme, setTheme, themes: THEMES }}>
      {children}
    </ThemeContext.Provider>
  );
}

export function useTheme() {
  return useContext(ThemeContext);
}