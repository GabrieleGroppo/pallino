<script lang="ts">
	import { errorText } from '$lib/data/account/CloudAccount';
	import type { SharedSpace } from '$lib/data/sync/local/SqliteSyncStore';
	import type { Invitation, Member } from '$lib/data/sync/remote/SharingApi';
	import type { Space } from '$lib/data/spaces/Space';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import QrImage from './QrImage.svelte';

	/**
	 * How a space is shared on Pallino Cloud, in its card in Spaces (the app's ui/sharing): the owner invites with a
	 * link and removes members; a member sees who owns it and can leave. Only for a signed-in account whose server shares.
	 */
	let { space, shared }: { space: Space; shared: SharedSpace | null } = $props();
	const { app, toast } = shell();

	let invitation = $state<Invitation | null>(null);
	let inviting = $state(false);
	let members = $state<Member[] | null>(null);
	let membersOpen = $state(false);
	let confirmLeave = $state(false);
	let confirmRemove = $state<Member | null>(null);

	const others = $derived(shared ? shared.members.filter((m) => m.id !== shared.membershipId) : []);

	async function invite() {
		inviting = true;
		const r = await app.cloud.invite(space.id);
		inviting = false;
		if (r.ok) invitation = r.value;
		else toast(errorText(r.error));
	}

	async function openMembers() {
		membersOpen = true;
		members = null;
		const r = await app.cloud.members(space.id);
		if (r.ok) members = r.value;
		else {
			membersOpen = false;
			toast(errorText(r.error));
		}
	}

	async function copy(text: string) {
		try {
			await navigator.clipboard.writeText(text);
			toast('Link copied');
		} catch {
			toast('Select the link and copy it');
		}
	}
</script>

{#if shared}
	<div class="sharing">
		<span class="label">Shared</span>
		{#if shared.role === 'member'}
			<span class="faint">Owned by @{shared.owner ?? '…'} · you can add and change its content, its name and colour are the owner's</span>
			<button class="small" onclick={() => (confirmLeave = true)}>Leave</button>
		{:else}
			<span class="faint">{others.length === 0 ? 'Only you' : `With ${others.map((m) => m.name).join(', ')}`}</span>
			<button class="small" disabled={inviting} onclick={invite}><Icon name="link" size={16} />Invite…</button>
		{/if}
		{#if shared.members.length > 1}<button class="small" onclick={openMembers}><Icon name="people" size={16} />Members</button>{/if}
	</div>
{/if}

<Dialog open={invitation != null} label="Invite to {space.name}" onclose={() => (invitation = null)} width={520}>
	{#if invitation}
		<div class="box">
			<h2>Invite to “{space.name}”</h2>
			<p>Show this code, or send the link, to someone with an account on this Pallino Cloud. It works once, until {new Date(invitation.expiresAt).toLocaleDateString()}.</p>
			<!-- the phone's camera opens it there; its colours stay in the dark theme, for the readers -->
			<div class="qr"><QrImage text={invitation.link} label="QR code of the invitation" /></div>
			<div class="link">
				<input readonly value={invitation.link} aria-label="Link of the invitation" onfocus={(e) => e.currentTarget.select()} />
				<button class="small" onclick={() => copy(invitation!.link)}><Icon name="copy" size={16} />Copy</button>
			</div>
			<p class="faint">Whoever joins sees and changes everything in this space: tasks, notes, projects.</p>
			<div class="end"><button class="small" onclick={() => (invitation = null)}>Done</button></div>
		</div>
	{/if}
</Dialog>

<Dialog open={membersOpen} label="Members of {space.name}" onclose={() => (membersOpen = false)} width={480}>
	<div class="box">
		<h2>Members of “{space.name}”</h2>
		{#if members == null}
			<p class="faint">Asking Pallino Cloud…</p>
		{:else}
			<ul class="members">
				{#each members as m (m.id)}
					<li>
						<span><strong>{m.name}</strong> <span class="faint">@{m.username}{m.role === 'owner' ? ' · owner' : ''}{m.id === shared?.membershipId ? ' · you' : ''}</span></span>
						{#if shared?.role === 'owner' && m.role !== 'owner'}
							<button class="small" aria-label={`Remove ${m.name}`} onclick={() => (confirmRemove = m)}>Remove</button>
						{/if}
					</li>
				{/each}
			</ul>
		{/if}
		<div class="end"><button class="small" onclick={() => (membersOpen = false)}>Close</button></div>
	</div>
</Dialog>

{#if confirmLeave}
	<ConfirmDialog
		open
		title={`Leave “${space.name}”?`}
		message="It stays for the others. It goes from this computer with what of it is on the account; what only this computer had goes to the trash."
		choices={[
			{
				label: 'Leave',
				danger: true,
				action: () =>
					void app.cloud.leave(space.id).then((r) => toast(r.ok ? `You left “${space.name}”` : errorText(r.error)))
			}
		]}
		onclose={() => (confirmLeave = false)}
	/>
{/if}

{#if confirmRemove}
	{@const m = confirmRemove}
	<ConfirmDialog
		open
		title={`Remove ${m.name}?`}
		message={`${m.name} won't see “${space.name}” any more. What they wrote in it stays.`}
		choices={[
			{
				label: 'Remove',
				danger: true,
				action: () =>
					void app.cloud.removeMember(space.id, m.id).then((r) => {
						if (!r.ok) toast(errorText(r.error));
						else {
							members = members?.filter((x) => x.id !== m.id) ?? null;
							toast(`${m.name} is out of “${space.name}”`);
						}
					})
			}
		]}
		onclose={() => (confirmRemove = null)}
	/>
{/if}

<style>
	.sharing {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 8px;
		font-size: 14px;
	}
	.label {
		font-size: 13px;
		color: var(--faint);
		min-width: 64px;
	}
	.faint {
		color: var(--faint);
	}
	.small {
		height: 32px;
		padding: 0 12px;
		border-radius: 999px;
		border: 1px solid var(--line);
		background: var(--surface);
		display: inline-flex;
		align-items: center;
		gap: 6px;
		font-weight: 500;
		color: var(--text);
	}
	.small:hover {
		background: var(--chip);
	}
	.box {
		display: flex;
		flex-direction: column;
		gap: 12px;
	}
	.box h2 {
		margin: 0;
		font-size: 18px;
	}
	.box p {
		margin: 0;
	}
	.qr {
		align-self: center;
		border: 1px solid var(--line);
		border-radius: 13px;
	}
	.link {
		display: flex;
		gap: 8px;
	}
	.link input {
		flex: 1;
		min-width: 0;
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 12px;
		padding: 8px 12px;
		font-size: 14px;
		color: var(--text);
	}
	.end {
		display: flex;
		justify-content: flex-end;
	}
	.members {
		list-style: none;
		margin: 0;
		padding: 0;
		display: flex;
		flex-direction: column;
		gap: 8px;
	}
	.members li {
		display: flex;
		justify-content: space-between;
		align-items: center;
		gap: 8px;
	}
</style>
