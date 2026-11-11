/** Gives the user a file to save, made here (a backup, an exported note). */
export function download(name: string, data: string | Uint8Array, type = 'application/octet-stream') {
	const part: BlobPart = typeof data === 'string' ? data : new Uint8Array(data);
	const url = URL.createObjectURL(new Blob([part], { type }));
	const a = document.createElement('a');
	a.href = url;
	a.download = name;
	document.body.append(a);
	a.click();
	a.remove();
	setTimeout(() => URL.revokeObjectURL(url), 10_000);
}
