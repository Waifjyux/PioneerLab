import { createContext, useCallback, useContext, useEffect, useLayoutEffect, useMemo, useRef, useState, type CSSProperties, type DragEvent, type PointerEvent as ReactPointerEvent } from 'react';
import {
    Background,
    BackgroundVariant,
    BaseEdge,
    Controls,
    EdgeLabelRenderer,
    Handle,
    Position,
    ReactFlow,
    ReactFlowProvider,
    applyNodeChanges,
    getSmoothStepPath,
    useReactFlow,
    useStore,
    useUpdateNodeInternals,
    type Connection,
    type Edge,
    type EdgeProps,
    type Node,
    type NodeChange,
    type NodeProps,
    type OnConnectStartParams,
} from '@xyflow/react';
import '@xyflow/react/dist/style.css';
import './factory-graph.css';
import { ReactAdapterElement, type RenderHooks } from 'Frontend/generated/flow/ReactAdapter.js';
import { ImagesContext, MachineIcon } from './machine-icons';
import { lastRouteStats, routeBelts, routeLabel, routePath, type Point, type Rect, type RouteRequest, type RouteStats, type Side } from './lx-router';

// the belt router runs in a worker (no lag while big factories are routed); null = workers not available -> inline
let routerWorker: Worker | null | undefined;
function getRouterWorker(): Worker | null {
    if (routerWorker === undefined) {
        try {
            routerWorker = new Worker(new URL('./lx-router-worker.ts', import.meta.url), { type: 'module' });
        } catch {
            routerWorker = null;
        }
    }
    return routerWorker;
}
let routeJob = 0;

// "Auto" in the selection bar (and its menu items) carries data-pl-highlight = node ids of the machines it balances
// from; they are highlighted while the mouse is on it. Plain DOM, no server round trip.
const clearBalanceHighlight = () =>
    document.querySelectorAll('.pl-balance-from').forEach((e) => e.classList.remove('pl-balance-from'));
document.addEventListener('mouseover', (event) => {
    const host = event.composedPath().find((e) => e instanceof Element && e.hasAttribute('data-pl-highlight')) as Element | undefined;
    clearBalanceHighlight();
    (host?.getAttribute('data-pl-highlight') ?? '').split(',').filter(Boolean).forEach((id) =>
        document.querySelector(`.react-flow__node[data-id="${CSS.escape(id)}"] .pl-machine`)?.classList.add('pl-balance-from'));
});
document.addEventListener('mousedown', clearBalanceHighlight);

// ---------- Layout (same values as CalculatorView.java) ----------

// one grid cell = one machine, machines snap cell by cell
const CELL_WIDTH = 260;
const CELL_HEIGHT = 240;
const PADDING = 60;
const HEADER = 60;
const FOOTER = 60;
const MIN_FACTORY_WIDTH = CELL_WIDTH + 2 * PADDING;
// the visible machine box inside its cell (.pl-cell padding 40px 30px): the selection rectangle counts only this
const BOX_X = 30;
const BOX_Y = 40;
const BOX_WIDTH = CELL_WIDTH - 2 * BOX_X;
const BOX_HEIGHT = CELL_HEIGHT - 2 * BOX_Y;
const MIN_FACTORY_HEIGHT = CELL_HEIGHT + HEADER + FOOTER;
// logistics mode (same values as LogisticsGrid.java): 4 connector columns per cell, free cells are split into 4 x 3
// sub cells for splitters / mergers / junctions
const SUB_W = 65;
const SUB_H = 80;  // logistics sub cells: 4 x 3 per cell (same as LogisticsGrid)
const LX_MARGIN = 4;  // the visible box of a logistics machine is 4 px narrower on each side than its cells
const LX_INSET = LX_MARGIN + 2;  // + its border: where its inside starts
const LX_H = 2 * SUB_H;  // a logistics machine group is 2 sub rows high, as wide as its machines (Lx.cells = sub columns)

// ---------- Model from the server (FactoryGraph.java) ----------

type Port = { resource: string; name: string; fluid: boolean; icon: string; amount: string; connected: string; status: string };

// imports = what the factory needs from other factories, exports = what it has left for them
type FactoryData = {
    index: number; name: string; x: number; y: number; width: number; height: number;
    power: string; imports: Port[]; exports: Port[]; selected: boolean; empty: boolean; logistics: boolean;
};

// logistics mode: the single machines of a group (offset = connector column inside one machine)
type LxPort = { handle: string; name: string; icon: string | null; fluid: boolean; offset: number };
type LxRate = { label: string; possible: string | null };
type LxMachine = {
    index: number; ratio: number; label: string; status: 'full' | 'partial' | 'stopped'; tip: string; possible: string | null;
    inputs: (LxRate | null)[] | null; // what comes in per minute at every input connector (order of Lx.inputs)
};
type Lx = { cells: number; columns: number; inputs: LxPort[]; outputs: LxPort[]; machines: LxMachine[] };

type MachineData = {
    factory: number; id: number; type: string; title: string; quantity: number; recipe: string; info: string; missing: boolean;
    x: number; y: number; inputs: Port[]; outputs: Port[]; acceptsAnyItem: boolean;
    openInputs: string[] | null; openOutputs: string[] | null; // machine without recipe: what still fits
    selected: boolean; problem: boolean; lx: Lx | null;
};

// splitter / merger / junction (logistics mode)
type PartData = {
    factory: number; id: number; type: 'SPLITTER' | 'OVERFLOW_SPLITTER' | 'MERGER' | 'JUNCTION'; name: string;
    x: number; y: number; resource: string | null; icon: string | null; flow: string; fluid: boolean; selected: boolean; tip: string;
    rotation: number; connected: string[]; spare: string[];
};

type TransportRow = { name: string; count: number; utilization: string; best: boolean };
type ModelEdge = {
    id: string; kind: 'belt' | 'link' | 'feed' | 'collect' | 'lbelt'; from: string; to: string; resource: string; name: string; icon: string; label: string; fluid: boolean;
    transport: TransportRow[]; selected: boolean; problem: boolean; color: string | null;
    fromHandle: string | null; toHandle: string | null; tier: string | null; load: string | null;  // logistics belts
    route?: [number, number][] | null;  // logistics belts: corners from the server router (between the two connector stubs)
};
type PaletteEntry = { type: string; name: string; category: string };
// Plan together: somebody else changed this node just now (key = unique per change)
type Mark = { id: string; key: string; name: string; color: string };
type Model = { factories: Omit<FactoryData, 'empty'>[]; machines: MachineData[]; edges: ModelEdge[]; palette: PaletteEntry[]; images: string[]; fluids: string[]; marks: Mark[]; version: number; parts: PartData[] };

// node id -> who changed it a moment ago (the name floats above the node for a moment, same time as the css animation)
const MARK_MS = 2200;
const MarksContext = createContext<Map<string, Mark>>(new Map());

function RemoteMark({ nodeId }: { nodeId: string }) {
    const mark = useContext(MarksContext).get(nodeId);
    if (!mark) {
        return null;
    }
    return (
        <div key={mark.key} className="pl-remote-mark" style={{ '--pl-mark': mark.color } as CSSProperties}>
            {mark.name}
        </div>
    );
}

type FactoryFlowNode = Node<FactoryData, 'factory'>;
type MachineFlowNode = Node<MachineData, 'machine'>;
type PartFlowNode = Node<PartData, 'part'>;
type FlowNode = FactoryFlowNode | MachineFlowNode | PartFlowNode;
// port = feed / collect belt between a factory port and a machine (thin, dashed, no label)
type BeltData = { label: string; name: string; icon: string; fluid: boolean; color?: string | null; problem: boolean; hovered: boolean;
    transport: TransportRow[]; port?: 'feed' | 'collect'; tier?: string | null; load?: string | null; dimmed?: boolean };
type BeltFlowEdge = Edge<BeltData, 'belt'>;
type LinkFlowEdge = Edge<BeltData, 'link'>;
type LogisticsFlowEdge = Edge<BeltData, 'lbelt'>;
type FlowEdge = BeltFlowEdge | LinkFlowEdge | LogisticsFlowEdge;

type Position2 = { id: string; x: number; y: number };
type Events = {
    onMove: (detail: { nodes: Position2[] }) => void;
    onConnect: (detail: { from: string; to: string; resource: string }) => void;
    onBelt: (detail: { from: string; fromHandle: string; to: string; toHandle: string }) => void;
    onSelect: (detail: { id: string; add: boolean }) => void;
    onSelectMany: (detail: { ids: string[] }) => void;
    onDuplicate: (detail: Record<string, never>) => void;
    onDelete: (detail: { ids: string[] }) => void;
    onHistory: (detail: { action: 'undo' | 'redo' }) => void;
    onDrop: (detail: { type: string; factory: number; x: number; y: number }) => void;
    onNewFactory: (detail: { x: number; y: number }) => void;
};

// Handle ids: "out:IRON_ORE", "in:IRON_ORE", "in:ANY" / "out:ANY" (free port of the AWESOME Sink / of a machine
// without recipe)
const OUT = 'out:';
const IN = 'in:';
// ports of a factory box (links between factories): "fout:IRON_PLATE" (has left), "fin:IRON_INGOT" (needs)
const FOUT = 'fout:';
const FIN = 'fin:';
// hidden handles of the factory ports for the feed / collect belts (not connectable by the user)
const FFEED = 'ffeed:';
const FCOLLECT = 'fcollect:';
const ANY = 'ANY';
// logistics mode: connectors of a single machine "lin:IRON_INGOT:2" / "lout:IRON_ROD:2" (machine 2 of the group),
// sides of a part "pin:L" / "pout:R"; the factory port chips take belts at "ffeed:RES" / "fcollect:RES" (RES may be ANY)
const LIN = 'lin:';
const LOUT = 'lout:';
const PIN = 'pin:';
const POUT = 'pout:';
const isLxSource = (h: string) => h.startsWith(LOUT) || h.startsWith(POUT) || h.startsWith(FFEED);
const isLxTarget = (h: string) => h.startsWith(LIN) || h.startsWith(PIN) || h.startsWith(FCOLLECT);
const DRAG_TYPE = 'application/x-pioneerlab-machine';

// While the user drags a connection: which resources fit, from which side, items = at least one of them is an item
// link = the drag started at a factory port (only factory ports match then, else only machine ports)
type Dragging = { resources: Set<string>; items: boolean; from: 'source' | 'target'; nodeId: string; link: boolean } | null;
const DraggingContext = createContext<Dragging>(null);

function canMatch(dragging: Dragging, nodeId: string, side: 'source' | 'target'): dragging is NonNullable<Dragging> {
    return dragging !== null && dragging.nodeId !== nodeId && dragging.from !== side;
}

// ---------- Factory box ----------

