<script lang="ts" module>
	import type { Seg } from '$lib/logic/notes/markdownInline';
	import { drawFormula } from './math';

	/**
	 * A line's pieces as DOM nodes: the text is always a text node, never HTML (Pallino's Markdown takes no HTML,
	 * docs/MARKDOWN.md). Built with plain DOM calls rather than a template per piece: a paragraph of thousands of
	 * styled words (a note of 150 KB) costs a loop, not thousands of reactive blocks. A link opens in a new tab, only
	 * for http(s), mailto and tel (webAddress keeps no other).
	 */
	export function build(target: HTMLElement, segs: Seg[], ontag?: (tag: string) => void) {
		const nodes: Node[] = [];
		for (const s of segs) {
			let cls = '';
			if (s.bold) cls += ' b';
			if (s.italic) cls += ' i';
			if (s.underline) cls += ' u';
			if (s.strike) cls += ' s';
			if (s.highlight) cls += ' hl';
			if (s.code) cls += ' code';
			if (s.math) cls += ' math';
			if (s.tag) cls += ' tag';
			cls = cls.trim();
			let el: HTMLElement | null = null;
			if (s.link) {
				const a = document.createElement('a');
				a.href = s.link;
				a.target = '_blank';
				a.rel = 'noopener noreferrer nofollow';
				a.addEventListener('click', (e) => e.stopPropagation());
				el = a;
			} else if (s.footnote) el = document.createElement('sup');
			else if (s.tag && ontag) {
				const b = document.createElement('button');
				b.type = 'button';
				b.classList.add('tag-btn');
				const tag = s.text.slice(1);
				b.addEventListener('click', (e) => {
					e.stopPropagation();
					ontag(tag);
				});
				el = b;
			} else if (cls) el = document.createElement('span');
			if (!el) {
				nodes.push(document.createTextNode(s.text));
				continue;
			}
			if (cls) el.className += (el.className ? ' ' : '') + cls;
			el.textContent = s.text;
			if (s.math) {
				// as written ("$x^2$") until KaTeX draws it, and if it can't
				const host = el;
				host.textContent = '$' + s.text + '$';
				drawFormula(s.text, false, (f) => {
					host.replaceChildren(f);
					host.classList.add('drawn');
				});
			}
			nodes.push(el);
		}
		target.replaceChildren(...nodes);
	}

	interface Params {
		segs: Seg[];
		ontag?: (tag: string) => void;
	}

	function pieces(node: HTMLElement, p: Params) {
		build(node, p.segs, p.ontag);
		return {
			update(next: Params) {
				if (next.segs !== p.segs || next.ontag !== p.ontag) build(node, next.segs, next.ontag);
				p = next;
			}
		};
	}
</script>

<script lang="ts">
	let { segs, ontag = undefined }: { segs: Seg[]; ontag?: (tag: string) => void } = $props();
</script>

<span class="inline" use:pieces={{ segs, ontag }}></span>

<style>
	.inline :global(.b) {
		font-weight: 700;
	}
	.inline :global(.i) {
		font-style: italic;
	}
	.inline :global(.u) {
		text-decoration: underline;
	}
	.inline :global(.s) {
		text-decoration: line-through;
	}
	.inline :global(.u.s) {
		text-decoration: underline line-through;
	}
	.inline :global(.hl) {
		background: var(--highlight);
		color: #1b1b21;
		padding: 0 2px;
		border-radius: 2px;
	}
	.inline :global(.code),
	.inline :global(.math) {
		font-family: ui-monospace, 'JetBrains Mono', 'DejaVu Sans Mono', monospace;
		font-size: 0.9em;
		background: color-mix(in srgb, currentColor 12%, transparent);
		padding: 1px 5px;
		border-radius: 6px;
	}
	.inline :global(.math.drawn) {
		font-family: inherit;
		font-size: inherit;
		background: none;
		padding: 0;
	}
	.inline :global(.tag) {
		opacity: 0.85;
		font-weight: 500;
	}
	.inline :global(a) {
		color: inherit;
		text-decoration: underline;
		text-underline-offset: 2px;
	}
	.inline :global(sup) {
		font-size: 0.7em;
	}
	.inline :global(.tag-btn) {
		border: 0;
		background: none;
		padding: 0;
		color: inherit;
		font: inherit;
	}
</style>
