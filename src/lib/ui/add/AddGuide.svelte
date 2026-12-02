<script lang="ts">
	import type { Space } from '$lib/data/spaces/Space';
	import { MODE_WORDS, shortestCommand, type AddMode } from '$lib/logic/add/AddCommands';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import Mascot from '$lib/ui/components/Mascot.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/**
	 * How to write on Add, told by Pallino: the words that steer Add itself (another kind, another space), what a task
	 * reads in what is written, and the keys. Opened with the (i) of Add, or Ctrl / there.
	 */
	let { open, space, spaces, onclose }: { open: boolean; space: Space | null; spaces: Space[]; onclose: () => void } = $props();

	const KINDS: { mode: AddMode; label: string; icon: string }[] = [
		{ mode: 'task', label: 'Task', icon: 'taskCircle' },
		{ mode: 'note', label: 'Note', icon: 'notes' },
		{ mode: 'list', label: 'List', icon: 'lists' },
		{ mode: 'bookmark', label: 'Bookmark', icon: 'bookmark' }
	];

	/** The example, a piece at a time, each marked with what it is. */
	const EXAMPLE: [string, string | null][] = [
		['Call the notary ', null],
		['tomorrow', 'day'],
		[' ', null],
		['at 5pm', 'time'],
		[' ', null],
		['!!!', 'prio'],
		[' ', null],
		['#docs', 'tag'],
		[' ', null],
		['&paperwork', 'project'],
		[' ', null],
		['@luca', 'person'],
		[' ', null],
		['~30m', 'duration']
	];

	const READS: { kind: string; icon: string; what: string; words: string[]; it?: string[]; note?: string }[] = [
		{ kind: 'day', icon: 'calendar', what: 'Day', words: ['tomorrow', 'friday', '3/12'], it: ['domani', 'venerdì'] },
		{ kind: 'time', icon: 'clock', what: 'Time', words: ['at 5pm', '17:30', 'tomorrow evening'], it: ['alle 17', 'domani sera'] },
		{ kind: 'prio', icon: 'important', what: 'Priority', words: ['!', '!!', '!!!'], note: 'On their own: !!! is urgent.' },
		{ kind: 'tag', icon: 'tag', what: 'Tags', words: ['#docs'], note: 'Three at most.' },
		{ kind: 'project', icon: 'folder', what: 'Project', words: ['&thesis'], note: 'A new one is made in the space.' },
		{ kind: 'person', icon: 'person', what: 'Person', words: ['@luca', '@me'], note: 'Nobody written? It is yours.' },
		{ kind: 'duration', icon: 'hourglass', what: 'Duration', words: ['~30m', '~1h30'] },
		{ kind: 'deadline', icon: 'deadline', what: 'Deadline', words: ['by friday'], it: ['entro venerdì'], note: 'By when, not when.' },
		{ kind: 'reminder', icon: 'bell', what: 'Reminder', words: [';evening', ';tomorrow 9am'], it: [';stasera'] },
		{ kind: 'repeat', icon: 'repeat', what: 'Repeat', words: ['every monday', 'every day'], it: ['ogni lunedì'] },
		{ kind: 'place', icon: 'place', what: 'Place', words: ['at the office'] }
	];

	const KEYS: [string[], string][] = [
		[['Enter'], 'Adds the task'],
		[['Ctrl', 'Enter'], 'Saves a note, a list or a bookmark'],
		[['↑', '↓'], 'Go through what is suggested'],
		[['Tab'], 'Writes the one chosen'],
		[['Esc'], 'Hides the suggestions, then closes Add'],
		[['N'], 'Opens Add from anywhere'],
		[['Ctrl', '/'], 'This guide, from Add']
	];

	/** The space of the example: the first one that isn't the one Add is in, as the user has it. */
	const other = $derived(spaces.find((s) => s.id !== space?.id) ?? space);
</script>

