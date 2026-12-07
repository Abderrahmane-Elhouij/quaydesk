import { definePreset } from '@primeuix/themes';
import Aura from '@primeuix/themes/aura';

/**
 * Aura with Quaydesk's palette: a petrol-blue primary and cool grey surfaces.
 * Status colours for SLA live in styles.scss as CSS variables.
 */
export const QuaydeskPreset = definePreset(Aura, {
  semantic: {
    primary: {
      50: '#eef5f8',
      100: '#d6e6ee',
      200: '#adcbdc',
      300: '#80adc5',
      400: '#4f8cab',
      500: '#2e6f8f',
      600: '#1f5673',
      700: '#1a4860',
      800: '#163a4d',
      900: '#122e3d',
      950: '#0b1d27',
    },
    focusRing: { width: '2px', style: 'solid', color: '{primary.500}', offset: '2px' },
    colorScheme: {
      light: {
        surface: {
          0: '#ffffff',
          50: '#f6f8f9',
          100: '#edf1f2',
          200: '#dde4e7',
          300: '#c6d0d5',
          400: '#9aa9b2',
          500: '#71828d',
          600: '#56656f',
          700: '#414e57',
          800: '#2c3741',
          900: '#1e2933',
          950: '#121a21',
        },
        primary: {
          color: '{primary.600}',
          contrastColor: '#ffffff',
          hoverColor: '{primary.700}',
          activeColor: '{primary.800}',
        },
        highlight: {
          background: '{primary.50}',
          focusBackground: '{primary.100}',
          color: '{primary.800}',
          focusColor: '{primary.900}',
        },
        text: {
          color: '{surface.900}',
          mutedColor: '{surface.600}',
        },
      },
    },
  },
});
