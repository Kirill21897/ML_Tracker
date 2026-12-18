import { toast } from '../toast.js';

// Copy full example: every code block marked data-example, in order.
document.querySelector('[data-copy-example]')?.addEventListener('click', async () => {
  const code = [...document.querySelectorAll('code[data-example]')]
    .map((el) => el.textContent)
    .join('\n\n');
  try {
    await navigator.clipboard.writeText(`${code}\n`);
    toast('Copied to clipboard');
  } catch {
    toast('Couldn’t copy — select the text and copy it manually', { type: 'error' });
  }
});

// "On this page": highlight the section currently in view.
const links = new Map(
  [...document.querySelectorAll('.mlt-toc a')].map((a) => [a.getAttribute('href').slice(1), a]),
);
const observer = new IntersectionObserver((entries) => {
  entries.forEach((entry) => {
    if (!entry.isIntersecting) return;
    links.forEach((a) => a.removeAttribute('aria-current'));
    links.get(entry.target.id)?.setAttribute('aria-current', 'true');
  });
}, { rootMargin: '0px 0px -70% 0px' });
document.querySelectorAll('.mlt-guide__step').forEach((section) => observer.observe(section));
