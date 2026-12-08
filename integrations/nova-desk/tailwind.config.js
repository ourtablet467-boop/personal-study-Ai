/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        nova: {
          bg: '#0B0D10',
          surface: '#14171C',
          surfaceAlt: '#1B1F27',
          border: '#252A34',
          ink: '#F8FAFC',
          muted: '#94A3B8',
          indigo: '#6366F1',
          violet: '#8B5CF6',
          emerald: '#22C55E',
          sky: '#38BDF8',
          amber: '#FF8F3D',
          rose: '#F43F5E'
        }
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'Segoe UI', 'Roboto', 'sans-serif'],
        mono: ['JetBrains Mono', 'ui-monospace', 'SFMono-Regular', 'Menlo', 'monospace']
      }
    }
  },
  plugins: []
};
