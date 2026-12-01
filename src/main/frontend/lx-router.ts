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
const GY = 16;           // vertical grid step (a fifth of a sub row, 80 px)
const STUB = 16;         // straight piece out of / into a connector
const MARGIN = 8;        // distance to machines / parts
const BEND = G * 3;      // cost of a corner
const SHARED = G * 8;    // cost per step on a lane another belt already uses
const CROSS = G * 1.5;   // cost of crossing another belt
const MAX_NODES = 600_000;  // bigger factories (300 machines) need ~300k grid nodes
const MAX_MS = 1500;  // runs in a worker (lx-router-worker.ts), the page does not wait for it

const DIRS: Point[] = [[1, 0], [0, 1], [-1, 0], [0, -1]];  // right, down, left, up

function out(side: Side): Point {
    return side === 'top' ? [0, -1] : side === 'bottom' ? [0, 1] : side === 'left' ? [-1, 0] : [1, 0];
}

const failures: string[] = [];

// fixed: routes that are already known (from the server router: id, group, corners); taken as they are, the requests
// are routed around them (in practice the belts to / from the factory ports)
export function routeBelts(requests: RouteRequest[], obstacles: Map<string, Rect[]>, fixed: [string, string, Point[]][] = []): Map<string, Point[]> {
    failures.length = 0;
    const routes = new Map<string, Point[]>();
    const start = performance.now();
    const groups = new Map<string, RouteRequest[]>();
    requests.forEach((r) => groups.set(r.group, [...(groups.get(r.group) ?? []), r]));
    const fixedOf = new Map<string, Point[][]>();
    for (const [id, group, pts] of fixed) {
        routes.set(id, pts);
        fixedOf.set(group, [...(fixedOf.get(group) ?? []), pts]);
    }
    for (const [group, list] of groups) {
        if (performance.now() - start > MAX_MS) {
            break;
        }
        routeGroup(list, obstacles.get(group) ?? [], routes, start, fixedOf.get(group) ?? []);
    }
    // for the browser checks: how long it took and how many belts got a route (the page puts it on window)
    stats = { ms: Math.round(performance.now() - start), routed: routes.size, total: requests.length + fixed.length, failures: [...failures] };
    return routes;
}

export type RouteStats = { ms: number; routed: number; total: number; failures: string[] };
let stats: RouteStats = { ms: 0, routed: 0, total: 0, failures: [] };

export function lastRouteStats(): RouteStats {
    return stats;
}