<Dialog {open} label="How to write in Add" {onclose} width={700}>
	<div class="guide" style={spaceStyle(space)}>
		<header class="hello">
			<Mascot size={132} />
			<div class="bubble">
				<h2>Hi, I’m Pallino!</h2>
				<p>Write the way you’d say it: I’ll pick out the day, the time and the rest. And a few words, typed on their own, move Add itself.</p>
			</div>
			<button type="button" class="close" aria-label="Close" onclick={onclose}><Icon name="close" size={20} /></button>
		</header>

		<section aria-labelledby="guide-switch">
			<h3 id="guide-switch">Change while you write</h3>
			<div class="cards">
				<article class="card" aria-label="Another kind">
					<h4><Icon name="layers" size={18} />Another kind</h4>
					<div class="demo">
						<span class="typed">Buy milk <b>nn</b><span class="sp">␣</span><i class="caret"></i></span>
						<Icon name="chevronRight" size={16} />
						<span class="pill"><Icon name="notes" size={15} />Note</span>
					</div>
					<ul class="kinds">
						{#each KINDS as k (k.mode)}
							<li><span class="word">{MODE_WORDS[k.mode]}<span class="sp" title="a space">␣</span></span><Icon name={k.icon} size={17} />{k.label}</li>
						{/each}
					</ul>
					<p>A word of its own, then a space: what you wrote comes along. <span class="kbd">Backspace</span> right after gives the letters back.</p>
				</article>
				<article class="card" aria-label="Another space">
					<h4><Icon name="all" size={18} />Another space</h4>
					{#if other}
						<div class="demo">
							<span class="typed">Buy milk <b>{shortestCommand(spaces, other)}</b><i class="caret"></i></span>
							<Icon name="chevronRight" size={16} />
							<span class="pill" style={spaceStyle(other)}><SpaceIcon space={other} size={15} />{other.name}</span>
						</div>
					{/if}
					<ul class="spaces">
						{#each spaces as sp (sp.id)}
							<li><span class="word">{shortestCommand(spaces, sp)}</span><SpaceIcon space={sp} size={16} /><span class="name">{sp.name}</span></li>
						{/each}
					</ul>
					<p>
						<b>/</b> or <b>\</b> and the name: the spaces show up under what you write. <span class="kbd">↑</span> <span class="kbd">↓</span> choose,
						<span class="kbd">Tab</span> or <span class="kbd">Enter</span> moves it there, and so does a space after a name only one of them has.
					</p>
				</article>
			</div>
		</section>

		<section aria-labelledby="guide-reads">
			<h3 id="guide-reads">What I read in a task</h3>
			<p class="example" aria-label="An example">
				{#each EXAMPLE as [t, k], i (i)}{#if k}<mark class={k}>{t}</mark>{:else}{t}{/if}{/each}
			</p>
			<dl class="reads">
				{#each READS as r (r.kind)}
					<div class="row {r.kind}">
						<dt><span class="dot"></span><Icon name={r.icon} size={17} />{r.what}</dt>
						<dd>
							<span class="codes">
								{#each r.words as w (w)}<code>{w}</code>{/each}
								{#if r.it}{#each r.it as w (w)}<code class="it" title="In Italian">{w}</code>{/each}{/if}
							</span>
							{#if r.note}<small>{r.note}</small>{/if}
						</dd>
					</div>
				{/each}
			</dl>
			<p class="aside"><Icon name="sparkle" size={16} />In English or in Italian, in any order: what I read shows up under the task as you write it.</p>
		</section>

		<section aria-labelledby="guide-keys">
			<h3 id="guide-keys">Keys</h3>
			<dl class="keys">
				{#each KEYS as [keys, what] (what)}
					<div>
						<dt>{#each keys as k (k)}<span class="kbd">{k}</span>{/each}</dt>
						<dd>{what}</dd>
					</div>
				{/each}
			</dl>
		</section>
	</div>
</Dialog>

<style>
	.guide {
		padding: 0 0 26px;
		--day: #3b82f6;
		--time: #0ea5e9;
		--prio: #ef4444;
		--tag: #8b5cf6;
		--project: #f59e0b;
		--person: #10b981;
		--duration: #14b8a6;
		--deadline: #f97316;
		--reminder: #ec4899;
		--repeat: #6366f1;
		--place: #84cc16;
	}
	.hello {
		position: relative;
		display: flex;
		align-items: center;
		gap: 18px;
		padding: 14px 64px 18px 18px;
		background: linear-gradient(160deg, var(--tint) 0%, var(--tint-faint) 100%);
		color: var(--ink);
	}
	.bubble {
		position: relative;
		background: var(--elevated);
		color: var(--text);
		border-radius: 20px;
		padding: 14px 18px;
		box-shadow: var(--shadow-float);
		animation: speak 0.45s 0.35s cubic-bezier(0.34, 1.56, 0.64, 1) both;
		transform-origin: 0 60%;
	}
	/* the bubble's tail, toward Pallino */
	.bubble::before {
		content: '';
		position: absolute;
		left: -8px;
		top: 50%;
		width: 16px;
		height: 16px;
		background: inherit;
		transform: translateY(-50%) rotate(45deg);
		border-radius: 3px;
	}
	.bubble h2 {
		position: relative;
		margin: 0 0 4px;
		font-size: 21px;
	}
	.bubble p {
		position: relative;
		margin: 0;
		color: var(--muted);
		line-height: 1.45;
	}
	@keyframes speak {
		from {
			opacity: 0;
			transform: scale(0.6);
		}
	}
	.close {
		position: absolute;
		top: 14px;
		right: 14px;
		width: 40px;
		height: 40px;
		border: 0;
		border-radius: 50%;
		background: transparent;
		color: var(--ink);
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.close:hover {
		background: rgba(0, 0, 0, 0.06);
	}
	section {
		padding: 0 26px;
	}
	h3 {
		margin: 24px 0 12px;
		font-size: 13px;
		color: var(--faint);
		font-weight: 600;
		text-transform: uppercase;
		letter-spacing: 0.5px;
	}
	.cards {
		display: grid;
		grid-template-columns: 1fr 1fr;
		gap: 12px;
	}
	.card {
		border: 1px solid var(--line);
		border-radius: 20px;
		padding: 16px 18px;
		display: flex;
		flex-direction: column;
		gap: 12px;
		animation: rise 0.4s ease-out both;
	}
	.card + .card {
		animation-delay: 0.08s;
	}
	@keyframes rise {
		from {
			opacity: 0;
			transform: translateY(8px);
		}
	}
	h4 {
		margin: 0;
		font-size: 16px;
		display: flex;
		align-items: center;
		gap: 8px;
	}
	h4 :global(svg) {
		color: var(--main);
	}
	.card p {
		margin: 0;
		font-size: 13.5px;
		line-height: 1.55;
		color: var(--muted);
	}
	.kinds,
	.spaces {
		list-style: none;
		margin: 0;
		padding: 0;
		display: grid;
		gap: 6px;
	}
	.kinds {
		grid-template-columns: 1fr 1fr;
	}
	.kinds li,
	.spaces li {
		display: flex;
		align-items: center;
		gap: 8px;
		font-size: 14px;
		min-width: 0;
	}
	.word {
		font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
		font-size: 13px;
		font-weight: 600;
		background: var(--tint);
		color: var(--ink);
		border-radius: 8px;
		padding: 3px 7px;
		min-width: 34px;
		text-align: center;
		flex: none;
	}
	.sp {
		opacity: 0.5;
		margin-left: 1px;
	}
	.spaces .name {
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.demo {
		display: flex;
		align-items: center;
		gap: 8px;
		flex-wrap: wrap;
		background: var(--chip);
		border-radius: 14px;
		padding: 10px 12px;
		font-size: 14px;
		color: var(--faint);
	}
	.typed {
		color: var(--text);
	}
	.typed b {
		color: var(--main);
	}
	.caret {
		display: inline-block;
		width: 2px;
		height: 1.1em;
		margin-left: 1px;
		vertical-align: text-bottom;
		background: var(--main);
		animation: caret 1s steps(1) infinite;
	}
	@keyframes caret {
		50% {
			opacity: 0;
		}
	}
	.pill {
		display: inline-flex;
		align-items: center;
		gap: 6px;
		background: var(--main);
		color: #fff;
		border-radius: 999px;
		padding: 3px 11px 3px 8px;
		font-weight: 500;
		font-size: 13px;
	}
	.pill :global(.shape) {
		fill: #fff;
	}
	.example {
		margin: 0 0 14px;
		padding: 14px 16px;
		border-radius: 16px;
		background: var(--chip);
		font-size: 16px;
		line-height: 2;
	}
	mark {
		color: color-mix(in srgb, var(--k) 62%, var(--text));
		background: color-mix(in srgb, var(--k) 16%, transparent);
		border-radius: 7px;
		padding: 2px 5px;
		font-weight: 500;
	}
	mark.day,
	.row.day {
		--k: var(--day);
	}
	mark.time,
	.row.time {
		--k: var(--time);
	}
	mark.prio,
	.row.prio {
		--k: var(--prio);
	}
	mark.tag,
	.row.tag {
		--k: var(--tag);
	}
	mark.project,
	.row.project {
		--k: var(--project);
	}
	mark.person,
	.row.person {
		--k: var(--person);
	}
	mark.duration,
	.row.duration {
		--k: var(--duration);
	}
	.row.deadline {
		--k: var(--deadline);
	}
	.row.reminder {
		--k: var(--reminder);
	}
	.row.repeat {
		--k: var(--repeat);
	}
	.row.place {
		--k: var(--place);
	}
	.reads {
		margin: 0;
		display: grid;
		grid-template-columns: 1fr 1fr;
		gap: 2px 18px;
	}
	.row {
		display: grid;
		grid-template-columns: 112px 1fr;
		align-items: baseline;
		gap: 10px;
		padding: 7px 0;
		border-bottom: 1px solid var(--line);
	}
	dt {
		display: flex;
		align-items: center;
		gap: 7px;
		font-weight: 500;
		font-size: 14px;
	}
	.row dt :global(svg) {
		color: color-mix(in srgb, var(--k) 70%, var(--text));
	}
	.dot {
		width: 6px;
		height: 6px;
		border-radius: 50%;
		background: var(--k);
		flex: none;
	}
	dd {
		margin: 0;
		min-width: 0;
	}
	.codes {
		display: flex;
		flex-wrap: wrap;
		gap: 4px;
	}
	code {
		font-size: 12.5px;
		background: color-mix(in srgb, var(--k) 13%, transparent);
		color: color-mix(in srgb, var(--k) 58%, var(--text));
		border-radius: 6px;
		padding: 1px 6px;
		white-space: nowrap;
	}
	code.it {
		background: transparent;
		box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--k) 30%, transparent);
	}
	small {
		display: block;
		margin-top: 4px;
		color: var(--faint);
		font-size: 12.5px;
	}
	.aside {
		display: flex;
		align-items: center;
		gap: 8px;
		margin: 12px 0 0;
		font-size: 13.5px;
		color: var(--muted);
	}
	.aside :global(svg) {
		color: var(--main);
		flex: none;
	}
	.keys {
		margin: 0;
		display: grid;
		grid-template-columns: 1fr 1fr;
		gap: 8px 18px;
	}
	.keys div {
		display: flex;
		align-items: center;
		gap: 10px;
		font-size: 14px;
	}
	.keys dt {
		display: flex;
		gap: 4px;
		min-width: 92px;
	}
	.keys dd {
		color: var(--muted);
	}

	@media (max-width: 860px) {
		.hello {
			padding: 8px 56px 20px 18px;
			gap: 12px;
		}
		.hello :global(.mascot) {
			width: 100px;
			height: 100px;
		}
		.close {
			top: 4px;
			right: 8px;
		}
		section {
			padding: 0 18px;
		}
		.cards,
		.reads,
		.keys {
			grid-template-columns: 1fr;
		}
		.row {
			grid-template-columns: 104px 1fr;
		}
	}
	@media (prefers-reduced-motion: reduce) {
		.bubble,
		.card,
		.caret {
			animation: none;
		}
	}
</style>
