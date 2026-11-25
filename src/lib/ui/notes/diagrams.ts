/*
 * A note's diagrams (```mermaid) drawn by Mermaid, as the phone draws them (docs/DIAGRAMS.md of the Android app, the
 * contract of the two): the same file of the same version, with the same options and the page's colours.
 *
 * A diagram is text anyone sharing a space can write, so Mermaid never works in the app's page. It runs in a frame of
 * its own, made at the first diagram, whose Content Security Policy allows that one script, by what is in it, and
 * nothing from the network: a picture on the web in a diagram isn't asked for, styles written in it stay in there.
 * Mermaid is in its strict mode (no scripts, no clicks, labels sanitized). What comes out is shown as a picture (an
 * <img>), where an SVG runs nothing and loads nothing: never HTML from a note's text.
 */
import { ENGINE_SHA256 } from '$lib/logic/notes/diagrams';
import { hexOf, themeOf, type DiagramLook } from '$lib/logic/notes/diagramTheme';

/** Mermaid as published on npm (static/diagrams): the phone's file. */
const ENGINE = '/diagrams/mermaid-11.17.2.min.js';

/** What drawing a diagram gave: a picture, [width] × [height] CSS pixels at its own size, or why it can't be drawn. */
export type DiagramResult = DrawnDiagram | { kind: 'failed'; reason: string };
export interface DrawnDiagram {
	kind: 'drawn';
	src: string;
	width: number;
	height: number;
}

const UNAVAILABLE: DiagramResult = { kind: 'failed', reason: 'Diagrams can’t be drawn right now' };

/** The base configuration: Mermaid's own defenses on (strict: no scripts, no clicks, labels sanitized). */
const BASE = {
	startOnLoad: false,
	securityLevel: 'strict',
	theme: 'base',
	// labels as SVG text: in a picture it is what every browser draws
	htmlLabels: false,
	flowchart: { htmlLabels: false },
	maxTextSize: 20000,
	maxEdges: 500,
	fontFamily: 'sans-serif',
	deterministicIds: true
};

const LOAD_MS = 15_000;
const DRAW_MS = 15_000;
/** The frame goes after this long without diagrams. */
const IDLE_MS = 30_000;

// ---- the frame Mermaid works in ----

interface Mermaid {
	initialize(config: object): void;
	render(id: string, source: string, container: Element): Promise<{ svg: string }>;
}

interface Engine {
	frame: HTMLIFrameElement;
	mermaid: Mermaid;
	/** Where Mermaid measures the text: about two phone widths, so a gantt chart stays readable. */
	work: HTMLElement;
}

let engine: Promise<Engine> | null = null;
let letGo: ReturnType<typeof setTimeout> | undefined;

/** [p], or null if it takes longer than [ms]. */
function within<T>(ms: number, p: Promise<T>): Promise<T | null> {
	let timer: ReturnType<typeof setTimeout>;
	const late = new Promise<null>((resolve) => (timer = setTimeout(() => resolve(null), ms)));
	return Promise.race([p, late]).finally(() => clearTimeout(timer));
}

async function load(): Promise<Engine> {
	const response = await fetch(ENGINE);
	if (!response.ok) throw new Error('No Mermaid');
	const code = await response.text();
	const frame = document.createElement('iframe');
	frame.setAttribute('aria-hidden', 'true');
	frame.tabIndex = -1;
	// never shown, but laid out: Mermaid measures the words it draws
	frame.style.cssText = 'position:fixed;left:0;top:0;width:0;height:0;border:0;visibility:hidden;pointer-events:none';
	frame.srcdoc =
		'<!doctype html><html lang="en"><head><meta charset="utf-8">' +
		`<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src '${ENGINE_SHA256}'; style-src 'unsafe-inline'; img-src data: blob:; font-src data:">` +
		'<style>html,body{margin:0;background:transparent}#work{position:absolute;left:0;top:0;width:640px;visibility:hidden}</style>' +
		'</head><body><div id="work"></div></body></html>';
	const loaded = new Promise<true>((resolve) => frame.addEventListener('load', () => resolve(true), { once: true }));
	document.body.append(frame);
	await within(LOAD_MS, loaded);
	const doc = frame.contentDocument;
	const work = doc?.getElementById('work');
	if (doc && work) {
		// the code itself, which the policy knows by its hash, and not its address: in Firefox a script's address in a
		// frame like this one is refused once a service worker answers for it
		const script = doc.createElement('script');
		script.textContent = code;
		doc.head.append(script);
	}
	const mermaid = (frame.contentWindow as (Window & { mermaid?: Mermaid }) | null)?.mermaid;
	if (!mermaid || !work) {
		frame.remove();
		throw new Error('No Mermaid');
	}
	return { frame, mermaid, work };
}

/** The frame with Mermaid in it; null when it can't be had (offline, before the service worker has it). */
async function open(): Promise<Engine | null> {
	engine ??= load();
	try {
		return await engine;
	} catch {
		// the next diagram tries again
		engine = null;
		return null;
	}
}

function drop() {
	void engine?.then((e) => e.frame.remove()).catch(() => {});
	engine = null;
}

// ---- the diagrams drawn ----

/** The pictures drawn in this page, and the reasons some can't be, the least lately used first. */
const remembered = new Map<string, DiagramResult>();
const REMEMBERED = 200;

const keyOf = (source: string, look: DiagramLook) => `${look.ink} ${look.fill} ${look.paper} ${look.accent}\n${source}`;

