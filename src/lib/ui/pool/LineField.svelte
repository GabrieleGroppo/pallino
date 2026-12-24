<script lang="ts">
	import type { LineMark } from '$lib/logic/pool/PoolLine';
	import { grow } from '$lib/ui/components/grow';

	/** A task written as one line, what is read in it coloured as it is typed. Enter is [onenter]. */
	let {
		value,
		marks,
		label,
		hint,
		size = 17,
		maxRows = 4,
		autofocus = false,
		el = $bindable(),
		onwrite,
		ontyped,
		oncaret,
		onenter,
		onkeydown,
		onfocus,
		onblur
	}: {
		value: string;
		marks: LineMark[];
		label: string;
		hint: string;
		size?: number;
		maxRows?: number;
		autofocus?: boolean;
		el?: HTMLTextAreaElement;
		/** What it has now; with a line break in it when a list was pasted. */
		onwrite: (text: string) => void;
		/** After [onwrite], for what is done only to what is typed. */
		ontyped?: (e: InputEvent) => void;
		/** Where the cursor is; null once it is elsewhere. */
		oncaret?: (at: number | null) => void;
		onenter: () => void;
		onkeydown?: (e: KeyboardEvent) => void;
		onfocus?: () => void;
		onblur?: () => void;
	} = $props();

	/** The words, those read as something apart. */
	const parts = $derived.by(() => {
		const out: { text: string; mark: string | null }[] = [];
		let at = 0;
		for (const m of marks) {
			if (m.start < at || m.end > value.length) continue;
			if (m.start > at) out.push({ text: value.slice(at, m.start), mark: null });
			out.push({ text: value.slice(m.start, m.end), mark: m.mark });
			at = m.end;
		}
		out.push({ text: value.slice(at), mark: null });
		return out;
	});

	const caret = (e: Event) => oncaret?.((e.currentTarget as HTMLTextAreaElement).selectionStart);

	function start(node: HTMLTextAreaElement) {
		if (!autofocus) return;
		node.focus({ preventScroll: true });
		node.setSelectionRange(node.value.length, node.value.length);
	}
</script>

<div class="field" style:font-size={`${size}px`} style:--rows={maxRows}>
	<div class="under" aria-hidden="true">{#each parts as p, i (i)}{#if p.mark}<span class="mk" data-mark={p.mark}>{p.text}</span>{:else}{p.text}{/if}{/each}&#8203;</div>
	<!-- svelte-ignore a11y_autofocus (asked for by who opens the surface it is on) -->
	<textarea
		bind:this={el}
		class="line"
		rows="1"
		{value}
		aria-label={label}
		placeholder={hint}
		{autofocus}
		enterkeyhint="done"
		autocomplete="off"
		spellcheck="false"
		use:grow={value}
		use:start
		onfocus={(e) => {
			caret(e);
			onfocus?.();
		}}
		onblur={() => {
			oncaret?.(null);
			onblur?.();
		}}
		onclick={caret}
		onkeyup={(e) => e.key.startsWith('Arrow') || e.key === 'Home' || e.key === 'End' ? caret(e) : undefined}
		oninput={(e) => {
			const node = e.currentTarget;
			caret(e);
			onwrite(node.value);
			ontyped?.(e as unknown as InputEvent);
			// a list pasted left as tasks: what is here is what is written
			if (node.value.includes('\n')) node.value = value;
		}}
		onkeydown={(e) => {
			onkeydown?.(e);
			if (e.defaultPrevented || e.key !== 'Enter' || e.isComposing) return;
			e.preventDefault();
			onenter();
		}}
	></textarea>
</div>

<style>
	.field {
		position: relative;
		flex: 1;
		min-width: 0;
		display: grid;
		line-height: 1.4;
	}
	.under,
	textarea {
		grid-area: 1 / 1;
		width: 100%;
		margin: 0;
		padding: 0;
		border: 0;
		font: inherit;
		line-height: inherit;
		letter-spacing: normal;
		white-space: pre-wrap;
		overflow-wrap: break-word;
		max-height: calc(var(--rows) * 1.4em);
	}
	.under {
		color: transparent;
		pointer-events: none;
		overflow: hidden;
	}
	textarea {
		position: relative;
		resize: none;
		background: none;
		color: var(--text);
		outline: none;
		overflow-y: auto;
		scrollbar-width: none;
	}
	textarea::placeholder {
		color: var(--muted);
		opacity: 1;
		white-space: nowrap;
		overflow: hidden;
		text-overflow: ellipsis;
	}
	.mk {
		border-radius: 4px;
		background: color-mix(in srgb, var(--hue) 20%, transparent);
		box-shadow: 0 0 0 1.5px color-mix(in srgb, var(--hue) 20%, transparent);
	}
	.mk[data-mark='Day'] { --hue: #3b82f6; }
	.mk[data-mark='Time'] { --hue: #0ea5e9; }
	.mk[data-mark='Priority'] { --hue: #ef4444; }
	.mk[data-mark='Project'] { --hue: #8b5cf6; }
	.mk[data-mark='Person'] { --hue: #10b981; }
	.mk[data-mark='Duration'] { --hue: #14b8a6; }
	.mk[data-mark='Deadline'] { --hue: #f97316; }
	.mk[data-mark='Reminder'] { --hue: #ec4899; }
	.mk[data-mark='Repeat'] { --hue: #6366f1; }
</style>
