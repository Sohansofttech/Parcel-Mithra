/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      fontFamily: {
        sans: ['Inter', 'system-ui', 'sans-serif'],
        display: ['"Plus Jakarta Sans"', 'Inter', 'system-ui', 'sans-serif'],
      },
      colors: {
        brand: {
          50: '#eff5ff',
          100: '#dce9ff',
          200: '#b8d3ff',
          300: '#85b3ff',
          400: '#5e9bff',
          500: '#337dff',
          600: '#1e6bff',
          700: '#1545b8',
          800: '#102b6b',
          900: '#0b1f4b',
          950: '#071330',
        },
        signal: {
          50: '#fffbeb',
          100: '#fef3c7',
          400: '#fbbf24',
          500: '#f59e0b',
          600: '#d97706',
        },
      },
    },
  },
  plugins: [],
};
