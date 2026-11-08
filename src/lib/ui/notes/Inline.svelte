<script lang="ts">
	import type { Seg } from '$lib/logic/notes/markdownInline';

	/**
	 * A line's pieces as DOM nodes, each with its styles: the text is always text, never HTML (Pallino's Markdown takes
	 * no HTML, docs/MARKDOWN.md). A link opens in a new tab, only for http(s), mailto and tel.
	 */
	let { segs, ontag = undefined }: { segs: Seg[]; ontag?: (tag: string) => void } = $props();

	function cls(s: Seg): string {
		let c = '';
		if (s.bold) c += ' b';
		if (s.italic) c += ' i';
		if (s.underline) c += ' u';
		if (s.strike) c += ' s';
		if (s.highlight) c += ' hl';
		if (s.code) c += ' code';
		if (s.math) c += ' math';
		if (s.tag) c += ' tag';
		return c.trim();
	}
</script>

{#each segs as s, i (i)}{#if s.link}<a
			class={cls(s)}
			href={s.link}
			target="_blank"
			rel="noopener noreferrer nofollow"
			onclick={(e) => e.stopPropagation()}>{s.text}</a
		>{:else if s.footnote}<sup class="fn">{s.text}</sup>{:else if s.tag && ontag}<button
			type="button"
			class="tag-btn {cls(s)}"
			onclick={(e) => {
				e.stopPropagation();
				ontag?.(s.text.slice(1));
			}}>{s.text}</button
		>{:else if cls(s)}<span class={cls(s)}>{s.text}</span>{:else}{s.text}{/if}{/each}

<style>
	.b {
		font-weight: 700;
	}
	.i {
		font-style: italic;
	}
	.u {
		text-decoration: underline;
	}
	.s {
		text-decoration: line-through;
	}
	.u.s {
		text-decoration: underline line-through;
	}
	.hl {
		background: var(--highlight);
		color: #1b1b21;
		padding: 0 2px;
		border-radius: 2px;
	}
	.code,
	.math {
		font-family: ui-monospace, 'JetBrains Mono', 'DejaVu Sans Mono', monospace;
		font-size: 0.9em;
		background: color-mix(in srgb, currentColor 12%, transparent);
		padding: 1px 5px;
		border-radius: 6px;
	}
	.math {
		font-style: italic;
	}
	.tag {
		opacity: 0.85;
		font-weight: 500;
	}
	a {
		color: inherit;
		text-decoration: underline;
		text-underline-offset: 2px;
	}
	.fn {
		font-size: 0.7em;
	}
	.tag-btn {
		border: 0;
		background: none;
		padding: 0;
		color: inherit;
		font: inherit;
	}
</style>
