/*
 * A QR code (ISO/IEC 18004, model 2) of a text, made here: the invitations to a shared space are shown as one, and nothing
 * else in the app needs a library for it. Byte mode (UTF-8), error correction M (about 15% of the code can be lost), the
 * smallest version from 1 to 40 that holds the text, and the mask with the lowest penalty unless one is asked for. Port of
 * logic/sharing/QrCode.kt.
 */

export interface QrCode {
	/** Modules a side (17 + 4 × version), without the quiet zone of four that a reader needs around it. */
	size: number;
	/** 1 to 40. */
	version: number;
	/** Whether the module at column [x], row [y] is dark. */
	dark(x: number, y: number): boolean;
}

// Error correction M: codewords of correction in each block, and blocks, by version (index 0 unused).
const ECC_PER_BLOCK = [
	-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28
];
const BLOCKS = [-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49];

/** Modules that carry codewords (data and correction): all but the patterns, format and version. */
function rawModules(version: number): number {
	let result = (16 * version + 128) * version + 64;
	if (version >= 2) {
		const align = Math.floor(version / 7) + 2;
		result -= (25 * align - 10) * align - 55;
		if (version >= 7) result -= 36;
	}
	return result;
}

const dataCodewords = (version: number) => Math.floor(rawModules(version) / 8) - ECC_PER_BLOCK[version] * BLOCKS[version];
const countBits = (version: number) => (version <= 9 ? 8 : 16);
/** Bits of a text of [length] bytes: mode, count, the bytes. */
const bitsFor = (length: number, version: number) => 4 + countBits(version) + 8 * length;

/** The longest text in bytes (UTF-8) a code can hold: version 40 at level M. */
export const MAX_QR_BYTES = dataCodewords(40) - 3;

/** The code of [text]. [mask] (0–7) forces a mask, for tests; null chooses the best. Throws for a text over [MAX_QR_BYTES]. */
export function qrCode(text: string, mask: number | null = null): QrCode {
	const bytes = new TextEncoder().encode(text);
	let version = 1;
	while (version <= 40 && bitsFor(bytes.length, version) > dataCodewords(version) * 8) version++;
	if (version > 40) throw new RangeError(`${bytes.length} bytes don't fit in a QR code`);
	const grid = new Grid(version);
	grid.drawFunctionPatterns();
	grid.drawCodewords(withCorrection(dataOf(bytes, version), version));
	let chosen = mask ?? 0;
	if (mask == null) {
		let best = Infinity;
		for (let m = 0; m < 8; m++) {
			grid.applyMask(m);
			grid.drawFormat(m);
			const penalty = grid.penalty();
			grid.applyMask(m);
			if (penalty < best) {
				best = penalty;
				chosen = m;
			}
		}
	}
	grid.applyMask(chosen);
	grid.drawFormat(chosen);
	return { size: grid.size, version, dark: (x, y) => grid.dark[y * grid.size + x] === 1 };
}

/** The data codewords: byte mode, the count, the bytes, the terminator, then padding to the capacity. */
function dataOf(bytes: Uint8Array, version: number): number[] {
	const capacity = dataCodewords(version) * 8;
	const bits: number[] = [];
	const add = (value: number, count: number) => {
		for (let i = count - 1; i >= 0; i--) bits.push((value >>> i) & 1);
	};
	add(0b0100, 4);
	add(bytes.length, countBits(version));
	for (const b of bytes) add(b, 8);
	add(0, Math.min(4, capacity - bits.length));
	add(0, (8 - (bits.length % 8)) % 8);
	for (let pad = 0xec; bits.length < capacity; pad ^= 0xec ^ 0x11) add(pad, 8);
	const out: number[] = [];
	for (let i = 0; i < bits.length; i += 8) out.push(bits.slice(i, i + 8).reduce((acc, b) => (acc << 1) | b, 0));
	return out;
}

/** The codewords as they are placed: the data in blocks, each with its Reed–Solomon correction, interleaved. */
function withCorrection(data: number[], version: number): number[] {
	const blocks = BLOCKS[version];
	const ecc = ECC_PER_BLOCK[version];
	const raw = Math.floor(rawModules(version) / 8);
	const shortBlocks = blocks - (raw % blocks);
	const shortLength = Math.floor(raw / blocks);
	const by = divisor(ecc);
	let k = 0;
	const all = Array.from({ length: blocks }, (_, i) => {
		const length = shortLength - ecc + (i < shortBlocks ? 0 : 1);
		const block = data.slice(k, k + length);
		k += length;
		// a short block gets a placeholder where the long ones have one more byte, left out when interleaving
		return [...block, ...(i < shortBlocks ? [0] : []), ...remainder(block, by)];
	});
	const out: number[] = [];
	for (let i = 0; i < all[0].length; i++) all.forEach((block, j) => (i !== shortLength - ecc || j >= shortBlocks) && out.push(block[i]));
	return out;
}

