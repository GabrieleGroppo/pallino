<script lang="ts">
	import MoreMenu from '$lib/ui/components/MoreMenu.svelte';
	import { otherViews, type TaskView } from './taskView.svelte';

	/**
	 * The ⋯ of Tasks on a computer, last in the header in every view: the views not shown, a list, a board or a calendar
	 * (a phone has them in its own ⋯, the timeline in place of the calendar). V goes through them.
	 */
	let { view }: { view: TaskView } = $props();
</script>

<MoreMenu label="Tasks menu" items={otherViews(view)} />
