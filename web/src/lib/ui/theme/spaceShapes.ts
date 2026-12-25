/*
 * Each space's own shape, after Material 3 Expressive's shapes for emphasis: one for each colour a space can have, so
 * with the colour it tells the spaces apart at a glance and stays the same wherever the space is in the list. Port of
 * ui/spaces/SpaceIcon.kt; the corners are rounded as androidx.graphics.shapes does (RoundedPolygon, without smoothing):
 * an arc tangent to the two sides, smaller where a side is too short for both of its corners.
 */

type Point = readonly [x: number, y: number];

/** The side of the icon's box, and the room left around the shape in it. */
const BOX = 24;
const MARGIN = 1;

const onCircle = (radius: number, angle: number): Point => [radius * Math.cos(angle), radius * Math.sin(angle)];

/** [points] corners out, and as many in at [inner] of the radius. */
function star(points: number, inner: number): Point[] {
	return Array.from({ length: points * 2 }, (_, i) => onCircle(i % 2 === 0 ? 1 : inner, (Math.PI / points) * i));
}

function polygon(corners: number): Point[] {
	return Array.from({ length: corners }, (_, i) => onCircle(1, ((2 * Math.PI) / corners) * i));
}

interface Corner {
	from: Point;
	to: Point;
	radius: number;
	/** Which way the arc turns, as SVG says it. */
	sweep: 0 | 1;
}

/** The arcs that round [points], in order. */
function corners(points: Point[], rounding: number): Corner[] {
	const n = points.length;
	const at = (i: number) => points[(i + n) % n];
	const side = (i: number) => Math.hypot(at(i + 1)[0] - at(i)[0], at(i + 1)[1] - at(i)[1]);
	const toward = (a: Point, b: Point): Point => {
		const d = Math.hypot(b[0] - a[0], b[1] - a[1]);
		return [(b[0] - a[0]) / d, (b[1] - a[1]) / d];
	};
	// how much of its sides each corner would take
	const cuts = points.map((p, i) => {
		const a = toward(p, at(i - 1));
		const b = toward(p, at(i + 1));
		const cos = a[0] * b[0] + a[1] * b[1];
		const sin = Math.sqrt(Math.max(0, 1 - cos * cos));
		return sin > 1e-3 ? (rounding * (cos + 1)) / sin : 0;
	});
	/** The part of it each corner of side [i] can have. */
	const share = (i: number) => {
		const wanted = cuts[(i + n) % n] + cuts[(i + 1) % n];
		return wanted > side(i) ? side(i) / wanted : 1;
	};
	return points.map((p, i) => {
		const cut = cuts[i] * Math.min(share((i + n - 1) % n), share(i));
		const a = toward(p, at(i - 1));
		const b = toward(p, at(i + 1));
		return {
			from: [p[0] + a[0] * cut, p[1] + a[1] * cut],
			to: [p[0] + b[0] * cut, p[1] + b[1] * cut],
			radius: cuts[i] === 0 ? 0 : (rounding * cut) / cuts[i],
			sweep: a[0] * b[1] - a[1] * b[0] < 0 ? 1 : 0
		};
	});
}

/** The points of [corner]'s arc furthest out, for the room the shape takes: its ends and its middle are enough here. */
function reach(corner: Corner): Point[] {
	const { from, to, radius, sweep } = corner;
	const mx = (from[0] + to[0]) / 2;
	const my = (from[1] + to[1]) / 2;
	const half = Math.hypot(to[0] - from[0], to[1] - from[1]) / 2;
	if (radius === 0 || half === 0) return [from, to];
	const ux = (to[0] - from[0]) / (2 * half);
	const uy = (to[1] - from[1]) / (2 * half);
	const rise = radius - Math.sqrt(Math.max(0, radius * radius - half * half));
	const out = sweep === 1 ? 1 : -1;
	return [from, to, [mx + uy * rise * out, my - ux * rise * out]];
}

/** [points] rounded, filling the icon's box and turned to stand on its base (the library starts a shape from its right). */
function pathOf(points: Point[], rounding: number): string {
	const arcs = corners(points, rounding);
	const seen = arcs.flatMap(reach);
	const [left, right] = [Math.min(...seen.map((p) => p[0])), Math.max(...seen.map((p) => p[0]))];
	const [top, bottom] = [Math.min(...seen.map((p) => p[1])), Math.max(...seen.map((p) => p[1]))];
	const size = Math.max(right - left, bottom - top);
	const scale = (BOX - 2 * MARGIN) / size;
	const dx = (size - (right - left)) / 2 - left;
	const dy = (size - (bottom - top)) / 2 - top;
	const put = ([x, y]: Point) => `${round(MARGIN + (y + dy) * scale)} ${round(MARGIN + (size - (x + dx)) * scale)}`;
	return `${arcs.map((c, i) => `${i === 0 ? 'M' : 'L'}${put(c.from)}A${round(c.radius * scale)} ${round(c.radius * scale)} 0 0 ${c.sweep} ${put(c.to)}`).join('')}Z`;
}

