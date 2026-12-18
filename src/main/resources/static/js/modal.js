// Native <dialog> modals: focus trap and Esc come from showModal();
// this adds backdrop click, close buttons, focus return and URL cleanup.

const DIALOG_PARAMS = ['new', 'edit', 'delete'];
const triggers = new WeakMap();

function cleanUrl() {
  const url = new URL(window.location.href);
  let changed = false;
  DIALOG_PARAMS.forEach((p) => { if (url.searchParams.has(p)) { url.searchParams.delete(p); changed = true; } });
  if (changed) history.replaceState(null, '', url);
}

export function openDialog(dialog, trigger = document.activeElement) {
  triggers.set(dialog, trigger);
  if (dialog.open) dialog.close();
  dialog.showModal();
  const first = dialog.querySelector('[aria-invalid="true"], input:not([type="hidden"]), textarea, select');
  first?.focus();
}

export function closeDialog(dialog) {
  if (dialog.open) dialog.close();
}

export function initDialogs() {
  document.querySelectorAll('dialog.mlt-modal').forEach((dialog) => {
    dialog.addEventListener('click', (event) => {
      if (event.target.closest('[data-dialog-close]')) {
        event.preventDefault();
        closeDialog(dialog);
      } else if (event.target === dialog) {
        closeDialog(dialog); // click on the backdrop
      }
    });

    dialog.addEventListener('close', () => {
      cleanUrl();
      const trigger = triggers.get(dialog);
      if (trigger && document.contains(trigger)) trigger.focus();
    });

    // Opened by the server (no-JS link or validation errors): upgrade to modal.
    if (dialog.dataset.open === 'true') {
      dialog.close();
      openDialog(dialog, null);
    }
  });
}
