/* ============================================================
   Vendored SVG icons (Phosphor-style, 24x24, stroke outline)
   Replaces unicode glyphs per ui-ux-pro-max-skill guidance:
   "No emojis as icons — use SVG (Heroicons/Lucide/Phosphor)".
   Drop-in replaceable by `@phosphor-icons/react` if Node/npm is
   available: the component API (size/weight/style/aria-hidden)
   mirrors Phosphor's React API.
   ============================================================ */

function SvgIcon({ size = 18, weight = 'regular', style, children, ...rest }) {
  const filled = weight === 'fill';
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill={filled ? 'currentColor' : 'none'}
      stroke={filled ? 'none' : 'currentColor'}
      strokeWidth={1.8}
      strokeLinecap="round"
      strokeLinejoin="round"
      style={style}
      aria-hidden="true"
      focusable="false"
      {...rest}
    >
      {children}
    </svg>
  );
}

export const House = (p) => (
  <SvgIcon {...p}>
    <path d="M3 11.5 L12 4 L21 11.5" />
    <path d="M5 10.5 V20 H9.5 V14 H14.5 V20 H19 V10.5" />
  </SvgIcon>
);

export const Shield = (p) => (
  <SvgIcon {...p}>
    <path d="M12 3 L20 6 V11 C20 16 16.5 19.5 12 21 C7.5 19.5 4 16 4 11 V6 Z" />
    <path d="M9 12 L11.5 14.5 L15.5 10" />
  </SvgIcon>
);

export const Bell = (p) => (
  <SvgIcon {...p}>
    <path d="M6 9 C6 5.5 8.5 3 12 3 C15.5 3 18 5.5 18 9 V13 L20 16 H4 L6 13 Z" />
    <path d="M10 19 C10 20.5 14 20.5 14 19" />
  </SvgIcon>
);

export const Crosshair = (p) => (
  <SvgIcon {...p}>
    <circle cx="12" cy="12" r="7" />
    <path d="M12 2 V5 M12 19 V22 M2 12 H5 M19 12 H22" />
  </SvgIcon>
);

export const Graph = (p) => (
  <SvgIcon {...p}>
    <circle cx="6" cy="6" r="2.2" />
    <circle cx="18" cy="7" r="2.2" />
    <circle cx="12" cy="18" r="2.2" />
    <path d="M7.7 7.7 L10.5 16 M8 6.5 L16 6.8 M16.3 8.7 L13.2 16.2" />
  </SvgIcon>
);

export const Desktop = (p) => (
  <SvgIcon {...p}>
    <rect x="3" y="4" width="18" height="12" rx="1.5" />
    <path d="M8 20 H16 M12 16 V20" />
  </SvgIcon>
);

export const Gear = (p) => (
  <SvgIcon {...p}>
    <circle cx="12" cy="12" r="3.2" />
    <path d="M12 2.5 L13 5 M12 21.5 L13 19 M2.5 12 L5 11 M21.5 12 L19 11 M5 5 L7 6.5 M19 19 L17 17.5 M19 5 L17 6.5 M5 19 L7 17.5" />
  </SvgIcon>
);

export const MagnifyingGlass = (p) => (
  <SvgIcon {...p}>
    <circle cx="10.5" cy="10.5" r="6.5" />
    <path d="M15.5 15.5 L21 21" />
  </SvgIcon>
);

export const Newspaper = (p) => (
  <SvgIcon {...p}>
    <rect x="3.5" y="4.5" width="17" height="15" rx="1.5" />
    <path d="M7 8.5 H17 M7 12 H17 M7 15.5 H13" />
  </SvgIcon>
);

export const CaretLeft = (p) => (
  <SvgIcon {...p}>
    <path d="M15 6 L9 12 L15 18" />
  </SvgIcon>
);

export const CaretRight = (p) => (
  <SvgIcon {...p}>
    <path d="M9 6 L15 12 L9 18" />
  </SvgIcon>
);

