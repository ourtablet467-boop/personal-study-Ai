/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        nova: {
          bg: '#0E1722',
          surface: '#142231',
          surfaceAlt: '#1B2D40',
          border: '#2B4159',
          ink: '#F1F5F9',
          muted: '#9FB3C8',
          indigo: '#6366F1',
          violet: '#7C3AED',
          emerald: '#22C55E',
          sky: '#38BDF8',
          amber: '#F59E0B',
          rose: '#F43F5E'
        }
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'Segoe UI', 'Roboto', 'sans-serif']
      }
    }
  },
  plugins: []
};
