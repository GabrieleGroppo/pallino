import { bookmarkNotes, readBookmark } from '$lib/logic/notes/bookmarks';
import { pictureName } from '$lib/logic/notes/noteImages';
import { shownPicture } from './pictures';
import { calloutLook } from '$lib/logic/notes/callouts';
import type { Seg } from '$lib/logic/notes/markdownInline';
import { diagramKind, diagramSources, isDiagram } from '$lib/logic/notes/diagrams';
import { PRINT_LOOK } from '$lib/logic/notes/diagramTheme';
import { drawBlock, parseNote, referencesOf, type DrawnBlock } from '$lib/logic/notes/preview';
import { PATHS } from '$lib/ui/components/Icon.svelte';
import { build as buildInline } from './Inline.svelte';
import { drawDiagram, type DrawnDiagram } from './diagrams';
import { drawFormula, formulasReady } from './math';

/*
 * A note as a PDF: the note becomes a page of HTML, white with dark text, in a frame of its own, and the browser's
 * print (Chrome's "Save as PDF", or any printer) takes it. Built as the preview is, from the note's blocks, with DOM
 * calls: the text is always a text node, never HTML. Everything is drawn, the whole note at once (the preview draws
 * only what is in view), formulas and diagrams included, and a folded callout is open: a sheet of paper can't be
 * clicked.
 */

export interface PrintableNote {
	title: string;
	body: string;
	type: string;
}

/** The page's own look: the note's type, the callouts' tones (app.css) on white, links that stay links in the PDF. */
const PRINT_CSS = `
@page { margin: 18mm 16mm; }
html, body { height: auto; margin: 0; background: #fff; color: #1b1b21; }
body { font-family: system-ui, -apple-system, 'Segoe UI', sans-serif; font-size: 11.5pt; line-height: 1.5;
  -webkit-print-color-adjust: exact; print-color-adjust: exact; overflow-wrap: anywhere; }
.note { max-width: 720px; margin: 0 auto; padding: 24px 8px; display: flex; flex-direction: column; gap: 5pt; }
@media print { .note { padding: 0; max-width: none; } }
h1.title { font-size: 24pt; line-height: 1.15; margin: 0; letter-spacing: -0.3px; }
hr.title-rule { border: 0; border-top: 1.5px solid #d6d6de; margin: 6pt 0 6pt; width: 100%; }
h2, h3, h4, p { margin: 0; }
h2 { font-size: 16pt; line-height: 1.25; padding-top: 10pt; }
h3 { font-size: 13.5pt; line-height: 1.3; padding-top: 7pt; }
h4 { font-size: 12pt; padding-top: 4pt; }
h4.small { color: #4a4a55; }
h2, h3, h4 { break-after: avoid; page-break-after: avoid; }
.item { display: flex; align-items: flex-start; gap: 9px; }
.bullet { width: 6px; height: 6px; border-radius: 50%; background: currentColor; margin: 0.62em 5px 0 4px; flex: none; }
.bullet.hollow { background: transparent; box-shadow: inset 0 0 0 1.3px currentColor; }
.num { min-width: 18px; text-align: right; flex: none; font-weight: 500; }
.box { width: 13px; height: 13px; border: 1.6px solid currentColor; border-radius: 3.5px; flex: none; margin-top: 0.25em;
  display: flex; align-items: center; justify-content: center; }
.box svg { width: 11px; height: 11px; fill: none; stroke: #fff; stroke-width: 3.4; stroke-linecap: round; stroke-linejoin: round; }
.done .box { background: currentColor; }
.done > span:last-child { text-decoration: line-through; color: #4a4a55; }
blockquote { margin: 0; padding: 1px 0 1px 12px; border-left: 3px solid #b9b9c4; color: #33333c; }
.callout { margin: 2pt 0; border-radius: 10px; background: var(--c-bg); box-shadow: inset 4px 0 0 var(--c-accent); padding: 8px 12px 8px 15px;
  display: flex; flex-direction: column; gap: 3px; break-inside: avoid; }
.callout-head { display: flex; align-items: center; gap: 7px; color: var(--c-accent); font-weight: 700; font-size: 0.92em; }
.callout-head svg { width: 15px; height: 15px; fill: none; stroke: currentColor; stroke-width: 2; stroke-linecap: round; stroke-linejoin: round; flex: none; }
pre { margin: 2pt 0; padding: 9px 12px; border-radius: 8px; background: #f1f1f5; white-space: pre-wrap; font-size: 9pt; line-height: 1.45; break-inside: avoid; }
code, .code, .math { font-family: ui-monospace, 'JetBrains Mono', 'DejaVu Sans Mono', monospace; font-variant-ligatures: none; }
.formula { text-align: center; overflow: hidden; }
.formula .katex-display { margin: 2pt 0; }
hr.rule { width: 100%; border: 0; border-top: 1.2px solid #c9c9d1; margin: 3pt 0; }
figure.picture { margin: 4pt 0; break-inside: avoid; text-align: center; }
figure.picture img { max-width: 100%; max-height: 70vh; border-radius: 6px; }
figure.picture figcaption { font-size: 0.85em; color: #55555f; margin-top: 3pt; }
figure.diagram { margin: 4pt 0; break-inside: avoid; text-align: center; }
figure.diagram img { max-width: 100%; max-height: 20cm; height: auto; object-fit: contain; }
table { border-collapse: collapse; font-size: 0.9em; min-width: 60%; break-inside: avoid; }
th { background: #ececf1; font-weight: 700; }
th, td { padding: 4px 10px; border-bottom: 1px solid #d6d6de; vertical-align: top; }
.footnote { font-size: 0.85em; color: #33333c; border-top: 1px solid #d6d6de; padding-top: 5px; }
.bookmark { display: flex; flex-direction: column; gap: 4px; padding: 10px 12px; border-radius: 10px; background: #f1f1f5; break-inside: avoid; }
.bookmark img { max-width: 100%; max-height: 200px; object-fit: cover; border-radius: 8px; }
.bookmark .b-title { font-weight: 700; font-size: 1.1em; }
.bookmark .b-url { font-size: 0.85em; color: #4a4a55; }
.b { font-weight: 700; } .i { font-style: italic; } .u { text-decoration: underline; } .s { text-decoration: line-through; }
.u.s { text-decoration: underline line-through; }
.hl { background: #ffe07a; color: #1b1b21; padding: 0 2px; border-radius: 2px; }
.code, .math { font-size: 0.9em; background: #ececf1; padding: 0 4px; border-radius: 4px; }
.math.drawn { font-family: inherit; font-size: inherit; background: none; padding: 0; }
.tag { font-weight: 500; color: #4a4a55; }
a { color: inherit; text-decoration: underline; text-underline-offset: 2px; }
sup { font-size: 0.7em; }
`;

