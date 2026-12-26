import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach } from 'vitest';

if (typeof HTMLCanvasElement !== 'undefined') {
  HTMLCanvasElement.prototype.getContext = () => ({
    lineWidth: 2,
    lineCap: 'round',
    lineJoin: 'round',
    strokeStyle: '#000',
    beginPath: () => {},
    moveTo: () => {},
    lineTo: () => {},
    stroke: () => {},
    clearRect: () => {},
  });

  HTMLCanvasElement.prototype.toDataURL = () =>
    'data:image/png;base64,mock-signature';
}

afterEach(() => {
  cleanup();
});
