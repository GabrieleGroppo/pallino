import { describe, expect, it } from 'vitest';
import { calloutLook, calloutTitle, quoteLine } from './callouts';
import { parseBlocks } from './markdownBlocks';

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

	it('show the items of a quote with their dot, not a to-do', () => {
		expect(quoteLine('- milk')).toBe('• milk');
		expect(quoteLine('  * eggs')).toBe('  • eggs');
		expect(quoteLine('- [ ] a to-do')).toBe('- [ ] a to-do');
		expect(quoteLine('-5 degrees')).toBe('-5 degrees');
	});
});
