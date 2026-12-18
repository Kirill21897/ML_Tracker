import { initDialogs, openDialog } from '../modal.js';
import { initFilterForms } from '../filters.js';

initDialogs();

// ---------- Create / edit dialog ----------
const formDialog = document.getElementById('experiment-dialog');
const deleteDialog = document.getElementById('delete-dialog');

function resetErrors(form) {
  form.querySelectorAll('[aria-invalid]').forEach((el) => el.removeAttribute('aria-invalid'));
  form.querySelectorAll('.mlt-field__error').forEach((el) => { el.hidden = true; });
  form.querySelectorAll('.mlt-field__hint[id]').forEach((el) => { el.hidden = false; });
  form.querySelector('.mlt-banner')?.remove();
}

function fillExperimentDialog(trigger) {
  const form = formDialog.querySelector('form');
  const mode = trigger.dataset.mode;
  const title = formDialog.querySelector('h2');
  const desc = formDialog.querySelector('.mlt-modal__desc');
  const submit = form.querySelector('[type="submit"]');

  resetErrors(form);
  title.textContent = title.dataset[mode === 'edit' ? 'titleEdit' : 'titleCreate'];
  desc.textContent = desc.dataset[mode === 'edit' ? 'descEdit' : 'descCreate'];
  submit.textContent = submit.dataset[mode === 'edit' ? 'labelEdit' : 'labelCreate'];
  form.action = mode === 'edit' ? form.dataset.editAction + trigger.dataset.id : form.dataset.createAction;
  form.elements.name.value = mode === 'edit' ? trigger.dataset.name : '';
  form.elements.description.value = mode === 'edit' ? (trigger.dataset.description || '') : '';
  updateCounter(form.elements.description);
}

function fillDeleteDialog(trigger) {
  const form = deleteDialog.querySelector('form');
  resetErrors(form);
  form.action = form.dataset.actionBase + trigger.dataset.id + '/delete';
  deleteDialog.querySelector('[data-delete-name]').textContent = trigger.dataset.name;
  deleteDialog.querySelector('[data-delete-runs]').textContent = trigger.dataset.runs;
  deleteDialog.querySelector('[data-delete-files]').textContent = trigger.dataset.files;
  const running = deleteDialog.querySelector('[data-delete-running]');
  running.textContent = trigger.dataset.running || '';
  running.hidden = !trigger.dataset.running;
  form.elements.confirmName.value = '';
  form.dataset.expected = trigger.dataset.name;
  syncDeleteButton();
}

document.addEventListener('click', (event) => {
  const trigger = event.target.closest('[data-dialog-open]');
  if (!trigger) return;
  const dialog = document.getElementById(trigger.dataset.dialogOpen);
  if (!dialog) return;
  event.preventDefault();
  // A menu item: close its menu first so focus returns to the menu button.
  const menuButton = trigger.closest('[data-menu]')?.querySelector('[aria-haspopup="menu"]');
  const menu = trigger.closest('[role="menu"]');
  if (menu) { menu.hidden = true; menuButton?.setAttribute('aria-expanded', 'false'); }
  if (dialog === formDialog) fillExperimentDialog(trigger);
  if (dialog === deleteDialog) fillDeleteDialog(trigger);
  if (dialog.id === 'run-dialog') dialog.querySelector('form').reset();
  openDialog(dialog, menuButton || trigger);
});

// ---------- Description counter ----------
function updateCounter(textarea) {
  const counter = document.querySelector(`[data-counter-for="${textarea.id}"]`);
  if (counter) counter.textContent = `${textarea.value.length} / ${textarea.maxLength}`;
}
document.querySelectorAll('[data-counter-for]').forEach((counter) => {
  const textarea = document.getElementById(counter.dataset.counterFor);
  textarea?.addEventListener('input', () => updateCounter(textarea));
});

// ---------- Client-side validation (server repeats it) ----------
formDialog?.querySelector('form').addEventListener('submit', (event) => {
  const input = event.currentTarget.elements.name;
  const error = event.currentTarget.querySelector('[data-error-for="name"]');
  const hint = document.getElementById('experiment-name-hint');
  if (!input.value.trim()) {
    event.preventDefault();
    error.querySelector('span').textContent = 'Enter a name';
    error.hidden = false;
    hint.hidden = true;
    input.setAttribute('aria-invalid', 'true');
    input.setAttribute('aria-describedby', error.id);
    input.focus();
  }
}, true);

// ---------- Delete: enabled only on an exact name match ----------
function syncDeleteButton() {
  const form = deleteDialog?.querySelector('form');
  if (!form) return;
  const expected = form.dataset.expected ?? deleteDialog.querySelector('[data-delete-name]').textContent;
  form.querySelector('[data-delete-submit]').disabled = form.elements.confirmName.value !== expected;
}
deleteDialog?.querySelector('form').elements.confirmName.addEventListener('input', syncDeleteButton);
syncDeleteButton();

// ---------- Filters ----------
initFilterForms();

// ---------- Run selection → Compare selected (2–20) ----------
const bar = document.querySelector('[data-selection-bar]');
if (bar) {
  const boxes = () => [...document.querySelectorAll('[data-run-select]')];
  const compare = bar.querySelector('[data-selection-compare]');
  const sync = () => {
    const selected = boxes().filter((b) => b.checked);
    bar.hidden = selected.length === 0;
    bar.querySelector('[data-selection-count]').textContent =
      `${selected.length} ${selected.length === 1 ? 'run' : 'runs'} selected`;
    boxes().forEach((b) => {
      b.closest('tr').setAttribute('aria-selected', String(b.checked));
      b.disabled = !b.checked && selected.length >= 20;
    });
    const ok = selected.length >= 2 && selected.length <= 20;
    compare.setAttribute('aria-disabled', String(!ok));
    compare.href = `${compare.pathname}?runs=${selected.map((b) => b.value).join(',')}`;
  };
  document.addEventListener('change', (event) => { if (event.target.matches('[data-run-select]')) sync(); });
  bar.querySelector('[data-selection-clear]').addEventListener('click', () => {
    boxes().forEach((b) => { b.checked = false; });
    sync();
  });
  sync();
}

// ---------- New run: live Python snippet ----------
const runName = document.querySelector('[data-run-name]');
const snippet = document.querySelector('[data-run-snippet]');
runName?.addEventListener('input', () => {
  const name = runName.value.trim() || 'my-run';
  snippet.textContent = `run = exp.start_run(${JSON.stringify(name)})`;
});
document.getElementById('run-dialog')?.querySelector('form').addEventListener('submit', (event) => {
  if (!runName.value.trim()) {
    event.preventDefault();
    const error = document.getElementById('run-name-error');
    error.querySelector('span').textContent = 'Enter a run name';
    error.hidden = false;
    document.getElementById('run-name-hint').hidden = true;
    runName.setAttribute('aria-invalid', 'true');
    runName.setAttribute('aria-describedby', error.id);
    runName.focus();
  }
}, true);
