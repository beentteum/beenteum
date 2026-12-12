const paths = {
  dashboard: 'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z',
  space: 'M3 21h18 M6 21V4h12v17 M10 8h4 M10 12h4 M10 16h4',
  data: 'M3 3h18v18H3z M3 9h18 M9 9v12 M15 9v12',
  analysis: 'M3 3v18h18 M6 15l5-5 4 3 6-8 M7 21v-3 M12 21v-6 M17 21v-4',
  report: 'M5 3h14v18H5z M8 7h8 M8 11h8 M8 15h5',
  history: 'M12 3a9 9 0 1 0 9 9 9 9 0 0 0-9-9z M12 7v5l4 2',
  users: 'M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z M2 21v-3a7 7 0 0 1 14 0v3 M17 4a4 4 0 0 1 0 7 M19 15a5 5 0 0 1 3 5',
  settings: 'M12 3v3 M12 18v3 M3 12h3 M18 12h3 M5.6 5.6l2 2 M16.4 16.4l2 2 M5.6 18.4l2-2 M16.4 7.6l2-2 M12 6a6 6 0 1 0 0 12 6 6 0 0 0 0-12z M12 10a2 2 0 1 0 0 4 2 2 0 0 0 0-4z',
  search: 'M10 3a7 7 0 1 0 0 14 7 7 0 0 0 0-14z M15 15l6 6',
  bell: 'M5 17h14l-2-3V9a5 5 0 0 0-10 0v5z M10 21h4 M12 2v2',
  user: 'M12 3a4 4 0 1 0 0 8 4 4 0 0 0 0-8z M4 21v-2a8 8 0 0 1 16 0v2z',
  chevron: 'M6 9l6 6 6-6',
}
export default function AdminIcon({ name }) {
  return <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round"><path d={paths[name]} /></svg>
}
