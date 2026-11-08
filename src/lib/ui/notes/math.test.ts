import { describe, expect, it } from 'vitest';
import { formulaFits } from './math';

describe('formulas', () => {
	it('takes what a note writes', () => {
		expect(formulaFits('x^2')).toBe(true);
		expect(formulaFits('\\frac{1}{n}\\sum_{i=1}^n \\ell(f_\\theta(x_i), y_i)')).toBe(true);
	});

	it('leaves as written what would cost a deep recursion (NoteMath.kt)', () => {
		expect(formulaFits('x'.repeat(4001))).toBe(false);
		expect(formulaFits('{'.repeat(101))).toBe(false);
		expect(formulaFits('{'.repeat(100))).toBe(true);
		expect(formulaFits('\\sqrt'.repeat(501))).toBe(false);
		expect(formulaFits('\\sqrt'.repeat(500))).toBe(true);
	});
});