function routeGroup(list: RouteRequest[], rects: Rect[], routes: Map<string, Point[]>, started: number, fixed: Point[][]) {
    const blocked = rects.map((r) => ({ x1: r.x - MARGIN, y1: r.y - MARGIN, x2: r.x + r.w + MARGIN, y2: r.y + r.h + MARGIN }));
    const stubs = list.map((r) => {
        const a = out(r.sSide);
        const b = out(r.tSide);
        // rounded like the grid lines (measured handle positions are fractional), so the lookup below finds them
        return { r, s1: [round(r.sx + a[0] * STUB), round(r.sy + a[1] * STUB)] as Point,
            t1: [round(r.tx + b[0] * STUB), round(r.ty + b[1] * STUB)] as Point };
    });
    // grid lines: a lattice over the area + the exact lines of every stub (so belts line up with the connectors)
    let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity;
    const grow = (x: number, y: number) => {
        minX = Math.min(minX, x); minY = Math.min(minY, y); maxX = Math.max(maxX, x); maxY = Math.max(maxY, y);
    };
    stubs.forEach((s) => { grow(s.s1[0], s.s1[1]); grow(s.t1[0], s.t1[1]); });
    fixed.forEach((pts) => pts.forEach((p) => grow(p[0], p[1])));
    blocked.forEach((b) => { grow(b.x1, b.y1); grow(b.x2, b.y2); });
    minX -= 3 * G; minY -= 3 * G; maxX += 3 * G; maxY += 3 * G;
    const exactX = stubs.flatMap((s) => [s.s1[0], s.t1[0]]);
    const exactY = stubs.flatMap((s) => [s.s1[1], s.t1[1]]);
    // the lattice lines up with the connectors (columns 65 px apart, centred at 32.5 = 2.5 x 13; rows 80 px = 5 x 16):
    // started at the edge of the area it was shifted by a random amount and the belts took other ways every time
    const xs = lines(minX, maxX, exactX, G, 32.5);
    const ys = lines(minY, maxY, exactY, GY, 0);
    const nx = xs.length, ny = ys.length;
    if (nx * ny > MAX_NODES) {
        return;
    }
    // per box only the grid lines inside it (binary search): nodes x boxes was too slow for big factories
    const free = new Uint8Array(nx * ny).fill(1);
    for (const b of blocked) {
        const i0 = above(xs, b.x1), i1 = below(xs, b.x2);
        const j0 = above(ys, b.y1), j1 = below(ys, b.y2);
        for (let j = j0; j <= j1; j++) {
            for (let i = i0; i <= i1; i++) {
                free[j * nx + i] = 0;
            }
        }
    }
    // lanes in use: horizontal step from node k to k+1 / vertical from k to k+nx; nodes: 1 = horizontal, 2 = vertical
    const usedH = new Uint16Array(nx * ny);
    const usedV = new Uint16Array(nx * ny);
    const nodeUse = new Uint8Array(nx * ny);
    const index = (v: number[], value: number) => v.indexOf(value);
    const w = work(nx * ny * 4);

    // a piece of belt that is not routed on the grid (straight pieces, stubs): its lanes are marked as used too,
    // otherwise later belts were laid right on top of it (user 2026-12-01: "less overlapping")
    const nearest = (v: number[], value: number) => {
        let best = -1;
        for (let k = 0; k < v.length; k++) {
            if (Math.abs(v[k] - value) <= 3 && (best < 0 || Math.abs(v[k] - value) < Math.abs(v[best] - value))) {
                best = k;
            }
        }
        return best;
    };
    const mark = (a: Point, b: Point) => {
        if (Math.abs(a[0] - b[0]) < 1) {
            const i = nearest(xs, a[0]);
            const lo = Math.min(a[1], b[1]) - 3, hi = Math.max(a[1], b[1]) + 3;
            for (let j = 0; i >= 0 && j + 1 < ny; j++) {
                if (ys[j] >= lo && ys[j + 1] <= hi) {
                    usedV[j * nx + i]++;
                    nodeUse[j * nx + i] |= 2; nodeUse[(j + 1) * nx + i] |= 2;
                }
            }
        } else if (Math.abs(a[1] - b[1]) < 1) {
            const j = nearest(ys, a[1]);
            const lo = Math.min(a[0], b[0]) - 3, hi = Math.max(a[0], b[0]) + 3;
            for (let i = 0; j >= 0 && i + 1 < nx; i++) {
                if (xs[i] >= lo && xs[i + 1] <= hi) {
                    usedH[j * nx + i]++;
                    nodeUse[j * nx + i] |= 1; nodeUse[j * nx + i + 1] |= 1;
                }
            }
        }
    };
    // the two ends face each other on one line with nothing in between (e.g. a merger right below the connector): a
    // straight piece, no stubs needed. Laid first, so the routed belts go around them
    const routed: typeof stubs = [];
    for (const s of stubs) {
        if (!straight(s.r, rects)) {
            routed.push(s);
            continue;
        }
        // one line on the source's axis, a few px offset are taken on the last 8 px (too small to see as a jog)
        const from: Point = [round(s.r.sx), round(s.r.sy)];
        const to: Point = [round(s.r.tx), round(s.r.ty)];
        const vert = out(s.r.sSide)[0] === 0;
        const off = vert ? to[0] - from[0] : to[1] - from[1];
        let pts: Point[];
        if (Math.abs(off) < 1) {
            pts = [from, to];
        } else {
            const dir = vert ? Math.sign(to[1] - from[1]) : Math.sign(to[0] - from[0]);
            const knee: Point = vert ? [from[0], to[1] - dir * 8] : [to[0] - dir * 8, from[1]];
            pts = [from, knee, to];
        }
        routes.set(s.r.id, pts);
        for (let k = 0; k + 1 < pts.length; k++) {
            mark(pts[k], pts[k + 1]);
        }
    }
    // the routes from the server are on the grid already: their lanes are taken
    for (const pts of fixed) {
        for (let k = 0; k + 1 < pts.length; k++) {
            mark(pts[k], pts[k + 1]);
        }
    }
    // the stubs of every routed belt are taken as well (nothing else runs into a connector's straight piece)
    routed.forEach((s) => {
        mark([round(s.r.sx), round(s.r.sy)], s.s1);
        mark(s.t1, [round(s.r.tx), round(s.r.ty)]);
    });
    const order = routed.sort((a, b) => manhattan(a.s1, a.t1) - manhattan(b.s1, b.t1));
    for (const s of order) {
        if (performance.now() - started > MAX_MS) {
            return;
        }
        const si = index(xs, s.s1[0]), sj = index(ys, s.s1[1]);
        const ti = index(xs, s.t1[0]), tj = index(ys, s.t1[1]);
        if (si < 0 || sj < 0 || ti < 0 || tj < 0) {
            failures.push(s.r.id + ': not on the grid');
            continue;
        }
        const startDir = dirIndex(out(s.r.sSide));
        const endDir = dirIndex(out(s.r.tSide).map((v) => -v) as Point);  // arriving towards the connector
        const path = astar(nx, ny, xs, ys, free, usedH, usedV, nodeUse, si, sj, startDir, ti, tj, endDir, w);
        if (!path) {
            failures.push(s.r.id + ': no way' + (free[sj * nx + si] ? '' : ' (start blocked)') + (free[tj * nx + ti] ? '' : ' (end blocked)')
                + ` ${s.r.sSide}->${s.r.tSide}`);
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
        const pts: Point[] = [[round(s.r.sx), round(s.r.sy)], ...path.map(([i, j]) => [xs[i], ys[j]] as Point), [round(s.r.tx), round(s.r.ty)]];
        routes.set(s.r.id, simplify(pts));
    }
}

// first index with v[i] > value / last index with v[i] < value (v sorted)
function above(v: number[], value: number): number {
    let lo = 0, hi = v.length;
    while (lo < hi) {
        const mid = (lo + hi) >> 1;
        if (v[mid] > value) hi = mid; else lo = mid + 1;
    }
    return lo;
}

function below(v: number[], value: number): number {
    let lo = 0, hi = v.length;
    while (lo < hi) {
        const mid = (lo + hi) >> 1;
        if (v[mid] >= value) hi = mid; else lo = mid + 1;
    }
    return lo - 1;
}

// lattice every `step` px from `origin` + the exact values (lattice values too close to an exact one are dropped)
function lines(min: number, max: number, exact: number[], step: number, origin: number): number[] {
    const set = new Set<number>(exact.map(round));
    const ex = [...set];
    for (let v = Math.floor((min - origin) / step) * step + origin; v <= max; v += step) {
        if (ex.every((e) => Math.abs(e - v) > 4)) {
            set.add(v);
        }
    }
    return [...set].sort((a, b) => a - b);
}

function straight(r: RouteRequest, rects: Rect[]): boolean {
    const a = out(r.sSide), b = out(r.tSide);
    // a few px apart still counts as one line (handles are measured, connectors sit a little inside their box): drawn
    // straight instead of a small jog with two corners
    const vertical = Math.abs(r.sx - r.tx) < 6 && a[0] === 0 && b[0] === 0 && a[1] === -b[1] && Math.sign(r.ty - r.sy) === a[1];
    const horizontal = Math.abs(r.sy - r.ty) < 6 && a[1] === 0 && b[1] === 0 && a[0] === -b[0] && Math.sign(r.tx - r.sx) === a[0];
    if (!vertical && !horizontal) {
        return false;
    }
    // the piece between the ends (6 px in from both) must not touch a box
    const x1 = Math.min(r.sx, r.tx) + (horizontal ? 6 : -1), x2 = Math.max(r.sx, r.tx) - (horizontal ? 6 : -1);
    const y1 = Math.min(r.sy, r.ty) + (vertical ? 6 : -1), y2 = Math.max(r.sy, r.ty) - (vertical ? 6 : -1);
    return !rects.some((o) => x1 < o.x + o.w && o.x < x2 && y1 < o.y + o.h && o.y < y2);
}

function round(v: number) {
    return Math.round(v * 100) / 100;
}

function manhattan(a: Point, b: Point) {
    return Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]);
}

