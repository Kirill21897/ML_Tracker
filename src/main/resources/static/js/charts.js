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
