import type { CompanionMood } from '../lib/models';

interface NovaMascotProps {
  mood?: CompanionMood;
  size?: number;
  reducedMotion?: boolean;
  className?: string;
}

export function NovaMascot({
  mood = 'IDLE',
  size = 64,
  reducedMotion = false,
  className = ''
}: NovaMascotProps) {
  const pulseClass = reducedMotion ? '' : 'transition-transform duration-300 hover:scale-105';
  const chestColor =
    mood === 'CELEBRATING'
      ? '#F59E0B'
      : mood === 'FOCUSED'
      ? '#38BDF8'
      : mood === 'DISAPPOINTED' || mood === 'WORRIED'
      ? '#F43F5E'
      : '#22C55E';

  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 128 128"
      fill="none"
      role="img"
      aria-label={`NOVA Cyber Owl (${mood.toLowerCase()})`}
      className={`${pulseClass} ${className}`}
    >
      <defs>
        <linearGradient id="novaBodyGrad" x1="24" y1="20" x2="104" y2="106" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#2A4278" />
          <stop offset="100%" stopColor="#1E2D52" />
        </linearGradient>
      </defs>
      <path
        d="M28 42 L44 21 L54 36 H74 L84 21 L100 42 V80 C100 96 86 107 64 107 C42 107 28 96 28 80 Z"
        fill="url(#novaBodyGrad)"
        stroke="#818CF8"
        strokeWidth="3"
      />
      <path d="M41 25 L48 33 L42 36 Z" fill="#FFC800" />
      <path d="M87 25 L80 33 L86 36 Z" fill="#FFC800" />
      <rect x="35" y="45" width="58" height="30" rx="15" fill="#F8FAFC" />

      {mood === 'SLEEPING' ? (
        <>
          <path d="M44 60 Q50 64 56 60" stroke="#0F172A" strokeWidth="3" strokeLinecap="round" />
          <path d="M72 60 Q78 64 84 60" stroke="#0F172A" strokeWidth="3" strokeLinecap="round" />
        </>
      ) : mood === 'HAPPY' || mood === 'CELEBRATING' ? (
        <>
          <path d="M44 61 Q50 53 56 61" stroke="#0F172A" strokeWidth="3.5" strokeLinecap="round" />
          <path d="M72 61 Q78 53 84 61" stroke="#0F172A" strokeWidth="3.5" strokeLinecap="round" />
        </>
      ) : (
        <>
          <circle cx="50" cy="60" r="6.8" fill="#0F172A" />
          <circle cx="78" cy="60" r="6.8" fill="#0F172A" />
          <circle cx="52" cy="57.5" r="2.2" fill="#FFC800" />
          <circle cx="80" cy="57.5" r="2.2" fill="#FFC800" />
        </>
      )}

      {mood === 'FOCUSED' && (
        <path d="M43 52 L57 55 M85 52 L71 55" stroke="#1E2D52" strokeWidth="2.5" strokeLinecap="round" />
      )}

      <path d="M64 68 L58 76 L64 82 L70 76 Z" fill="#FF9600" />
      <circle cx="64" cy="93" r="6.5" fill={chestColor} />
      <circle cx="64" cy="93" r="3" fill="#FFFFFF" fillOpacity="0.65" />
    </svg>
  );
}
