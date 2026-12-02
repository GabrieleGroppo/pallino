/*
 * A task done (ui/common/CelebrationLayer.kt): confetti from both bottom corners of the window; for an urgent or high
 * priority one (!!! or !!), Pallino comes up from the bottom instead and shoots down with its rockets the tasks escaping
 * from its head. On a canvas over everything that takes no click, there only while it plays; none with less motion
 * asked of the computer.
 */

/** Pallino's head, then a few bright colours, as the phone's. */
const COLOURS = ['#cbae8b', '#ff7a6b', '#ffc94d', '#3fcf9e', '#58b4ee', '#ae8bf0'];
/** Air slows the confetti down: per second. */
const DRAG = 2.4;
const PIECES = 88;
/** How long a burst lasts, at most: the last piece is gone by then. */
const LENGTH = 3.1;
const MAX_PLAYING = 3;

let playing = 0;

interface Piece {
	x: number;
	y: number;
	vx: number;
	vy: number;
	w: number;
	h: number;
	round: boolean;
	colour: string;
	rot: number;
	spin: number;
	flip: number;
	phase: number;
	sway: number;
	swayRate: number;
	delay: number;
	life: number;
}

/** Two cannons in the bottom corners, shooting up and across: each piece from its start, its speed and the time alone. */
function cannons(width: number, height: number): Piece[] {
	return pieces(PIECES, 0.15, (i) => {
		const left = i % 2 === 0;
		const angle = ((50 + Math.random() * 28) * Math.PI) / 180;
		const speed = height * (1.45 + Math.random() * 0.9);
		return [left ? -8 : width + 8, height * 0.9, Math.cos(angle) * speed * (left ? 1 : -1), -Math.sin(angle) * speed];
	});
}

/** A burst from [x], [y], every way and a little upwards: the white thought, hit (CelebrationLayer.kt, burst). */
function burst(x: number, y: number, height: number, count: number): Piece[] {
	return pieces(count, 0.05, () => {
		const angle = Math.random() * 2 * Math.PI;
		const speed = height * (0.35 + Math.random() * 0.55);
		return [x, y, Math.cos(angle) * speed, Math.sin(angle) * speed - height * 0.3];
	});
}

/** [n] pieces, each from where [start] puts it (x, y and its speed), waiting up to [maxDelay] seconds. */
function pieces(n: number, maxDelay: number, start: (i: number) => [number, number, number, number]): Piece[] {
	const r = Math.random;
	return Array.from({ length: n }, (_, i) => {
		const [x, y, vx, vy] = start(i);
		const round = r() < 0.3;
		const w = round ? 6.5 + r() * 2 : 7 + r() * 4;
		return {
			x,
			y,
			vx,
			vy,
			w,
			h: round ? w : 3.5 + r() * 1.5,
			round,
			colour: COLOURS[Math.floor(r() * COLOURS.length)],
			rot: r() * 360,
			spin: (120 + r() * 480) * (r() < 0.5 ? 1 : -1),
			flip: 4 + r() * 6,
			phase: r() * 2 * Math.PI,
			sway: 6 + r() * 12,
			swayRate: 3 + r() * 4,
			delay: r() * maxDelay,
			life: 2.2 + r() * 0.6
		};
	});
}

function draw(ctx: CanvasRenderingContext2D, pieces: Piece[], t: number, gravity: number) {
	const fall = gravity / DRAG;
	for (const p of pieces) {
		const s = t - p.delay;
		if (s <= 0 || s >= p.life) continue;
		const e = (1 - Math.exp(-DRAG * s)) / DRAG;
		const x = p.x + p.vx * e + p.sway * Math.sin(p.swayRate * s + p.phase) * Math.min(1, s * 1.6);
		const y = p.y + (p.vy - fall) * e + fall * s;
		ctx.globalAlpha = Math.min(1, Math.max(0, (p.life - s) / 0.5));
		ctx.fillStyle = p.colour;
		if (p.round) {
			ctx.beginPath();
			ctx.arc(x, y, p.w / 2, 0, 2 * Math.PI);
			ctx.fill();
		} else {
			// turning over as it falls: thinner and wider again
			const turn = Math.max(0.2, Math.abs(Math.cos(p.flip * s + p.phase)));
			ctx.save();
			ctx.translate(x, y);
			ctx.rotate(((p.rot + p.spin * s) * Math.PI) / 180);
			ctx.scale(1, turn);
			ctx.fillRect(-p.w / 2, -p.h / 2, p.w, p.h);
			ctx.restore();
		}
	}
	ctx.globalAlpha = 1;
}

