import type { CloudAi } from '$lib/data/ai/CloudAi';

/** A service of AI in the cloud, as Profile shows it (ui/ai/CloudAiUi.kt). */
export interface CloudAiUi {
	name: string;
	/** What Tidy runs on there. */
	runsOn: string;
	/** What its key is called. */
	keyName: string;
	/** How a key starts, when they all start alike. */
	keyLike: string;
	/** Where a key is made. */
	keysPage: string;
	/** What to know before making a key there. */
	note?: string;
}

export const CLOUD_AI_UI: Record<CloudAi, CloudAiUi> = {
	Google: { name: 'Google', runsOn: "Google's Gemini", keyName: 'Google AI Studio key', keyLike: 'AIza…', keysPage: 'aistudio.google.com/apikey' },
	Mistral: {
		name: 'Mistral',
		runsOn: 'Mistral Small 4',
		keyName: 'Mistral API key',
		keyLike: '',
		keysPage: 'console.mistral.ai/api-keys',
		note: "Mistral's free plan doesn't include its API: the account needs a paid plan or prepaid credit."
	}
};
