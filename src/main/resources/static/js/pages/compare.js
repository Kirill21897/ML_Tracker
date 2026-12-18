// Comparison dashboard: bar chart of latest values and the metric history of every run.
import { initFilterForms } from '../filters.js';
import { lineChart, htmlLegend, chartTable, seriesStyle, setupCharts, token, bestIndices } from '../charts.js';
import { metric as formatMetric } from '../format.js';

initFilterForms();

const data = JSON.parse(document.getElementById('compare-data')?.textContent || '{}');
const runs = data.runs || [];

function barChart(canvas) {
  setupCharts();
  const values = runs.map((r) => r.value);
  const best = bestIndices(values, data.lowerIsBetter);
  const present = values.filter((v) => v !== null);
  const min = Math.min(...present);
  const max = Math.max(...present);

  // Zoom in when values are close, and say so: the bar axis must otherwise start at 0.
  let axisMin = 0;
  if (present.length > 1 && min > 0 && (max - min) / max < 0.2) {
    const span = max - min || max * 0.05;
    const step = 10 ** Math.floor(Math.log10(span));
    axisMin = Math.max(0, Math.floor((min - span * 0.5) / step) * step);
  }
  const note = document.querySelector('[data-bar-note]');
  if (note && axisMin > 0) {
    note.textContent = `Bar axis starts at ${Number(axisMin.toPrecision(6))} to show the gap.`;
    note.hidden = false;
  }

  const mono = { family: token('--mlt-font-mono'), size: 11 };
  const labels = {
    id: 'valueLabels',
    afterDatasetsDraw(chart) {
      const { ctx } = chart;
      const meta = chart.getDatasetMeta(0);
      ctx.save();
      ctx.font = `11px ${token('--mlt-font-mono')}`;
      ctx.textBaseline = 'middle';
      meta.data.forEach((bar, i) => {
        const v = values[i];
        ctx.fillStyle = v === null ? token('--mlt-text-2') : token('--mlt-ink');
        const text = v === null ? '— not logged' : `${formatMetric(v)}${best.has(i) ? ' best' : ''}`;
        const x = v === null ? chart.scales.x.left + 6 : bar.x + 6;
        ctx.fillText(text, x, bar.y);
      });
      ctx.restore();
    },
  };

  return new Chart(canvas, {
    type: 'bar',
    data: {
      labels: runs.map((r) => r.name),
      datasets: [{
        data: values,
        backgroundColor: runs.map((r, i) => (best.has(i) ? token('--mlt-best') : seriesStyle(r.index).color)),
        borderRadius: 3,
        barThickness: 18,
      }],
    },
    options: {
      indexAxis: 'y',
      layout: { padding: { right: 90 } },
      scales: {
        x: { min: axisMin, beginAtZero: axisMin === 0, border: { display: false }, ticks: { font: mono } },
        y: { grid: { display: false }, border: { display: false }, ticks: { font: mono, color: token('--mlt-ink') } },
      },
      plugins: { tooltip: { enabled: false } },
    },
    plugins: [labels],
  });
}

if (typeof Chart !== 'undefined' && data.metric) {
  const bar = document.getElementById('bar-chart');
  if (bar) barChart(bar);

  const canvas = document.getElementById('history-chart');
  if (canvas) {
    const series = runs.map((r) => ({
      label: r.name,
      points: r.points,
      lowerIsBetter: data.lowerIsBetter,
      style: seriesStyle(r.index),
    }));
    const chart = lineChart(canvas, series, { yTitle: data.metric });
    const legend = document.querySelector('[data-legend-for="history-chart"]');
    htmlLegend(legend, chart);
    // Runs without the metric stay in the legend, marked "no data".
    [...legend.children].forEach((li, i) => {
      if (!series[i].points.length) {
        li.classList.add('is-empty');
        li.querySelector('button').append(document.createTextNode(' · no data'));
      }
    });
    const table = document.querySelector('[data-chart-table="history-chart"]');
    table?.addEventListener('toggle', () => { if (table.open) chartTable(table, series); });
  }
}
