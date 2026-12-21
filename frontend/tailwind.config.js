/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        brand: {
          blue: '#315BDD',
          indigo: '#252B67',
          cyan: '#20B8CF',
          text: '#172033',
          canvas: '#F5F7FB',
          success: '#16A36A',
        },
      },
      fontFamily: {
        sans: ['Inter', 'ui-sans-serif', 'system-ui', 'sans-serif'],
      },
      boxShadow: {
        card: '0 1px 2px rgba(23, 32, 51, 0.06), 0 8px 24px rgba(23, 32, 51, 0.04)',
      },
    },
  },
  plugins: [],
}