/** The generator polynomial of [degree] in GF(256), highest term left out. */
function divisor(degree: number): number[] {
	const result = new Array<number>(degree).fill(0);
	result[degree - 1] = 1;
	let root = 1;
	for (let i = 0; i < degree; i++) {
		for (let j = 0; j < degree; j++) {
			result[j] = multiply(result[j], root);
			if (j + 1 < degree) result[j] ^= result[j + 1];
		}
		root = multiply(root, 0x02);
	}
	return result;
}

function remainder(data: number[], by: number[]): number[] {
	const result = new Array<number>(by.length).fill(0);
	for (const b of data) {
		const factor = b ^ result[0];
		result.shift();
		result.push(0);
		for (let i = 0; i < result.length; i++) result[i] ^= multiply(by[i], factor);
	}
	return result;
}

/** Multiplication in GF(2^8) modulo x^8 + x^4 + x^3 + x^2 + 1. */
function multiply(x: number, y: number): number {
	let z = 0;
	for (let i = 7; i >= 0; i--) {
		z = (z << 1) ^ ((z >>> 7) * 0x11d);
		z ^= ((y >>> i) & 1) * x;
	}
	return z;
}

/** The modules while the code is made, and which of them are patterns rather than codewords. */
class Grid {
	readonly size: number;
	readonly dark: Uint8Array;
	private readonly pattern: Uint8Array;

	constructor(private readonly version: number) {
		this.size = version * 4 + 17;
		this.dark = new Uint8Array(this.size * this.size);
		this.pattern = new Uint8Array(this.size * this.size);
	}

	private set(x: number, y: number, on: boolean) {
		this.dark[y * this.size + x] = on ? 1 : 0;
		this.pattern[y * this.size + x] = 1;
	}

	drawFunctionPatterns() {
		const { size } = this;
		for (let i = 0; i < size; i++) {
			this.set(6, i, i % 2 === 0);
			this.set(i, 6, i % 2 === 0);
		}
		this.finder(3, 3);
		this.finder(size - 4, 3);
		this.finder(3, size - 4);
		const at = this.alignmentPositions();
		const last = at.length - 1;
		for (let i = 0; i <= last; i++)
			for (let j = 0; j <= last; j++) {
				// not over the finders
				if (!((i === 0 && j === 0) || (i === 0 && j === last) || (i === last && j === 0))) this.alignment(at[i], at[j]);
			}
		this.drawFormat(0);
		this.drawVersion();
	}

	private finder(x: number, y: number) {
		for (let dy = -4; dy <= 4; dy++)
			for (let dx = -4; dx <= 4; dx++) {
				const distance = Math.max(Math.abs(dx), Math.abs(dy));
				const [xx, yy] = [x + dx, y + dy];
				if (xx >= 0 && xx < this.size && yy >= 0 && yy < this.size) this.set(xx, yy, distance !== 2 && distance !== 4);
			}
	}

	private alignment(x: number, y: number) {
		for (let dy = -2; dy <= 2; dy++) for (let dx = -2; dx <= 2; dx++) this.set(x + dx, y + dy, Math.max(Math.abs(dx), Math.abs(dy)) !== 1);
	}

	private alignmentPositions(): number[] {
		if (this.version === 1) return [];
		const count = Math.floor(this.version / 7) + 2;
		const step = Math.floor((this.version * 8 + count * 3 + 5) / (count * 4 - 4)) * 2;
		const result = new Array<number>(count).fill(6);
		for (let i = count - 1, position = this.size - 7; i >= 1; i--, position -= step) result[i] = position;
		return result;
	}

