import type { CloudAi } from './CloudAi';
import type { CloudAiApi } from './CloudAiApi';
import { gemini } from './gemini';
import { mistral } from './mistral';

/** Only the service picked is ever asked: a problem with it never goes to the other. */
export const cloudAiApis: Record<CloudAi, CloudAiApi> = { Google: gemini, Mistral: mistral };