/** A canvas over the whole window, that takes no click: its context, scaled for the screen, and its size. */
function overlay(cls: string): { canvas: HTMLCanvasElement; ctx: CanvasRenderingContext2D; width: number; height: number } | null {
	const width = window.innerWidth;
	const height = window.innerHeight;
	const ratio = Math.min(2, window.devicePixelRatio || 1);
	const canvas = document.createElement('canvas');
	canvas.className = cls;
	canvas.setAttribute('aria-hidden', 'true');
	canvas.width = Math.round(width * ratio);
	canvas.height = Math.round(height * ratio);
	canvas.style.cssText = `position:fixed;inset:0;width:${width}px;height:${height}px;pointer-events:none;z-index:10000`;
	const ctx = canvas.getContext('2d');
	if (!ctx) return null;
	ctx.scale(ratio, ratio);
	document.body.append(canvas);
	return { canvas, ctx, width, height };
}

/** Draws [step] at each frame for [length] seconds, then takes the canvas away and calls [end]. */
function play(canvas: HTMLCanvasElement, ctx: CanvasRenderingContext2D, width: number, height: number, length: number, step: (t: number) => void, end: () => void) {
	const start = performance.now();
	const frame = (now: number) => {
		const t = (now - start) / 1000;
		ctx.clearRect(0, 0, width, height);
		if (t >= length || !canvas.isConnected) {
			canvas.remove();
			end();
			return;
		}
		step(t);
		requestAnimationFrame(frame);
	};
	requestAnimationFrame(frame);
}

let rocketShow = false;

/**
 * A task just done (not one unticked, nor an Undo): confetti, or with [rockets] (an urgent or high priority task,
 * Celebrations.ROCKETS_UP_TO) Pallino's rockets. One show of rockets at a time: another tick meanwhile has its confetti.
 */
export function celebrate(rockets = false): void {
	if (typeof window === 'undefined' || playing >= MAX_PLAYING) return;
	if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;
	const show = rockets && !rocketShow;
	const o = overlay(show ? 'rockets' : 'confetti');
	if (!o) return;
	const { canvas, ctx, width, height } = o;
	playing++;
	if (show) {
		rocketShow = true;
		const draw = rocketsShow(ctx, width, height);
		play(canvas, ctx, width, height, SHOW.END, draw, () => {
			playing--;
			rocketShow = false;
		});
		return;
	}
	const flying = cannons(width, height);
	const gravity = height * 0.5;
	play(canvas, ctx, width, height, LENGTH, (t) => draw(ctx, flying, t, gravity), () => playing--);
}

/** Urgent (1) and high (2) priority tasks get the rockets. */
export const ROCKETS_UP_TO = 2;

// ---------------------------------------------------------------- rockets

/** When the show's moments come, in seconds. */
const SHOW = {
	RISE: 0.45,
	/** The thoughts that escape: the two beside the white one, then the white one. */
	RUNAWAYS: [1, 2, 0],
	ESCAPE: 0.45,
	ESCAPE_FOR: 0.55,
	LAUNCH: 0.8,
	LAUNCH_EVERY: 0.17,
	FLIGHT: 0.48,
	LAST_HIT: 0.8 + 0.17 * 2 + 0.48,
	REGROW: 2.2,
	LEAVE: 2.6,
	END: 3.05
};

/** The colours of the official mascot (pallino-icon/README.md), and of the rockets. */
const NIGHT = '#3b2f25';
const HEAD = '#cbae8b';
const TONGUE = '#d8705f';
const SMOKE = '#d9cfc3';
const FLAME = '#ff9f43';
const FLAME_CORE = '#ffe066';
const NOSE = '#ff7a6b';
const DONE = '#3fcf9e';

/** The thoughts above the head, in the icon's 120 × 120 box: x, y, radius and alpha of each; the first is the white one. */
const DOTS = [60, 47, 9, 1, 42, 52, 5, 1, 78, 52, 5, 1, 50, 30, 4, 1, 32, 36, 3.5, 0.7, 88, 36, 3.5, 0.7, 70, 27, 3, 0.7, 60, 17, 2.5, 0.5];
const DOT_COUNT = 8;