function el<K extends keyof HTMLElementTagNameMap>(tag: K, cls = '', text: string | null = null): HTMLElementTagNameMap[K] {
	const e = document.createElement(tag);
	if (cls) e.className = cls;
	if (text != null) e.textContent = text;
	return e;
}

/** An icon of Icon.svelte: its paths are the app's own constants, never text from a note. */
function icon(name: string): SVGSVGElement {
	const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
	svg.setAttribute('viewBox', '0 0 24 24');
	svg.setAttribute('aria-hidden', 'true');
	svg.innerHTML = PATHS[name] ?? '';
	return svg;
}

function inline(tag: 'p' | 'span' | 'h2' | 'h3' | 'h4' | 'th' | 'td', segs: Seg[], cls = ''): HTMLElement {
	const e = el(tag, cls);
	const host = el('span');
	buildInline(host, segs);
	e.append(...host.childNodes);
	return e;
}

function indent(e: HTMLElement, level: number, step = 22): HTMLElement {
	if (level > 0) e.style.marginLeft = `${level * step}px`;
	return e;
}

/** The note's diagrams by their text, drawn for a print before its page is made; one that can't be is its code. */
type Diagrams = Map<string, DrawnDiagram>;

/** One block of the note as nodes, as MarkdownBlock.svelte draws it in the preview. */
function blockNode(b: DrawnBlock, diagrams: Diagrams): HTMLElement | null {
	switch (b.kind) {
		case 'H1':
			return inline('h2', b.segs);
		case 'H2':
			return inline('h3', b.segs);
		case 'H3':
			return inline('h4', b.segs, b.level > 0 ? 'small' : '');
		case 'Bullet': {
			const row = indent(el('div', 'item'), b.level);
			row.append(el('span', b.level % 2 === 1 ? 'bullet hollow' : 'bullet'), inline('span', b.segs));
			return row;
		}
		case 'Numbered': {
			const row = indent(el('div', 'item'), b.level);
			row.append(el('span', 'num', b.marker), inline('span', b.segs));
			return row;
		}
		case 'Todo': {
			const row = indent(el('div', b.done ? 'item todo done' : 'item todo'), b.level);
			const box = el('span', 'box');
			if (b.done) box.append(icon('check'));
			row.append(box, inline('span', b.segs));
			return row;
		}
		case 'Quote': {
			const lines = (b.lines ?? []).map((l) => inline('p', l));
			if (b.callout) {
				const look = calloutLook(b.callout.kind);
				const box = indent(el('div', `callout tone-${look.tone}`), b.level);
				const head = el('div', 'callout-head');
				head.append(icon(look.icon), inline('span', b.title ?? []));
				box.append(head, ...lines);
				return box;
			}
			const q = indent(el('blockquote'), b.level, 14);
			q.append(...lines);
			return q;
		}
		case 'Code': {
			const diagram = isDiagram(b) ? diagrams.get(b.raw ?? '') : undefined;
			if (diagram) {
				const fig = el('figure', 'diagram');
				const img = el('img');
				img.src = diagram.src;
				img.alt = `Diagram: ${diagramKind(b.raw ?? '')}`;
				img.style.width = `${diagram.width}px`;
				fig.append(img);
				return fig;
			}
			const pre = el('pre');
			pre.append(el('code', '', b.raw ?? ''));
			return pre;
		}
		case 'Math': {
			const box = el('div', 'formula');
			const pre = el('pre');
			pre.append(el('code', '', b.raw ?? ''));
			box.append(pre);
			// KaTeX is loaded already ([printNote]): the formula is drawn now, or stays as written
			drawFormula(b.raw ?? '', true, (f) => box.replaceChildren(f));
			return box;
		}
		case 'Rule':
			return el('hr', 'rule');
		case 'Image': {
			// a picture this page has shown is printed; one it hasn't (on its way, or never opened here) is its caption
			const fig = el('figure', 'picture');
			const url = shownPicture(pictureName(b.marker));
			const caption = b.segs.map((s) => s.text).join('');
			if (url) {
				const img = el('img');
				img.src = url;
				if (b.imageWidth) img.style.width = b.imageWidth + '%';
				img.alt = caption || 'Picture';
				fig.append(img);
			}
			if (caption || !url) fig.append(el('figcaption', '', caption || 'Picture'));
			return fig;
		}
		case 'Table': {
			if (!b.table) return null;
			const t = b.table;
			const align = (i: number) => (t.aligns[i] === 'Center' ? 'center' : t.aligns[i] === 'End' ? 'right' : 'left');
			const table = el('table');
			const head = el('tr');
			t.header.forEach((c, i) => {
				const th = inline('th', c);
				th.style.textAlign = align(i);
				head.append(th);
			});
			const thead = el('thead');
			thead.append(head);
			const tbody = el('tbody');
			for (const r of t.rows) {
				const tr = el('tr');
				r.forEach((c, i) => {
					const td = inline('td', c);
					td.style.textAlign = align(i);
					tr.append(td);
				});
				tbody.append(tr);
			}
			table.append(thead, tbody);
			return table;
		}
		case 'Footnote': {
			const row = el('div', 'footnote');
			const n = el('sup', '', String(b.level || b.marker));
			row.append(n, document.createTextNode(' '), inline('span', b.segs));
			return row;
		}
		default:
			return inline('p', b.segs);
	}
}

