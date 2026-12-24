<script lang="ts">
	import { tick, untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import { carried, MODE_WORDS, modeWordAt, type AddMode } from '$lib/logic/add/AddCommands';
	import { tagKey } from '$lib/logic/pool/PoolLine';
	import { projectSlug } from '$lib/logic/tasks/TaskLanguage';
	import { isoDate, isoTime, parseIsoDate, parseIsoTime } from '$lib/logic/time';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref } from '$lib/ui/navigation';
	import FormatBar from '$lib/ui/notes/FormatBar.svelte';
	import NoteEditor from '$lib/ui/notes/NoteEditor.svelte';
	import NoteShortcuts from '$lib/ui/notes/NoteShortcuts.svelte';
	import { NoteWriting, type NoteEditorHandle } from '$lib/ui/notes/NoteWriting.svelte';
	import NoteWritingPanels from '$lib/ui/notes/NoteWritingPanels.svelte';
	import LineField from '$lib/ui/pool/LineField.svelte';
	import SmallMenu from '$lib/ui/pool/SmallMenu.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import AddGuide from './AddGuide.svelte';
	import { taskParts, type PartChoice, type TaskPart } from './taskParts';

	/**
	 * Add on a wide window: a task or a note, written over the page. A task is one line, what is read in it coloured, with
	 * one bar of all it can have: each button opens its choices over the bar, and they write on the line what could be
	 * typed. A note is written as on its page.
	 */
	const { app, vm, add, toast } = shell();

	const MODES: { id: AddMode; label: string; icon: string }[] = [
		{ id: 'task', label: 'Task', icon: 'taskCircle' },
		{ id: 'note', label: 'Note', icon: 'notes' }
	];
	const task = $derived(add.mode === 'task');
	const space = $derived(add.target?.space ?? null);
	/** The project it goes in: the one written, or the page's. */
	const project = $derived(add.target?.name == null ? null : projectSlug(add.target.name));
	const tags = $derived(vm.pool.tagsIn({ space: space?.id ?? null, tag: null }));

	let field = $state<HTMLTextAreaElement>();
	let editor = $state<NoteEditorHandle>();
	let bar = $state<{ pickPictures(): void }>();
	let spaces = $state<{ anchor: HTMLElement; keys: boolean } | null>(null);
	let guideOpen = $state(false);

	/** The cursor back in what is being written, where it is after a choice. */
	async function back() {
		await tick();
		if (!task) return editor?.focus();
		const at = add.caret ?? add.text.length;
		field?.focus();
		field?.setSelectionRange(at, at);
	}

	// ---- the bar: what the task has, or can ----
	const parts = $derived(taskParts(add.line, tags, space, vm.today, vm.now).filter((p) => p.label !== 'Project'));
	/** The part whose choices are open over the bar. */
	let opened = $state<string | null>(null);
	const part = $derived<TaskPart | null>(parts.find((p) => p.label === opened) ?? null);
	$effect(() => {
		// another kind, or Add closed: they go
		void [add.mode, add.open];
		untrack(() => {
			opened = null;
			spaces = null;
			cleared = null;
		});
	});

	function put(text: string) {
		add.put(text);
		opened = null;
		void back();
	}

	function pickedIn(c: PartChoice, value: string) {
		if (c.pick?.kind === 'date') {
			const day = parseIsoDate(value);
			// a year being typed is not one yet
			if (day != null && day >= vm.today - 366) put(c.pick.put(day));
		} else if (c.pick) {
			const time = parseIsoTime(value);
			if (time != null) put(c.pick.put(time));
		}
	}

	function chooseProject(slug: string | null) {
		opened = null;
		if (task) return put(add.line.put({ edit: (l) => l.inProject(slug) }));
		add.noteProject = slug;
		void back();
	}

	// ---- what is typed: the offers under it, "/uni" and the words that turn it into the other kind ----
	/** The one Tab or Enter takes: a space from the start; another only once the arrows choose it, so Enter still adds. */
	let chosen = $state<number | null>(null);
	const offered = $derived(add.offers ? `${add.offers.kind} ${add.offers.items.map((o) => o.key).join(' ')}` : '');
	$effect.pre(() => {
		void offered;
		untrack(() => (chosen = add.offers?.kind === 'space' ? 0 : null));
	});

	/** The other kind, asked for by a word: what it was, to give the word back with Backspace right after. */
	let switched = $state.raw<{ mode: AddMode; text: string; body: string } | null>(null);
	/** A word given back is a word. */
	let kept = '';

	function turnInto(mode: AddMode, moved: string, was: { text: string; body: string }) {
		switched = { mode: add.mode, ...was };
		if (mode === 'note') {
			add.text = '';
			add.body = carried(add.body, moved);
		} else {
			add.body = '';
			add.put(carried(add.text, moved.replace(/\s*\n+\s*/g, ' ')));
		}
		add.mode = mode;
		if (mode === 'task') void back();
	}

	function undoSwitch() {
		if (!switched) return;
		kept = switched.mode === 'task' ? switched.text : switched.body;
		[add.text, add.body, add.mode] = [switched.text, switched.body, switched.mode];
		add.caret = add.text.length;
		switched = null;
		void back();
	}

	/** Right after means right after: any other key, and Backspace is Backspace again. True when the key was this one. */
	function backspaced(e: KeyboardEvent): boolean {
		if (!switched || ['Shift', 'Control', 'Meta', 'Alt', 'CapsLock'].includes(e.key)) return false;
		if (e.key === 'Backspace' && !e.ctrlKey && !e.metaKey && !e.shiftKey && !e.altKey) {
			e.preventDefault();
			e.stopPropagation();
			undoSwitch();
			return true;
		}
		switched = null;
		return false;
	}

	function onTyped(e: InputEvent) {
		if (!add.text.startsWith(kept)) kept = '';
		if (!e.inputType.startsWith('insert') || e.inputType === 'insertFromPaste' || e.inputType === 'insertFromDrop' || add.caret == null) return;
		if (add.goSaid()) return void back();
		const word = modeWordAt(add.text, add.caret);
		if (!word || word.mode !== 'note' || (kept !== '' && add.text.startsWith(kept))) return;
		const { text, body } = add;
		turnInto('note', word.text, { text: text.slice(0, word.cursor) + word.word + text.slice(word.cursor + word.word.length + 1), body });
	}

	/** "tt " as the first thing of a note makes it a task; further on the letters are words. */
	function onNoteTyped(next: string) {
		const before = add.body;
		add.body = next;
		if (!next.startsWith(kept)) kept = '';
		const at = editor?.current?.();
		if (!at || at.from !== at.to || next.length !== before.length + 1 || next[at.from - 1] !== ' ') return;
		const word = modeWordAt(next, at.from);
		if (!word || word.mode !== 'task' || next.slice(0, word.cursor).trim() !== '' || (kept !== '' && next.startsWith(kept))) return;
		turnInto('task', word.text, { text: add.text, body: before });
	}

	function onkeydown(e: KeyboardEvent) {
		if (e.isComposing || backspaced(e)) return;
		if ((e.ctrlKey || e.metaKey) && !e.altKey) {
			const key = e.key.toLowerCase();
			const does = key === 'z' ? (e.shiftKey ? 'redo' : 'undo') : key === 'y' ? 'redo' : null;
			if (!does) return;
			e.preventDefault();
			add[does]();
			return void back();
		}
		const n = add.offers?.items.length;
		if (!n || e.altKey) return;
		const does: (() => void) | undefined = {
			ArrowDown: () => (chosen = chosen == null ? 0 : (chosen + 1) % n),
			ArrowUp: () => (chosen = chosen == null ? n - 1 : (chosen - 1 + n) % n),
			Tab: e.shiftKey ? undefined : () => take(chosen ?? 0),
			Enter: chosen == null ? undefined : () => take(chosen!),
			// they go, Add stays: a cancelled key doesn't close the window
			Escape: () => add.hideOffers()
		}[e.key];
		if (!does) return;
		e.preventDefault();
		e.stopPropagation();
		does();
	}

	function take(i: number) {
		add.take(i);
		void back();
	}

	// ---- all of it: cleared, saved ----
	let cleared = $state.raw<{ text: string; body: string } | null>(null);
	function clear() {
		cleared = { text: add.text, body: add.body };
		if (task) add.put('');
		else add.body = '';
		opened = null;
		void back();
	}
	function undoClear() {
		if (!cleared) return;
		if (task) add.put(cleared.text);
		else add.body = cleared.body;
		cleared = null;
		void back();
	}

	async function save() {
		switched = cleared = null;
		opened = null;
		kept = '';
		// a note is one at a time; the next task doesn’t wait for the one before
		if (!add.ready || (add.saving && !task)) return;
		if (task) {
			void add.addTask();
			return back();
		}
		if (writing.adding) return;
		const id = await add.addNote();
		if (id == null) return toast('Couldn’t save the note. It is still here: try again');
		add.open = false;
		await goto(noteHref(id));
	}

	// ---- a note is written as on its page: the same editor, bar and mechanics (NoteWriting) ----
	const writing = new NoteWriting({
		app,
		editor: () => editor,
		text: () => add.body,
		space: () => space?.id ?? null,
		spaceName: (id) => vm.pool.spaces.find((s) => s.id === id)?.name,
		canInsert: () => add.open && add.mode === 'note',
		toast
	});
	$effect(() => (add.open && !task ? writing.watchTemplates() : undefined));
	/** Where the cursor starts in a note: after what is there already. */
	const end = $derived.by(() => {
		void [add.open, add.mode];
		const lines = untrack(() => add.body).split('\n');
		return { line: lines.length - 1, column: lines.at(-1)!.length, top: 0 };
	});
