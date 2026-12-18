// Chart.js setup shared by all charts. Pages call only the factories below.
// Colours are read from the CSS tokens (css/tokens.css), never hard-coded.
/* global Chart */

const css = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

export const token = css;

export const SERIES_DASH = [[], [6, 4], [2, 3], [9, 3, 2, 3]];
export const SERIES_POINT = ['circle', 'rect', 'triangle', 'rectRot'];

/** Series style by selection order: colour 1–8, then the next dash pattern. */
export function seriesStyle(index) {
  const color = css(`--mlt-series-${(index % 8) + 1}`);
  const dash = SERIES_DASH[(index + Math.floor(index / 8)) % SERIES_DASH.length];
  return { color, dash, pointStyle: SERIES_POINT[index % 4] };
}

let configured = false;

export function setupCharts() {
  if (configured || typeof Chart === 'undefined') return;
  configured = true;
  Chart.defaults.font.family = css('--mlt-font-sans');
  Chart.defaults.font.size = 12;
  Chart.defaults.locale = 'en-US';
  Chart.defaults.color = css('--mlt-text-2');
  Chart.defaults.borderColor = css('--mlt-track');
  Chart.defaults.animation = matchMedia('(prefers-reduced-motion: reduce)').matches ? false : { duration: 250 };
  Chart.defaults.maintainAspectRatio = false;
  Chart.defaults.plugins.legend.display = false;
}

/** Doughnut, cutout 68%, legend is rendered in HTML by the page. */
export function donutChart(canvas, { labels, values, colors }) {
  setupCharts();
  return new Chart(canvas, {
    type: 'doughnut',
    data: {
      labels,
      datasets: [{
        data: values,
        backgroundColor: colors,
        borderColor: css('--mlt-surface'),
        borderWidth: 2,
        hoverOffset: 0,
      }],
    },
    options: {
      cutout: '68%',
      plugins: {
        tooltip: {
          backgroundColor: css('--mlt-surface'),
          borderColor: css('--mlt-border-strong'),
          borderWidth: 1,
          titleColor: css('--mlt-ink'),
          bodyColor: css('--mlt-ink'),
          bodyFont: { family: css('--mlt-font-mono') },
          padding: 10,
          cornerRadius: 8,
          displayColors: true,
        },
      },
    },
  });
}

/** Indices of the best value(s) of a series; ties are all best. */
export function bestIndices(values, lowerIsBetter) {
  const present = values.filter((v) => v !== null && v !== undefined);
  if (!present.length) return new Set();
  const best = lowerIsBetter ? Math.min(...present) : Math.max(...present);
  return new Set(values.flatMap((v, i) => (v === best ? [i] : [])));
}

function tooltipStyle() {
  return {
    backgroundColor: css('--mlt-surface'),
    borderColor: css('--mlt-border-strong'),
    borderWidth: 1,
    titleColor: css('--mlt-ink'),
    bodyColor: css('--mlt-ink'),
    titleFont: { family: css('--mlt-font-mono'), size: 12, weight: '600' },
    bodyFont: { family: css('--mlt-font-mono'), size: 11 },
    padding: 10,
    cornerRadius: 8,
    boxWidth: 8,
    boxHeight: 8,
  };
}

/**
 * Points as {x, y}; a step missing from the run's regular stride becomes a
 * null point, so the line breaks there instead of bridging the gap.
 */
function withGaps(points) {
  const data = [];
  let stride = Infinity;
  for (let i = 1; i < points.length; i += 1) stride = Math.min(stride, points[i][0] - points[i - 1][0]);
  points.forEach(([x, y], i) => {
    if (i > 0 && Number.isFinite(stride) && stride > 0 && x - points[i - 1][0] > stride) {
      data.push({ x: points[i - 1][0] + stride, y: null, i: -1 });
    }
    data.push({ x, y, i });
  });
  return data;
}

/**
 * Learning curve: metric value by step.
 * series: [{ label, points: [[step, value], ...], lowerIsBetter, style }]
 * The best point of every series is marked with the "best" colour.
 */
export function lineDataset(s, index) {
  const style = s.style || seriesStyle(index);
  const bestColor = css('--mlt-best');
  const white = css('--mlt-surface');
  const values = s.points.map((p) => p[1]);
  const best = bestIndices(values, s.lowerIsBetter);
  const data = withGaps(s.points);
  const isBest = data.map((p) => best.has(p.i));
  return {
    label: s.label,
    data,
    borderColor: style.color,
    backgroundColor: style.color,
    borderDash: style.dash,
    borderWidth: 2,
    tension: 0,
    spanGaps: false,
    pointStyle: style.pointStyle,
    pointRadius: isBest.map((b) => (b ? 4.5 : 0)),
    pointHoverRadius: 4,
    pointBackgroundColor: isBest.map((b) => (b ? bestColor : style.color)),
    pointBorderColor: isBest.map((b) => (b ? white : style.color)),
    pointBorderWidth: isBest.map((b) => (b ? 2 : 0)),
  };
}

