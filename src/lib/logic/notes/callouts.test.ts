import { describe, expect, it } from 'vitest';
import { calloutLook, calloutTitle } from './callouts';
import { noteReferences, parseBlocks } from './markdownBlocks';
import { drawBlock } from './preview';

describe('callouts', () => {
	it('keeps text typed after leaving a callout outside it in preview and print', () => {
		const [tip, next, quote] = parseBlocks('> [!TIP] Supplies\n> Tea\nOutside\n\n> Ordinary quote\ncontinued');
		expect(tip.text).toBe('Tea');
		expect(next).toMatchObject({ kind: 'Paragraph', text: 'Outside' });
		expect(quote.text).toBe('Ordinary quote\ncontinued');
	});

	it('take their colour and icon from their kind, as on the phone', () => {
		expect(calloutLook('NOTE')).toEqual({ tone: 'blue', icon: 'info' });
		expect(calloutLook('TIP')).toEqual({ tone: 'green', icon: 'lightbulb' });
		expect(calloutLook('IMPORTANT').tone).toBe('purple');
		expect(calloutLook('WARNING').tone).toBe('amber');
		expect(calloutLook('CAUTION').tone).toBe('red');
		expect(calloutLook('SUMMARY').tone).toBe('teal');
		expect(calloutLook('QUOTE').tone).toBe('grey');
		// any other kind is a note
		expect(calloutLook('WHATEVER')).toEqual({ tone: 'blue', icon: 'info' });
	});

	it('are titled by what is written after the kind, or by the kind', () => {
		const [tip, warning, custom] = parseBlocks('> [!TIP] Bring water\n> text\n\n> [!warning]-\n> hidden\n\n> [!to-do]');
		expect(calloutTitle(tip.callout!)).toBe('Bring water');
		expect(calloutTitle(warning.callout!)).toBe('Warning');
		expect(warning.callout!.fold).toBe('-');
		expect(calloutTitle(custom.callout!)).toBe('To do');
	});

	it('keep what is quoted in them, and what comes after it', () => {
		const [tip, end] = parseBlocks('> [!TIP] T\n> a\n> > b\n> > > c\n> ```\n> d\n> ```\n\nEnd');
		expect(tip).toMatchObject({ kind: 'Quote', callout: { kind: 'TIP' }, text: 'a\n> b\n> > c\n```\nd\n```' });
		expect(end).toMatchObject({ kind: 'Paragraph', text: 'End' });
		// a card shows its words
		expect(drawBlock(tip, noteReferences(tip.text)).lines!.slice(0, 3).map((l) => l.map((x) => x.text).join(''))).toEqual(['a', 'b', 'c']);
		expect(parseBlocks('> a\n> > b\n> c\n\n> d').map((b) => [b.text, b.level, !!b.joined])).toEqual([['a', 0, false], ['b', 1, true], ['c', 0, true], ['d', 0, false]]);
	});
});