/** A face of Pallino's (PallinoMascot.kt, Face), in the icon's units. */
type Face = [mouthWidth: number, mouthLift: number, upperLip: number, lowerLip: number, mouthFill: number, eyeSize: number, eyeOpen: number, eyeSmile: number, browTilt: number, browAlpha: number];
const CALM: Face = [3.2, 0, 3.2, 3.2, 0, 1, 1, 0, 0, 0];
const HAPPY: Face = [7, 2.2, -1.2, 6.5, 1, 1, 1, 1, 0, 0];
const WORRIED: Face = [3.4, -0.6, 1.4, 2, 1, 1.12, 1, 0, 1, 1];
const mixFace = (a: Face, b: Face, t: number): Face => (t <= 0 ? a : t >= 1 ? b : (a.map((v, i) => v + (b[i] - v) * t) as Face));

const ease = (t: number) => 1 - (1 - t) * (1 - t) * (1 - t);
function back(t: number) {
	const c = 1.9;
	const p = t - 1;
	return 1 + (c + 1) * p * p * p + c * p * p;
}
const clamp01 = (t: number) => Math.min(1, Math.max(0, t));
const pulse = (t: number, length: number) => (t >= 0 && t <= length ? Math.sin((Math.PI * t) / length) : 0);

function circle(ctx: CanvasRenderingContext2D, x: number, y: number, r: number, colour: string, alpha = 1) {
	if (r <= 0) return;
	ctx.globalAlpha = alpha;
	ctx.fillStyle = colour;
	ctx.beginPath();
	ctx.arc(x, y, r, 0, 2 * Math.PI);
	ctx.fill();
	ctx.globalAlpha = 1;
}

/** Pallino in the square at [left], [top], [side] wide, with [face], looking aside by [gx], [gy], [hop] up, [stretch]ed. */
function drawPallino(ctx: CanvasRenderingContext2D, face: Face, left: number, top: number, side: number, gx: number, gy: number, hop: number, stretch: number, dots: number[]) {
	const [mouthWidth, mouthLift, upperLip, lowerLip, mouthFill, eyeSize, eyeOpen, eyeSmile, browTilt, browAlpha] = face;
	ctx.save();
	ctx.translate(left, top);
	ctx.scale(side / 120, side / 120);
	const lift = -hop * 16;
	for (let i = 0; i < DOT_COUNT; i++) {
		if (dots[i] <= 0.01) continue;
		const b = i * 4;
		circle(ctx, DOTS[b], DOTS[b + 1] + lift * 0.75, DOTS[b + 2] * dots[i], i === 0 ? '#fff' : HEAD, DOTS[b + 3]);
	}
	ctx.translate(0, lift);
	ctx.translate(60, 96);
	ctx.scale(1 - stretch * 0.5, 1 + stretch);
	ctx.translate(-60, -96);
	// the icon's half dot
	ctx.fillStyle = HEAD;
	ctx.beginPath();
	ctx.moveTo(88, 68);
	ctx.arc(60, 68, 28, 0, Math.PI);
	ctx.closePath();
	ctx.fill();
	const r = 3.5 * eyeSize;
	for (const ex of [50, 70]) {
		const cx = ex + gx;
		const cy = 78 + gy;
		ctx.fillStyle = NIGHT;
		ctx.beginPath();
		ctx.ellipse(cx, cy, r, r * Math.max(0.1, eyeOpen), 0, 0, 2 * Math.PI);
		ctx.fill();
		// happy: the cheeks push the eyes up into arches
		if (eyeSmile > 0.01) circle(ctx, cx, cy + r * (2.35 - 1.35 * eyeSmile), r * 1.3, HEAD);
	}
	if (browAlpha > 0.01) {
		const y = 71.6 + gy * 0.4;
		const t = browTilt * 1.4;
		ctx.globalAlpha = browAlpha;
		ctx.strokeStyle = NIGHT;
		ctx.lineWidth = 1.8;
		ctx.lineCap = 'round';
		ctx.beginPath();
		ctx.moveTo(45.5 + gx, y + t);
		ctx.lineTo(54.5 + gx, y - t);
		ctx.moveTo(65.5 + gx, y - t);
		ctx.lineTo(74.5 + gx, y + t);
		ctx.stroke();
		ctx.globalAlpha = 1;
	}
	const cy = 88 - mouthLift;
	const l = 60 - mouthWidth * 0.75;
	const rr = 60 + mouthWidth * 0.75;
	const mouth = new Path2D();
	mouth.moveTo(60 - mouthWidth, cy);
	mouth.bezierCurveTo(l, cy - upperLip * 1.33, rr, cy - upperLip * 1.33, 60 + mouthWidth, cy);
	mouth.bezierCurveTo(rr, cy + lowerLip * 1.33, l, cy + lowerLip * 1.33, 60 - mouthWidth, cy);
	mouth.closePath();
	if (mouthFill > 0.01) {
		ctx.globalAlpha = mouthFill;
		ctx.fillStyle = NIGHT;
		ctx.fill(mouth);
		const tongue = clamp01((lowerLip - 3) / 3) * mouthFill;
		if (tongue > 0.01) {
			ctx.save();
			ctx.clip(mouth);
			circle(ctx, 60, cy + lowerLip + 2, 3.4, TONGUE, tongue);
			ctx.restore();
		}
		ctx.globalAlpha = 1;
	}
	ctx.strokeStyle = NIGHT;
	ctx.lineWidth = 2.5;
	ctx.lineCap = 'round';
	ctx.lineJoin = 'round';
	ctx.stroke(mouth);
	ctx.restore();
}

