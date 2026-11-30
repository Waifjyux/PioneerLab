// Belt routing of the logistics mode: all belts of a factory are routed together on a fine orthogonal grid (A*).
// - belts leave / enter a connector straight (a short stub in the direction of the handle),
// - they go around machines and splitters / mergers (with a margin),
// - few bends, and a lane already used by another belt is expensive, so belts run side by side instead of on top of
//   each other; crossing another belt costs a little.
// Short belts are routed first (they get the straight lines). Too big factories / time budget used up: the belts
// that are left get no route (the edge falls back to the simple step path).

export type Side = 'top' | 'bottom' | 'left' | 'right';
export type RouteRequest = { id: string; group: string; sx: number; sy: number; sSide: Side; tx: number; ty: number; tSide: Side };
export type Rect = { x: number; y: number; w: number; h: number };
export type Point = [number, number];

const G = 13;            // grid step (a fifth of a connector column, 65 px)
const STUB = 16;         // straight piece out of / into a connector
const MARGIN = 8;        // distance to machines / parts
const BEND = G * 3;      // cost of a corner
const SHARED = G * 8;    // cost per step on a lane another belt already uses
const CROSS = G * 1.5;   // cost of crossing another belt
const MAX_NODES = 90_000;
const MAX_MS = 250;

const DIRS: Point[] = [[1, 0], [0, 1], [-1, 0], [0, -1]];  // right, down, left, up

function out(side: Side): Point {
    return side === 'top' ? [0, -1] : side === 'bottom' ? [0, 1] : side === 'left' ? [-1, 0] : [1, 0];
}

export function routeBelts(requests: RouteRequest[], obstacles: Map<string, Rect[]>): Map<string, Point[]> {
    const routes = new Map<string, Point[]>();
    const start = performance.now();
    const groups = new Map<string, RouteRequest[]>();
    requests.forEach((r) => groups.set(r.group, [...(groups.get(r.group) ?? []), r]));
    for (const [group, list] of groups) {
        if (performance.now() - start > MAX_MS) {
            break;
        }
        routeGroup(list, obstacles.get(group) ?? [], routes, start);
    }
    return routes;
}

function routeGroup(list: RouteRequest[], rects: Rect[], routes: Map<string, Point[]>, started: number) {
    const blocked = rects.map((r) => ({ x1: r.x - MARGIN, y1: r.y - MARGIN, x2: r.x + r.w + MARGIN, y2: r.y + r.h + MARGIN }));
    const stubs = list.map((r) => {
        const a = out(r.sSide);
        const b = out(r.tSide);
        return { r, s1: [r.sx + a[0] * STUB, r.sy + a[1] * STUB] as Point, t1: [r.tx + b[0] * STUB, r.ty + b[1] * STUB] as Point };
    });
    // grid lines: a lattice over the area + the exact lines of every stub (so belts line up with the connectors)
    let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity;
    const grow = (x: number, y: number) => {
        minX = Math.min(minX, x); minY = Math.min(minY, y); maxX = Math.max(maxX, x); maxY = Math.max(maxY, y);
    };
    stubs.forEach((s) => { grow(s.s1[0], s.s1[1]); grow(s.t1[0], s.t1[1]); });
    blocked.forEach((b) => { grow(b.x1, b.y1); grow(b.x2, b.y2); });
    minX -= 3 * G; minY -= 3 * G; maxX += 3 * G; maxY += 3 * G;
    const exactX = stubs.flatMap((s) => [s.s1[0], s.t1[0]]);
    const exactY = stubs.flatMap((s) => [s.s1[1], s.t1[1]]);
    const xs = lines(minX, maxX, exactX);
    const ys = lines(minY, maxY, exactY);
    const nx = xs.length, ny = ys.length;
    if (nx * ny > MAX_NODES) {
        return;
    }
    const free = new Uint8Array(nx * ny);
    for (let j = 0; j < ny; j++) {
        for (let i = 0; i < nx; i++) {
            const x = xs[i], y = ys[j];
            free[j * nx + i] = blocked.some((b) => x > b.x1 && x < b.x2 && y > b.y1 && y < b.y2) ? 0 : 1;
        }
    }
    // lanes in use: horizontal step from node k to k+1 / vertical from k to k+nx; nodes: 1 = horizontal, 2 = vertical
    const usedH = new Uint16Array(nx * ny);
    const usedV = new Uint16Array(nx * ny);
    const nodeUse = new Uint8Array(nx * ny);
    const index = (v: number[], value: number) => v.indexOf(value);

    const order = [...stubs].sort((a, b) => manhattan(a.s1, a.t1) - manhattan(b.s1, b.t1));
    for (const s of order) {
        if (performance.now() - started > MAX_MS) {
            return;
        }
        const si = index(xs, s.s1[0]), sj = index(ys, s.s1[1]);
        const ti = index(xs, s.t1[0]), tj = index(ys, s.t1[1]);
        if (si < 0 || sj < 0 || ti < 0 || tj < 0) {
            continue;
        }
        const startDir = dirIndex(out(s.r.sSide));
        const endDir = dirIndex(out(s.r.tSide).map((v) => -v) as Point);  // arriving towards the connector
        const path = astar(nx, ny, xs, ys, free, usedH, usedV, nodeUse, si, sj, startDir, ti, tj, endDir);
        if (!path) {
            continue;
        }
        // mark the lanes
        for (let k = 0; k + 1 < path.length; k++) {
            const a = path[k], b = path[k + 1];
            if (a[1] === b[1]) {
                const i = Math.min(a[0], b[0]);
                usedH[a[1] * nx + i]++;
                nodeUse[a[1] * nx + a[0]] |= 1; nodeUse[b[1] * nx + b[0]] |= 1;
            } else {
                const j = Math.min(a[1], b[1]);
                usedV[j * nx + a[0]]++;
                nodeUse[a[1] * nx + a[0]] |= 2; nodeUse[b[1] * nx + b[0]] |= 2;
            }
        }
        const pts: Point[] = [[s.r.sx, s.r.sy], ...path.map(([i, j]) => [xs[i], ys[j]] as Point), [s.r.tx, s.r.ty]];
        routes.set(s.r.id, simplify(pts));
    }
}