// port of a factory box: drag from "has left" (bottom) to "needs" (top) of another factory
function FactoryPortChip({ port, side, nodeId, logistics }: { port: Port; side: 'source' | 'target'; nodeId: string; logistics: boolean }) {
    const dragging = useContext(DraggingContext);
    const match = canMatch(dragging, nodeId, side) && dragging.link && dragging.resources.has(port.resource);
    const dim = dragging !== null && dragging.link && !match && dragging.nodeId !== nodeId;
    const unit = port.fluid ? ' m³/min' : '/min';
    const verb = side === 'target' ? 'needs' : 'has left';
    return (
        <div className={`pl-chip pl-factory-chip ${dim ? 'pl-dim' : ''}`}
             title={`${verb} ${port.amount}${unit} ${port.name}, ${port.connected}${unit} linked`}>
            <Handle
                type={side}
                position={side === 'target' ? Position.Top : Position.Bottom}
                id={(side === 'target' ? FIN : FOUT) + port.resource}
                className={`pl-handle pl-link-handle ${match ? 'pl-match' : ''}`}
            />
            {/* the other side of the chip: where the feed / collect belts inside the factory start / end */}
            <Handle
                type={side === 'target' ? 'source' : 'target'}
                position={side === 'target' ? Position.Bottom : Position.Top}
                id={(side === 'target' ? FFEED : FCOLLECT) + port.resource}
                className={logistics ? `pl-handle pl-port-handle ${port.fluid ? 'pl-fluid' : 'pl-item'}` : 'pl-hidden-handle'}
                isConnectable={logistics}
            />
            <img className="pl-chip-icon" src={port.icon} alt="" width={18} height={18} draggable={false} />
            <span className={`pl-chip-amount pl-${port.status}`}>{port.amount}</span>
            <span className="pl-chip-name">{port.name}</span>
        </div>
    );
}

// logistics mode: drag a belt from here to a machine input ("+ from outside") or from a machine output to here
function FreePortChip({ side }: { side: 'in' | 'out' }) {
    return (
        <div className="pl-chip pl-factory-chip pl-free pl-free-port"
             title={side === 'in' ? 'Input port: drag a belt from here to a machine input (comes from outside)'
                 : 'Output port: drag a belt from a machine output here (goes out of the factory)'}>
            <Handle type={side === 'in' ? 'source' : 'target'} position={side === 'in' ? Position.Bottom : Position.Top}
                    id={(side === 'in' ? FFEED : FCOLLECT) + ANY} className="pl-handle pl-port-handle pl-free-handle" />
            <span className="pl-chip-name">{side === 'in' ? '+ from outside' : '+ to outside'}</span>
        </div>
    );
}

// React Flow has to measure a node again when its handles change. One call per node was a store update per node: with
// a few hundred nodes every update ran all store selectors again (seconds of lag after Auto setup). Changes are
// collected and measured in one call; the first render is skipped (React Flow measures new nodes by itself).
const pendingInternals = new Set<string>();
let internalsScheduled = false;
function useInternalsOnChange(id: string, key: string) {
    const update = useUpdateNodeInternals();
    const first = useRef(true);
    useEffect(() => {
        if (first.current) {
            first.current = false;
            return;
        }
        pendingInternals.add(id);
        if (!internalsScheduled) {
            internalsScheduled = true;
            requestAnimationFrame(() => {
                internalsScheduled = false;
                const ids = [...pendingInternals];
                pendingInternals.clear();
                if (ids.length > 0) {
                    update(ids);
                }
            });
        }
    }, [id, key, update]);
}

function FactoryNode({ id, data }: NodeProps<FactoryFlowNode>) {
    // new port chips = new handles: React Flow has to measure them again before belts / links can attach
    const ports = [...data.imports, ...data.exports].map((p) => p.resource).join(',') + (data.logistics ? '|lx' : '');
    useInternalsOnChange(id, ports);
    return (
        <div className={`pl-factory ${data.selected ? 'pl-selected' : ''}`} style={{ width: data.width, height: data.height }}>
            <RemoteMark nodeId={id} />
            {(data.imports.length > 0 || data.logistics) && (
                <div className="pl-factory-ports pl-factory-in" title="Needs from other factories">
                    {data.imports.map((p) => <FactoryPortChip key={p.resource} port={p} side="target" nodeId={id} logistics={data.logistics} />)}
                    {data.logistics && <FreePortChip side="in" />}
                </div>
            )}
            <div className="pl-factory-head">
                <span className="pl-factory-name">{data.name?.trim() || 'Unnamed factory'}</span>
                {data.power && <span className={`pl-factory-power ${data.power.startsWith('-') ? 'pl-negative' : ''}`}>{data.power}</span>}
            </div>
            {data.empty && <div className="pl-factory-empty">Drag machines from the left edge in here</div>}
            {(data.exports.length > 0 || data.logistics) && (
                <div className="pl-factory-ports pl-factory-out" title="Left for other factories">
                    {data.exports.map((p) => <FactoryPortChip key={p.resource} port={p} side="source" nodeId={id} logistics={data.logistics} />)}
                    {data.logistics && <FreePortChip side="out" />}
                </div>
            )}
        </div>
    );
}

// ---------- Machine box ----------

function PortChip({ port, side, nodeId }: { port: Port; side: 'source' | 'target'; nodeId: string }) {
    const dragging = useContext(DraggingContext);
    const match = canMatch(dragging, nodeId, side) && !dragging.link && dragging.resources.has(port.resource);
    const dim = dragging !== null && !match && dragging.nodeId !== nodeId;
    const unit = port.fluid ? ' m³/min' : '/min';
    const title = port.status === 'pending'
        ? `${port.name}: ${port.amount}${unit}`
        : `${port.name}: ${port.connected} of ${port.amount}${unit} connected`;
    return (
        <div className={`pl-chip ${dim ? 'pl-dim' : ''}`} title={title}>
            <Handle
                type={side}
                position={side === 'target' ? Position.Top : Position.Bottom}
                id={(side === 'target' ? IN : OUT) + port.resource}
                className={`pl-handle ${port.fluid ? 'pl-fluid' : 'pl-item'} ${match ? 'pl-match' : ''}`}
            />
            <img className="pl-chip-icon" src={port.icon} alt="" width={18} height={18} draggable={false} />
            <span className={`pl-chip-amount pl-${port.status}`}>{port.amount}</span>
            <span className="pl-chip-name">{port.name}</span>
        </div>
    );
}

// Free port: AWESOME Sink (every item) or machine without recipe (everything one of its recipes still fits)
function FreeChip({ nodeId, side, accepted, label, title }: {
    nodeId: string; side: 'source' | 'target'; accepted: string[] | 'items'; label: string; title: string;
}) {
    const dragging = useContext(DraggingContext);
    const match = canMatch(dragging, nodeId, side)
        && (accepted === 'items' ? dragging.items : [...dragging.resources].some((r) => accepted.includes(r)));
    const dim = dragging !== null && !match && dragging.nodeId !== nodeId;
    return (
        <div className={`pl-chip pl-free ${dim ? 'pl-dim' : ''}`} title={title}>
            <Handle type={side} position={side === 'target' ? Position.Top : Position.Bottom}
                    id={(side === 'target' ? IN : OUT) + ANY}
                    className={`pl-handle pl-free-handle ${match ? 'pl-match' : ''}`} />
            <span className="pl-chip-name">{label}</span>
        </div>
    );
}

// Logistics mode: the group as its single machines side by side (a stripe each, how fast it runs below), every machine
// with its own connectors in its columns
function LxMachineNode({ id, data, selected }: NodeProps<MachineFlowNode>) {
    const lx = data.lx!;
    const shape = `${lx.cells}|${lx.machines.length}|${lx.inputs.map((p) => p.handle).join(',')}|${lx.outputs.map((p) => p.handle).join(',')}`;
    useInternalsOnChange(id, shape);
    // on the sub grid: at least 4 columns (one cell), beyond that as wide as its machines (5 smelters: 5 columns)
    const width = lx.cells * SUB_W;
    const columnX = (machine: number, offset: number) => (machine * lx.columns + offset + 0.5) * SUB_W - LX_INSET;
    const inner = width - 2 * LX_INSET;
    const stripeLeft = (machine: number) => Math.max(2, machine * lx.columns * SUB_W - LX_INSET + 2);
    const stripeRight = (machine: number) => Math.min(inner - 2, (machine + 1) * lx.columns * SUB_W - LX_INSET - 2);
    return (
        <div className="pl-cell pl-lx-cell" style={{ width, height: LX_H }}>
            <div className={`pl-machine pl-lx-machine ${selected ? 'pl-selected' : ''} ${data.problem ? 'pl-problem' : ''}`}>
                <RemoteMark nodeId={id} />
                {lx.machines.map((m) => (
                    <div key={m.index} className={`pl-lx-stripe pl-lx-${m.status}`} title={m.tip}
                         style={{ left: stripeLeft(m.index), width: stripeRight(m.index) - stripeLeft(m.index) }}>
                        {m.label && <span className="pl-lx-ratio">{m.label}{m.possible && <span className="pl-lx-possible">/{m.possible}</span>}<span className="pl-lx-unit">/min</span></span>}
                    </div>
                ))}
                {lx.machines.map((m) => lx.inputs.map((p) => (
                    <div key={`i${m.index}${p.handle}`} className={`pl-lx-port pl-lx-port-in ${p.handle === ANY && !data.acceptsAnyItem ? 'pl-lx-port-free' : ''}`}
                         style={{ left: columnX(m.index, p.offset) }}
                         title={p.handle === ANY && !data.acceptsAnyItem ? p.name : `Machine ${m.index + 1}: ${p.name} in`}>
                        <Handle type="target" position={Position.Top} id={`${LIN}${p.handle}:${m.index}`}
                                className={`pl-handle ${p.fluid ? 'pl-fluid' : 'pl-item'}`} />
                        {p.icon ? <img src={p.icon} alt="" width={16} height={16} draggable={false} /> : <span>{data.acceptsAnyItem ? '*' : '+'}</span>}
                    </div>
                )))}
                {lx.machines.map((m) => lx.inputs.map((p, k) => {
                    const rate = m.inputs?.[k];
                    return rate && (
                        <div key={`r${m.index}${p.handle}`} className={`pl-lx-in-rate pl-lx-${m.status}`} style={{ left: columnX(m.index, p.offset) }}>
                            {rate.label}{rate.possible && <span className="pl-lx-possible">/{rate.possible}</span>}<span className="pl-lx-unit">/min</span>
                        </div>
                    );
                }))}
                <div className="pl-machine-body pl-lx-body">
                    <MachineIcon type={data.type} size={40} />
                    <div className="pl-machine-text">
                        <div className="pl-machine-title" title={data.quantity > 1 ? `${data.quantity} × ${data.title}` : data.title}>
                            {data.quantity > 1 && <span className="pl-machine-count">{data.quantity}×</span>}
                            <span className="pl-machine-name">{data.title}</span>
                        </div>
                        {data.recipe && <div className={`pl-machine-recipe ${data.missing ? 'pl-missing' : ''}`}>{data.recipe}</div>}
                        {data.info && <div className="pl-machine-info">{data.info}</div>}
                    </div>
                </div>
                {lx.machines.map((m) => lx.outputs.map((p) => (
                    <div key={`o${m.index}${p.handle}`} className={`pl-lx-port pl-lx-port-out ${p.handle === ANY && !data.acceptsAnyItem ? 'pl-lx-port-free' : ''}`}
                         style={{ left: columnX(m.index, p.offset) }}
                         title={p.handle === ANY && !data.acceptsAnyItem ? p.name : `Machine ${m.index + 1}: ${p.name} out`}>
                        {p.icon ? <img src={p.icon} alt="" width={16} height={16} draggable={false} /> : <span>{data.acceptsAnyItem ? '*' : '+'}</span>}
                        <Handle type="source" position={Position.Bottom} id={`${LOUT}${p.handle}:${m.index}`}
                                className={`pl-handle ${p.fluid ? 'pl-fluid' : 'pl-item'}`} />
                    </div>
                )))}
            </div>
        </div>
    );
}

