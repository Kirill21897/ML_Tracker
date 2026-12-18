// Compare · select: the selection (in pick order) drives series colours on the dashboard.
import { initFilterForms } from '../filters.js';

initFilterForms();

const MAX = 20;
const MIN = 2;
const SHAPES = ['circle', 'rect', 'triangle', 'diamond'];

const form = document.querySelector('[data-compare-form]');
const list = document.querySelector('[data-selected-list]');
const template = document.getElementById('selected-item');
let selected = JSON.parse(document.getElementById('selected-data')?.textContent || '[]');

const boxes = () => [...document.querySelectorAll('[data-pick]')];

function render() {
  if (!list) return;
  list.replaceChildren(...selected.map((run, index) => {
    const item = template.content.firstElementChild.cloneNode(true);
    item.dataset.id = run.id;
    item.querySelector('.mlt-marker').classList.add(`mlt-marker--c${(index % 8) + 1}`, `mlt-marker--${SHAPES[index % 4]}`);
    item.querySelector('[data-name]').textContent = run.name;
    item.querySelector('[data-id-label]').textContent = `#${run.id} · ${run.experiment}`;
    const remove = item.querySelector('[data-unpick]');
    remove.dataset.id = run.id;
    remove.setAttribute('aria-label', `Remove ${run.name}`);
    return item;
  }));

  const ids = selected.map((r) => String(r.id));
  const full = selected.length >= MAX;
  boxes().forEach((box) => {
    box.checked = ids.includes(box.value);
    box.disabled = full && !box.checked;
    box.closest('.mlt-pick').title = box.disabled ? 'Up to 20 runs' : '';
  });

  document.querySelector('[data-selected-count]').textContent = `${selected.length} / ${MAX}`;
  const submit = document.querySelector('[data-compare-submit]');
  submit.disabled = selected.length < MIN;
  document.querySelector('[data-compare-label]').textContent = `Compare ${selected.length} runs`;
  document.querySelector('[data-selection-hint]').textContent = selected.length < MIN
    ? 'Select at least 2 runs. Runs can come from different experiments.'
    : 'Pick 2–20 runs. Runs can come from different experiments.';

  const joined = ids.join(',');
  document.querySelectorAll('[data-selection-field]').forEach((field) => { field.value = joined; });
  const url = new URL(window.location.href);
  if (joined) url.searchParams.set('runs', joined); else url.searchParams.delete('runs');
  history.replaceState(null, '', url);
}

document.addEventListener('change', (event) => {
  const box = event.target.closest('[data-pick]');
  if (!box) return;
  const id = Number(box.value);
  if (box.checked && !selected.some((r) => r.id === id) && selected.length < MAX) {
    selected.push({ id, name: box.dataset.name, experiment: box.dataset.experiment });
  } else if (!box.checked) {
    selected = selected.filter((r) => r.id !== id);
  }
  render();
});

document.addEventListener('click', (event) => {
  const unpick = event.target.closest('[data-unpick]');
  if (unpick) {
    const id = Number(unpick.dataset.id);
    const next = unpick.closest('li')?.nextElementSibling?.querySelector('[data-unpick]')
      || document.querySelector('[data-compare-submit]');
    selected = selected.filter((r) => r.id !== id);
    render();
    next?.focus();
    return;
  }
  if (event.target.closest('[data-clear-selection]')) {
    event.preventDefault();
    selected = [];
    render();
  }
});

// Keep pick order in the URL (it fixes series colours), not DOM order.
form?.addEventListener('submit', (event) => {
  event.preventDefault();
  if (selected.length < MIN) return;
  window.location.assign(`${form.action}?runs=${selected.map((r) => r.id).join(',')}`);
});