	/** The level (M) and the mask, with their BCH correction, in both places, and the dark module. */
	drawFormat(mask: number) {
		const { size } = this;
		const data = (0b00 << 3) | mask;
		let rem = data;
		for (let i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
		const bits = ((data << 10) | rem) ^ 0x5412;
		const bit = (i: number) => ((bits >>> i) & 1) !== 0;
		for (let i = 0; i <= 5; i++) this.set(8, i, bit(i));
		this.set(8, 7, bit(6));
		this.set(8, 8, bit(7));
		this.set(7, 8, bit(8));
		for (let i = 9; i <= 14; i++) this.set(14 - i, 8, bit(i));
		for (let i = 0; i <= 7; i++) this.set(size - 1 - i, 8, bit(i));
		for (let i = 8; i <= 14; i++) this.set(8, size - 15 + i, bit(i));
		this.set(8, size - 8, true);
	}

	private drawVersion() {
		if (this.version < 7) return;
		let rem = this.version;
		for (let i = 0; i < 12; i++) rem = (rem << 1) ^ ((rem >>> 11) * 0x1f25);
		const bits = (this.version << 12) | rem;
		for (let i = 0; i < 18; i++) {
			const on = ((bits >>> i) & 1) !== 0;
			const a = this.size - 11 + (i % 3);
			const b = Math.floor(i / 3);
			this.set(a, b, on);
			this.set(b, a, on);
		}
	}

	/** The codewords, two columns at a time from the right, up and down in turn, round the patterns. */
	drawCodewords(codewords: number[]) {
		const { size } = this;
		let i = 0;
		for (let right = size - 1; right >= 1; right -= 2) {
			if (right === 6) right = 5;
			for (let vertical = 0; vertical < size; vertical++)
				for (let j = 0; j <= 1; j++) {
					const x = right - j;
					const upward = ((right + 1) & 2) === 0;
					const y = upward ? size - 1 - vertical : vertical;
					if (this.pattern[y * size + x] === 0 && i < codewords.length * 8) {
						this.dark[y * size + x] = (codewords[i >>> 3] >>> (7 - (i & 7))) & 1;
						i++;
					}
				}
		}
	}

	/** Mask [mask] over the codewords: applied twice, it is taken away. */
	applyMask(mask: number) {
		const flips = [
			(x: number, y: number) => (x + y) % 2 === 0,
			(_: number, y: number) => y % 2 === 0,
			(x: number) => x % 3 === 0,
			(x: number, y: number) => (x + y) % 3 === 0,
			(x: number, y: number) => (Math.floor(x / 3) + Math.floor(y / 2)) % 2 === 0,
			(x: number, y: number) => ((x * y) % 2) + ((x * y) % 3) === 0,
			(x: number, y: number) => (((x * y) % 2) + ((x * y) % 3)) % 2 === 0,
			(x: number, y: number) => (((x + y) % 2) + ((x * y) % 3)) % 2 === 0
		][mask];
		for (let y = 0; y < this.size; y++)
			for (let x = 0; x < this.size; x++) {
				const k = y * this.size + x;
				if (this.pattern[k] === 0 && flips(x, y)) this.dark[k] ^= 1;
			}
	}

	/** The standard's penalty: long runs, 2×2 blocks, finder-like patterns, and how far from half dark it is. */
	penalty(): number {
		const { size, dark } = this;
		let result = 0;
		const at = (x: number, y: number) => dark[y * size + x];
		for (const horizontal of [true, false])
			for (let a = 0; a < size; a++) {
				const line = Array.from({ length: size }, (_, b) => (horizontal ? at(b, a) : at(a, b)));
				let run = 1;
				for (let b = 1; b < size; b++) {
					if (line[b] === line[b - 1]) run++;
					else {
						if (run >= 5) result += run - 2;
						run = 1;
					}
				}
				if (run >= 5) result += run - 2;
				// dark-light-dark×3-light-dark with four light before or after
				for (let b = 0; b <= size - 7; b++) {
					if (line[b] && !line[b + 1] && line[b + 2] && line[b + 3] && line[b + 4] && !line[b + 5] && line[b + 6]) {
						if ([1, 2, 3, 4].every((d) => !line[b - d])) result += 40;
						if ([7, 8, 9, 10].every((d) => !line[b + d])) result += 40;
					}
				}
			}
		for (let y = 0; y < size - 1; y++)
			for (let x = 0; x < size - 1; x++) {
				const c = at(x, y);
				if (c === at(x + 1, y) && c === at(x, y + 1) && c === at(x + 1, y + 1)) result += 3;
			}
		const total = size * size;
		const darkCount = dark.reduce((sum, d) => sum + d, 0);
		const k = Math.trunc((Math.abs(darkCount * 20 - total * 10) + total - 1) / total - 1);
		return result + k * 10;
	}
}
