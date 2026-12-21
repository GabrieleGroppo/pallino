<script lang="ts">
	import HomeScreen from '$lib/ui/home/HomeScreen.svelte';
	import PhoneHome from '$lib/ui/home/PhoneHome.svelte';
	import { phone } from '$lib/ui/phone.svelte';
</script>

<svelte:head><title>Home · Pallino</title></svelte:head>
{#if phone.current}<PhoneHome />{:else}<HomeScreen />{/if}
