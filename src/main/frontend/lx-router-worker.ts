// Belt routing in its own thread (user 2026-12-01: big factories in the logistics mode made the browser lag): the
// page sends the requests + obstacles, gets the routes back and only draws them.
import { lastRouteStats, routeBelts, type Rect, type RouteRequest } from './lx-router';

type Job = { id: number; requests: RouteRequest[]; obstacles: [string, Rect[]][] };

self.onmessage = (e: MessageEvent<Job>) => {
    const { id, requests, obstacles } = e.data;
    const routes = routeBelts(requests, new Map(obstacles));
    (self as unknown as Worker).postMessage({ id, routes: [...routes], stats: lastRouteStats() });
};