</script>

<Dialog open={add.open} label="Add" onclose={() => (add.open = false)} width={820} radius={20}>
	<!-- svelte-ignore a11y_no_noninteractive_element_interactions (its keys, wherever the cursor is in it) -->
	<form
		class="add"
		style={spaceStyle(space)}
		onsubmit={(e) => {
			e.preventDefault();
			void save();
		}}
		onkeydown={(e) => {
			if (!(e.ctrlKey || e.metaKey) || e.altKey) return;
			if (e.key === 'Enter') void save();
			else if (e.key === '/') guideOpen = true;
			else return;
			e.preventDefault();
			e.stopPropagation();
		}}
	>
		<div class="top">
			{#if space}
				<button
					type="button"
					class="space"
					aria-label={`Space: ${space.name}`}
					aria-haspopup="menu"
					aria-expanded={spaces != null}
					title="Space (/ and its name)"
					onclick={(e) => (spaces = spaces ? null : { anchor: e.currentTarget, keys: e.detail === 0 })}
				>
					<SpaceIcon {space} size={18} /><span class="name">{space.name}</span><Icon name="chevronDown" size={16} />
				</button>
			{/if}
			<div class="modes" role="radiogroup" aria-label="What to add">
				{#each MODES as m (m.id)}
					<button
						type="button"
						role="radio"
						aria-checked={add.mode === m.id}
						title={`${m.label} (type “${MODE_WORDS[m.id]}” and a space)`}
						onclick={() => {
							switched = null;
							add.mode = m.id;
							void back();
						}}><Icon name={m.icon} size={18} />{m.label}</button
					>
				{/each}
			</div>
			<button type="button" class="round" aria-label="How to write here" title="How to write here (Ctrl /)" aria-keyshortcuts="Control+/" onclick={() => (guideOpen = true)}
				><Icon name="info" size={20} /></button
			>
			<button type="button" class="round" aria-label="Close" title="Close (Esc)" onclick={() => (add.open = false)}><Icon name="close" size={20} /></button>
		</div>

		<div class="body">
			{#if task}
				<div class="task-field">
					<LineField
						bind:el={field}
						value={add.text}
						marks={add.line.marks}
						label="Task"
						hint="Call the notary tomorrow at 5pm !!! #paperwork"
						size={18}
						maxRows={6}
						autofocus
						onwrite={(t) => {
							cleared = null;
							add.write(t);
						}}
						ontyped={onTyped}
						oncaret={(at) => (add.caret = at)}
						onenter={() => void save()}
						{onkeydown}
					/>
				</div>
			{:else}
				<div class="note-text" data-scroller role="presentation" onkeydowncapture={(e) => void backspaced(e)}>
					<NoteEditor
						bind:this={editor}
						text={add.body}
						start={end}
						onchange={(t) => {
							cleared = null;
							onNoteTyped(t);
						}}
						placeholder="Write freely"
						oncursor={writing.onCursor}
						onformat={(f) => (writing.formatting = f)}
						onpictures={writing.addPictures}
						live={writing.live}
						slash={() => writing.slash(() => bar?.pickPictures())}
					/>
				</div>
			{/if}
		</div>

		<!-- over the bar: a button's choices, or what the word being typed may be -->
		{#if opened === 'Project'}
			<div class="choices" role="group" aria-label="Project">
				<button type="button" class="choice" aria-pressed={project == null} onclick={() => chooseProject(null)}>None</button>
				{#each tags as t (t.key)}
					<button type="button" class="choice" aria-pressed={project != null && tagKey(project) === t.key} onclick={() => chooseProject(t.slug)}>#{t.slug}</button>
				{/each}
			</div>
		{:else if part}
			<div class="choices" role="group" aria-label={part.label}>
				{#each part.choices() as c (c.label)}
					{#if c.pick}
						{@const pick = c.pick}
						<!-- the browser's own calendar or clock, over the words that ask for it -->
						<label class="choice" class:on={c.on}
							>{c.label}<input
								type={pick.kind}
								aria-label={`${part.label}: ${c.label}`}
								value={pick.kind === 'date' ? (pick.value == null ? '' : isoDate(pick.value)) : pick.value == null ? '' : isoTime(pick.value)}
								onclick={(e) => {
									try {
										e.currentTarget.showPicker();
									} catch {
										// the browser opens its own
									}
								}}
								onchange={(e) => pickedIn(c, e.currentTarget.value)}
							/></label
						>
					{:else}
						<button type="button" class="choice" aria-pressed={c.on} onclick={() => put(c.text!())}>{c.label}</button>
					{/if}
				{/each}
				{#if part.said != null}<button type="button" class="choice quiet" onclick={() => put(part.without())}><Icon name="close" size={14} />None</button>{/if}
			</div>
		{:else if task && add.offers}
			<div class="choices" role="listbox" aria-label="What it may be">
				{#each add.offers.items as o, i (o.key)}
					{@const of = vm.pool.space(o.space)}
					<button
						type="button"
						role="option"
						tabindex="-1"
						class="choice"
						class:tinted={of}
						aria-selected={i === chosen}
						style={of ? spaceStyle(of) : undefined}
						onpointerdown={(e) => e.preventDefault()}
						onclick={() => take(i)}
						>{#if of && o.insert == null}<SpaceIcon space={of} size={16} />{/if}{o.label}</button
					>
				{/each}
				<span class="hint"><span class="kbd">Tab</span> {add.offers.kind === 'space' ? 'moves it there' : 'writes it'}</span>
			</div>
		{:else if !task && writing.shortcuts}
			<div class="choices"><NoteShortcuts {writing} /></div>
		{/if}

		<div class="status">
			{#if switched}
				<span class="hint" role="status">Now a {add.mode}</span>
				<button type="button" class="ghost" onclick={undoSwitch}><Icon name="undo" size={16} />Undo</button>
			{:else}
				<span class="hint"
					>{task ? 'Enter adds it' : 'Ctrl Enter saves it'}{#if task && add.target?.fresh && project}<span role="status">, in a new project <b>#{project}</b></span>{/if}</span
				>
				{#if add.writing}<button type="button" class="ghost" onclick={clear}><Icon name="trash" size={16} />Clear</button>
				{:else if cleared}<button type="button" class="ghost" onclick={undoClear}><Icon name="undo" size={16} />Undo clear</button>{/if}
			{/if}
		</div>

		<div class="barrow">
			<div class="bar" role="toolbar" aria-label={task ? 'All a task can have' : 'Note'}>
				{#if tags.length > 0 || project != null}
					<button
						type="button"
						class="tool"
						class:set={project != null}
						class:open={opened === 'Project'}
						aria-label={`Project: ${project == null ? 'none' : `#${project}`}`}
						aria-expanded={opened === 'Project'}
						title={project == null ? 'Project (#)' : `Project: #${project}`}
						onpointerdown={(e) => e.preventDefault()}
						onclick={() => (opened = opened === 'Project' ? null : 'Project')}><Icon name="folder" size={18} />{#if project != null}<span class="value">#{project}</span>{/if}</button
					>
				{/if}
				{#if task}
					{#each parts as p (p.label)}
						<button
							type="button"
							class="tool"
							class:set={p.said != null}
							class:open={opened === p.label}
							aria-label={`${p.label}: ${p.said ?? 'none'}`}
							aria-expanded={opened === p.label}
							title={p.said == null ? p.label : `${p.label}: ${p.said}`}
							onpointerdown={(e) => e.preventDefault()}
							onclick={() => (opened = opened === p.label ? null : p.label)}><Icon name={p.icon} size={18} />{#if p.said != null}<span class="value">{p.short ?? p.said}</span>{/if}</button
						>
					{/each}
					<span class="gap"></span>
					<button type="button" class="tool" aria-label="Undo" title="Undo (Ctrl Z)" disabled={!add.canUndo} onpointerdown={(e) => e.preventDefault()} onclick={() => (add.undo(), back())}><Icon name="undo" size={18} /></button>
					<button type="button" class="tool" aria-label="Redo" title="Redo (Ctrl Y)" disabled={!add.canRedo} onpointerdown={(e) => e.preventDefault()} onclick={() => (add.redo(), back())}><Icon name="redo" size={18} /></button>
				{:else}
					<div class="format"><FormatBar bind:this={bar} state={writing.formatting} busy={writing.adding} oncommand={(c) => editor?.format(c)} onpictures={writing.addPictures} /></div>
				{/if}
			</div>
			<button type="submit" class="send" disabled={!add.ready || writing.adding} title={task ? 'Add task (Enter)' : 'Save (Ctrl Enter)'}><Icon name="arrowUp" size={21} strokeWidth={2.2} />{task ? 'Add task' : 'Save note'}</button>
		</div>
	</form>
	{#if spaces}
		<SmallMenu
			anchor={spaces.anchor}
			label="Space"
			keys={spaces.keys}
			choices={vm.pool.spaces.map((s) => ({
				label: s.name,
				space: s,
				on: s.id === space?.id,
				onpick: () => {
					add.picked = s.id;
					spaces = null;
					void back();
				}
			}))}
			onclose={() => (spaces = null)}
		/>
	{/if}
</Dialog>

<AddGuide
	open={guideOpen}
	{space}
	onclose={() => {
		guideOpen = false;
		void back();
	}}
/>
<NoteWritingPanels {writing} />

<style>
	.add {
		display: flex;
		flex-direction: column;
	}
	.top {
		padding: 16px 20px;
		background: var(--backdrop);
		display: flex;
		align-items: center;
		gap: 10px;
	}
	.space,
	.round {
		height: 42px;
		border: 0;
		border-radius: 10px;
		background: var(--neutral-container);
		color: var(--text);
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.space {
		max-width: 260px;
		padding: 0 12px 0 14px;
		gap: 10px;
		font-size: 15px;
		font-weight: 600;
		flex: 0 1 auto;
		min-width: 0;
	}
	.round {
		width: 42px;
	}
	.space:hover,
	.round:hover {
		background: var(--handle);
	}
	.name {
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.modes {
		margin-left: auto;
		padding: 3px;
		border-radius: 10px;
		background: var(--neutral-container);
		display: flex;
		gap: 2px;
	}
	.modes button {
		height: 36px;
		padding: 0 14px 0 12px;
		border: 0;
		border-radius: 7px;
		background: none;
		color: var(--text);
		font-size: 15px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 7px;
	}
	.modes button[aria-checked='true'] {
		background: var(--main);
		color: #fff;
	}
	.body {
		padding: 20px 24px 8px;
	}
	.task-field,
	.note-text {
		border-radius: 12px;
		background: var(--chip);
	}
	.task-field {
		padding: 14px 16px;
	}
	.task-field:focus-within,
	.note-text:focus-within {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	/* a note's editor, as on its page, on the field's ground */
	.note-text {
		--ground: var(--chip);
		--md-size: 17px;
		height: clamp(240px, 44dvh, 480px);
		overflow-y: auto;
		padding: 12px 18px;
		display: flex;
		flex-direction: column;
		scrollbar-width: thin;
	}
	.note-text :global(.cm-content) {
		/* the last line can come up to the middle of the field */
		padding-bottom: 120px;
		min-height: 200px;
	}
	.choices {
		margin: 4px 24px 0;
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 6px;
	}
	.choice {
		position: relative;
		height: 34px;
		padding: 0 13px;
		border: 1px solid var(--handle);
		border-radius: 9px;
		background: var(--elevated);
		color: var(--text);
		font-size: 14px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 7px;
	}
	.choice:hover,
	.choice:focus-within {
		border-color: var(--main);
	}
	.choice.tinted {
		color: var(--ink);
	}
	.choice[aria-pressed='true'],
	.choice[aria-selected='true'],
	.choice.on {
		background: var(--main);
		border-color: var(--main);
		color: #fff;
	}
	.choice[aria-selected='true'] :global(.shape) {
		fill: #fff;
	}
	.quiet {
		color: var(--muted);
	}
	.choice input {
		position: absolute;
		inset: 0;
		width: 100%;
		height: 100%;
		padding: 0;
		border: 0;
		opacity: 0;
		cursor: pointer;
	}
	.status {
		min-height: 34px;
		padding: 8px 24px 0;
		display: flex;
		align-items: center;
		gap: 8px;
	}
	.hint {
		color: var(--faint);
		font-size: 13.5px;
	}
	.hint b {
		color: var(--ink);
		font-weight: 600;
	}
	.status .hint {
		margin-right: auto;
	}
	.ghost {
		height: 32px;
		padding: 0 12px;
		border: 0;
		border-radius: 8px;
		background: var(--chip);
		color: var(--text);
		font-size: 13.5px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 6px;
	}
	.ghost:hover {
		background: var(--neutral-container);
	}
	/* the bar, and the button that adds on its level, always in reach */
	.barrow {
		padding: 10px 24px 22px;
		display: flex;
		align-items: center;
		gap: 10px;
	}
	.bar {
		flex: 1;
		min-width: 0;
		padding: 4px;
		border-radius: 12px;
		background: var(--chip);
		display: flex;
		align-items: center;
		gap: 3px;
	}
	.gap {
		flex: 1;
	}
	.tool {
		height: 38px;
		min-width: 36px;
		padding: 0 9px;
		border: 0;
		border-radius: 8px;
		background: none;
		color: var(--text);
		font-size: 13.5px;
		font-weight: 500;
		white-space: nowrap;
		display: flex;
		align-items: center;
		justify-content: center;
		gap: 6px;
		flex: none;
	}
	.tool:not(.set):hover:not(:disabled) {
		background: var(--neutral-container);
	}
	.tool:disabled {
		opacity: 0.35;
	}
	/* said by the words: in the space's colour, with what they say as long as there is room */
	.tool.set {
		flex: 0 1 auto;
		background: var(--tint);
		color: var(--ink);
	}
	.tool.open {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	.value {
		overflow: hidden;
		text-overflow: ellipsis;
	}
	.format {
		min-width: 0;
		display: flex;
	}
	.format :global(.bar) {
		background: none;
		box-shadow: none;
	}
	.send {
		height: 46px;
		padding: 0 20px 0 15px;
		border: 0;
		border-radius: 12px;
		background: var(--main);
		color: #fff;
		font-size: 15px;
		font-weight: 600;
		display: flex;
		align-items: center;
		gap: 8px;
		flex: none;
	}
	.send:disabled {
		opacity: 0.45;
	}
</style>