export const Pulse = (p) => (
  <SvgIcon {...p}>
    <path d="M3 12 H8 L10.5 6 L13.5 18 L16 12 H21" />
  </SvgIcon>
);

export const WarningCircle = (p) => (
  <SvgIcon {...p}>
    <circle cx="12" cy="12" r="9" />
    <path d="M12 7.5 V13 M12 16 V16.5" />
  </SvgIcon>
);

export const Info = (p) => (
  <SvgIcon {...p}>
    <circle cx="12" cy="12" r="9" />
    <path d="M12 8 V8.01 M12 11 V16.5" />
  </SvgIcon>
);

export const GridFour = (p) => (
  <SvgIcon {...p}>
    <rect x="3.5" y="3.5" width="7" height="7" rx="1" />
    <rect x="13.5" y="3.5" width="7" height="7" rx="1" />
    <rect x="3.5" y="13.5" width="7" height="7" rx="1" />
    <rect x="13.5" y="13.5" width="7" height="7" rx="1" />
  </SvgIcon>
);
export const X = (p) => (
  <SvgIcon {...p}>
    <path d="M6 6 L18 18 M18 6 L6 18" />
  </SvgIcon>
);

export const ArrowUpRight = (p) => (
  <SvgIcon {...p}>
    <path d="M7 17 L17 7 M8 7 H17 V16" />
  </SvgIcon>
);
export const Copy = (p) => (
  <SvgIcon {...p}>
    <rect x="8" y="8" width="12" height="12" rx="2" />
    <path d="M16 8 V6 a2 2 0 0 0 -2 -2 H6 a2 2 0 0 0 -2 2 V14 a2 2 0 0 0 2 2 H8" />
  </SvgIcon>
);

export const Check = (p) => (
  <SvgIcon {...p}>
    <path d="M5 12 L10 17 L19 7" />
  </SvgIcon>
);
export const Palette = (p) => (
  <SvgIcon {...p}>
    <path d="M12 2 C6.5 2 2 6.5 2 12 C2 17.5 6.5 22 12 22 C13.1 22 14 21.1 14 20 C14 19.5 13.8 19.1 13.5 18.8 C13.2 18.5 13 18.1 13 17.5 C13 16.7 13.7 16 14.5 16 H17 C19.8 16 22 13.8 22 11 C22 6.5 17.5 2 12 2 Z" />
    <circle cx="7" cy="11" r="1.3" fill="currentColor" stroke="none" />
    <circle cx="9.5" cy="7" r="1.3" fill="currentColor" stroke="none" />
    <circle cx="14.5" cy="7" r="1.3" fill="currentColor" stroke="none" />
    <circle cx="17" cy="11" r="1.3" fill="currentColor" stroke="none" />
  </SvgIcon>
);

export const Sun = (p) => (
  <SvgIcon {...p}>
    <circle cx="12" cy="12" r="4" />
    <path d="M12 2 V4 M12 20 V22 M2 12 H4 M20 12 H22 M4.9 4.9 L6.3 6.3 M17.7 17.7 L19.1 19.1 M4.9 19.1 L6.3 17.7 M17.7 6.3 L19.1 4.9" />
  </SvgIcon>
);

export const Moon = (p) => (
  <SvgIcon {...p}>
    <path d="M21 12.8 A9 9 0 1 1 11.2 3 A7 7 0 0 0 21 12.8 Z" />
  </SvgIcon>
);
export const GithubLogo = ({ size = 18, style, ...rest }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" style={style} aria-hidden="true" focusable="false" {...rest}>
    <path d="M12 2C6.48 2 2 6.48 2 12c0 4.42 2.87 8.17 6.84 9.5.5.09.68-.22.68-.48v-1.7c-2.78.6-3.37-1.34-3.37-1.34-.45-1.16-1.11-1.47-1.11-1.47-.91-.62.07-.6.07-.6 1 .07 1.53 1.03 1.53 1.03.89 1.52 2.34 1.08 2.91.83.09-.65.35-1.09.63-1.34-2.22-.25-4.55-1.11-4.55-4.94 0-1.09.39-1.98 1.03-2.68-.1-.25-.45-1.27.1-2.64 0 0 .84-.27 2.75 1.02.8-.22 1.65-.33 2.5-.33s1.7.11 2.5.33c1.91-1.29 2.75-1.02 2.75-1.02.55 1.37.2 2.39.1 2.64.64.7 1.03 1.59 1.03 2.68 0 3.84-2.34 4.69-4.57 4.94.36.31.68.92.68 1.85v2.74c0 .27.18.58.69.48A10 10 0 0 0 22 12c0-5.52-4.48-10-10-10z" />
  </svg>
);

