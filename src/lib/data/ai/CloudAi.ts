/** A service that runs AI in the cloud with the user's own key (data/ai/CloudAi.kt). Its name is how it is saved. */
export const CLOUD_AIS = ['Google', 'Mistral'] as const;
export type CloudAi = (typeof CLOUD_AIS)[number];

/** The one saved as [value]; Google without one, the only service of earlier versions. */
export const readCloudAi = (value: string | undefined): CloudAi => CLOUD_AIS.find((s) => s === value) ?? 'Google';