// lattice every G px + the exact values (lattice values too close to an exact one are dropped)
function lines(min: number, max: number, exact: number[]): number[] {
    const set = new Set<number>(exact.map((v) => Math.round(v * 100) / 100));
    const ex = [...set];
    for (let v = Math.floor(min / G) * G; v <= max; v += G) {
        if (ex.every((e) => Math.abs(e - v) > 4)) {
            set.add(v);
        }
    }
    return [...set].sort((a, b) => a - b);
}

function manhattan(a: Point, b: Point) {
    return Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]);
}

function dirIndex(d: Point): number {
    return DIRS.findIndex((x) => x[0] === d[0] && x[1] === d[1]);
}

// A* over (node, direction); returns the grid nodes from start to target
function astar(nx: number, ny: number, xs: number[], ys: number[], free: Uint8Array, usedH: Uint16Array, usedV: Uint16Array,
               nodeUse: Uint8Array, si: number, sj: number, sd: number, ti: number, tj: number, td: number): [number, number][] | null {
    const states = nx * ny * 4;
    const cost = new Float64Array(states).fill(Infinity);
    const prev = new Int32Array(states).fill(-1);
    const heap = new Heap();
    const s0 = (sj * nx + si) * 4 + sd;
    cost[s0] = 0;
    heap.push(s0, h(si, sj));
    function h(i: number, j: number) {
        return Math.abs(xs[i] - xs[ti]) + Math.abs(ys[j] - ys[tj]);
    }
    let found = -1;
    let expanded = 0;
    while (heap.size() > 0) {
        const st = heap.pop();
        const node = st >> 2;
        const d = st & 3;
        const i = node % nx, j = (node - i) / nx;
        if (i === ti && j === tj) {
            found = st;
            break;
        }
        if (++expanded > 400_000) {
            return null;
        }
        const base = cost[st];
        for (let nd = 0; nd < 4; nd++) {
            if (nd === ((d + 2) & 3)) {
                continue;  // no u-turn
            }
            const ni = i + DIRS[nd][0], nj = j + DIRS[nd][1];
            if (ni < 0 || nj < 0 || ni >= nx || nj >= ny) {
                continue;
            }
            const nn = nj * nx + ni;
            if (!free[nn] && !(ni === ti && nj === tj)) {
                continue;
            }
            const horizontal = nd === 0 || nd === 2;
            const len = horizontal ? Math.abs(xs[ni] - xs[i]) : Math.abs(ys[nj] - ys[j]);
            let c = base + len;
            if (nd !== d) {
                c += BEND;
            }
            const lane = horizontal ? usedH[j * nx + Math.min(i, ni)] : usedV[Math.min(j, nj) * nx + i];
            if (lane > 0) {
                c += SHARED * lane * (len / G);
            }
            const crossing = nodeUse[nn] & (horizontal ? 2 : 1);
            if (crossing) {
                c += CROSS;
            }
            if (ni === ti && nj === tj && nd !== td) {
                c += BEND;  // the last corner into the stub
            }
            const ns = nn * 4 + nd;
            if (c < cost[ns]) {
                cost[ns] = c;
                prev[ns] = st;
                heap.push(ns, c + h(ni, nj));
            }
        }
    }
    if (found < 0) {
        return null;
    }
    const path: [number, number][] = [];
    for (let st = found; st >= 0; st = prev[st]) {
        const node = st >> 2;
        const i = node % nx;
        path.push([i, (node - i) / nx]);
    }
    return path.reverse();
}