export const GitlabLogo = ({ size = 18, style, ...rest }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" style={style} aria-hidden="true" focusable="false" {...rest}>
    <path d="M23.6 9.6l-.03-.08L21.5 3.3a.85.85 0 0 0-.81-.57.85.85 0 0 0-.8.57l-1.35 4.13H5.8L4.45 3.3a.85.85 0 0 0-.8-.57.85.85 0 0 0-.81.57L.43 9.52l-.03.08a1.2 1.2 0 0 0 .43 1.38l10.97 8.06.01.01.02.01.2.13.01.01.02.01a1 1 0 0 0 .68 0l.02-.01.01-.01.2-.13.02-.01.01-.01 10.97-8.06a1.2 1.2 0 0 0 .43-1.38z" />
  </svg>
);

export const YoutubeLogo = ({ size = 18, style, ...rest }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" style={style} aria-hidden="true" focusable="false" {...rest}>
    <path d="M23.5 6.2a3 3 0 0 0-2.1-2.1C19.5 3.5 12 3.5 12 3.5s-7.5 0-9.4.6A3 3 0 0 0 .5 6.2 31 31 0 0 0 0 12a31 31 0 0 0 .5 5.8 3 3 0 0 0 2.1 2.1c1.9.6 9.4.6 9.4.6s7.5 0 9.4-.6a3 3 0 0 0 2.1-2.1A31 31 0 0 0 24 12a31 31 0 0 0-.5-5.8zM9.6 15.6V8.4l6.2 3.6z" />
  </svg>
);

export const ArrowCounterClockwise = (p) => (
  <SvgIcon {...p}>
    <path d="M12 4 V1 L8 5 L12 9 V6.5 A6.5 6.5 0 1 1 5.5 8.5" />
  </SvgIcon>
);

export const Spinner = (p) => (
  <SvgIcon {...p}>
    <path d="M12 2 A10 10 0 0 1 22 12" strokeLinecap="round" />
  </SvgIcon>
);

export const MagnifyingGlassPlus = (p) => (
  <SvgIcon {...p}>
    <circle cx="10.5" cy="10.5" r="6.5" />
    <path d="M15.5 15.5 L21 21" />
    <path d="M10.5 7.5 V13.5 M7.5 10.5 H13.5" />
  </SvgIcon>
);

export const Star = ({ size = 14, style, ...rest }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" style={style} aria-hidden="true" focusable="false" {...rest}>
    <path d="M12 2l2.9 6.3 6.9.6-5.2 4.6 1.6 6.8L12 17.3 5.8 20.9l1.6-6.8L2.2 8.9l6.9-.6z" />
  </svg>
);
export const Bug = (p) => (
  <SvgIcon {...p}>
    <path d="M12 8 V4" />
    <path d="M8 5 L10 7 M16 5 L14 7" />
    <ellipse cx="12" cy="13" rx="5" ry="7" />
    <path d="M5 12 H2 M5 16 H2 M5 20 H3" />
    <path d="M19 12 H22 M19 16 H22 M19 20 H21" />
    <path d="M8 11 L10 13 M8 15 L10 15 M8 19 L10 18" />
    <path d="M16 11 L14 13 M16 15 L14 15 M16 19 L14 18" />
  </SvgIcon>
);