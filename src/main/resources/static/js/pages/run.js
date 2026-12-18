// Run Details tabs: confirm dialogs, charts, live polling and artifact uploads.
import { initDialogs, openDialog } from '../modal.js';
import { initFilterForms } from '../filters.js';
import { api } from '../api.js';
import { toast } from '../toast.js';
import { metric as formatMetric, fileSize } from '../format.js';
import { lineChart, lineDataset, htmlLegend, chartTable, seriesStyle } from '../charts.js';

initDialogs();
initFilterForms();

const head = document.querySelector('[data-run-live]');
const runId = head?.dataset.runId;
const running = head?.dataset.status === 'RUNNING';

// ---------- Dialogs opened from links (no-JS fallback: ?confirm= / ?log=) ----------
document.addEventListener('click', (event) => {
  const trigger = event.target.closest('[data-dialog-open]');
  const dialog = trigger && document.getElementById(trigger.dataset.dialogOpen);
  if (!dialog) return;
  event.preventDefault();
  openDialog(dialog, trigger);
});

// Log metric: instant checks, the server repeats them.
document.getElementById('log-dialog')?.querySelector('form').addEventListener('submit', (event) => {
  const form = event.currentTarget;
  const problems = [];
  if (!form.elements.name.value.trim()) problems.push([form.elements.name, 'Enter a metric name']);
  const value = form.elements.value.value.trim();
  if (value === '' || !Number.isFinite(Number(value))) problems.push([form.elements.value, 'Enter a number']);
  const step = form.elements.step.value.trim();
  if (step !== '' && !/^\d+$/.test(step)) problems.push([form.elements.step, 'Step must be a whole number']);
  if (!problems.length) return;
  event.preventDefault();
  event.stopImmediatePropagation();
  form.querySelectorAll('[data-client-error]').forEach((el) => el.remove());
  problems.forEach(([input, message]) => {
    input.setAttribute('aria-invalid', 'true');
    const p = document.createElement('p');
    p.className = 'mlt-field__error';
    p.id = `${input.id}-client-error`;
    p.dataset.clientError = '';
    p.textContent = message;
    input.setAttribute('aria-describedby', p.id);
    input.closest('.mlt-field').append(p);
  });
  problems[0][0].focus();
}, true);

// ---------- Charts ----------
const dataEl = document.getElementById('metric-data');
let metricData = dataEl ? JSON.parse(dataEl.textContent || '{}') : {};
const charts = [];

function seriesFor(canvas) {
  return (canvas.dataset.series || '').split(',').filter(Boolean)
    .filter((name) => metricData[name])
    .map((name, index) => ({
      label: name,
      points: metricData[name].points,
      lowerIsBetter: metricData[name].lowerIsBetter,
      style: seriesStyle(index),
    }));
}

function renderCharts() {
  if (typeof Chart === 'undefined') return;
  document.querySelectorAll('canvas[data-line-chart]').forEach((canvas) => {
    const series = seriesFor(canvas);
    if (!series.length) return;
    const chart = lineChart(canvas, series);
    charts.push({ canvas, chart });
    const legend = canvas.id && document.querySelector(`[data-legend-for="${canvas.id}"]`);
    if (legend) htmlLegend(legend, chart);
    const table = canvas.id && document.querySelector(`[data-chart-table="${canvas.id}"]`);
    if (table) table.addEventListener('toggle', () => { if (table.open) chartTable(table, seriesFor(canvas)); });
  });
}
renderCharts();

// ---------- Live updates for RUNNING runs: every 10 s ----------
const liveText = document.querySelector('[data-live-text]');
let lastUpdate = Date.now();

function updateLiveText() {
  if (!liveText) return;
  const seconds = Math.round((Date.now() - lastUpdate) / 1000);
  liveText.textContent = seconds < 5 ? 'Live · updated just now' : `Live · updated ${seconds} s ago`;
}