// only the corners
function simplify(pts: Point[]): Point[] {
    const res: Point[] = [];
    for (const p of pts) {
        if (res.length > 0 && res[res.length - 1][0] === p[0] && res[res.length - 1][1] === p[1]) {
            continue;
        }
        if (res.length >= 2) {
            const a = res[res.length - 2], b = res[res.length - 1];
            if ((a[0] === b[0] && b[0] === p[0]) || (a[1] === b[1] && b[1] === p[1])) {
                res[res.length - 1] = p;
                continue;
            }
        }
        res.push(p);
    }
    return res;
}

// svg path through the corners, rounded for pipes
export function routePath(pts: Point[], radius: number): string {
    if (radius <= 0 || pts.length < 3) {
        return 'M ' + pts.map((p) => `${p[0]} ${p[1]}`).join(' L ');
    }
    let d = `M ${pts[0][0]} ${pts[0][1]}`;
    for (let k = 1; k < pts.length - 1; k++) {
        const [px, py] = pts[k - 1], [x, y] = pts[k], [qx, qy] = pts[k + 1];
        const r = Math.min(radius, Math.hypot(x - px, y - py) / 2, Math.hypot(qx - x, qy - y) / 2);
        const ax = x - Math.sign(x - px) * r, ay = y - Math.sign(y - py) * r;
        const bx = x + Math.sign(qx - x) * r, by = y + Math.sign(qy - y) * r;
        d += ` L ${ax} ${ay} Q ${x} ${y} ${bx} ${by}`;
    }
    const last = pts[pts.length - 1];
    return d + ` L ${last[0]} ${last[1]}`;
}

// middle of the longest piece (for the label)
export function routeLabel(pts: Point[]): Point {
    let best: Point = pts[0];
    let bestLen = -1;
    for (let k = 0; k + 1 < pts.length; k++) {
        const len = manhattan(pts[k], pts[k + 1]);
        if (len > bestLen) {
            bestLen = len;
            best = [(pts[k][0] + pts[k + 1][0]) / 2, (pts[k][1] + pts[k + 1][1]) / 2];
        }
    }
    return best;
}

class Heap {
    private keys: number[] = [];
    private prio: number[] = [];

    size() {
        return this.keys.length;
    }

    push(key: number, p: number) {
        const k = this.keys, q = this.prio;
        k.push(key); q.push(p);
        let i = k.length - 1;
        while (i > 0) {
            const parent = (i - 1) >> 1;
            if (q[parent] <= q[i]) {
                break;
            }
            [k[parent], k[i]] = [k[i], k[parent]];
            [q[parent], q[i]] = [q[i], q[parent]];
            i = parent;
        }
    }

    pop(): number {
        const k = this.keys, q = this.prio;
        const top = k[0];
        const lastK = k.pop()!, lastP = q.pop()!;
        if (k.length > 0) {
            k[0] = lastK; q[0] = lastP;
            let i = 0;
            for (;;) {
                const l = 2 * i + 1, r = l + 1;
                let m = i;
                if (l < k.length && q[l] < q[m]) m = l;
                if (r < k.length && q[r] < q[m]) m = r;
                if (m === i) break;
                [k[m], k[i]] = [k[i], k[m]];
                [q[m], q[i]] = [q[i], q[m]];
                i = m;
            }
        }
        return top;
    }
}