// ---------- Splitter / merger / junction ----------

const SIDES: Record<string, Position> = { L: Position.Left, T: Position.Top, R: Position.Right, B: Position.Bottom };
const PART_SIDES: Record<PartData['type'], { inputs: string[]; outputs: string[] }> = {
    SPLITTER: { inputs: ['L'], outputs: ['T', 'R', 'B'] },
    OVERFLOW_SPLITTER: { inputs: ['L'], outputs: ['T', 'R', 'B'] },
    MERGER: { inputs: ['L', 'T', 'B'], outputs: ['R'] },
    JUNCTION: { inputs: ['L', 'T'], outputs: ['R', 'B'] },
};

function PartIcon({ type, size }: { type: string; size: number }) {
    const stroke = { fill: 'none', stroke: 'currentColor', strokeWidth: 2.2, strokeLinecap: 'round', strokeLinejoin: 'round' } as const;
    return (
        <svg width={size} height={size} viewBox="0 0 24 24" className={`pl-part-icon pl-part-icon-${type}`}>
            {type === 'MERGER' && <path {...stroke} d="M3 12h14M8 4c0 5 4 8 9 8M8 20c0-5 4-8 9-8M14 9l3 3-3 3" />}
            {(type === 'SPLITTER' || type === 'OVERFLOW_SPLITTER') && <path {...stroke} d="M3 12h18M7 12c5 0 7-3 9-8M7 12c5 0 7 3 9 8M18 9l3 3-3 3" />}
            {type === 'JUNCTION' && <>
                <path {...stroke} d="M2 12h20M12 2v20" />
                <circle cx="12" cy="12" r="5" fill="currentColor" />
            </>}
        </svg>
    );
}

// a part turned clockwise by quarter turns: logical side (as the belts store it) -> where it is drawn
const CLOCKWISE = ['L', 'T', 'R', 'B'];
const turned = (side: string, rotation: number) => SIDES[CLOCKWISE[(CLOCKWISE.indexOf(side) + (rotation ?? 0)) % 4]];

function PartNode({ id, data, selected }: NodeProps<PartFlowNode>) {
    const sides = PART_SIDES[data.type];
    const tint = data.fluid ? 'pl-fluid' : 'pl-item';
    const rotation = data.rotation ?? 0;
    useInternalsOnChange(id, String(rotation));
    return (
        <div className="pl-subcell" style={{ width: SUB_W, height: SUB_H }}>
            <div className={`pl-part pl-part-${data.type} ${selected ? 'pl-selected' : ''} ${data.resource ? '' : 'pl-part-empty'}`}
                 title={`${data.name}${data.resource ? ` · ${data.flow}` : ''}\n${data.tip}`}>
                <RemoteMark nodeId={id} />
                <span className="pl-part-turn" style={{ transform: `rotate(${rotation * 90}deg)` }}>
                    <PartIcon type={data.type} size={24} />
                </span>
                {sides.inputs.map((side) => (
                    <Handle key={`i${side}`} type="target" position={turned(side, rotation)} id={PIN + side} className={`pl-handle pl-part-handle ${tint} ${(data.connected ?? []).includes(side) ? '' : 'pl-part-free'}`} />
                ))}
                {sides.outputs.map((side) => (
                    <Handle key={`o${side}`} type="source" position={turned(side, rotation)} id={POUT + side}
                            className={`pl-handle pl-part-handle pl-part-out ${tint} ${(data.connected ?? []).includes(side) ? '' : 'pl-part-free'}`} />
                ))}
            </div>
        </div>
    );
}

function MachineNode(props: NodeProps<MachineFlowNode>) {
    // switching simple <-> logistics keeps the node (same size for one cell): React Flow has to measure the new handles
    const { id, data } = props;
    const handles = (data.lx ? 'lx' : 'simple') + '|' + data.inputs.map((p) => p.resource).join(',') + '|'
        + data.outputs.map((p) => p.resource).join(',') + '|' + (data.openInputs ?? []).length + '|' + (data.openOutputs ?? []).length;
    useInternalsOnChange(id, handles);
    return data.lx ? <LxMachineNode {...props} /> : <SimpleMachineNode {...props} />;
}

function SimpleMachineNode({ id, data, selected }: NodeProps<MachineFlowNode>) {
    const freeIn = data.openInputs && data.openInputs.length > 0;
    const freeOut = data.openOutputs && data.openOutputs.length > 0;
    const inCount = data.inputs.length + (data.acceptsAnyItem || freeIn ? 1 : 0);
    const outCount = data.outputs.length + (freeOut ? 1 : 0);
    return (
        <div className="pl-cell" style={{ width: CELL_WIDTH, height: CELL_HEIGHT }}>
            <div className={`pl-machine ${selected ? 'pl-selected' : ''} ${data.problem ? 'pl-problem' : ''}`}>
                <RemoteMark nodeId={id} />
                <div className={`pl-ports pl-ports-in ${inCount > 2 ? 'pl-compact' : ''}`}>
                    {data.inputs.map((p) => <PortChip key={p.resource} port={p} side="target" nodeId={id} />)}
                    {data.acceptsAnyItem && <FreeChip nodeId={id} side="target" accepted="items" label="Any item"
                                                      title="Takes every item" />}
                    {freeIn && <FreeChip nodeId={id} side="target" accepted={data.openInputs!} label="+ input"
                                         title="Connect an input here, the recipe is chosen from what comes in" />}
                </div>
                <div className="pl-machine-body">
                    <MachineIcon type={data.type} size={52} />
                    <div className="pl-machine-text">
                        {/* the number of machines stays visible, a long name is cut */}
                        <div className="pl-machine-title" title={data.quantity > 1 ? `${data.quantity} × ${data.title}` : data.title}>
                            {data.quantity > 1 && <span className="pl-machine-count">{data.quantity}×</span>}
                            <span className="pl-machine-name">{data.title}</span>
                        </div>
                        {data.recipe && <div className={`pl-machine-recipe ${data.missing ? 'pl-missing' : ''}`}>{data.recipe}</div>}
                        {data.info && <div className="pl-machine-info">{data.info}</div>}
                    </div>
                </div>
                <div className={`pl-ports pl-ports-out ${outCount > 2 ? 'pl-compact' : ''}`}>
                    {data.outputs.map((p) => <PortChip key={p.resource} port={p} side="source" nodeId={id} />)}
                    {freeOut && <FreeChip nodeId={id} side="source" accepted={data.openOutputs!} label="+ output"
                                          title="Connect an output here, the recipe is chosen from what goes out" />}
                </div>
            </div>
        </div>
    );
}

// ---------- Conveyor belt / pipe (90° corners) ----------

// ---------- Belt routing ----------
// Machines only stand inside their grid cell (box 200 x 160, gaps of 60 px sideways and 80 px up / down), so a belt
// that stays in the gaps never runs through a machine: next row = straight through the gap between the rows,
// further = into the gap below the source, sideways into the lane between two columns, along it and from above
// into the target. Belts that share a gap / lane get their own track in it (planBelts), like lanes on a road:
// every belt reports where it starts / ends, the graph sorts them into tracks and gives each its route back.

const ROW_GAP = 40;  // half of the gap between two rows
const TRACK = 17;  // distance between two belts side by side (belt is 14 px wide)
const ROW_SPREAD = 26;  // how far a track may be from the middle of the gap between two rows (gap 80 px)
const LANE_SPREAD = 22;  // same for the lane between two columns (gap 60 px)

// where a belt starts / ends (from React Flow), reported by every BeltEdge
type BeltGeometry = { sx: number; sy: number; tx: number; ty: number; source: string; target: string;
    sourceHandle: string; targetHandle: string; drop: number };
// adjacent = target in the next row: one sideways part in the gap between (mid). Else below -> lane -> above,
// unless the cells straight down are free (straight): 'source' = down in the column of the source and sideways in the
// gap above the target, 'target' = sideways in the gap below the source and down in the column of the target.
type BeltRoute = { adjacent: boolean; straight: 'none' | 'source' | 'target'; mid: number; below: number; lane: number; above: number };
type BeltLanes = { report: (id: string, geometry: BeltGeometry | null) => void; routes: Map<string, BeltRoute> };
const BeltLanesContext = createContext<BeltLanes | null>(null);

// route in the middle of the gaps / lanes (no track yet); machine ends use the grid cell, factory ports the handle
function baseRoute(g: BeltGeometry, positions: Map<string, { x: number; y: number }>): BeltRoute {
    const source = g.source.startsWith('m:') ? positions.get(g.source) : undefined;
    const target = g.target.startsWith('m:') ? positions.get(g.target) : undefined;
    const adjacent = g.ty > g.sy && g.ty - g.sy < CELL_HEIGHT;
    const below = source ? source.y + CELL_HEIGHT : g.sy + g.drop;
    const above = target ? target.y : g.ty - ROW_GAP;
    let lane: number;
    if (source) {
        lane = source.x + (g.tx >= g.sx ? CELL_WIDTH : 0);
    } else if (target) {
        lane = target.x + (g.sx >= g.tx ? CELL_WIDTH : 0);  // feed belt: the lane next to the target
    } else {
        lane = Math.floor(g.sx / CELL_WIDTH) * CELL_WIDTH + (g.tx >= g.sx ? CELL_WIDTH : 0);
    }
    const mid = source && target && Math.abs(source.y + CELL_HEIGHT - target.y) < 1 ? target.y : (g.sy + g.ty) / 2;
    let straight: BeltRoute['straight'] = 'none';
    if (!adjacent && source && target && target.y > source.y + CELL_HEIGHT - 1) {
        // a column is free when no machine stands in it in the rows between source and target
        const free = (x: number) => ![...positions].some(([id, p]) => id.startsWith('m:') && Math.abs(p.x - x) < CELL_WIDTH / 2
            && p.y > source.y + 1 && p.y < target.y - 1);
        straight = free(source.x) ? 'source' : free(target.x) ? 'target' : 'none';
    }
    return { adjacent, straight, mid, below, lane, above };
}