async function refreshMetrics() {
  if (!dataEl) return;
  const all = await api(`/api/runs/${runId}/metrics`);
  const byName = {};
  all.forEach((m) => { (byName[m.name] ||= []).push([m.step, m.value]); });
  Object.values(byName).forEach((points) => points.sort((a, b) => a[0] - b[0]));
  const next = { ...metricData };
  Object.keys(next).forEach((name) => {
    if (byName[name]) next[name] = { ...next[name], points: byName[name] };
  });
  metricData = next;

  charts.forEach(({ canvas, chart }) => {
    const series = seriesFor(canvas);
    chart.data.datasets.forEach((dataset, index) => {
      const s = series.find((x) => x.label === dataset.label);
      if (s) Object.assign(dataset, lineDataset(s, index));
    });
    chart.update('none');
  });

  document.querySelectorAll('[data-metric-latest]').forEach((el) => {
    const points = byName[el.dataset.metricLatest];
    if (points?.length) el.textContent = formatMetric(points[points.length - 1][1]);
  });
}

async function poll() {
  try {
    const run = await api(`/api/runs/${runId}`);
    if (run.status !== head.dataset.status) {
      window.location.reload();
      return;
    }
    await refreshMetrics();
    lastUpdate = Date.now();
    updateLiveText();
  } catch (error) {
    if (liveText) liveText.textContent = 'Can’t reach the server · retrying';
  }
}

if (running && runId) {
  setInterval(poll, 10_000);
  setInterval(updateLiveText, 5_000);
}

