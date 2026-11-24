/**
 * Logotipo provisional (guía §8): "SILMAY" en Barlow Semi Condensed con el talud de
 * extracción en ámbar. Mismo trazo que `MarcaTalud` en la app móvil.
 */
export function LogoSilmay({ tamano = 30 }: { readonly tamano?: number }) {
  return (
    <span className="marca" role="img" aria-label="SILMAY">
      <svg width={tamano} height={tamano} viewBox="0 0 100 100" aria-hidden="true" focusable="false">
        <path d="M0 100 L22 58 L38 58 L58 18 L72 18 L100 100 Z" fill="#F2B705" />
        <rect x="0" y="96" width="100" height="8" fill="#F2B705" />
      </svg>
      <span aria-hidden="true">SILMAY</span>
    </span>
  );
}
