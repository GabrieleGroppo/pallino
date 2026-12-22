import type { Text } from '@codemirror/state';

let doc: Text | null = null;
let text = '';

/** The whole text of [of]: made once for all that read it after a key (a long note's takes a millisecond on a phone). */
export function textOf(of: Text): string {
	if (of !== doc) {
		text = of.toString();
		doc = of;
	}
	return text;
}