// ---------- Artifact uploads: XHR for progress, one file at a time ----------
const dropzone = document.querySelector('[data-dropzone]');
if (dropzone) {
  const input = dropzone.querySelector('[data-file-input]');
  const list = document.querySelector('[data-uploads]');
  const template = document.getElementById('upload-row');
  const maxBytes = Number(dropzone.dataset.maxBytes);
  const meta = (name) => document.querySelector(`meta[name="${name}"]`)?.content;
  const existing = new Set([...document.querySelectorAll('.mlt-file__name')].map((el) => el.textContent.trim()));
  const queue = [];
  let busy = false;
  let uploaded = [];

  document.querySelector('[data-choose-files]')?.addEventListener('click', () => input.click());
  input.addEventListener('change', () => { addFiles([...input.files]); input.value = ''; });

  ['dragenter', 'dragover'].forEach((type) => dropzone.addEventListener(type, (event) => {
    event.preventDefault();
    dropzone.dataset.dragover = '';
  }));
  ['dragleave', 'drop'].forEach((type) => dropzone.addEventListener(type, (event) => {
    event.preventDefault();
    delete dropzone.dataset.dragover;
  }));
  dropzone.addEventListener('drop', (event) => addFiles([...event.dataTransfer.files]));

  function addFiles(files) {
    files.forEach((file) => {
      const row = template.content.firstElementChild.cloneNode(true);
      row.querySelector('[data-name]').textContent = file.name;
      list.append(row);
      const item = { file, row, xhr: null };
      row.querySelector('[data-cancel]').addEventListener('click', () => cancel(item));
      row.querySelector('[data-retry]').addEventListener('click', () => { reset(item); queue.push(item); next(); });

      if (file.size > maxBytes) fail(item, `File is larger than ${dropzone.dataset.maxLabel}`);
      else if (file.size === 0) fail(item, 'The file is empty');
      else if (existing.has(file.name)) fail(item, 'A file with this name already exists');
      else { reset(item); queue.push(item); }
    });
    next();
  }

  function reset(item) {
    const { row } = item;
    row.dataset.state = 'queued';
    row.querySelector('[data-error]').hidden = true;
    row.querySelector('[data-retry]').hidden = true;
    row.querySelector('[data-cancel]').hidden = false;
    row.querySelector('.mlt-upload__icon').hidden = false;
    row.querySelector('.mlt-upload__icon--error').hidden = true;
    row.querySelector('progress').value = 0;
    row.querySelector('[data-progress-text]').textContent = `Waiting · ${fileSize(item.file.size)}`;
  }

  function fail(item, message) {
    const { row } = item;
    row.dataset.state = 'error';
    const error = row.querySelector('[data-error]');
    error.textContent = `Upload failed · ${message}`;
    error.hidden = false;
    row.querySelector('[data-progress-text]').textContent = '';
    row.querySelector('.mlt-upload__icon').hidden = true;
    row.querySelector('.mlt-upload__icon--error').hidden = false;
    row.querySelector('[data-cancel]').setAttribute('aria-label', 'Dismiss');
    const retryable = !/larger than|already exists|empty|finished/.test(message);
    row.querySelector('[data-retry]').hidden = !retryable;
  }

  function cancel(item) {
    const index = queue.indexOf(item);
    if (index >= 0) queue.splice(index, 1);
    item.xhr?.abort();
    item.row.remove();
  }

  function next() {
    if (busy) return;
    const item = queue.shift();
    if (!item) { finish(); return; }
    busy = true;
    upload(item).finally(() => { busy = false; next(); });
  }

  function upload(item) {
    return new Promise((resolve) => {
      const { file, row } = item;
      const xhr = new XMLHttpRequest();
      item.xhr = xhr;
      row.dataset.state = 'uploading';
      xhr.open('POST', dropzone.dataset.uploadUrl);
      xhr.setRequestHeader('X-Requested-With', 'XMLHttpRequest');
      xhr.setRequestHeader('Accept', 'application/json');
      const token = meta('csrf-token');
      if (token) xhr.setRequestHeader(meta('csrf-header') || 'X-CSRF-TOKEN', token);

      xhr.upload.addEventListener('progress', (event) => {
        if (!event.lengthComputable) return;
        const percent = Math.min(100, Math.round((event.loaded / event.total) * 100));
        row.querySelector('progress').value = percent;
        row.querySelector('[data-progress-text]').textContent =
          `${percent}% · ${fileSize(Math.min(event.loaded, file.size))} of ${fileSize(file.size)}`;
      });
      xhr.addEventListener('load', () => {
        if (xhr.status === 401) { window.location.assign('/session-expired'); return; }
        if (xhr.status >= 200 && xhr.status < 300) {
          existing.add(file.name);
          uploaded.push(file.name);
          row.remove();
          toast(`${file.name} uploaded`);
        } else {
          let message = 'something went wrong';
          try { message = JSON.parse(xhr.responseText).error || message; } catch { /* not JSON */ }
          if (/already exists/i.test(message)) message = 'A file with this name already exists';
          else if (/finished run/i.test(message)) message = 'This run is already finished — it can’t be changed.';
          else if (xhr.status === 413 || /size/i.test(message)) message = `File is larger than ${dropzone.dataset.maxLabel}`;
          fail(item, message);
        }
        resolve();
      });
      xhr.addEventListener('error', () => { fail(item, 'connection lost'); resolve(); });
      xhr.addEventListener('abort', () => resolve());

      const body = new FormData();
      body.append('file', file);
      xhr.send(body);
    });
  }

  // Queue done: reload to show the new rows. Final errors (no Retry) are carried
  // over the reload; with a retryable error the page stays so Retry keeps working.
  function finish() {
    if (!uploaded.length) return;
    const rows = [...list.querySelectorAll('[data-state="error"]')];
    if (rows.some((row) => !row.querySelector('[data-retry]').hidden)) return;
    const message = uploaded.length === 1 ? `${uploaded[0]} uploaded` : `${uploaded.length} files uploaded`;
    uploaded = [];
    sessionStorage.setItem('mlt.toast', JSON.stringify({ message, type: 'success' }));
    sessionStorage.setItem('mlt.uploadErrors', JSON.stringify(rows.map((row) => ({
      name: row.querySelector('[data-name]').textContent,
      message: row.querySelector('[data-error]').textContent,
    }))));
    setTimeout(() => window.location.reload(), 600);
  }

  const carried = sessionStorage.getItem('mlt.uploadErrors');
  if (carried) {
    sessionStorage.removeItem('mlt.uploadErrors');
    try {
      JSON.parse(carried).forEach(({ name, message }) => {
        const row = template.content.firstElementChild.cloneNode(true);
        row.querySelector('[data-name]').textContent = name;
        list.append(row);
        fail({ row }, '');
        row.querySelector('[data-error]').textContent = message;
        row.querySelector('[data-retry]').hidden = true;
        const close = row.querySelector('[data-cancel]');
        close.hidden = false;
        close.setAttribute('aria-label', 'Dismiss');
        close.addEventListener('click', () => row.remove());
      });
    } catch { /* ignore */ }
  }
}