/** The rocket's shapes, pointing right: its body from -9 to 13. Made the first time (there is no Path2D in Node). */
let rocketPaths: { nose: Path2D; fins: Path2D } | null = null;

/**
 * A rocket [p] of the way (0 to 1, gathering speed) from Pallino's head to [tx], [ty], [k]th of three: they spread out
 * and come back on their runaway. Behind it, its flame and smoke.
 */
function drawRocket(ctx: CanvasRenderingContext2D, hx: number, hy: number, tx: number, ty: number, p: number, k: number, t: number, unit: number) {
	const dist = Math.hypot(tx - hx, ty - hy);
	const bx = hx + (k - 1) * dist * 0.35;
	const by = hy - dist * 0.55;
	const at = (s: number): [number, number] => {
		const e = 0.2 * s + 0.8 * s * s;
		const a = 1 - e;
		return [hx * a * a + bx * 2 * a * e + tx * e * e, hy * a * a + by * 2 * a * e + ty * e * e];
	};
	const s = clamp01(p);
	// smoke where it has been
	for (let j = 7; j >= 1; j--) {
		const was = s - j * 0.045;
		if (was <= 0) continue;
		const [x, y] = at(was);
		circle(ctx, x, y, (2 + j * 0.9) * unit, SMOKE, 0.32 * (1 - j / 8));
	}
	const [x, y] = at(s);
	const [ax, ay] = at(Math.min(1, s + 0.02));
	const angle = ax === x && ay === y ? Math.atan2(ty - hy, tx - hx) : Math.atan2(ay - y, ax - x);
	// out of the head: it comes up small
	const grow = 0.4 + 0.6 * clamp01(s / 0.12);
	const flicker = 0.75 + 0.25 * Math.sin(t * 70 + k * 2);
	ctx.save();
	ctx.translate(x, y);
	ctx.rotate(angle);
	ctx.scale(unit * grow, unit * grow);
	ctx.fillStyle = FLAME;
	ctx.beginPath();
	ctx.ellipse(-9 - 10 * flicker + (10 * flicker + 2) / 2, 0, (10 * flicker + 2) / 2, 2.8, 0, 0, 2 * Math.PI);
	ctx.fill();
	ctx.fillStyle = FLAME_CORE;
	ctx.beginPath();
	ctx.ellipse(-9 - 6 * flicker + (6 * flicker + 1) / 2, 0, (6 * flicker + 1) / 2, 1.6, 0, 0, 2 * Math.PI);
	ctx.fill();
	rocketPaths ??= { nose: new Path2D('M6 -4 Q11 -3 13 0 Q11 3 6 4 Z'), fins: new Path2D('M-5 -4 L-11 -8 L-9 -4 Z M-5 4 L-11 8 L-9 4 Z') };
	ctx.fillStyle = HEAD;
	ctx.fill(rocketPaths.fins);
	ctx.fillStyle = '#fff';
	ctx.beginPath();
	ctx.roundRect(-9, -4, 16, 8, 4);
	ctx.fill();
	ctx.fillStyle = NOSE;
	ctx.fill(rocketPaths.nose);
	circle(ctx, 1, 0, 1.9, NIGHT);
	ctx.restore();
}