// Sorts the belts of every gap / lane into tracks: parts that overlap get different tracks, belts from the same
// output (or into the same input) share one (looks like a splitter / merger). The tracks are spread around the
// middle of the gap, closer together when there are many.
function planBelts(geometries: Map<string, BeltGeometry>, positions: Map<string, { x: number; y: number }>): Map<string, BeltRoute> {
    type Part = { id: string; field: 'mid' | 'below' | 'lane' | 'above'; group: string; lo: number; hi: number };
    const routes = new Map<string, BeltRoute>();
    const channels = new Map<string, Part[]>();
    const add = (channel: string, part: Part) => {
        if (part.hi - part.lo < 1) {
            return;
        }
        const list = channels.get(channel);
        if (list) {
            list.push(part);
        } else {
            channels.set(channel, [part]);
        }
    };
    for (const [id, g] of geometries) {
        const r = baseRoute(g, positions);
        routes.set(id, r);
        const out = `${g.source}|${g.sourceHandle}`;
        const into = `${g.target}|${g.targetHandle}`;
        const span = (a: number, b: number) => ({ lo: Math.min(a, b), hi: Math.max(a, b) });
        if (r.adjacent) {
            add(`h${Math.round(r.mid)}`, { id, field: 'mid', group: out, ...span(g.sx, g.tx) });
        } else if (r.straight === 'source') {
            add(`h${Math.round(r.above)}`, { id, field: 'above', group: into, ...span(g.sx, g.tx) });
        } else if (r.straight === 'target') {
            add(`h${Math.round(r.below)}`, { id, field: 'below', group: out, ...span(g.sx, g.tx) });
        } else {
            add(`h${Math.round(r.below)}`, { id, field: 'below', group: out, ...span(g.sx, r.lane) });
            add(`v${Math.round(r.lane)}`, { id, field: 'lane', group: out, ...span(r.below, r.above) });
            add(`h${Math.round(r.above)}`, { id, field: 'above', group: into, ...span(r.lane, g.tx) });
        }
    }
    for (const [channel, parts] of channels) {
        // one interval per group, then greedy: first track that is free there
        const groups = new Map<string, { lo: number; hi: number; parts: Part[] }>();
        for (const p of parts) {
            const g = groups.get(p.group);
            if (g) {
                g.lo = Math.min(g.lo, p.lo);
                g.hi = Math.max(g.hi, p.hi);
                g.parts.push(p);
            } else {
                groups.set(p.group, { lo: p.lo, hi: p.hi, parts: [p] });
            }
        }
        const sorted = [...groups.entries()].sort((a, b) => a[1].lo - b[1].lo || a[1].hi - b[1].hi || (a[0] < b[0] ? -1 : 1));
        const trackEnds: number[] = [];
        const assigned: [Part[], number][] = [];
        for (const [, g] of sorted) {
            let track = trackEnds.findIndex((end) => end + TRACK < g.lo);
            if (track < 0) {
                track = trackEnds.length;
                trackEnds.push(g.hi);
            } else {
                trackEnds[track] = g.hi;
            }
            assigned.push([g.parts, track]);
        }
        const n = trackEnds.length;
        if (n < 2) {
            continue;
        }
        const spread = channel.startsWith('v') ? LANE_SPREAD : ROW_SPREAD;
        const step = Math.min(TRACK, (2 * spread) / (n - 1));
        for (const [list, track] of assigned) {
            const offset = (track - (n - 1) / 2) * step;
            for (const p of list) {
                const r = routes.get(p.id)!;
                r[p.field] += offset;
            }
        }
    }
    return routes;
}

function beltPoints(route: BeltRoute, sx: number, sy: number, tx: number, ty: number): [number, number][] {
    if (route.adjacent) {
        return Math.abs(tx - sx) < 1 ? [[sx, sy], [tx, ty]] : [[sx, sy], [sx, route.mid], [tx, route.mid], [tx, ty]];
    }
    const { below, lane, above } = route;
    if (route.straight !== 'none') {
        const y = route.straight === 'source' ? above : below;
        return Math.abs(tx - sx) < 1 ? [[sx, sy], [tx, ty]] : [[sx, sy], [sx, y], [tx, y], [tx, ty]];
    }
    return [[sx, sy], [sx, below], [lane, below], [lane, above], [tx, above], [tx, ty]];
}

// svg path through the points, belts with hard 90 degree corners, pipes with round ones
function beltPath(points: [number, number][], radius: number): string {
    let d = `M ${points[0][0]} ${points[0][1]}`;
    for (let i = 1; i < points.length; i++) {
        const [x, y] = points[i];
        if (radius > 0 && i < points.length - 1) {
            const [px, py] = points[i - 1];
            const [nx, ny] = points[i + 1];
            const r = Math.min(radius, Math.hypot(x - px, y - py) / 2, Math.hypot(nx - x, ny - y) / 2);
            const inX = x - Math.sign(x - px) * r, inY = y - Math.sign(y - py) * r;
            const outX = x + Math.sign(nx - x) * r, outY = y + Math.sign(ny - y) * r;
            d += ` L ${inX} ${inY} Q ${x} ${y} ${outX} ${outY}`;
        } else {
            d += ` L ${x} ${y}`;
        }
    }
    return d;
}

