import { donutChart, token } from '../charts.js';

const canvas = document.getElementById('status-chart');
const data = document.getElementById('status-data');

if (canvas && data) {
  const counts = JSON.parse(data.textContent);
  donutChart(canvas, {
    labels: ['Finished', 'Failed', 'Cancelled', 'Running'],
    values: [counts.finished, counts.failed, counts.cancelled, counts.running],
    colors: [token('--mlt-finished'), token('--mlt-failed'), token('--mlt-cancelled'), token('--mlt-running')],
  });
}
