import { describe, expect, it } from 'vitest';
import { formatoHoras, formatoUsd } from './formatos';

describe('formatos (RNF-24, igual que la app móvil)', () => {
  it('horas con coma decimal y espacio de miles', () => {
    expect(formatoHoras(2500)).toBe('2 500,0 h');
    expect(formatoHoras(620.5)).toBe('620,5 h');
    expect(formatoHoras(1234567.25)).toBe('1 234 567,3 h');
    expect(formatoHoras(0)).toBe('0,0 h');
  });

  it('redondea a la mitad hacia arriba sobre el valor decimal visible', () => {
    expect(formatoHoras(1.05)).toBe('1,1 h');
    expect(formatoUsd(12.345)).toBe('USD 12,35');
    expect(formatoUsd(1250)).toBe('USD 1 250,00');
  });

  it('negativos, sin "-0"', () => {
    expect(formatoUsd(-4.5)).toBe('USD -4,50');
    expect(formatoUsd(-0.001)).toBe('USD 0,00');
  });
});