function BeltEdge(props: EdgeProps<BeltFlowEdge>) {
    const { id, source, target, sourceHandleId, targetHandleId, sourceX, sourceY, targetX, targetY, data, selected } = props;
    // feed belts start above the box: first down past the head of the factory, then into the lanes
    const drop = data?.port === 'feed' ? HEADER : ROW_GAP;
    const lanes = useContext(BeltLanesContext);
    const report = lanes?.report;
    useLayoutEffect(() => {
        report?.(id, { sx: sourceX, sy: sourceY, tx: targetX, ty: targetY, source, target,
            sourceHandle: sourceHandleId ?? '', targetHandle: targetHandleId ?? '', drop });
    }, [report, id, sourceX, sourceY, targetX, targetY, source, target, sourceHandleId, targetHandleId, drop]);
    useLayoutEffect(() => () => report?.(id, null), [report, id]);
    // until the graph planned the tracks (first frame): middle of the gaps
    const route = lanes?.routes.get(id) ?? baseRoute({ sx: sourceX, sy: sourceY, tx: targetX, ty: targetY, source: '',
        target: '', sourceHandle: '', targetHandle: '', drop }, new Map());
    const path = beltPath(beltPoints(route, sourceX, sourceY, targetX, targetY), data?.fluid ? 12 : 0);
    const kind = `${data?.fluid ? 'pl-pipe' : 'pl-belt'} ${data?.port ? 'pl-port-belt' : ''}`;
    const state = `${selected ? 'pl-selected' : ''} ${data?.problem ? 'pl-problem' : ''}`;
    // pipes in the color of what flows through them (css variable, see .pl-pipe)
    const tint = data?.fluid && data.color ? ({ '--pl-pipe': data.color } as CSSProperties) : undefined;
    return (
        <>
            <path d={path} className={`pl-line-base ${kind} ${state}`} style={tint} />
            <path d={path} className={`pl-line-top ${kind} ${state}`} style={tint} />
            <BaseEdge id={id} path={path} className={`pl-line-flow ${kind} ${state}`} style={tint} interactionWidth={24} />
            <EdgeLabelRenderer>
                {/* label next to the belt, not on top of it (feed / collect belts: the port chip shows the amount) */}
                {!data?.port && (
                    <div className={`pl-edge-label ${state}`}
                         style={{ transform: `translate(12px, -50%) translate(${targetX}px, ${targetY - 30}px)` }}>
                        {data?.label}
                    </div>
                )}
                {data?.hovered && (
                    <div className="pl-transport-tip"
                         style={{ transform: `translate(12px, -100%) translate(${targetX}px, ${targetY - 46}px)` }}>
                        <div className="pl-tip-head">
                            <img src={data.icon} alt="" width={20} height={20} />
                            <span>{data.name}</span>
                            <b>{data.label}</b>
                        </div>
                        <table>
                            <thead>
                                <tr><th>{data.fluid ? 'Pipe' : 'Belt'}</th><th>needed</th><th>load</th></tr>
                            </thead>
                            <tbody>
                                {data.transport.map((t) => (
                                    <tr key={t.name} className={t.best ? 'pl-best' : ''}>
                                        <td>{t.name}</td><td>{t.count}×</td><td>{t.utilization}</td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </div>
                )}
            </EdgeLabelRenderer>
        </>
    );
}

// belt / pipe of the logistics mode: 90 degree corners (pipes round), tier + load next to it (yellow = too small)
function LogisticsBeltEdge(props: EdgeProps<LogisticsFlowEdge>) {
    const { id, sourceX, sourceY, targetX, targetY, sourcePosition, targetPosition, data, selected } = props;
    const zoom = useStore((s) => s.transform[2]);
    const route = useContext(LxRoutesContext).get(id);
    const [path, labelX, labelY] = route
        ? [routePath(route, data?.fluid ? 8 : 0), ...routeLabel(route)] as [string, number, number]
        : getSmoothStepPath({
            sourceX, sourceY, sourcePosition, targetX, targetY, targetPosition, borderRadius: data?.fluid ? 10 : 0, offset: 14,
        });
    const kind = data?.fluid ? 'pl-pipe' : 'pl-belt';
    const state = `${selected ? 'pl-selected' : ''} ${data?.problem ? 'pl-problem' : ''} ${data?.dimmed ? 'pl-dimmed' : ''}`;
    const tint = data?.fluid && data.color ? ({ '--pl-pipe': data.color } as CSSProperties) : undefined;
    // full chip (icon + amount) only on hover / selection / problem; otherwise a small number where the belt arrives
    // (dense balancers stay readable), only when zoomed in enough and the belt is long enough for it
    const length = Math.abs(targetX - sourceX) + Math.abs(targetY - sourceY);
    const showLabel = !!(data?.problem || selected || data?.hovered);
    const showQuiet = !showLabel && !data?.dimmed && zoom >= 0.9 && length >= 90;
    const amount = (data?.label ?? '').replace(/\s*(m³)?\s*\/min$/, '');
    const quietPos = targetPosition === Position.Top ? [targetX, targetY - 18] : targetPosition === Position.Bottom
        ? [targetX, targetY + 18] : targetPosition === Position.Left ? [targetX - 22, targetY] : [targetX + 22, targetY];
    return (
        <>
            <path d={path} className={`pl-line-base pl-lx-line ${kind} ${state}`} style={tint} />
            <path d={path} className={`pl-line-top pl-lx-line ${kind} ${state}`} style={tint} />
            <BaseEdge id={id} path={path} className={`pl-line-flow pl-lx-line ${kind} ${state}`} style={tint} interactionWidth={16} />
            <EdgeLabelRenderer>
                {showQuiet && amount && amount !== '0' && (
                    <div className={`pl-lx-quiet ${state}`}
                         style={{ transform: `translate(-50%, -50%) translate(${quietPos[0]}px, ${quietPos[1]}px)` }}>
                        {amount}
                    </div>
                )}
                {showLabel && (
                    <div className={`pl-edge-label pl-lx-label ${state}`}
                         style={{ transform: `translate(-50%, -50%) translate(${labelX}px, ${labelY}px)` }}>
                        {data?.icon && <img src={data.icon} alt="" width={14} height={14} draggable={false} />} {data?.label}
                    </div>
                )}
                {data?.hovered && (
                    <div className="pl-transport-tip"
                         style={{ transform: `translate(12px, -100%) translate(${labelX}px, ${labelY - 16}px)` }}>
                        <div className="pl-tip-head">
                            {data.icon && <img src={data.icon} alt="" width={20} height={20} />}
                            <span>{data.name}</span>
                            <b>{data.label}</b>
                        </div>
                        <div className="pl-lx-tip">{data.fluid ? 'Pipeline' : 'Conveyor Belt'} {data.tier}: {data.load} used
                            {data.problem && <div className="pl-lx-tip-warn">Too small, everything behind it gets less</div>}
                        </div>
                    </div>
                )}
            </EdgeLabelRenderer>
        </>
    );
}

// link between two factories: a wide dashed logistics line with rounded corners, label in the middle
function LinkEdge(props: EdgeProps<LinkFlowEdge>) {
    const { id, sourceX, sourceY, targetX, targetY, sourcePosition, targetPosition, data, selected } = props;
    const [path, labelX, labelY] = getSmoothStepPath({
        sourceX, sourceY, sourcePosition, targetX, targetY, targetPosition, borderRadius: 24, offset: 30,
    });
    const state = `${selected ? 'pl-selected' : ''} ${data?.problem ? 'pl-problem' : ''}`;
    return (
        <>
            <path d={path} className={`pl-link-base ${state}`} />
            <BaseEdge id={id} path={path} className={`pl-link-line ${state}`} interactionWidth={28} />
            <EdgeLabelRenderer>
                <div className={`pl-edge-label pl-link-label ${state}`}
                     style={{ transform: `translate(-50%, -50%) translate(${labelX}px, ${labelY}px)` }}>
                    {data?.icon && <img src={data.icon} alt="" width={16} height={16} />}
                    {data?.label}
                </div>
            </EdgeLabelRenderer>
        </>
    );
}

const nodeTypes = { factory: FactoryNode, machine: MachineNode, part: PartNode };
const edgeTypes = { belt: BeltEdge, link: LinkEdge, lbelt: LogisticsBeltEdge };

// logistics mode: the routes of all belts (lx-router.ts), edge id -> corners; missing = simple step path
const LxRoutesContext = createContext<Map<string, Point[]>>(new Map());

// A server route (corners from the node in front of the source connector to the node in front of the target) with
// the measured connectors added: only when each connector is right behind its end node, on one line with it
// (connectors are measured, a few px off is snapped); null = the drawing moved (e.g. dragged), route it here
function fitsRoute(route: [number, number][], a: { x: number; y: number; side: Side }, b: { x: number; y: number; side: Side }): Point[] | null {
    if (route.length < 2) {
        return null;
    }
    const pts: Point[] = route.map((p) => [p[0], p[1]] as Point);
    const attach = (end: Point, next: Point | undefined, h: { x: number; y: number; side: Side }): boolean => {
        const vertical = h.side === 'top' || h.side === 'bottom';
        const along = vertical ? Math.abs(h.y - end[1]) : Math.abs(h.x - end[0]);
        const across = vertical ? Math.abs(h.x - end[0]) : Math.abs(h.y - end[1]);
        if (along > 40 || across > 4) {
            return false;
        }
        if (across > 0.5) {
            // move the end (and the corner after it, if that piece runs the same way) onto the connector's line
            const k = vertical ? 0 : 1;
            const old = end[k];
            end[k] = vertical ? h.x : h.y;
            if (next && Math.abs(next[k] - old) < 0.5) {
                next[k] = end[k];
            }
        }
        return true;
    };
    if (!attach(pts[0], pts.length > 2 ? pts[1] : undefined, a) || !attach(pts[pts.length - 1], pts.length > 2 ? pts[pts.length - 2] : undefined, b)) {
        return null;
    }
    return [[a.x, a.y], ...pts, [b.x, b.y]];
}

// ---------- Model -> React Flow ----------

function toNodes(model: Model): FlowNode[] {
    const factories: FactoryFlowNode[] = model.factories.map((f) => ({
        id: `f:${f.index}`,
        type: 'factory',
        position: { x: f.x, y: f.y },
        data: { ...f, empty: !model.machines.some((m) => m.factory === f.index) },
        selected: f.selected,
        dragHandle: '.pl-factory-head',
        zIndex: 0,
        style: { pointerEvents: 'none' }, // only head / foot catch the mouse, the inside lets you pan the grid
    }));
    const machines: MachineFlowNode[] = model.machines.map((m) => ({
        id: `m:${m.factory}:${m.id}`,
        type: 'machine',
        position: { x: m.x, y: m.y },
        data: m,
        selected: m.selected,
        zIndex: 2,
        style: { pointerEvents: 'none' }, // only the visible box catches the mouse, the gap around it belongs to the belts
    }));
    const parts: PartFlowNode[] = (model.parts ?? []).map((p) => ({
        id: `p:${p.factory}:${p.id}`,
        type: 'part',
        position: { x: p.x, y: p.y },
        data: p,
        selected: p.selected,
        zIndex: 3,
        style: { pointerEvents: 'none' },
    }));
    return [...factories, ...machines, ...parts];
}

// logistics mode: the belts that stay bright while the mouse is on a belt / part / machine (everything connected to
// it), null = nothing in focus. A belt in focus also lights up the parts at its ends and their belts, so a line can be
// followed through a balancer.
function focusedBelts(model: Model, hoveredEdge: string | null, hoveredNode: string | null): Set<string> | null {
    const belts = model.edges.filter((e) => e.kind === 'lbelt');
    if (belts.length === 0) {
        return null;
    }
    const nodes = new Set<string>();
    const result = new Set<string>();
    if (hoveredEdge) {
        const e = belts.find((b) => b.id === hoveredEdge);
        if (!e) {
            return null;
        }
        result.add(e.id);
        nodes.add(e.from);
        nodes.add(e.to);
    } else if (hoveredNode && (hoveredNode.startsWith('p:') || hoveredNode.startsWith('m:'))) {
        nodes.add(hoveredNode);
    } else {
        return null;
    }
    belts.filter((b) => nodes.has(b.from) || nodes.has(b.to))
        .filter((b) => !hoveredEdge || b.from.startsWith('p:') && nodes.has(b.from) || b.to.startsWith('p:') && nodes.has(b.to))
        .forEach((b) => result.add(b.id));
    return result;
}

function toEdges(model: Model, hovered: string | null, focus: Set<string> | null): FlowEdge[] {
    const sinks = new Set(model.machines.filter((m) => m.acceptsAnyItem).map((m) => `m:${m.factory}:${m.id}`));
    return model.edges.map((e) => {
        const data = { label: e.label, name: e.name, icon: e.icon, fluid: e.fluid, color: e.color, problem: e.problem,
            hovered: e.id === hovered, transport: e.transport };
        if (e.kind === 'lbelt') {
            const inFocus = focus !== null && focus.has(e.id);
            return { id: e.id, type: 'lbelt' as const, source: e.from, target: e.to, sourceHandle: e.fromHandle,
                targetHandle: e.toHandle, selected: e.selected, zIndex: e.id === hovered || e.selected ? 4 : inFocus ? 3 : 1,
                data: { ...data, tier: e.tier, load: e.load, dimmed: focus !== null && !inFocus } };
        }
        if (e.kind === 'link') {
            return { id: e.id, type: 'link' as const, source: e.from, target: e.to, sourceHandle: FOUT + e.resource,
                targetHandle: FIN + e.resource, selected: e.selected, zIndex: 4, data };
        }
        if (e.kind === 'feed' || e.kind === 'collect') {
            const feed = e.kind === 'feed';
            return { id: e.id, type: 'belt' as const, source: e.from, target: e.to,
                sourceHandle: feed ? FFEED + e.resource : OUT + e.resource,
                targetHandle: feed ? IN + e.resource : FCOLLECT + e.resource,
                selected: e.selected, zIndex: e.id === hovered ? 3 : 1, data: { ...data, port: e.kind } };
        }
        return {
            id: e.id,
            type: 'belt' as const,
            source: e.from,
            target: e.to,
            sourceHandle: OUT + e.resource,
            targetHandle: sinks.has(e.to) ? IN + ANY : IN + e.resource,
            selected: e.selected,
            zIndex: e.id === hovered ? 3 : 1,
            data,
        };
    });
}

// The factory boxes are wrapped around their machines (live while dragging)
function layoutFactories(nodes: FlowNode[]): FlowNode[] {
    const machines = nodes.filter((n): n is MachineFlowNode => n.type === 'machine');
    const parts = nodes.filter((n): n is PartFlowNode => n.type === 'part');
    return nodes.map((n) => {
        if (n.type !== 'factory') {
            return n;
        }
        const inside = machines.filter((m) => m.data.factory === n.data.index);
        const own = parts.filter((p) => p.data.factory === n.data.index);
        if (inside.length === 0 && own.length === 0) {
            return n;
        }
        const minX = Math.min(...inside.map((m) => m.position.x), ...own.map((p) => p.position.x)) - PADDING;
        const minY = Math.min(...inside.map((m) => m.position.y), ...own.map((p) => p.position.y)) - HEADER;
        const maxX = Math.max(...inside.map((m) => m.position.x + (m.data.lx ? m.data.lx.cells * SUB_W : CELL_WIDTH)),
            ...own.map((p) => p.position.x + SUB_W)) + PADDING;
        // logistics: one more sub row below the machines, the belts to the output port need room around its chips
        // (same as CalculatorView.bounds)
        const maxY = Math.max(...inside.map((m) => m.position.y + (m.data.lx ? LX_H : CELL_HEIGHT)),
            ...own.map((p) => p.position.y + SUB_H)) + FOOTER + (n.data.logistics ? SUB_H : 0);
        const width = Math.max(MIN_FACTORY_WIDTH, maxX - minX);
        const height = Math.max(MIN_FACTORY_HEIGHT, maxY - minY);
        if (n.position.x === minX && n.position.y === minY && n.data.width === width && n.data.height === height) {
            return n;
        }
        return { ...n, position: { x: minX, y: minY }, data: { ...n.data, width, height } };
    });
}

// ---------- Machine palette (left edge) ----------

function Palette({ palette, onNewFactory }: { palette: PaletteEntry[]; onNewFactory: () => void }) {
    const [closed, setClosed] = useState(false);
    const categories = useMemo(() => {
        const map = new Map<string, PaletteEntry[]>();
        palette.forEach((p) => map.set(p.category, [...(map.get(p.category) ?? []), p]));
        return [...map.entries()];
    }, [palette]);

    const dragStart = (event: DragEvent<HTMLDivElement>, type: string) => {
        event.dataTransfer.setData(DRAG_TYPE, type);
        event.dataTransfer.effectAllowed = 'copy';
        // close the drawer so the grid below is free for the drop (after the browser took the drag image)
        setTimeout(() => setClosed(true), 0);
    };

    return (
        <div className={`pl-drawer pl-drawer-left ${closed ? 'pl-force-closed' : ''}`}
             onMouseLeave={() => setClosed(false)}>
            <div className="pl-drawer-content">
                <button className="pl-new-factory" onClick={onNewFactory}>+ New factory</button>
                <div className="pl-palette-hint">Drag a machine into a factory</div>
                {categories.map(([category, entries]) => (
                    <div key={category}>
                        <div className="pl-palette-title">{category}</div>
                        <div className="pl-palette-grid">
                            {entries.map((e) => (
                                <div key={e.type} className="pl-tile" draggable
                                     onDragStart={(ev) => dragStart(ev, e.type)}
                                     onDragEnd={() => setClosed(false)}
                                     title={e.name}>
                                    {e.type.startsWith('PART:') ? <span className="pl-palette-part"><PartIcon type={e.type.substring(5)} size={30} /></span>
                                        : <MachineIcon type={e.type} size={40} />}
                                    <span>{e.name}</span>
                                </div>
                            ))}
                        </div>
                    </div>
                ))}
            </div>
            <div className="pl-drawer-tab"><span>Build</span></div>
        </div>
    );
}

// ---------- Graph ----------

// light / dark like the page (the top bar sets the class pl-light on <html>)
function useColorMode(): 'light' | 'dark' {
    const read = () => (document.documentElement.classList.contains('pl-light') ? 'light' : 'dark');
    const [mode, setMode] = useState<'light' | 'dark'>(read);
    useEffect(() => {
        const observer = new MutationObserver(() => setMode(read()));
        observer.observe(document.documentElement, { attributes: true, attributeFilter: ['class'] });
        return () => observer.disconnect();
    }, []);
    return mode;
}

function Graph({ model, events }: { model: Model; events: Events }) {
    const colorMode = useColorMode();
    const flow = useReactFlow();
    const wrapper = useRef<HTMLDivElement>(null);
    const [nodes, setNodes] = useState<FlowNode[]>([]);
    const nodesRef = useRef<FlowNode[]>([]);
    const modelRef = useRef(model);
    modelRef.current = model;
    const [dragging, setDragging] = useState<Dragging>(null);
    nodesRef.current = nodes;

    // The server model is the truth, local state only keeps positions while dragging. A model that comes in during a
    // drag (Plan together: somebody else changed something) waits until the drag ends, otherwise the dragged machine
    // would jump back; the drop sends the move and the answer brings the newest model anyway
    const nodeDrag = useRef(false);
    useEffect(() => {
        if (!nodeDrag.current) {
            setNodes(toNodes(model));
        }
    }, [model]);
    // the server asks to show everything (e.g. after loading the example world)
    useEffect(() => {
        const fit = () => flow.fitView({ padding: 0.08, duration: 400 });
        window.addEventListener('pl-fit-view', fit);
        return () => window.removeEventListener('pl-fit-view', fit);
    }, [flow]);
    const [hoveredEdge, setHoveredEdge] = useState<string | null>(null);
    const [hoveredNode, setHoveredNode] = useState<string | null>(null);
    const focus = useMemo(() => focusedBelts(model, hoveredEdge, hoveredNode), [model, hoveredEdge, hoveredNode]);
    const edges = useMemo(() => toEdges(model, hoveredEdge, focus), [model, hoveredEdge, focus]);
    const images = useMemo(() => new Set(model.images), [model.images]);

    const fluids = useMemo(() => new Set(model.fluids), [model.fluids]);

    // floating names of the others: every mark is shown once for 4 seconds (the server repeats recent marks in
    // every model, the key keeps them from starting again)
    const [marks, setMarks] = useState<Map<string, Mark>>(new Map());
    const seenMarks = useRef(new Set<string>());
    useEffect(() => {
        const fresh = (model.marks ?? []).filter((m) => !seenMarks.current.has(m.key));
        if (fresh.length === 0) {
            return;
        }
        fresh.forEach((m) => seenMarks.current.add(m.key));
        setMarks((old) => {
            const next = new Map(old);
            fresh.forEach((m) => next.set(m.id, m));
            return next;
        });
        // not cleared when the next model comes (the server sends recent marks again), only when the graph goes
        setTimeout(() => setMarks((old) => {
            const next = new Map(old);
            fresh.forEach((m) => {
                if (next.get(m.id)?.key === m.key) {
                    next.delete(m.id);
                }
            });
            return next;
        }), MARK_MS);
    }, [model.marks]);
    const machinesById = useMemo(() => new Map(model.machines.map((m) => [`m:${m.factory}:${m.id}`, m])), [model]);

    // belt tracks: every belt reports its ends (layout effect, so the second render happens before the paint)
    const geometries = useRef(new Map<string, BeltGeometry>());
    const [beltVersion, setBeltVersion] = useState(0);
    const reportBelt = useCallback((id: string, g: BeltGeometry | null) => {
        const map = geometries.current;
        const old = map.get(id);
        if (g === null) {
            if (old && map.delete(id)) {
                setBeltVersion((v) => v + 1);
            }
            return;
        }
        if (!old || (Object.keys(g) as (keyof BeltGeometry)[]).some((k) => old[k] !== g[k])) {
            map.set(id, g);
            setBeltVersion((v) => v + 1);
        }
    }, []);
    // logistics belts: routed together around machines / parts (recomputed when nodes move or get measured)
    const nodeLookup = useStore((s) => s.nodeLookup);
    // the input of the router (rebuilt when nodes move / get measured); the routing itself runs in an effect, once
    // the layout stopped changing for a moment (a big factory is measured node by node: routing after every single
    // measurement froze the tab, e.g. an AI Expansion Server chain)
    const routeInput = useMemo(() => {
        const belts = model.edges.filter((e) => e.kind === 'lbelt');
        // while something is dragged the simple paths are used (no routing on every frame), on drop it is routed again
        if (belts.length === 0 || (nodeDrag.current && belts.length > 60)) {
            return null;
        }
        // measured positions carry sub pixel noise (measured at whatever zoom the node had then): snapped to 2.5 px
        // (every connector / part position is a multiple of it), otherwise the same factory was routed differently
        // from one page load to the next
        const snap = (v: number) => Math.round(v / 2.5) * 2.5;
        const obstacles = new Map<string, Rect[]>();
        const add = (group: string, r: Rect) => obstacles.set(group, [...(obstacles.get(group) ?? []),
            { x: snap(r.x), y: snap(r.y), w: snap(r.w), h: snap(r.h) }]);
        for (const n of nodeLookup.values()) {
            const abs = n.internals.positionAbsolute;
            const w = n.measured?.width ?? 0, h = n.measured?.height ?? 0;
            const group = n.id.split(':')[1];
            if (n.id.startsWith('p:')) {
                add(group, { x: abs.x + w / 2 - 20, y: abs.y + h / 2 - 20, w: 40, h: 40 });
            } else if (n.id.startsWith('m:') && (n.data as MachineData)?.lx) {
                add(group, { x: abs.x + LX_MARGIN, y: abs.y, w: w - 2 * LX_MARGIN, h });
            }
        }
        const point = (nodeId: string, handleId: string | null | undefined, source: boolean) => {
            const n = nodeLookup.get(nodeId);
            const bounds = n?.internals.handleBounds?.[source ? 'source' : 'target'];
            const hb = bounds?.find((b) => b.id === handleId);
            if (!n || !hb) {
                return null;
            }
            const abs = n.internals.positionAbsolute;
            return { x: snap(abs.x + hb.x + hb.width / 2), y: snap(abs.y + hb.y + hb.height / 2), side: hb.position as Side };
        };
        const requests: RouteRequest[] = [];
        // routes from the server (the same router turned the splitters / mergers): taken as they are when they still
        // start / end in front of the connectors as drawn now (while a part is dragged they do not: routed here)
        const fixed: [string, string, Point[]][] = [];
        for (const e of belts) {
            const a = point(e.from, e.fromHandle, true);
            const b = point(e.to, e.toHandle, false);
            if (!a || !b) {
                continue;
            }
            const group = e.from.split(':')[1];
            const route = e.route ? fitsRoute(e.route, a, b) : null;
            if (route) {
                fixed.push([e.id, group, route]);
            } else {
                requests.push({ id: e.id, group, sx: a.x, sy: a.y, sSide: a.side, tx: b.x, ty: b.y, tSide: b.side });
            }
        }
        const key = requests.map((r) => `${r.id}:${Math.round(r.sx)},${Math.round(r.sy)},${Math.round(r.tx)},${Math.round(r.ty)}`).join('|')
            + '#' + fixed.map(([id, , pts]) => id + ':' + pts.map((p) => p.join(',')).join(' ')).join('|')
            + '#' + [...obstacles.values()].flat().map((o) => `${Math.round(o.x)},${Math.round(o.y)},${Math.round(o.w)},${Math.round(o.h)}`).join('|');
        return { requests, obstacles, fixed, key, big: belts.length > 60 };
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [model, nodes, nodeLookup]);
    const [lxRoutes, setLxRoutes] = useState<Map<string, Point[]>>(() => new Map());
    const routedKey = useRef('');
    useEffect(() => {
        if (!routeInput) {
            if (routedKey.current !== '') {
                routedKey.current = '';
                setLxRoutes(new Map());
            }
            return;
        }
        if (routeInput.key === routedKey.current) {
            return;  // same geometry (e.g. only a hover changed the nodes)
        }
        const timer = setTimeout(() => {
            routedKey.current = routeInput.key;
            const publish = (routes: Map<string, Point[]>, stats: RouteStats) => {
                (window as unknown as { plRouteStats?: object }).plRouteStats = stats;
                setLxRoutes(routes);
            };
            const worker = getRouterWorker();
            if (!worker) {
                const routes = routeBelts(routeInput.requests, routeInput.obstacles, routeInput.fixed);
                publish(routes, lastRouteStats());
                return;
            }
            // only the answer to the newest job counts (the factory may have changed while it was routed)
            const id = ++routeJob;
            worker.onmessage = (e: MessageEvent<{ id: number; routes: [string, Point[]][]; stats: RouteStats }>) => {
                if (e.data.id === routeJob) {
                    publish(new Map(e.data.routes), e.data.stats);
                }
            };
            worker.onerror = () => {
                // the worker could not start (e.g. blocked): route here from now on
                routerWorker = null;
                if (id === routeJob) {
                    publish(routeBelts(routeInput.requests, routeInput.obstacles, routeInput.fixed), lastRouteStats());
                }
            };
            worker.postMessage({ id, requests: routeInput.requests, obstacles: [...routeInput.obstacles], fixed: routeInput.fixed });
        }, routeInput.big ? 150 : 0);
        return () => clearTimeout(timer);
    }, [routeInput]);

    const beltLanes = useMemo<BeltLanes>(() => {
        const positions = new Map(nodes.map((n) => [n.id, n.position]));
        return { report: reportBelt, routes: planBelts(geometries.current, positions) };
    }, [nodes, beltVersion, reportBelt]); // eslint-disable-line react-hooks/exhaustive-deps

    const onNodesChange = useCallback((changes: NodeChange<FlowNode>[]) => {
        setNodes((current) => {
            // removal and selection are decided by the server
            // snap cell by cell: machines to a grid cell, factory boxes so that their inside starts on a cell
            const allowed = changes.filter((c) => c.type !== 'remove' && c.type !== 'select').map((c) => {
                if (c.type !== 'position' || !c.position) {
                    return c;
                }
                const factory = c.id.startsWith('f:');
                const lxMachine = c.id.startsWith('m:') && (current.find((n) => n.id === c.id)?.data as MachineData | undefined)?.lx;
                if (c.id.startsWith('p:') || lxMachine) {
                    // splitters / mergers and the machines of the logistics mode snap to the sub cells
                    return { ...c, position: { x: Math.round(c.position.x / SUB_W) * SUB_W, y: Math.round(c.position.y / SUB_H) * SUB_H } };
                }
                const dx = factory ? PADDING : 0;
                const dy = factory ? HEADER : 0;
                return {
                    ...c,
                    position: {
                        x: Math.round((c.position.x + dx) / CELL_WIDTH) * CELL_WIDTH - dx,
                        y: Math.round((c.position.y + dy) / CELL_HEIGHT) * CELL_HEIGHT - dy,
                    },
                };
            });
            let next = applyNodeChanges(allowed, current);
            // dragging a factory box moves its machines along
            for (const change of allowed) {
                if (change.type !== 'position' || !change.position || !change.id.startsWith('f:')) {
                    continue;
                }
                const before = current.find((n) => n.id === change.id);
                if (!before || before.type !== 'factory') {
                    continue;
                }
                const dx = change.position.x - before.position.x;
                const dy = change.position.y - before.position.y;
                const index = before.data.index;
                next = next.map((n) => (n.type === 'machine' || n.type === 'part') && n.data.factory === index
                    ? { ...n, position: { x: n.position.x + dx, y: n.position.y + dy } } : n);
            }
            return layoutFactories(next);
        });
    }, []);

    const onNodeDragStart = useCallback(() => {
        nodeDrag.current = true;
    }, []);

    const onNodeDragStop = useCallback((_: unknown, __: unknown, dragged: FlowNode[]) => {
        nodeDrag.current = false;
        const current = nodesRef.current;
        const moved = new Map<string, Position2>();
        for (const d of dragged) {
            const node = current.find((n) => n.id === d.id) ?? d;
            moved.set(node.id, { id: node.id, x: node.position.x, y: node.position.y });
            if (node.type === 'factory') {
                current.filter((n) => (n.type === 'machine' || n.type === 'part') && n.data.factory === node.data.index)
                    .forEach((m) => moved.set(m.id, { id: m.id, x: m.position.x, y: m.position.y }));
            }
        }
        events.onMove({ nodes: [...moved.values()] });
    }, [events]);

    // ---------- Rectangle: Ctrl + drag on empty space ----------
    // Done here, not with React Flow's own box selection: only the visible machine box counts (not the empty edge of
    // its cell) and the selection stays with the server. The Ctrl mouse down is taken before React Flow sees it (no
    // panning), machines are marked live while drawing, at the end they go to the server like every other selection.
    const [rectangle, setRectangle] = useState<{ x0: number; y0: number; x1: number; y1: number } | null>(null);
    const caught = useCallback((r: { x0: number; y0: number; x1: number; y1: number }) => {
        const a = flow.screenToFlowPosition({ x: r.x0, y: r.y0 });
        const b = flow.screenToFlowPosition({ x: r.x1, y: r.y1 });
        const x0 = Math.min(a.x, b.x), x1 = Math.max(a.x, b.x);
        const y0 = Math.min(a.y, b.y), y1 = Math.max(a.y, b.y);
        return new Set(nodesRef.current.filter((n) => {
            if (n.type !== 'machine') {
                return false;
            }
            // the visible box: inside the cell (simple mode) / the node itself (logistics mode, sub grid)
            const lx = (n.data as MachineData).lx;
            const bx = n.position.x + (lx ? LX_MARGIN : BOX_X), by = n.position.y + (lx ? 0 : BOX_Y);
            const bw = lx ? lx.cells * SUB_W - 2 * LX_MARGIN : BOX_WIDTH, bh = lx ? LX_H : BOX_HEIGHT;
            return bx < x1 && x0 < bx + bw && by < y1 && y0 < by + bh;
        }).map((n) => n.id));
    }, [flow]);
    const markCaught = useCallback((ids: Set<string>) => {
        setNodes((current) => current.map((n) => n.type === 'machine' && n.selected !== ids.has(n.id)
            ? { ...n, selected: ids.has(n.id) } : n));
    }, []);
    const startRectangle = useCallback((e: ReactPointerEvent<HTMLDivElement>) => {
        const target = e.target as HTMLElement;
        const onSomething = target.closest('.pl-machine, .react-flow__edge, .react-flow__handle, .pl-factory-head, '
            + '.pl-factory-foot, .pl-factory-ports, .react-flow__controls, .pl-edge-label, .pl-drawer, .pl-start');
        if (!(e.ctrlKey || e.metaKey) || e.button !== 0 || onSomething) {
            return;  // Ctrl + click on a machine adds it (onNodeClick), everything else as usual
        }
        e.stopPropagation();
        e.preventDefault();
        const r = { x0: e.clientX, y0: e.clientY, x1: e.clientX, y1: e.clientY };
        setRectangle(r);
        markCaught(new Set());
        const move = (ev: PointerEvent) => {
            r.x1 = ev.clientX;
            r.y1 = ev.clientY;
            setRectangle({ ...r });
            markCaught(caught(r));
        };
        const up = () => {
            window.removeEventListener('pointermove', move);
            window.removeEventListener('pointerup', up);
            setRectangle(null);
            // the click that follows the release would clear the selection (pane) or select one machine: swallow it
            const swallow = (ev: MouseEvent) => ev.stopPropagation();
            window.addEventListener('click', swallow, { capture: true, once: true });
            setTimeout(() => window.removeEventListener('click', swallow, { capture: true }), 0);
            const ids = [...caught(r)];
            if (ids.length > 0) {
                events.onSelectMany({ ids });
            } else {
                setNodes(toNodes(modelRef.current));  // nothing caught: back to what the server says
            }
        };
        window.addEventListener('pointermove', move);
        window.addEventListener('pointerup', up);
    }, [caught, markCaught, events]);

    // out:RES -> in:RES, or one side is a free port (sink / machine without recipe) that accepts the resource
    const partsById = useMemo(() => new Map((model.parts ?? []).map((p) => [`p:${p.factory}:${p.id}`, p])), [model]);
    const isValidConnection = useCallback((c: Connection | Edge) => {
        const source = c.sourceHandle ?? '';
        const target = c.targetHandle ?? '';
        // logistics mode: connector -> connector inside one factory, the server checks the details
        if (isLxSource(source) || isLxTarget(target) || source.startsWith(LOUT) || target.startsWith(LIN)) {
            if (!isLxSource(source) || !isLxTarget(target) || c.source.split(':')[1] !== c.target.split(':')[1]) {
                return false;
            }
            if (source.startsWith(FFEED) && target.startsWith(FCOLLECT)) {
                return false;
            }
            if (c.source === c.target && !source.startsWith(FFEED)) {
                return false;
            }
            // what each side carries (null = not known yet: a part without belts, a free port chip)
            const carried = (node: string, handle: string): string | null => {
                if (handle.startsWith(LOUT) || handle.startsWith(LIN)) {
                    const r = handle.split(':')[1];
                    return r === ANY ? null : r;
                }
                if (handle.startsWith(FFEED) || handle.startsWith(FCOLLECT)) {
                    const r = handle.substring(handle.indexOf(':') + 1);
                    return r === ANY ? null : r;
                }
                return partsById.get(node)?.resource ?? null;
            };
            const a = carried(c.source, source);
            const b = carried(c.target, target);
            if (a && b && a !== b) {
                return false;
            }
            const r = a ?? b;
            if (r && target.startsWith(LIN) && target.split(':')[1] === ANY && fluids.has(r)
                && model.machines.some((m) => m.acceptsAnyItem && `m:${m.factory}:${m.id}` === c.target)) {
                return false;  // AWESOME Sink: items only (a free connector of a machine without recipe takes fluids too)
            }
            // two parts without resource yet: items and fluids still do not meet
            const pa = partsById.get(c.source);
            const pb = partsById.get(c.target);
            if (pa && pb && pa.fluid !== pb.fluid) {
                return false;
            }
            for (const [node] of [[c.source, source], [c.target, target]]) {
                const part = partsById.get(node);
                if (part && r && part.fluid !== fluids.has(r)) {
                    return false;
                }
            }
            return true;
        }
        // factory "has left" -> another factory "needs", same resource
        if (source.startsWith(FOUT) || target.startsWith(FIN)) {
            return c.source !== c.target && source.startsWith(FOUT) && target.startsWith(FIN)
                && source.substring(FOUT.length) === target.substring(FIN.length);
        }
        if (c.source === c.target || !source.startsWith(OUT) || !target.startsWith(IN)) {
            return false;
        }
        if (c.source.split(':')[1] !== c.target.split(':')[1]) {
            return false; // only inside one factory
        }
        const out = source.substring(OUT.length);
        const wanted = target.substring(IN.length);
        if (out !== ANY && wanted !== ANY) {
            return out === wanted;
        }
        if (out !== ANY) {
            const to = machinesById.get(c.target);
            return to ? (to.acceptsAnyItem ? !fluids.has(out) : (to.openInputs ?? []).includes(out)) : false;
        }
        if (wanted !== ANY) {
            return (machinesById.get(c.source)?.openOutputs ?? []).includes(wanted);
        }
        return false;
    }, [machinesById, fluids]);

    const handleConnect = useCallback((c: Connection) => {
        const sourceHandle = c.sourceHandle ?? '';
        if (isLxSource(sourceHandle) && isLxTarget(c.targetHandle ?? '')) {
            events.onBelt({ from: c.source, fromHandle: sourceHandle, to: c.target, toHandle: c.targetHandle ?? '' });
            return;
        }
        if (sourceHandle.startsWith(FOUT)) {
            events.onConnect({ from: c.source, to: c.target, resource: sourceHandle.substring(FOUT.length) });
            return;
        }
        const out = (c.sourceHandle ?? '').substring(OUT.length);
        const wanted = (c.targetHandle ?? '').substring(IN.length);
        const resource = out !== ANY ? out : wanted;
        if (resource && resource !== ANY) {
            events.onConnect({ from: c.source, to: c.target, resource });
        }
    }, [events]);

    const handleConnectStart = useCallback((_: unknown, params: OnConnectStartParams) => {
        const handle = params.handleId ?? '';
        if (!params.nodeId || !params.handleType) {
            return;
        }
        if (isLxSource(handle) || isLxTarget(handle)) {
            return;  // logistics connectors: no highlighting of the simple ports
        }
        if (handle.startsWith(FOUT) || handle.startsWith(FIN)) {
            const linked = handle.substring(handle.indexOf(':') + 1);
            setDragging({ resources: new Set([linked]), items: !fluids.has(linked), from: params.handleType,
                nodeId: params.nodeId, link: true });
            return;
        }
        const resource = handle.startsWith(OUT) ? handle.substring(OUT.length) : handle.substring(IN.length);
        let resources: string[] = [];
        if (resource !== ANY) {
            resources = [resource];
        } else {
            const machine = machinesById.get(params.nodeId);
            resources = (params.handleType === 'source' ? machine?.openOutputs : machine?.openInputs) ?? [];
        }
        if (resources.length > 0) {
            setDragging({ resources: new Set(resources), items: resources.some((r) => !fluids.has(r)),
                from: params.handleType, nodeId: params.nodeId, link: false });
        }
    }, [machinesById, fluids]);

    // Delete / Backspace removes what is selected. Listens on the whole page: a hovered belt is drawn in another layer,
    // so clicking it and moving the mouse away loses the keyboard focus (it was on the belt). Not while typing.
    useEffect(() => {
        const onKey = (event: globalThis.KeyboardEvent) => {
            const target = event.composedPath()[0] as HTMLElement | undefined;
            const typing = target && (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.isContentEditable);
            if (typing || document.querySelector('vaadin-dialog-overlay[opened], vaadin-dialog[opened]')) {
                return;  // text fields have their own undo
            }
            const key = event.key.toLowerCase();
            if ((event.ctrlKey || event.metaKey) && (key === 'z' || key === 'y')) {
                event.preventDefault();
                events.onHistory({ action: key === 'y' || event.shiftKey ? 'redo' : 'undo' });
                return;
            }
            // Ctrl+D (the browser would add a bookmark): duplicate the selected machines
            if ((event.ctrlKey || event.metaKey) && key === 'd') {
                event.preventDefault();
                if (model.machines.some((m) => m.selected)) {
                    events.onDuplicate({});
                }
                return;
            }
            if (event.key === 'Escape') {
                events.onSelect({ id: '', add: false });
                return;
            }
            if (event.key !== 'Delete' && event.key !== 'Backspace') {
                return;
            }
            const ids = [
                ...model.factories.filter((f) => f.selected).map((f) => `f:${f.index}`),
                ...model.machines.filter((m) => m.selected).map((m) => `m:${m.factory}:${m.id}`),
                ...(model.parts ?? []).filter((p) => p.selected).map((p) => `p:${p.factory}:${p.id}`),
                ...model.edges.filter((e) => e.selected).map((e) => e.id),
            ];
            if (ids.length > 0) {
                event.preventDefault();
                events.onDelete({ ids });
            }
        };
        window.addEventListener('keydown', onKey);
        return () => window.removeEventListener('keydown', onKey);
    }, [model, events]);

    // ---------- Drop from the palette ----------

    const handleDragOver = useCallback((event: DragEvent<HTMLDivElement>) => {
        if (event.dataTransfer.types.includes(DRAG_TYPE)) {
            event.preventDefault();
            event.dataTransfer.dropEffect = 'copy';
        }
    }, []);

    const handleDrop = useCallback((event: DragEvent<HTMLDivElement>) => {
        const type = event.dataTransfer.getData(DRAG_TYPE);
        if (!type) {
            return;
        }
        event.preventDefault();
        const p = flow.screenToFlowPosition({ x: event.clientX, y: event.clientY });
        const box = nodesRef.current.filter((n): n is FactoryFlowNode => n.type === 'factory')
            .reverse()
            .find((f) => p.x >= f.position.x && p.x <= f.position.x + f.data.width
                && p.y >= f.position.y && p.y <= f.position.y + f.data.height);
        events.onDrop({ type, factory: box ? box.data.index : -1, x: p.x, y: p.y });
    }, [flow, events]);

    const newFactory = useCallback(() => {
        const rect = wrapper.current?.getBoundingClientRect();
        const p = rect
            ? flow.screenToFlowPosition({ x: rect.left + rect.width / 2, y: rect.top + rect.height / 2 })
            : { x: 0, y: 0 };
        events.onNewFactory(p);
    }, [flow, events]);

    return (
        <ImagesContext.Provider value={images}>
        <MarksContext.Provider value={marks}>
        <DraggingContext.Provider value={dragging}>
        <BeltLanesContext.Provider value={beltLanes}>
        <LxRoutesContext.Provider value={lxRoutes}>
            <div className={`pl-graph ${dragging ? 'pl-connecting' : ''}`} ref={wrapper} tabIndex={0}
                 onMouseDown={(e) => (e.currentTarget as HTMLDivElement).focus()}
                 onPointerDownCapture={startRectangle}
                 onDragOver={handleDragOver} onDrop={handleDrop}>
                <ReactFlow
                    nodes={nodes}
                    edges={edges}
                    nodeTypes={nodeTypes}
                    edgeTypes={edgeTypes}
                    colorMode={colorMode}
                    defaultViewport={{ x: 300, y: 120, zoom: 1 }}
                    minZoom={0.2}
                    maxZoom={2}
                    deleteKeyCode={null}
                    elevateNodesOnSelect={false}
                    elevateEdgesOnSelect={false}
                    onNodesChange={onNodesChange}
                    onNodeDragStart={onNodeDragStart}
                    onNodeDragStop={onNodeDragStop}
                    onNodeClick={(e, n) => events.onSelect({ id: n.id, add: e.ctrlKey || e.metaKey })}
                    onEdgeClick={(_, e) => events.onSelect({ id: e.id, add: false })}
                    onPaneClick={(e) => {
                        // the inside of a factory box lets the grid through (panning): a click on its empty space
                        // still selects the factory (user 2026-12-03, not only its header)
                        const p = flow.screenToFlowPosition({ x: e.clientX, y: e.clientY });
                        const box = nodes.find((n) => n.type === 'factory' && p.x >= n.position.x && p.y >= n.position.y
                            && p.x <= n.position.x + (n.data as FactoryData).width && p.y <= n.position.y + (n.data as FactoryData).height);
                        events.onSelect({ id: box ? box.id : '', add: false });
                    }}
                    selectionKeyCode={null}
                    multiSelectionKeyCode={null}
                    onEdgeMouseEnter={(_, e) => setHoveredEdge(e.id)}
                    onEdgeMouseLeave={() => setHoveredEdge(null)}
                    onNodeMouseEnter={(_, n) => setHoveredNode(n.id)}
                    onNodeMouseLeave={() => setHoveredNode(null)}
                    isValidConnection={isValidConnection}
                    onConnect={handleConnect}
                    onConnectStart={handleConnectStart}
                    onConnectEnd={() => setDragging(null)}
                    connectionRadius={30}
                    proOptions={{ hideAttribution: true }}
                >
                    <Background variant={BackgroundVariant.Lines} gap={[CELL_WIDTH, CELL_HEIGHT]} />
                    <Controls showInteractive={false} position="bottom-left" />
                </ReactFlow>
                {rectangle && (
                    <div className="pl-select-rect" style={{
                        left: Math.min(rectangle.x0, rectangle.x1) - (wrapper.current?.getBoundingClientRect().left ?? 0),
                        top: Math.min(rectangle.y0, rectangle.y1) - (wrapper.current?.getBoundingClientRect().top ?? 0),
                        width: Math.abs(rectangle.x1 - rectangle.x0),
                        height: Math.abs(rectangle.y1 - rectangle.y0),
                    }} />
                )}
                {model.factories.length === 0 && (
                    <div className="pl-start">
                        <div className="pl-start-title">Start with a factory</div>
                        <div>A factory is a box you give a name. Then drag machines from the left edge into it
                            and connect them from top (miners) to bottom (products).</div>
                        <button className="pl-new-factory" onClick={newFactory}>+ New factory</button>
                    </div>
                )}
            </div>
            <Palette palette={model.palette} onNewFactory={newFactory} />
        </LxRoutesContext.Provider>
        </BeltLanesContext.Provider>
        </DraggingContext.Provider>
        </MarksContext.Provider>
        </ImagesContext.Provider>
    );
}

// ---------- Web component ----------

class FactoryGraphElement extends ReactAdapterElement {
    protected override render(hooks: RenderHooks) {
        const [model] = hooks.useState<Model>('model');
        const events: Events = {
            onMove: hooks.useCustomEvent('graph-move'),
            onSelectMany: hooks.useCustomEvent('graph-select-many'),
            onDuplicate: hooks.useCustomEvent('graph-duplicate'),
            onConnect: hooks.useCustomEvent('graph-connect'),
            onBelt: hooks.useCustomEvent('graph-belt'),
            onSelect: hooks.useCustomEvent('graph-select'),
            onDelete: hooks.useCustomEvent('graph-delete'),
            onHistory: hooks.useCustomEvent('graph-history'),
            onDrop: hooks.useCustomEvent('graph-drop'),
            onNewFactory: hooks.useCustomEvent('graph-new-factory'),
        };
        const stable = useMemo(() => events, Object.values(events)); // eslint-disable-line react-hooks/exhaustive-deps
        if (!model) {
            return null;
        }
        return (
            <ReactFlowProvider>
                <Graph model={model} events={stable} />
            </ReactFlowProvider>
        );
    }
}

customElements.define('factory-graph', FactoryGraphElement);
