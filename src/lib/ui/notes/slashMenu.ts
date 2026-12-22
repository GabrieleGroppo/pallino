import { acceptCompletion, autocompletion, closeCompletion, completionKeymap, completionStatus, currentCompletions, type Completion, type CompletionContext, type CompletionResult } from '@codemirror/autocomplete';
import { Prec, type Extension } from '@codemirror/state';
import { EditorView, keymap } from '@codemirror/view';
import { PATHS } from '$lib/ui/components/Icon.svelte';
import { fencedLines } from '$lib/logic/notes/markdownBlocks';
import { opaqueRanges } from '$lib/logic/notes/markdownInline';
import { SLASH_BLOCKS, slashAt, slashChoices, type SlashBlock, type SlashChoice } from '$lib/logic/notes/slash';
import { inTable } from './tables';

/** What a page adds to the blocks of "/": words put in its place (a date), or what is done once it is gone (a picture, a task). */
export type SlashAction = SlashChoice & ({ act: () => void } | { insert: () => string });

// its arrows and pages
const listKeys = completionKeymap.filter((k) => /^(Arrow|Page)/.test(k.key ?? ''));

type Choice = Completion & { choice: SlashChoice };

function iconOf(completion: Completion): Node {
	const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
	svg.setAttribute('viewBox', '0 0 24 24');
	svg.setAttribute('aria-hidden', 'true');
	svg.classList.add('cm-slash-icon');
	// the icon's own constants, never text of the note
	svg.innerHTML = PATHS[(completion as Choice).choice.icon] ?? '';
	return svg;
}

const look = EditorView.theme({
	'.cm-tooltip.cm-slash': {
		background: 'var(--elevated)',
		color: 'var(--text)',
		border: '0',
		borderRadius: '14px',
		boxShadow: '0 12px 36px rgba(0, 0, 0, 0.3)',
		padding: '6px',
		zIndex: '20'
	},
	'.cm-tooltip.cm-slash > ul': { fontFamily: 'var(--font)', maxHeight: 'min(320px, 45dvh)', minWidth: '230px', scrollbarWidth: 'thin' },
	'.cm-tooltip.cm-slash > ul > li': {
		display: 'flex',
		alignItems: 'center',
		gap: '10px',
		padding: '7px 10px',
		borderRadius: '9px',
		fontSize: '14.5px',
		lineHeight: '1.35',
		cursor: 'pointer'
	},
	'.cm-tooltip.cm-slash > ul > li:hover': { background: 'color-mix(in srgb, var(--chip) 55%, transparent)' },
	'.cm-tooltip.cm-slash > ul > li[aria-selected]': { background: 'var(--chip)', color: 'inherit' },
	'.cm-slash .cm-completionLabel': { flex: '1' },
	'.cm-slash .cm-completionDetail': { margin: '0', fontStyle: 'normal', fontFamily: 'var(--code-font)', fontVariantLigatures: 'none', fontSize: '12px', opacity: '0.6' },
	'.cm-slash-icon': { width: '18px', height: '18px', flex: 'none', fill: 'none', stroke: 'currentColor', strokeWidth: '2', strokeLinecap: 'round', strokeLinejoin: 'round' }
});

/** Esc closes the list; with none, it is the page's (it leaves the text), also while the last key is being looked at. */
function escape(view: EditorView): boolean {
	const { state } = view;
	const head = state.selection.main.head;
	const open = currentCompletions(state).length > 0 || slashAt(state.sliceDoc(state.doc.lineAt(head).from, head)) != null;
	return closeCompletion(view) && open;
}

/**
 * The list "/" opens where the cursor is: the arrows and Enter (or Tab), a click, Esc to leave the "/" as it is.
 * [run] makes the block in place of [from]..[to], the "/" and what follows it.
 */
export function slashMenu(run: (view: EditorView, choice: SlashBlock | SlashAction, from: number, to: number) => void, actions: () => SlashAction[]): Extension {
	function source({ state, pos }: Pick<CompletionContext, 'state' | 'pos'>): CompletionResult | null {
		// a table's cell holds words, not blocks: there "/" is a "/"
		if (state.readOnly || inTable(state)) return null;
		const line = state.doc.lineAt(pos);
		const at = slashAt(state.sliceDoc(line.from, pos));
		if (!at) return null;
		const found = slashChoices<SlashBlock | SlashAction>([...SLASH_BLOCKS, ...actions()], at.query);
		if (found.length === 0) return null;
		// in code and formulas "/" is a "/"
		if (opaqueRanges(line.text).some(([a, b]) => a < at.start && at.start < b) || fencedLines(state.doc.toString(), true).has(line.number - 1)) return null;
		return {
			from: line.from + at.start,
			filter: false,
			options: found.map((choice): Choice => ({ label: choice.label, detail: choice.hint, choice, apply: (view, _c, from, to) => run(view, choice, from, to) }))
		};
	}
	/** The choice lit; right after a key, the list still being made again, the first one it will have. */
	function accept(view: EditorView): boolean {
		if (acceptCompletion(view)) return true;
		const { state } = view;
		if (completionStatus(state) !== 'pending' || !state.selection.main.empty) return false;
		const pos = state.selection.main.head;
		const found = source({ state, pos });
		if (!found) return false;
		closeCompletion(view);
		run(view, (found.options[0] as Choice).choice as SlashBlock | SlashAction, found.from, pos);
		return true;
	}
	return [
		autocompletion({
			override: [source],
			icons: false,
			defaultKeymap: false,
			// opened by a "/" of its own: nothing to guard Enter from
			activateOnTypingDelay: 0,
			interactionDelay: 0,
			tooltipClass: () => 'cm-slash',
			addToOptions: [{ render: iconOf, position: 20 }]
		}),
		Prec.highest(keymap.of([{ key: 'Escape', run: escape }, { key: 'Enter', run: accept }, { key: 'Tab', run: accept }, ...listKeys])),
		look
	];
}
