import type { CompanionMood } from '../lib/models';

interface NovaMascotProps {
  mood?: CompanionMood;
  size?: number;
  reducedMotion?: boolean;
  className?: string;
  onClick?: () => void;
}

/**
 * NOVA Celestial Cyber-Owl Mascot — cross-platform visual parity with Android MascotCharacter.kt.
 * Features sharp feathered ear-tufts with gold tips, emerald crescent crown gem,
 * articulated wings, expressive iris/brow/beak rig, open study book overlay, and emotion aura.
 */
export function NovaMascot({
  mood = 'IDLE',
  size = 64,
  reducedMotion = false,
  className = '',
  onClick
}: NovaMascotProps) {
  const interactive = Boolean(onClick);
  const hoverAnim =
    reducedMotion
      ? ''
      : interactive
      ? 'cursor-pointer transition-transform duration-200 hover:scale-105 active:scale-95'
      : 'transition-transform duration-300';

  const auraColor =
    mood === 'CELEBRATING'
      ? '#F59E0B'
      : mood === 'STUDYING' || mood === 'FOCUSED'
      ? '#38BDF8'
      : mood === 'DISAPPOINTED' || mood === 'FRUSTRATED'
      ? '#F43F5E'
      : mood === 'WORRIED'
      ? '#60A5FA'
      : mood === 'RECOVERING' || mood === 'MOTIVATING'
      ? '#22C55E'
      : '#818CF8';

  const eyeDirX =
    mood === 'SIDE_EYE' ? 2.8 : mood === 'CURIOUS' ? 1.5 : mood === 'THINKING' ? -1.5 : 0;
  const eyeDirY = mood === 'THINKING' ? -1.4 : mood === 'DISAPPOINTED' ? 1.5 : 0;

  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 128 128"
      fill="none"
      role={interactive ? 'button' : 'img'}
      tabIndex={interactive ? 0 : undefined}
      onClick={onClick}
      onKeyDown={
        interactive
          ? (e) => {
              if (e.key === 'Enter' || e.key === ' ') {
                e.preventDefault();
                onClick?.();
              }
            }
          : undefined
      }
      aria-label={`NOVA Cyber Owl (${mood.toLowerCase().replace('_', ' ')})`}
      className={`${hoverAnim} ${className}`}
    >
      <defs>
        <radialGradient id="novaAuraGrad" cx="50%" cy="52%" r="48%">
          <stop offset="0%" stopColor={auraColor} stopOpacity="0.34" />
          <stop offset="100%" stopColor={auraColor} stopOpacity="0" />
        </radialGradient>
        <linearGradient id="novaBodyGrad" x1="24" y1="18" x2="104" y2="108" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#325195" />
          <stop offset="55%" stopColor="#23376B" />
          <stop offset="100%" stopColor="#162348" />
        </linearGradient>
        <linearGradient id="novaWingGrad" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#1D2E5E" />
          <stop offset="100%" stopColor="#111C3B" />
        </linearGradient>
      </defs>

      {/* Emotion Aura */}
      <circle cx="64" cy="66" r="56" fill="url(#novaAuraGrad)" />

      {/* Ground Shadow */}
      <ellipse cx="64" cy="113" rx="28" ry="4.5" fill="#0A1024" fillOpacity="0.45" />

      {/* Articulated Left & Right Feather Wings */}
      <path
        d={
          mood === 'CELEBRATING' || mood === 'MOTIVATING'
            ? 'M31 58 C14 44 12 66 26 84 Z'
            : 'M31 58 C18 64 17 82 29 91 Z'
        }
        fill="url(#novaWingGrad)"
        stroke="#6366F1"
        strokeWidth="2.2"
        strokeLinejoin="round"
      />
      <path
        d={
          mood === 'CELEBRATING' || mood === 'MOTIVATING'
            ? 'M97 58 C114 44 116 66 102 84 Z'
            : 'M97 58 C110 64 111 82 99 91 Z'
        }
        fill="url(#novaWingGrad)"
        stroke="#6366F1"
        strokeWidth="2.2"
        strokeLinejoin="round"
      />

      {/* Golden Talons */}
      <path d="M47 104 L43 111 M51 105 L51 112 M55 104 L57 110" stroke="#F59E0B" strokeWidth="2.8" strokeLinecap="round" />
      <path d="M73 104 L71 110 M77 105 L77 112 M81 104 L85 111" stroke="#F59E0B" strokeWidth="2.8" strokeLinecap="round" />

      {/* Owl Silhouette & Sharp Ear Tufts */}
      <path
        d="M29 44 L36 16 L51 33 H77 L92 16 L99 44 C101 62 100 80 96 90 C90 101 79 107 64 107 C49 107 38 101 32 90 C28 80 27 62 29 44 Z"
        fill="url(#novaBodyGrad)"
        stroke="#818CF8"
        strokeWidth="2.6"
        strokeLinejoin="round"
      />

      {/* Gold Ear-Tuft Tips */}
      <path d="M35 20 L45 30 L37 35 Z" fill="#FBBF24" />
      <path d="M93 20 L83 30 L91 35 Z" fill="#FBBF24" />

      {/* Crescent Crown Crest + Emerald Core Gem */}
      <path d="M56 32 Q64 25 72 32 L64 38 Z" fill="#FBBF24" />
      <polygon points="64,29 68,34 64,39 60,34" fill="#34D399" stroke="#A7F3D0" strokeWidth="1" />

      {/* Visor Face Mask */}
      <rect x="35" y="43" width="58" height="32" rx="16" fill="#F8FAFC" stroke="#CBD5E1" strokeWidth="1.5" />

      {/* Cheek Blush on Positive Moods */}
      {(mood === 'HAPPY' || mood === 'CELEBRATING' || mood === 'RECOVERING') && (
        <>
          <ellipse cx="41" cy="68" rx="4.5" ry="2.6" fill="#FB7185" fillOpacity="0.45" />
          <ellipse cx="87" cy="68" rx="4.5" ry="2.6" fill="#FB7185" fillOpacity="0.45" />
        </>
      )}

      {/* Expressive Eyes */}
      {mood === 'SLEEPING' ? (
        <>
          <path d="M43 59 Q50 64 57 59" stroke="#0F172A" strokeWidth="3.2" strokeLinecap="round" />
          <path d="M71 59 Q78 64 85 59" stroke="#0F172A" strokeWidth="3.2" strokeLinecap="round" />
        </>
      ) : mood === 'HAPPY' || mood === 'CELEBRATING' ? (
        <>
          <path d="M43 60 Q50 51 57 60" stroke="#0F172A" strokeWidth="3.5" strokeLinecap="round" />
          <path d="M71 60 Q78 51 85 60" stroke="#0F172A" strokeWidth="3.5" strokeLinecap="round" />
        </>
      ) : (
        <>
          <circle cx="50" cy="59" r="7.5" fill="#0F172A" />
          <circle cx="78" cy="59" r="7.5" fill="#0F172A" />
          <circle cx={50 + eyeDirX} cy={59 + eyeDirY} r="4.2" fill="#F59E0B" />
          <circle cx={78 + eyeDirX} cy={59 + eyeDirY} r="4.2" fill="#F59E0B" />
          <circle cx={50 + eyeDirX} cy={59 + eyeDirY} r="2.3" fill="#090D16" />
          <circle cx={78 + eyeDirX} cy={59 + eyeDirY} r="2.3" fill="#090D16" />
          <circle cx={51.8 + eyeDirX} cy={56.6 + eyeDirY} r="1.8" fill="#FFFFFF" />
          <circle cx={79.8 + eyeDirX} cy={56.6 + eyeDirY} r="1.8" fill="#FFFFFF" />
        </>
      )}

      {/* Brows (Focused / Frustrated / Worried / Curious) */}
      {(mood === 'FOCUSED' || mood === 'STUDYING' || mood === 'MOTIVATING') && (
        <path d="M42 49 L57 52.5 M86 49 L71 52.5" stroke="#1E2D52" strokeWidth="2.6" strokeLinecap="round" />
      )}
      {mood === 'FRUSTRATED' && (
        <path d="M42 48 L57 54 M86 48 L71 54" stroke="#E11D48" strokeWidth="3" strokeLinecap="round" />
      )}
      {(mood === 'WORRIED' || mood === 'DISAPPOINTED') && (
        <path d="M42 53 L56 49 M86 53 L72 49" stroke="#334155" strokeWidth="2.6" strokeLinecap="round" />
      )}
      {mood === 'CURIOUS' && (
        <path d="M43 49 Q50 45 57 49 M71 51 L85 51" stroke="#1E2D52" strokeWidth="2.5" strokeLinecap="round" />
      )}

      {/* Tear Overlay for Worried / Disappointed */}
      {(mood === 'WORRIED' || mood === 'DISAPPOINTED') && (
        <path d="M44 65 C42 69 43 72 45 72 C47 72 48 69 44 65 Z" fill="#38BDF8" />
      )}

      {/* Golden Diamond Beak */}
      <path d="M64 66 L58.5 74 L64 80 L69.5 74 Z" fill="#F59E0B" stroke="#B45309" strokeWidth="1" />

      {/* Chest V-Crest & Glowing Core */}
      <path d="M47 84 L64 98 L81 84" stroke="#6366F1" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
      <circle cx="64" cy="92" r="6.5" fill={auraColor} />
      <circle cx="64" cy="92" r="2.8" fill="#FFFFFF" fillOpacity="0.82" />

      {/* Study Book Prop during STUDYING / THINKING */}
      {(mood === 'STUDYING' || mood === 'THINKING') && (
        <g>
          <path d="M41 96 L64 101 L87 96 L87 109 L64 114 L41 109 Z" fill="#0EA5E9" stroke="#BAE6FD" strokeWidth="1.6" />
          <line x1="64" y1="101" x2="64" y2="114" stroke="#E0F2FE" strokeWidth="1.6" />
        </g>
      )}

      {/* Sparkles for CELEBRATING / MOTIVATING */}
      {(mood === 'CELEBRATING' || mood === 'MOTIVATING') && (
        <>
          <path d="M22 28 L24 23 L26 28 L31 30 L26 32 L24 37 L22 32 L17 30 Z" fill="#FBBF24" />
          <path d="M104 26 L105.5 22 L107 26 L111 27.5 L107 29 L105.5 33 L104 29 L100 27.5 Z" fill="#34D399" />
        </>
      )}

      {/* Sleeping Z */}
      {mood === 'SLEEPING' && (
        <text x="95" y="34" fill="#93C5FD" fontSize="14" fontWeight="800">
          Z
        </text>
      )}
    </svg>
  );
}
