/*
 * A task done: confetti from both bottom corners of the window (ui/common/CelebrationLayer.kt, ConfettiBurst). On a
 * canvas over everything that takes no click, there only while it plays; none with less motion asked of the computer.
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
	const r = Math.random;
	return Array.from({ length: PIECES }, (_, i) => {
		const left = i % 2 === 0;
		const angle = ((50 + r() * 28) * Math.PI) / 180;
		const speed = height * (1.45 + r() * 0.9);
		const round = r() < 0.3;
		const w = round ? 6.5 + r() * 2 : 7 + r() * 4;
		return {
			x: left ? -8 : width + 8,
			y: height * 0.9,
			vx: Math.cos(angle) * speed * (left ? 1 : -1),
			vy: -Math.sin(angle) * speed,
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
			delay: r() * 0.15,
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

/** Throws confetti for a task just done (not for one unticked, nor for an Undo). */
export function celebrate(): void {
	if (typeof window === 'undefined' || playing >= MAX_PLAYING) return;
	if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;
	const width = window.innerWidth;
	const height = window.innerHeight;
	const ratio = Math.min(2, window.devicePixelRatio || 1);
	const canvas = document.createElement('canvas');
	canvas.className = 'confetti';
	canvas.setAttribute('aria-hidden', 'true');
	canvas.width = Math.round(width * ratio);
	canvas.height = Math.round(height * ratio);
	canvas.style.cssText = `position:fixed;inset:0;width:${width}px;height:${height}px;pointer-events:none;z-index:10000`;
	const ctx = canvas.getContext('2d');
	if (!ctx) return;
	ctx.scale(ratio, ratio);
	document.body.append(canvas);
	playing++;
	const pieces = cannons(width, height);
	const gravity = height * 0.5;
	const start = performance.now();
	const frame = (now: number) => {
		const t = (now - start) / 1000;
		ctx.clearRect(0, 0, width, height);
		if (t >= LENGTH || !canvas.isConnected) {
			canvas.remove();
			playing--;
			return;
		}
		draw(ctx, pieces, t, gravity);
		requestAnimationFrame(frame);
	};
	requestAnimationFrame(frame);
}