const round = (v: number) => Number(v.toFixed(2));

/**
 * A shape: [solid] all full, as a box under its tick needs, and [fill] with what is cut out of it, for the icon alone
 * (drawn even-odd); [outline] is drawn with a line, or full where the shape is a ring already.
 */
export interface SpaceShape {
	solid: string;
	fill: string;
	ring: boolean;
}

const full = (path: string): SpaceShape => ({ solid: path, fill: path, ring: false });

/** A simplified Rotaract wheel (ui/spaces/RotaractWheel.kt): twelve broad teeth keep the rim legible at 16 px. */
function wheel(): SpaceShape {
	const at = (radius: number, degrees: number) => {
		const [x, y] = onCircle(radius, (degrees * Math.PI) / 180);
		return `${round(12 + x)} ${round(12 + y)}`;
	};
	const teeth = Array.from({ length: 12 }, (_, i) => i * 30).flatMap((a) => [at(11.9, a - 6), at(11.9, a + 6), at(10, a + 9), at(10, a + 21)]);
	const rim = `M${at(10, -9)}L${teeth.join('L')}Z`;
	return { solid: rim, fill: `${rim}M12 4A8 8 0 0 1 12 20A8 8 0 0 1 12 4Z`, ring: true };
}

// in the order of the palettes
const SHAPES: (() => SpaceShape)[] = [
	// a cookie: nine soft scallops
	() => full(pathOf(star(9, 0.8), 0.5)),
	// four soft leaves
	() => full(pathOf(star(4, 0.42), 0.36)),
	// the Rotaract wheel
	wheel,
	// a sun: eight soft points
	() => full(pathOf(star(8, 0.76), 0.14)),
	// a gem: a rounded diamond, taller than wide
	() => full(pathOf([[0, 0.5], [0.5, 0.1], [1, 0.5], [0.5, 0.9]], 0.2)),
	// a soft pentagon
	() => full(pathOf(polygon(5), 0.28)),
	// a soft triangle
	() => full(pathOf(polygon(3), 0.3)),
	// a soft square
	() => full(pathOf([[0, 0], [1, 0], [1, 1], [0, 1]], 0.32))
];

/** The shapes of the colours past the eight there are to choose (theme/palettes.ts, extraPalette). */
const EXTRA = 8;

export const SHAPE_COUNT = SHAPES.length;

const made = new Map<number, SpaceShape>();

/** The shape of the spaces in the colour [palette], as SVG paths in a 24 × 24 box; made the first time it is drawn. */
export function spaceShape(palette: number): SpaceShape {
	const i = palette < SHAPES.length ? Math.max(0, palette) : SHAPES.length + (palette % EXTRA);
	let shape = made.get(i);
	if (!shape) made.set(i, (shape = i < SHAPES.length ? SHAPES[i]() : full(pathOf(star(5 + i - SHAPES.length, 0.63), 0.32))));
	return shape;
}

function hue(colour: string): number {
	const [r, g, b] = [1, 3, 5].map((at) => parseInt(colour.slice(at, at + 2), 16) / 255);
	const max = Math.max(r, g, b);
	const d = max - Math.min(r, g, b);
	if (d === 0) return 0;
	const sector = max === r ? ((g - b) / d + 6) % 6 : max === g ? (b - r) / d + 2 : (r - g) / d + 4;
	return sector * 60;
}

/** [colours] ("#rrggbb") around the wheel, from the end of its widest gap: each next to the nearest, whatever the spaces' order. */
export function byHue(colours: string[]): string[] {
	if (colours.length < 2) return colours;
	const sorted = colours.map((c) => ({ c, h: hue(c) })).sort((a, b) => a.h - b.h);
	const gap = (i: number) => (i === 0 ? sorted[0].h + 360 - sorted[sorted.length - 1].h : sorted[i].h - sorted[i - 1].h);
	let start = 0;
	for (let i = 1; i < sorted.length; i++) if (gap(i) > gap(start)) start = i;
	return [...sorted.slice(start), ...sorted.slice(0, start)].map((x) => x.c);
}