function dirIndex(d: Point): number {
    return DIRS.findIndex((x) => x[0] === d[0] && x[1] === d[1]);
}

// A* over (node, direction); returns the grid nodes from start to target
// arrays of one A* run, kept for the whole group (a stamp marks which entries belong to the current run: no
// allocation and no clearing per belt)
type Work = { cost: Float64Array; prev: Int32Array; stamp: Int32Array; run: number };

function work(states: number): Work {
    return { cost: new Float64Array(states), prev: new Int32Array(states), stamp: new Int32Array(states), run: 0 };
}

function astar(nx: number, ny: number, xs: number[], ys: number[], free: Uint8Array, usedH: Uint16Array, usedV: Uint16Array,
               nodeUse: Uint8Array, si: number, sj: number, sd: number, ti: number, tj: number, td: number, w: Work): [number, number][] | null {
    const run = ++w.run;
    const { cost: costArr, prev, stamp } = w;
    const cost = {
        get: (st: number) => stamp[st] === run ? costArr[st] : Infinity,
        set: (st: number, c: number, p: number) => { stamp[st] = run; costArr[st] = c; prev[st] = p; },
    };
    const heap = new Heap();
    const s0 = (sj * nx + si) * 4 + sd;
    cost.set(s0, 0, -1);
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
        const base = cost.get(st);
        for (let nd = 0; nd < 4; nd++) {
            if (nd === ((d + 2) & 3)) {
                continue;  // no u-turn
            }
            const ni = i + DIRS[nd][0], nj = j + DIRS[nd][1];
            if (ni < 0 || nj < 0 || ni >= nx || nj >= ny) {
                continue;
            }
            const nn = nj * nx + ni;
            // inside a margin / box: only when there is no other way (very expensive, e.g. a part right below a
            // connector, the stubs are inside each other's margin)
            const blockedStep = !free[nn] && !(ni === ti && nj === tj);
            const horizontal = nd === 0 || nd === 2;
            const len = horizontal ? Math.abs(xs[ni] - xs[i]) : Math.abs(ys[nj] - ys[j]);
            let c = base + len + (blockedStep ? len * 40 : 0);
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
            if (c < cost.get(ns)) {
                cost.set(ns, c, st);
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