/** A runaway hit at [hit]: a ring and sparks where it was, and a tick that pops up and fades. [big] for the white one. */
function drawDone(ctx: CanvasRenderingContext2D, hit: number, t: number, x: number, y: number, radius: number, big: boolean) {
	const q = t - hit;
	if (q < 0 || q > 1.05) return;
	if (q < 0.32) {
		const f = q / 0.32;
		ctx.globalAlpha = 0.8 * (1 - f);
		ctx.strokeStyle = '#fff';
		ctx.lineWidth = 3;
		ctx.beginPath();
		ctx.arc(x, y, radius * (1 + f * 1.4), 0, 2 * Math.PI);
		ctx.stroke();
		ctx.globalAlpha = 1;
		for (let j = 0; j < 8; j++) {
			const a = (j * Math.PI) / 4 + (big ? 0.2 : 0);
			const d = radius + 36 * ease(f);
			circle(ctx, x + Math.cos(a) * d, y + Math.sin(a) * d, 3 * (1 - f), j % 2 === 0 ? FLAME_CORE : HEAD);
		}
	}
	const pop = q < 0.25 ? back(q / 0.25) : 1;
	const alpha = 1 - clamp01((q - 0.75) / 0.3);
	const r = radius * pop;
	circle(ctx, x, y, r, DONE, alpha);
	ctx.globalAlpha = alpha;
	ctx.strokeStyle = '#fff';
	ctx.lineWidth = big ? 4.5 : 3.2;
	ctx.lineCap = 'round';
	ctx.beginPath();
	ctx.moveTo(x - r * 0.42, y + r * 0.02);
	ctx.lineTo(x - r * 0.1, y + r * 0.34);
	ctx.lineTo(x + r * 0.45, y - r * 0.3);
	ctx.stroke();
	ctx.globalAlpha = 1;
}

/**
 * The show (CelebrationLayer.kt, RocketShow): Pallino comes up from the bottom in its night square, the thoughts above
 * its head (the tasks) try to escape, it shoots a rocket from its head at each, and each one hit is done. A frame's
 * drawing, from the time alone.
 */
