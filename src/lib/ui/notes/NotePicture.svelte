<script lang="ts">
	import { onDestroy, tick } from 'svelte';
	import { MIN_PICTURE_WIDTH, pictureName, pictureWidth } from '$lib/logic/notes/noteImages';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { notePictures, type PictureState } from './pictures';

	/**
	 * A picture of a note, as wide as the page, in the room its size keeps (known from the account, or 4:3 until it is)
	 * so that nothing moves when it comes; its caption under it (NotePictures.kt). One not in this browser yet is its
	 * room until it arrives from Pallino Cloud, asked again every half minute while the note is open. While the note is
	 * written its caption is a field, saved as it is typed.
	 */
	let { path, caption, width = 100, resize, recaption, leaveCaption }: {
		path: string;
		caption: string;
		width?: number;
		resize?: (width: number) => void;
		/** The caption as it is now. */
		recaption?: (caption: string) => void;
		/** Out of the caption, with the keyboard: to the picture, or [under] it. */
		leaveCaption?: (under: boolean) => void;
	} = $props();

	let frame: HTMLDivElement;
	let drag = $state<{ pointer: number; x: number; initial: number; column: number } | null>(null);
	let percent = $derived(width);

	// CodeMirror can update just the size on undo without reloading the image or losing keyboard focus.
	export function setWidth(value: number) {
		drag = null;
		percent = value;
	}

	let words = $derived(caption);
	let writing = $state(false);
	let field = $state<HTMLTextAreaElement>();
	/** The caption as it was when it was opened, for Escape. */
	let before = '';

	export function setCaption(value: string) {
		words = value;
	}

	async function writeCaption() {
		before = words;
		writing = true;
		await tick();
		field?.focus();
		field?.select();
	}

	function typed(value: string) {
		// one line in the text, whatever is pasted
		words = value.replace(/\s*\n\s*/g, ' ');
		recaption?.(words);
	}

	function captionKey(e: KeyboardEvent) {
		// the page's own keys, and the editor's, aren't for here
		e.stopPropagation();
		if (e.isComposing || (e.key !== 'Enter' && e.key !== 'Escape')) return;
		e.preventDefault();
		if (e.key === 'Escape' && words !== before) typed(before);
		writing = false;
		leaveCaption?.(e.key === 'Enter');
	}

	/* as tall as its words, where the browser doesn't do it alone (field-sizing) */
	function fitted(at: HTMLTextAreaElement, _words: string) {
		const fit = () => {
			at.style.height = 'auto';
			at.style.height = `${at.scrollHeight}px`;
		};
		if (CSS.supports('field-sizing', 'content')) return {};
		fit();
		return { update: fit };
	}

	function start(e: PointerEvent) {
		if (!e.isPrimary || e.button !== 0 || drag) return;
		(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
		drag = { pointer: e.pointerId, x: e.clientX, initial: percent, column: frame.clientWidth };
	}

	function move(e: PointerEvent) {
		if (drag?.pointer !== e.pointerId) return;
		// The picture stays centred, so both edges travel the same distance.
		percent = pictureWidth(drag.initial + (200 * (e.clientX - drag.x)) / drag.column);
	}

	function finish(e: PointerEvent) {
		if (drag?.pointer !== e.pointerId) return;
		const { initial } = drag;
		drag = null;
		if (e.type !== 'pointerup') percent = initial;
		else if (percent !== initial) resize?.(percent);
	}

	// Dragging leaves focus in the text, so Escape must be caught before the page handles it.
	$effect(() => {
		if (!drag) return;
		const cancel = (e: KeyboardEvent) => {
			if (!drag || e.key !== 'Escape') return;
			e.preventDefault();
			e.stopPropagation();
			percent = drag.initial;
			drag = null;
		};
		window.addEventListener('keydown', cancel, true);
		return () => window.removeEventListener('keydown', cancel, true);
	});

	function adjust(e: KeyboardEvent) {
		const step = e.shiftKey ? 1 : 5;
		const keys: Record<string, number> = {
			ArrowLeft: -step, ArrowDown: -step, ArrowRight: step, ArrowUp: step, Home: -100, End: 100
		};
		if (Object.hasOwn(keys, e.key) && !drag) {
			const next = pictureWidth(percent + keys[e.key]);
			if (next !== percent) resize?.(next);
		} else return;
		e.preventDefault();
		e.stopPropagation();
	}

	const pictures = notePictures();
	const file = $derived(pictureName(path));
	let shown = $state<PictureState>({ kind: 'waiting' });
	let ratio = $state(4 / 3);
	let retry: ReturnType<typeof setTimeout> | null = null;
	let gone = false;

	async function load(f: string) {
		if (!pictures) {
			shown = { kind: 'none' };
			return;
		}
		const size = await pictures.size(f);
		if (size && !gone) ratio = Math.min(4, Math.max(0.3, size.width / size.height));
		const s = await pictures.load(f);
		if (gone || f !== file) return;
		shown = s;
		if (s.kind === 'waiting') retry = setTimeout(() => void load(f), 30_000);
	}

	$effect(() => {
		const f = file;
		if (retry) clearTimeout(retry);
		void load(f);
	});
	onDestroy(() => {
		gone = true;
		if (retry) clearTimeout(retry);
	});
	const label = $derived(words.trim() || 'Picture');
</script>

<figure class="picture">
	<div class="frame" bind:this={frame}>
		<div class="media" class:dragging={!!drag} style:width={percent + '%'}>
			{#if shown.kind === 'here'}
				<img src={shown.url} alt={label} draggable="false" />
				{#if resize}
					<div
						class="grip" role="slider" tabindex="0"
						aria-label="Picture width" aria-valuemin={MIN_PICTURE_WIDTH} aria-valuemax="100"
						aria-valuenow={percent} aria-valuetext={percent + '%'}
						title="Drag to resize · Double-click for full width"
						onpointerdown={start} onpointermove={move} onpointerup={finish}
						onlostpointercapture={finish} onpointercancel={finish}
						onkeydown={adjust} ondblclick={() => resize?.(100)}
					>
						<span>{percent}%</span>
					</div>
				{/if}
				{#if recaption && !writing && !words.trim()}
					<button type="button" class="add" onclick={writeCaption}>Add a caption</button>
				{/if}
			{:else}
				<div class="room" style:aspect-ratio={ratio} role="img" aria-label={shown.kind === 'waiting' ? `${label}, on its way` : `${label}, not on this computer`}>
					<Icon name="fill" size={28} />
					<span>{shown.kind === 'waiting' ? 'On its way from Pallino Cloud' : 'Not on this computer'}</span>
				</div>
			{/if}
		</div>
	</div>
	{#if writing}
		<textarea
			class="caption" rows="1" aria-label="Caption" placeholder="Write a caption…" spellcheck="true"
			bind:this={field} use:fitted={words} value={words}
			oninput={(e) => typed(e.currentTarget.value)} onkeydown={captionKey} onblur={() => (writing = false)}
		></textarea>
	{:else if words.trim()}
		<figcaption>{#if recaption}<button type="button" class="caption" title="Edit the caption" onclick={writeCaption}>{words}</button>{:else}{words}{/if}</figcaption>
	{/if}
</figure>

<style>
	.picture {
		margin: 4px 0;
		display: flex;
		flex-direction: column;
		gap: 6px;
	}
	.media {
		/* CodeMirror preserves whitespace. Keep the space between the image and grip out of the outline. */
		white-space: normal;
		position: relative;
		margin-inline: auto;
	}
	:global(.cm-live-picture.selected) .media,
	.media:has(.grip:focus),
	.media.dragging {
		border-radius: 12px;
		outline: 2px solid var(--main);
		outline-offset: 2px;
	}
	.grip {
		position: absolute;
		top: 50%;
		right: 0;
		transform: translate(35%, -50%);
		width: 40px;
		height: 44px;
		display: grid;
		place-items: center;
		cursor: ew-resize;
		touch-action: none;
		user-select: none;
		border-radius: 12px;
		transition: opacity 120ms ease;
	}
	.grip::before {
		content: '';
		width: 6px;
		height: 28px;
		border-radius: 5px;
		background: white;
		border: 1px solid #0003;
		box-shadow: 0 1px 5px #0005;
	}
	@media (hover: hover) {
		:global(.cm-live-picture:not(.selected)) .media:not(:hover, :focus-within, .dragging) .grip {
			opacity: 0;
		}
	}
	.grip span {
		position: absolute;
		right: 34px;
		pointer-events: none;
		background: #161616d9;
		color: white;
		padding: 4px 8px;
		border-radius: 8px;
		font: 500 12px/1.4 var(--ui-font);
		font-variant-numeric: tabular-nums;
		opacity: 0;
	}
	.dragging .grip span, .grip:focus-visible span, .grip:hover span {
		opacity: 1;
	}
	img {
		display: block;
		width: 100%;
		height: auto;
		max-height: 80vh;
		object-fit: contain;
		border-radius: 12px;
		background: rgba(127, 127, 127, 0.08);
	}
	.room {
		overflow-wrap: anywhere;
		text-align: center;
		width: 100%;
		max-height: 60vh;
		border-radius: 12px;
		background: rgba(127, 127, 127, 0.12);
		display: flex;
		flex-direction: column;
		align-items: center;
		justify-content: center;
		gap: 8px;
		font-size: 14px;
		opacity: 0.8;
	}
	figcaption,
	.caption {
		font-size: 0.8em;
		text-align: center;
		opacity: 0.85;
	}
	.caption {
		display: block;
		width: 100%;
		margin: 0;
		padding: 0;
		border: 0;
		border-radius: 6px;
		background: none;
		color: inherit;
		font-family: inherit;
		line-height: inherit;
		white-space: pre-wrap;
		overflow-wrap: anywhere;
	}
	figcaption .caption {
		font-size: inherit;
		opacity: 1;
		cursor: text;
	}
	figcaption .caption:hover {
		background: color-mix(in srgb, currentColor 7%, transparent);
	}
	textarea.caption {
		resize: none;
		overflow: hidden;
		field-sizing: content;
		outline: none;
		opacity: 1;
		user-select: text;
	}
	textarea.caption::placeholder {
		color: inherit;
		opacity: 0.55;
	}
	/* over the picture, so that nothing moves when it comes */
	.add {
		position: absolute;
		bottom: 10px;
		left: 50%;
		transform: translateX(-50%);
		max-width: calc(100% - 20px);
		background: #161616d9;
		color: white;
		border: 0;
		padding: 5px 12px;
		border-radius: 8px;
		font: 500 13px/1.4 var(--ui-font);
		white-space: nowrap;
		overflow: hidden;
		text-overflow: ellipsis;
		cursor: pointer;
		transition: opacity 120ms ease;
	}
	:global(.cm-live-picture:not(.selected)) .media:not(:hover, :focus-within) .add,
	.dragging .add {
		opacity: 0;
		pointer-events: none;
	}
</style>