const hasMath = (b: DrawnBlock) =>
	b.kind === 'Math' || [b.segs, ...(b.lines ?? []), ...(b.table ? [...b.table.header, ...b.table.rows.flat()] : [])].some((segs) => segs.some((s) => s.math));

/** The note as an article: a list's title, the bookmark's site, then its blocks. */
async function noteNodes(note: PrintableNote): Promise<HTMLElement> {
	const bookmark = note.type === 'bookmark' ? readBookmark(note.body) : null;
	const parsed = parseNote(bookmark ? bookmarkNotes(note.body) : note.body);
	const refs = referencesOf(parsed);
	const blocks = parsed.blocks.map((b) => drawBlock(b, refs));
	if (blocks.some(hasMath)) await formulasReady().catch(() => undefined);
	const diagrams: Diagrams = new Map();
	for (const source of diagramSources(blocks)) {
		const d = await drawDiagram(source, PRINT_LOOK);
		if (d?.kind === 'drawn') diagrams.set(source, d);
	}

	const article = el('article', 'note');
	// a note is its text, its first heading leading (since the phone's 0.20); a list has its title over its items
	if (note.type === 'list') article.append(el('h1', 'title', note.title), el('hr', 'title-rule'));
	if (bookmark) {
		const box = el('div', 'bookmark');
		if (bookmark.imageUrl) {
			const img = el('img');
			img.src = bookmark.imageUrl;
			img.alt = '';
			img.referrerPolicy = 'no-referrer';
			box.append(img);
		}
		const link = el('a', 'b-url', bookmark.url);
		link.href = bookmark.url;
		box.append(el('span', 'b-title', bookmark.title));
		if (bookmark.description) box.append(el('span', 'b-desc', bookmark.description));
		box.append(link);
		article.append(box);
	}
	for (const b of blocks) {
		const node = blockNode(b, diagrams);
		if (node) article.append(node);
	}
	return article;
}

