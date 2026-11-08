import { atTime, dayOfMoment, localDateTimeOf, type LocalDate, type LocalDateTime } from '$lib/logic/time';

/**
 * Where "now" comes from (data/time/TodayRepository): the computer's clock, or a fixed day for the demo and the
 * tests (`?today=2026-11-04`), with the real time of day.
 */
export interface Clock {
	now(): LocalDateTime;
	today(): LocalDate;
	/** Milliseconds since the epoch, for what is kept as an instant. */
	nowMs(): number;
}

export const systemClock: Clock = {
	now: () => localDateTimeOf(new Date()),
	today: () => dayOfMoment(localDateTimeOf(new Date())),
	nowMs: () => Date.now()
};

/** The computer's time of day, on [day]. */
export function dayClock(day: LocalDate): Clock {
	return {
		now: () => {
			const real = localDateTimeOf(new Date());
			return atTime(day, real - dayOfMoment(real) * 1440);
		},
		today: () => day,
		nowMs: () => Date.now()
	};
}
