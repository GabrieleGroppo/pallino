type Nullable<T> = T | null | undefined
declare function KtSingleton<T>(): T & (abstract new() => any);
export declare class AddReading {
    constructor(text: string, places: Array<string>, now: number, morning: number, afternoon: number, evening: number, yearOf: (p0: number) => number, dateOf: (p0: number, p1: number, p2: number) => Nullable<number>, dateLabel: (p0: number) => string, weekdayName: (p0: number) => string);
    get title(): string;
    get dateWord(): Nullable<string>;
    get dateSet(): boolean;
    get dateVal(): string;
    get day(): Nullable<number>;
    get time(): Nullable<string>;
    get taskTime(): string;
    get deadlineWord(): Nullable<string>;
    get deadlineSet(): boolean;
    get deadlineAt(): Nullable<string>;
    get deadlineVal(): string;
    get deadline(): Nullable<number>;
    get deadlineTime(): string;
    get durationMinutes(): Nullable<number>;
    get prio(): Nullable<number>;
    get prioVal(): string;
    get projectToken(): Nullable<string>;
    get tags(): Array<string>;
    get tagsWritten(): Array<string>;
    get tagVal(): string;
    get who(): Nullable<string>;
    get whoVal(): string;
    get assignedTo(): string;
    get location(): Nullable<string>;
    get locVal(): string;
    get chips(): Array<string>;
    get unit(): Nullable<string>;
    get interval(): number;
    get fromCompletion(): boolean;
    get reminders(): Array<Alarm>;
    get marks(): Array<Mark>;
    withDate(word: Nullable<string>): string;
    withTime(time: Nullable<string>): string;
    withoutDate(): string;
    withPrio(priority: Nullable<number>): string;
    withDuration(minutes: Nullable<number>): string;
    withProject(slug: Nullable<string>): string;
    withDeadline(day: Nullable<string>, time: Nullable<string>): string;
    withReminder(token: Nullable<string>): string;
    withRepeat(phrase: Nullable<string>): string;
    withTag(tag: string): string;
    withoutTag(tag: string): string;
    withPerson(mention: Nullable<string>): string;
    withPlace(place: Nullable<string>): string;
}
export declare namespace AddReading {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => AddReading;
    }
}
export declare class Alarm {
    constructor(before: boolean, minutes: number);
    get before(): boolean;
    get minutes(): number;
}
export declare namespace Alarm {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => Alarm;
    }
}
export declare class CompletedOccurrence {
    private constructor();
    get day(): number;
    get anchorDay(): number;
    get total(): number;
    get streak(): number;
    get best(): number;
    get lastCompleted(): number;
    get lastScheduled(): number;
    resetChild(day: Nullable<number>, recurring: boolean, reopen: (p0: Nullable<number>) => void): void;
}
export declare namespace CompletedOccurrence {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => CompletedOccurrence;
    }
}
export declare class Mark {
    constructor(mark: string, start: number, end: number);
    get mark(): string;
    get start(): number;
    get end(): number;
}
export declare namespace Mark {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => Mark;
    }
}
export declare abstract class MistralAi {
    static readonly getInstance: () => typeof MistralAi.$metadata$.type;
    private constructor();
}
export declare namespace MistralAi {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        abstract class type extends KtSingleton<constructor>() {
            private constructor();
        }
        abstract class constructor {
            get keyCheck(): string;
            get questions(): string;
            authorization(key: string): Array<string>;
            question(system: string, input: string, maxTokens: number): string;
            read(status: number, body: string): MistralAnswer;
            private constructor();
        }
    }
}
export declare class MistralAnswer {
    private constructor();
    get status(): string;
    get text(): Nullable<string>;
}
export declare namespace MistralAnswer {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => MistralAnswer;
    }
}
export declare class RepeatSchedule {
    constructor(monthIndex: (p0: number) => number, dayOfMonth: (p0: number) => number, inMonth: (p0: number, p1: number) => number);
    next(unit: string, interval: number, fromCompletion: boolean, anchorDay: Nullable<number>, scheduled: number, completed: number): number;
    complete(unit: string, interval: number, fromCompletion: boolean, anchorDay: Nullable<number>, scheduled: number, today: number, total: number, streak: number, best: number, lastCompleted: Nullable<number>, lastScheduled: Nullable<number>): CompletedOccurrence;
    currentStreak(streak: number, day: Nullable<number>, done: boolean, today: number): number;
}
export declare namespace RepeatSchedule {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => RepeatSchedule;
    }
}
export declare abstract class TaskReminders {
    static readonly getInstance: () => typeof TaskReminders.$metadata$.type;
    private constructor();
}
export declare namespace TaskReminders {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        abstract class type extends KtSingleton<constructor>() {
            private constructor();
        }
        abstract class constructor {
            times(day: Nullable<number>, time: string, who: string, done: boolean, at: Array<number>, before: Array<number>, lead: Nullable<number>): Array<number>;
            deadlinePassed(day: Nullable<number>, time: string, now: number): boolean;
            private constructor();
        }
    }
}
export declare function resolveTidyDay(day: Nullable<number>, time: Nullable<number>, repeatStart: Nullable<number>, today: number): Nullable<number>;
export declare class TidyReading {
    constructor(title: string, day: Nullable<number>, time: Nullable<number>, deadline: Nullable<number>, deadlineTime: Nullable<number>, priority: Nullable<number>, location: Nullable<string>, space: Nullable<string>, project: Nullable<string>);
}
export declare namespace TidyReading {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => TidyReading;
    }
}
export declare class TidyDecision {
    constructor(rules: TidyReading, ai: TidyReading, spaceKnown: boolean, sameSpaceName: (p0: string, p1: string) => boolean, sameProjectName: (p0: string, p1: string) => boolean);
    get disagreements(): Array<string>;
    get retitled(): boolean;
    changes(aiWins: boolean): boolean;
    movesProject(aiWins: boolean): boolean;
    textOnAdd(written: string, places: Array<string>, now: number, morning: number, afternoon: number, evening: number, yearOf: (p0: number) => number, dateOf: (p0: number, p1: number, p2: number) => Nullable<number>, dateLabel: (p0: number) => string, weekdayName: (p0: number) => string, dateWordFor: (p0: number, p1: number) => string, projectKey: (p0: string) => string): string;
}
export declare namespace TidyDecision {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => TidyDecision;
    }
}