export function lineChart(canvas, series, { yTitle } = {}) {
  setupCharts();
  const mono = { family: css('--mlt-font-mono'), size: 11 };

  const datasets = series.map((s, index) => lineDataset(s, index));

  return new Chart(canvas, {
    type: 'line',
    data: { datasets },
    options: {
      parsing: true,
      interaction: { mode: 'nearest', axis: 'x', intersect: false },
      scales: {
        x: {
          type: 'linear',
          title: { display: true, text: 'step', font: mono },
          grid: { display: false },
          border: { display: false },
          ticks: { font: mono, precision: 0 },
        },
        y: {
          beginAtZero: false,
          title: { display: Boolean(yTitle), text: yTitle, font: mono },
          border: { display: false },
          ticks: { font: mono },
        },
      },
      plugins: {
        tooltip: {
          ...tooltipStyle(),
          callbacks: {
            title: (items) => `step ${items[0]?.parsed.x ?? ''}`,
            label: (item) => `${item.dataset.label}  ${formatMetric(item.parsed.y)}`,
          },
        },
      },
    },
  });
}

function formatMetric(value) {
  if (value === null || value === undefined) return '—';
  const abs = Math.abs(value);
  if (Number.isInteger(value)) return String(value);
  if (abs !== 0 && (abs < 1e-4 || abs >= 1e6)) return value.toExponential(1).replace('e+', 'e');
  return value.toFixed(4);
}

/** HTML legend: dash sample + name; click toggles the series (aria-pressed). */
export function htmlLegend(list, chart) {
  list.replaceChildren();
  chart.data.datasets.forEach((dataset, index) => {
    const li = document.createElement('li');
    const button = document.createElement('button');
    button.type = 'button';
    button.setAttribute('aria-pressed', 'true');
    const svgNS = 'http://www.w3.org/2000/svg';
    const svg = document.createElementNS(svgNS, 'svg');
    svg.setAttribute('width', '24');
    svg.setAttribute('height', '8');
    svg.setAttribute('aria-hidden', 'true');
    const line = document.createElementNS(svgNS, 'line');
    line.setAttribute('x1', '0'); line.setAttribute('x2', '24');
    line.setAttribute('y1', '4'); line.setAttribute('y2', '4');
    line.setAttribute('stroke', dataset.borderColor);
    line.setAttribute('stroke-width', '2');
    if (dataset.borderDash?.length) line.setAttribute('stroke-dasharray', dataset.borderDash.join(' '));
    svg.append(line);
    button.append(svg, document.createTextNode(dataset.label));
    button.addEventListener('click', () => {
      const visible = chart.isDatasetVisible(index);
      chart.setDatasetVisibility(index, !visible);
      button.setAttribute('aria-pressed', String(!visible));
      chart.update();
    });
    li.append(button);
    list.append(li);
  });
}

/** "View as table": steps × series, missing values shown as "—". */
export function chartTable(details, series) {
  details.querySelector('.mlt-table-wrap')?.remove();
  const steps = [...new Set(series.flatMap((s) => s.points.map((p) => p[0])))].sort((a, b) => a - b);
  const lookup = series.map((s) => new Map(s.points.map(([x, y]) => [x, y])));
  const wrap = document.createElement('div');
  wrap.className = 'mlt-table-wrap';
  const table = document.createElement('table');
  table.className = 'mlt-table';
  const head = table.createTHead().insertRow();
  ['step', ...series.map((s) => s.label)].forEach((text, i) => {
    const th = document.createElement('th');
    th.scope = 'col';
    th.textContent = text;
    th.className = i === 0 ? 'mono' : 'num mono';
    head.append(th);
  });
  const body = table.createTBody();
  steps.forEach((step) => {
    const row = body.insertRow();
    const th = document.createElement('th');
    th.scope = 'row';
    th.className = 'mono';
    th.textContent = step;
    row.append(th);
    lookup.forEach((map) => {
      const cell = row.insertCell();
      cell.className = 'num';
      cell.textContent = formatMetric(map.has(step) ? map.get(step) : null);
    });
  });
  wrap.append(table);
  details.append(wrap);
}