function remember(key: string, result: DiagramResult): DiagramResult {
	remembered.delete(key);
	remembered.set(key, result);
	if (remembered.size > REMEMBERED) remembered.delete(remembered.keys().next().value!);
	return result;
}

/** [source] in [look] if this page has drawn it already: shown at once. */
export function knownDiagram(source: string, look: DiagramLook): DiagramResult | null {
	const key = keyOf(source, look);
	const known = remembered.get(key);
	return known ? remember(key, known) : null;
}

/** An SVG as a picture the size of its viewBox. */
function sized(svgText: string): DrawnDiagram {
	const svg = new DOMParser().parseFromString(svgText, 'image/svg+xml').documentElement;
	if (svg.nodeName !== 'svg') throw new Error('No diagram');
	const box = (svg.getAttribute('viewBox') ?? '').trim().split(/[\s,]+/).map(Number);
	const width = Math.ceil(box.length === 4 ? box[2] : parseFloat(svg.getAttribute('width') ?? ''));
	const height = Math.ceil(box.length === 4 ? box[3] : parseFloat(svg.getAttribute('height') ?? ''));
	if (!(width > 0 && height > 0)) throw new Error('The diagram has no size');
	svg.setAttribute('width', String(width));
	svg.setAttribute('height', String(height));
	svg.removeAttribute('style');
	const text = new XMLSerializer().serializeToString(svg);
	return { kind: 'drawn', src: 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(text), width, height };
}

/** The first lines of what went wrong: Mermaid's parse errors are long, with the text around the mistake. */
function reason(e: unknown): string {
	const said = e as { message?: unknown; str?: unknown } | null;
	const lines = String(said?.message || said?.str || e).split('\n').filter((l) => l.trim());
	return lines.slice(0, 2).join(' ').slice(0, 300) || 'Not a diagram';
}

let drawings = 0;

async function drawNow(key: string, source: string, look: DiagramLook): Promise<DiagramResult> {
	// a page of many diagrams shows each as it comes, and answers between one and the next
	await new Promise((resolve) => setTimeout(resolve, 0));
	clearTimeout(letGo);
	const e = await open();
	// not remembered: tried again the next time the diagram is shown
	if (!e) return UNAVAILABLE;
	try {
		e.mermaid.initialize({ ...BASE, themeVariables: themeOf(look) });
		const drawn = await within(DRAW_MS, e.mermaid.render(`pallino-diagram-${++drawings}`, source, e.work));
		if (!drawn) {
			// stuck on it (or the tab is in the background): a new frame for the next one
			drop();
			return UNAVAILABLE;
		}
		return remember(key, sized(drawn.svg));
	} catch (err) {
		// the engine read it and said no: so it will say for this text, and is told once
		return remember(key, { kind: 'failed', reason: reason(err) });
	} finally {
		e.work.textContent = '';
		clearTimeout(letGo);
		letGo = setTimeout(drop, IDLE_MS);
	}
}

interface Job {
	/** How many still want it: a diagram scrolled away before its turn isn't drawn. */
	wanted: number;
	result: Promise<DiagramResult | null>;
}
const jobs = new Map<string, Job>();
let last: Promise<unknown> = Promise.resolve();

/** [source] drawn in [look], one diagram at a time; null when [signal] let it go before its turn. Never rejects. */
export function drawDiagram(source: string, look: DiagramLook, signal?: AbortSignal): Promise<DiagramResult | null> {
	const known = knownDiagram(source, look);
	if (known) return Promise.resolve(known);
	const key = keyOf(source, look);
	let job = jobs.get(key);
	if (!job) {
		const made: Job = { wanted: 0, result: Promise.resolve(null) };
		made.result = last.then(async () => {
			try {
				return made.wanted > 0 ? await drawNow(key, source, look) : null;
			} finally {
				jobs.delete(key);
			}
		});
		last = made.result;
		jobs.set(key, (job = made));
	}
	const mine = job;
	mine.wanted++;
	signal?.addEventListener('abort', () => mine.wanted--, { once: true });
	return mine.result;
}

// ---- the colours of the page ----

/**
 * The colours of what [node] is on: its text's, --ground behind it, --diagram-fill for shapes and --diagram-accent,
 * which the note's page and the cards set.
 */
export function lookOf(node: HTMLElement): DiagramLook {
	const probe = document.createElement('span');
	probe.style.cssText =
		'display:none;color:inherit;background-color:var(--ground,var(--surface));' +
		'border-top-color:var(--diagram-fill,var(--chip));border-bottom-color:var(--diagram-accent,var(--main))';
	node.append(probe);
	const css = getComputedStyle(probe);
	const ink = hexOf(css.color) ?? '#1b1b21';
	const look: DiagramLook = {
		ink,
		paper: hexOf(css.backgroundColor) ?? '#ffffff',
		fill: hexOf(css.borderTopColor) ?? '#f1f1f5',
		accent: hexOf(css.borderBottomColor) ?? ink
	};
	probe.remove();
	return look;
}

/** Calls [changed] when the colours [node] is on may have changed: the theme, low colour, the note's space. */
export function watchLook(node: HTMLElement, changed: () => void): () => void {
	const watch = new MutationObserver(changed);
	watch.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme', 'data-colour'] });
	const space = node.closest('[style*="--main"]');
	if (space) watch.observe(space, { attributes: true, attributeFilter: ['style'] });
	return () => watch.disconnect();
}