/** Resolves when [img] has loaded or failed, or after [ms]: a site's picture never holds the print up for long. */
function settled(img: HTMLImageElement, ms: number): Promise<void> {
	if (img.complete) return Promise.resolve();
	return new Promise((resolve) => {
		const done = () => resolve();
		img.addEventListener('load', done, { once: true });
		img.addEventListener('error', done, { once: true });
		setTimeout(done, ms);
	});
}

let current: HTMLIFrameElement | null = null;

/**
 * Prints [note] through the browser: Chrome's print dialog offers "Save as PDF". The page is made in a hidden frame,
 * with the app's stylesheets (its fonts, KaTeX's) and its own look, and goes when the dialog closes.
 */
export async function printNote(note: PrintableNote): Promise<void> {
	current?.remove();
	const article = await noteNodes(note);

	const frame = document.createElement('iframe');
	current = frame;
	frame.setAttribute('aria-hidden', 'true');
	frame.tabIndex = -1;
	frame.style.cssText = 'position:fixed;right:0;bottom:0;width:0;height:0;border:0;visibility:hidden';
	// a document of its own, in standards mode; the note goes in as nodes below
	frame.srcdoc = '<!doctype html><html lang="en"><head><meta charset="utf-8"></head><body></body></html>';
	const loaded = new Promise<void>((resolve) => frame.addEventListener('load', () => resolve(), { once: true }));
	document.body.append(frame);
	await loaded;
	const win = frame.contentWindow;
	const doc = frame.contentDocument;
	if (!win || !doc || current !== frame) return;

	doc.title = note.title;
	// the app's stylesheets bring its fonts and KaTeX's; the page's own look comes after them
	const sheets = [...document.querySelectorAll<HTMLLinkElement>('link[rel="stylesheet"]')].map((link) => {
		const copy = doc.createElement('link');
		copy.rel = 'stylesheet';
		copy.href = link.href;
		return copy;
	});
	const ready = sheets.map((s) => new Promise<void>((resolve) => {
		s.addEventListener('load', () => resolve(), { once: true });
		s.addEventListener('error', () => resolve(), { once: true });
	}));
	const style = doc.createElement('style');
	style.textContent = PRINT_CSS;
	doc.head.append(...sheets, style);
	doc.body.append(doc.adoptNode(article));
	await Promise.all(ready);
	await Promise.all([...doc.images].map((img) => settled(img, 2500)));
	// the fonts the page uses (KaTeX's among them) load once it is laid out
	void doc.body.offsetHeight;
	await doc.fonts.ready;
	if (current !== frame) return;

	// the file's name in "Save as PDF" is the page's title: the note's, while the dialog is open
	const appTitle = document.title;
	document.title = note.title;
	const cleanup = () => {
		document.title = appTitle;
		setTimeout(() => {
			frame.remove();
			if (current === frame) current = null;
		}, 0);
	};
	win.addEventListener('afterprint', cleanup, { once: true });
	win.focus();
	win.print();
}
