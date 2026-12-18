// Formatters shared by all pages. Same rules as the server-side #mlt utility (web/Formats.java).

const pad = (n) => String(n).padStart(2, '0');

/** Metric value: 4 decimals, integers without fraction, exponent for |x| < 1e-4 or >= 1e6. */
export function metric(value) {
  if (value === null || value === undefined || !Number.isFinite(value)) return '—';
  const abs = Math.abs(value);
  if (abs !== 0 && (abs < 0.0001 || abs >= 1_000_000)) {
    return value.toExponential(1).replace('e+', 'e');
  }
  if (Number.isInteger(value)) return String(value);
  return value.toFixed(4);
}

/** Two most significant units: 1h 42m, 4m 05s, 38s, 2d 03h. Three units with full=true. */
export function duration(ms, full = false) {
  const total = Math.max(0, Math.floor(ms / 1000));
  const d = Math.floor(total / 86400);
  const h = Math.floor((total % 86400) / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  if (full) {
    if (d > 0) return `${d}d ${pad(h)}h ${pad(m)}m`;
    if (h > 0) return `${h}h ${pad(m)}m ${pad(s)}s`;
    if (m > 0) return `${m}m ${pad(s)}s`;
    return `${s}s`;
  }
  if (d > 0) return `${d}d ${pad(h)}h`;
  if (h > 0) return `${h}h ${pad(m)}m`;
  if (m > 0) return `${m}m ${pad(s)}s`;
  return `${s}s`;
}

/** YYYY-MM-DD HH:mm in the browser's time zone (seconds with full=true). */
export function dateTime(date, full = false) {
  const base = `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
  return full ? `${base}:${pad(date.getSeconds())}` : base;
}

/** just now · 12 min ago · 3 h ago · yesterday · 4 days ago · then the date. */
export function relative(date, now = new Date()) {
  const sec = Math.round((now - date) / 1000);
  if (sec < 60) return 'just now';
  const min = Math.floor(sec / 60);
  if (min < 60) return `${min} min ago`;
  const hours = Math.floor(min / 60);
  if (hours < 24) return `${hours} h ago`;
  const startOfDay = (d) => new Date(d.getFullYear(), d.getMonth(), d.getDate());
  const days = Math.round((startOfDay(now) - startOfDay(date)) / 86400000);
  if (days <= 1) return 'yesterday';
  if (days < 7) return `${days} days ago`;
  return dateTime(date);
}

/** Decimal units, one decimal: B, KB, MB, GB. */
export function fileSize(bytes) {
  if (bytes < 1000) return `${bytes} B`;
  const units = ['KB', 'MB', 'GB', 'TB'];
  let value = bytes;
  let unit = -1;
  while (value >= 1000 && unit < units.length - 1) { value /= 1000; unit += 1; }
  return `${value.toFixed(1)} ${units[unit]}`;
}

export const count = (n) => n.toLocaleString('en-US');

/** Rewrites server-rendered <time data-format> elements in the local time zone. */
export function formatTimes(root = document) {
  root.querySelectorAll('time[data-format][datetime]').forEach((el) => {
    const date = new Date(el.getAttribute('datetime'));
    if (Number.isNaN(date.getTime())) return;
    const mode = el.dataset.format;
    el.title = dateTime(date, true);
    if (mode === 'relative') el.textContent = relative(date);
    else el.textContent = dateTime(date, mode === 'full');
  });
}

/** Ticks [data-live-since] durations once a second (RUNNING runs). */
export function startLiveDurations(root = document) {
  const tick = () => {
    root.querySelectorAll('[data-live-since]').forEach((el) => {
      const since = new Date(el.dataset.liveSince);
      if (!Number.isNaN(since.getTime())) {
        el.textContent = duration(Date.now() - since, el.hasAttribute('data-live-full'));
      }
    });
  };
  tick();
  return setInterval(tick, 1000);
}
