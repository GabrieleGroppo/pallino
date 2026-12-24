import { pictureName } from '$lib/logic/notes/noteImages';
import { drawnNote, type DrawnBlock } from '$lib/logic/notes/preview';
import type { Seg } from '$lib/logic/notes/markdownInline';
import { inlineNodes } from './inline';
import { shownPicture } from './pictures';

/*
 * A note as a page to print, or a PDF (logic/notes/NoteHtml.kt): its blocks as the note draws them, black on white, in a
 * frame of its own the browser's print takes. Built with DOM calls: the text is always a text node, never HTML. No title
 * is over it, as on its page: its name is the document's, and the PDF's file.
 */

export interface PrintableNote {
	title: string;
	body: string;
}

const PRINT_CSS = `
@page { margin: 18mm 16mm; }
html, body { height: auto; margin: 0; background: #fff; color: #111; }
body { font-family: system-ui, -apple-system, 'Segoe UI', sans-serif; font-size: 12pt; line-height: 1.45; overflow-wrap: anywhere;
  -webkit-print-color-adjust: exact; print-color-adjust: exact; }
h1 { font-size: 18pt; } h2 { font-size: 15pt; } h3 { font-size: 13pt; }
h1, h2, h3 { line-height: 1.25; margin: 12pt 0 6pt; break-after: avoid; }
body > :first-child { margin-top: 0; }
p { margin: 0 0 6pt; } p.item { margin: 0 0 3pt; display: flex; gap: 6pt; }
p.item > :first-child { flex: none; }
blockquote { margin: 6pt 0; padding: 2pt 10pt; border-left: 3pt solid #999; color: #333; }
blockquote blockquote { margin: 0; } blockquote.joined { margin-top: -6pt; }
pre { background: #f4f4f4; padding: 8pt; white-space: pre-wrap; font-size: 10pt; margin: 6pt 0; }
code { font-family: ui-monospace, 'DejaVu Sans Mono', monospace; background: #f4f4f4; padding: 0 2pt; }
figure { margin: 8pt 0; text-align: center; break-inside: avoid; }
figure img { max-width: 100%; max-height: 20cm; }
figcaption { font-size: 10pt; color: #444; margin-top: 3pt; }
hr { border: 0; border-top: 1px solid #bbb; margin: 8pt 0; }
a { color: #0645ad; }
`;

function el(tag: string, cls = '', ...inside: (Node | string)[]): HTMLElement {
	const e = document.createElement(tag);
	if (cls) e.className = cls;
	e.append(...inside);
	return e;
}

/** An item of a list: its mark, and its words beside it. */
function item(mark: string, segs: Seg[], done = false): HTMLElement {
	return el('p', 'item', el('span', '', mark), el(done ? 's' : 'span', '', ...inlineNodes(segs)));
}

function blockNode(b: DrawnBlock): HTMLElement {
	switch (b.kind) {
		case 'H1':
			return el('h1', '', ...inlineNodes(b.segs));
		case 'H2':
			return el('h2', '', ...inlineNodes(b.segs));
		case 'H3':
			return el('h3', '', ...inlineNodes(b.segs));
		case 'Bullet':
			return item('•', b.segs);
		case 'Numbered':
			return item(b.marker, b.segs);
		case 'Todo':
			return item(b.done ? '☑' : '☐', b.segs, b.done);
		case 'Quote': {
			// a line for each quote it is in, that goes on from the one above when nothing is between them
			const outer = el('blockquote', b.joined ? 'joined' : '');
			let q = outer;
			for (let i = 0; i < b.level; i++) q = q.appendChild(el('blockquote'));
			q.append(...(b.lines ?? []).map((l) => el('p', '', ...inlineNodes(l))));
			return outer;
		}
		case 'Code':
			return el('pre', '', el('code', '', b.raw ?? ''));
		case 'Rule':
			return el('hr');
		case 'Image': {
			// a picture this page has shown is printed; one it hasn't (on its way, or never opened here) is its caption
			const url = shownPicture(pictureName(b.marker));
			const caption = b.segs.map((s) => s.text).join('');
			const fig = el('figure');
			if (url) {
				const img = document.createElement('img');
				img.src = url;
				img.alt = caption || 'Picture';
				if (b.imageWidth) img.style.width = `${b.imageWidth}%`;
				fig.append(img);
			}
			if (caption || !url) fig.append(el('figcaption', '', caption || 'Picture'));
			return fig;
		}
		default:
			return el('p', '', ...inlineNodes(b.segs));
	}
}

function noteNodes(body: string): HTMLElement[] {
	return drawnNote(body).map((b) => {
		const node = blockNode(b);
		if (b.level > 0 && b.kind !== 'Quote') node.style.marginLeft = `${b.level * 1.4}em`;
		return node;
	});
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
 * Prints [note] through the browser: Chrome's print dialog offers "Save as PDF". The page is made in a hidden frame and
 * goes when the dialog closes.
 */
export async function printNote(note: PrintableNote): Promise<void> {
	current?.remove();
	const blocks = noteNodes(note.body);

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
	const style = doc.createElement('style');
	style.textContent = PRINT_CSS;
	doc.head.append(style);
	doc.body.append(...blocks.map((b) => doc.adoptNode(b)));
	await Promise.all([...doc.images].map((img) => settled(img, 2500)));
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
