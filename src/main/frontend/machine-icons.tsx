import { createContext, useContext, type ReactNode } from 'react';

// Machine pictures: with "Game pictures" in the settings menu the server lists the machines that have a picture in
// META-INF/resources/icons/official/machines/<MACHINE>.png (transparent building render, e.g. MINER_MK1.png), those
// are shown, otherwise a simple drawn icon with the color of the machine group.

// machine types that have a picture (sent by the server)
export const ImagesContext = createContext<Set<string>>(new Set());

type Look = { color: string; glyph: ReactNode; badge?: string };

const W = { fill: 'none', stroke: '#fff', strokeWidth: 1.8, strokeLinecap: 'round', strokeLinejoin: 'round' } as const;

const drill = <path fill="#fff" d="M7 3h10l-1.5 4h-7zM8.5 8h7l-1.6 6.5h-3.8zM10.3 15.5h3.4L12 22z" />;
const drop = <path fill="#fff" d="M12 2.5c3.5 4.5 7 8.6 7 12.2a7 7 0 0 1-14 0c0-3.6 3.5-7.7 7-12.2z" />;
const flame = <path fill="#fff" d="M12 2c1 4 6 6 6 12a6 6 0 0 1-12 0c0-3 2-5 3-6 0 2 1 3 2 3 0-4-1.2-6 1-9z" />;
const gear = (
    <>
        <circle cx="12" cy="12" r="7.5" fill="none" stroke="#fff" strokeWidth="4" strokeDasharray="2.95 2.95" />
        <circle cx="12" cy="12" r="6" fill="#fff" />
        <circle cx="12" cy="12" r="2.4" fill="rgba(0,0,0,0.45)" />
    </>
);
const flask = <path fill="#fff" d="M9 2h6v2h-1v5l5 9a2 2 0 0 1-1.8 3H6.8A2 2 0 0 1 5 18l5-9V4H9z" />;
const atom = (
    <>
        {[0, 60, 120].map((r) => <ellipse key={r} cx="12" cy="12" rx="10" ry="3.8" {...W} transform={`rotate(${r} 12 12)`} />)}
        <circle cx="12" cy="12" r="2.2" fill="#fff" />
    </>
);
const bolt = <path fill="#fff" d="M13.5 2 4.5 14h7l-1 8 9-12h-7z" />;
const nuclear = (
    <>
        <circle cx="12" cy="12" r="6" fill="none" stroke="#fff" strokeWidth="6.5" strokeDasharray="6.28 6.28" />
        <circle cx="12" cy="12" r="1.8" fill="#fff" />
    </>
);
const steam = (
    <>
        {[7, 12, 17].map((x) => <path key={x} {...W} d={`M${x} 21c-2-2 2-4 0-6s2-4 0-6 2-3 0-5`} />)}
    </>
);
const star = <path fill="#fff" d="m12 2 3 7 7 3-7 3-3 7-3-7-7-3 7-3z" />;
const funnel = <path fill="#fff" d="M3 4h18l-7 8.5V19l-4 2v-8.5z" />;
const gauge = (
    <>
        <circle cx="12" cy="13" r="8.5" {...W} />
        <path {...W} d="m12 13 4.5-4.5" />
        <circle cx="12" cy="13" r="1.6" fill="#fff" />
    </>
);

const EXTRACT = '#c98a3c';
const LIQUID = '#2f7fc4';
const SMELT = '#d35a2f';
const BUILD = '#e0a030';
const CHEM = '#3aa58a';
const QUANTUM = '#8a5ad6';
const POWER = '#d4b229';

const LOOKS: Record<string, Look> = {
    MINER_MK1: { color: EXTRACT, glyph: drill, badge: '1' },
    MINER_MK2: { color: EXTRACT, glyph: drill, badge: '2' },
    MINER_MK3: { color: EXTRACT, glyph: drill, badge: '3' },
    WATER_EXTRACTOR: { color: LIQUID, glyph: drop },
    OIL_EXTRACTOR: { color: '#4b4f5a', glyph: drop },
    RESOURCE_WELL_PRESSURIZER: { color: LIQUID, glyph: gauge },
    RESOURCE_WELL_EXTRACTOR: { color: LIQUID, glyph: drop, badge: 'W' },
    SMELTER: { color: SMELT, glyph: flame },
    FOUNDRY: { color: '#a8402a', glyph: flame, badge: '2' },
    CONSTRUCTOR: { color: BUILD, glyph: gear },
    ASSEMBLER: { color: '#d0832a', glyph: gear, badge: '2' },
    MANUFACTURER: { color: '#b8672a', glyph: gear, badge: '4' },
    REFINERY: { color: CHEM, glyph: flask },
    PACKAGER: { color: '#3a8fa5', glyph: flask, badge: 'P' },
    BLENDER: { color: '#2f8a6a', glyph: flask, badge: '4' },
    PARTICLE_ACCELERATOR: { color: QUANTUM, glyph: atom },
    CONVERTER: { color: '#6a5ad6', glyph: atom, badge: 'C' },
    QUANTUM_ENCODER: { color: '#a04ad0', glyph: atom, badge: 'Q' },
    AWESOME_SINK: { color: '#c0448a', glyph: funnel },
    BIOMASS_BURNER: { color: '#6a9a3a', glyph: flame },
    COAL_GENERATOR: { color: '#5a5e68', glyph: bolt },
    FUEL_GENERATOR: { color: '#b0702a', glyph: bolt },
    NUCLEAR_POWER_PLANT: { color: '#5aa83a', glyph: nuclear },
    GEOTHERMAL_GENERATOR: { color: '#c0502a', glyph: steam },
    ALIEN_POWER_AUGMENTER: { color: '#7a4ad6', glyph: star },
};

const FALLBACK: Look = { color: POWER, glyph: gear };

export function MachineIcon({ type, size }: { type: string; size: number }) {
    const images = useContext(ImagesContext);
    if (images.has(type)) {
        return <img className="pl-icon pl-icon-game" src={`icons/official/machines/${type}.png`} width={size} height={size} alt="" draggable={false} />;
    }
    const look = LOOKS[type] ?? FALLBACK;
    return (
        <div className="pl-icon pl-icon-drawn" style={{ width: size, height: size, background: look.color }}>
            <svg viewBox="0 0 24 24" width={size * 0.62} height={size * 0.62}>{look.glyph}</svg>
            {look.badge && <span className="pl-icon-badge">{look.badge}</span>}
        </div>
    );
}