function rocketsShow(ctx: CanvasRenderingContext2D, w: number, h: number): (t: number) => void {
	const dots = Array<number>(DOT_COUNT).fill(1);
	let confetti: Piece[] | null = null;
	return (t) => {
		// Pallino comes up from the bottom, and goes back down; it stops above the toasts
		const side = 128;
		const boxLeft = (w - side) / 2;
		const rest = h - 164 - side;
		const boxTop =
			rest +
			(t < SHOW.RISE
				? (1 - back(t / SHOW.RISE)) * (h - rest)
				: t > SHOW.LEAVE
					? clamp01((t - SHOW.LEAVE) / (SHOW.END - SHOW.LEAVE - 0.05)) ** 2 * (h - rest + 8)
					: 0);
		const u = side / 120;
		const hx = boxLeft + 60 * u;
		const hy = boxTop + 66 * u;
		// where the runaways go: up and around Pallino
		const sky = Math.max(h * 0.3, 190);
		const goal = (k: number): [number, number] => (k === 0 ? [w * 0.2, sky + (h - sky) * 0.32] : k === 1 ? [w * 0.8, sky + (h - sky) * 0.18] : [w * 0.5, sky]);
		const hitAt = (k: number) => SHOW.LAUNCH + SHOW.LAUNCH_EVERY * k + SHOW.FLIGHT;
		/** Where runaway [k] is at [now]. */
		const runaway = (k: number, now = t): [number, number] => {
			const i = SHOW.RUNAWAYS[k];
			const homeX = boxLeft + DOTS[i * 4] * u;
			const homeY = boxTop + DOTS[i * 4 + 1] * u;
			const begin = SHOW.ESCAPE + k * 0.06;
			// trembling, about to go
			if (now < begin) return [homeX + (now > 0.25 ? Math.sin(now * 90 + k * 2) * 1.3 : 0), homeY];
			const p = clamp01((now - begin) / SHOW.ESCAPE_FOR);
			const [gx, gy] = goal(k);
			const awayX = gx - homeX;
			const awayY = gy - homeY;
			const d = Math.max(1, Math.hypot(awayX, awayY));
			const zig = Math.sin(p * Math.PI * 3) * 16 * (1 - p);
			// there, it still tries to get away
			const hoverX = Math.sin(now * 6 + k) * 6 * p;
			const hoverY = Math.cos(now * 5 + k * 1.7) * 5 * p;
			return [homeX + awayX * ease(p) + (-awayY / d) * zig + hoverX, homeY + awayY * ease(p) + (awayX / d) * zig + hoverY];
		};
		const runawayRadius = (k: number) => {
			const i = SHOW.RUNAWAYS[k];
			const p = ease(clamp01((t - SHOW.ESCAPE - k * 0.06) / SHOW.ESCAPE_FOR));
			const big = i === 0 ? 18 : 13;
			return DOTS[i * 4 + 2] * u + (big - DOTS[i * 4 + 2] * u) * p;
		};

		// the night square it comes up in, as on the icon
		ctx.fillStyle = 'rgba(0,0,0,0.16)';
		ctx.beginPath();
		ctx.roundRect(boxLeft, boxTop + 4, side, side, side * 0.225);
		ctx.fill();
		ctx.fillStyle = NIGHT;
		ctx.beginPath();
		ctx.roundRect(boxLeft, boxTop, side, side, side * 0.225);
		ctx.fill();

		// surprised, then worried as its thoughts run away, aiming, and happy once they are all done
		const face =
			t < 0.3
				? CALM
				: t < 0.75
					? mixFace(CALM, WORRIED, clamp01((t - 0.3) / 0.12))
					: t < SHOW.LAST_HIT
						? mixFace(WORRIED, CALM, clamp01((t - 0.75) / 0.12))
						: mixFace(CALM, HAPPY, clamp01((t - SHOW.LAST_HIT) / 0.15));
		const next = [0, 1, 2].find((k) => t < hitAt(k));
		let gx = 0;
		let gy = 0;
		if (next != null) {
			const [rx, ry] = runaway(next);
			const d = Math.max(1, Math.hypot(rx - hx, ry - hy));
			gx = ((rx - hx) / d) * 2.2;
			gy = ((ry - hy) / d) * 2.2;
		}
		let stretch = 0;
		for (let k = 0; k < 3; k++) stretch -= 0.14 * pulse(t - (SHOW.LAUNCH + SHOW.LAUNCH_EVERY * k), 0.18);
		const hop = pulse(t - SHOW.LAST_HIT - 0.05, 0.45);
		for (let k = 0; k < 3; k++) {
			const i = SHOW.RUNAWAYS[k];
			dots[i] = t < SHOW.REGROW ? 0 : Math.max(0, back(clamp01((t - SHOW.REGROW - k * 0.08) / 0.3)));
		}
		drawPallino(ctx, face, boxLeft, boxTop, side, gx, gy, hop, stretch, dots);

		for (let k = 0; k < 3; k++) {
			const i = SHOW.RUNAWAYS[k];
			const hit = hitAt(k);
			if (t < hit) {
				// the runaway, with a frightened look back
				const [x, y] = runaway(k);
				const r = runawayRadius(k);
				circle(ctx, x, y, r, i === 0 ? '#fff' : HEAD, DOTS[i * 4 + 3]);
				// the white one on a light page: a faint edge, to be seen
				if (i === 0) {
					ctx.strokeStyle = 'rgba(59, 47, 37, 0.22)';
					ctx.lineWidth = 1.5;
					ctx.beginPath();
					ctx.arc(x, y, r, 0, 2 * Math.PI);
					ctx.stroke();
				}
				if (r > 5) {
					const d = Math.max(1, Math.hypot(hx - x, hy - y));
					const lx = ((hx - x) / d) * r * 0.12;
					const ly = ((hy - y) / d) * r * 0.12;
					circle(ctx, x - r * 0.32 + lx, y - r * 0.08 + ly, r * 0.13, NIGHT);
					circle(ctx, x + r * 0.32 + lx, y - r * 0.08 + ly, r * 0.13, NIGHT);
				}
				// its rocket
				const launch = SHOW.LAUNCH + SHOW.LAUNCH_EVERY * k;
				if (t >= launch) drawRocket(ctx, hx, hy, x, y, (t - launch) / SHOW.FLIGHT, k, t, 1.2);
			} else {
				const [x, y] = runaway(k, hit);
				drawDone(ctx, hit, t, x, y, i === 0 ? 20 : 14, i === 0);
			}
		}
		// the white one goes up in confetti
		if (t >= SHOW.LAST_HIT) {
			const [x, y] = runaway(2, SHOW.LAST_HIT);
			confetti ??= burst(x, y, h, 48);
			draw(ctx, confetti, t - SHOW.LAST_HIT, h * 0.45);
		}
	};
}
