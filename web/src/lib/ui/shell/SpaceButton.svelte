<script lang="ts">
	import { goto } from '$app/navigation';
	import type { SpaceId } from '$lib/data/ids';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { placeHref, type Section } from '$lib/ui/navigation';
	import SmallMenu from '$lib/ui/pool/SmallMenu.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/** On a phone, the space whose tasks or notes are shown: a tap lists them all. */
	let { section }: { section: Section } = $props();
	const { vm } = shell();
	const space = $derived(vm.pool.space(vm.place.space));
	let open = $state<{ anchor: HTMLElement; keys: boolean } | null>(null);

	function go(to: SpaceId | null) {
		open = null;
		void goto(placeHref(section, { space: to, tag: null }));
	}
</script>

<button
	type="button"
	class:tinted={space}
	style={space ? spaceStyle(space) : undefined}
	aria-label={`Space: ${space?.name ?? 'All spaces'}`}
	aria-haspopup="menu"
	aria-expanded={open != null}
	onclick={(e) => (open = open ? null : { anchor: e.currentTarget, keys: e.detail === 0 })}
>
	{#if space}<SpaceIcon {space} size={23} />{:else}<Icon name="layers" size={21} />{/if}
</button>
{#if open}
	<SmallMenu
		anchor={open.anchor}
		label="Spaces"
		keys={open.keys}
		choices={[
			{ label: 'All spaces', icon: 'layers', on: space == null, onpick: () => go(null) },
			...vm.pool.spaces.map((s) => ({ label: s.name, space: s, on: s.id === space?.id, onpick: () => go(s.id) }))
		]}
		onclose={() => (open = null)}
	/>
{/if}

<style>
	button {
		width: 44px;
		height: 44px;
		border: 0;
		border-radius: 50%;
		background: var(--chip);
		display: grid;
		place-items: center;
		flex: none;
	}
	.tinted {
		background: var(--tint);
	}
</style>
