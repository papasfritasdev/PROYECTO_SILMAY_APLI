/**
 * Formato de cifras (RNF-24, guía §3): `1 234,5 h`, `USD 1 250,00`. Idéntico al de la app
 * móvil (`Formatos.kt`): coma decimal, espacio como separador de miles y redondeo a la mitad
 * hacia arriba sobre el valor decimal que ve el usuario.
 */
function decimal(valor: number, decimales: number): string {
  const factor = 10 ** decimales;
  // toPrecision(15) evita arrastrar el error binario (1.05 → 1.0499999…) antes de redondear.
  const redondeado = Math.round(Number((Math.abs(valor) * factor).toPrecision(15))) / factor;
  const [entero, fraccion] = redondeado.toFixed(decimales).split('.');
  const conMiles = entero.replace(/\B(?=(\d{3})+(?!\d))/g, ' ');
  const signo = valor < 0 && redondeado !== 0 ? '-' : '';
  return `${signo}${conMiles}${fraccion ? `,${fraccion}` : ''}`;
}

/** Horas y horómetros: 1 decimal. */
export const formatoHoras = (horas: number): string => `${decimal(horas, 1)} h`;

/** Montos en dólares: 2 decimales con prefijo USD. */
export const formatoUsd = (valor: number): string => `USD ${decimal(valor, 2)}`;
