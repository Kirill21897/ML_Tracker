// Behaviour shared by every page. Pages work without JS; this only adds interactivity.
import { formatTimes, startLiveDurations } from './format.js';
import { toast } from './toast.js';
import { initRegisterForm } from './register.js';

// ---------- Sidebar collapse (persisted as mlt.sidebar=collapsed) ----------
function initSidebar() {
  const button = document.querySelector('[data-sidebar-toggle]');
  if (!button) return;
  const label = button.querySelector('.mlt-nav-item__label');
  const sync = () => {
    const collapsed = document.documentElement.dataset.sidebar === 'collapsed';
    button.setAttribute('aria-pressed', String(collapsed));
    button.setAttribute('aria-label', collapsed ? 'Expand sidebar' : 'Collapse sidebar');
    if (label) label.textContent = collapsed ? 'Expand' : 'Collapse';
  };
  sync();
  button.addEventListener('click', () => {
    const root = document.documentElement;
    const collapsed = root.dataset.sidebar !== 'collapsed';
    if (collapsed) root.dataset.sidebar = 'collapsed';
    else delete root.dataset.sidebar;
    try {
      if (collapsed) localStorage.setItem('mlt.sidebar', 'collapsed');
      else localStorage.removeItem('mlt.sidebar');
    } catch { /* storage unavailable */ }
    sync();
  });
}

// ---------- Dropdown menus: arrows, Home/End, Esc, click outside ----------
function initMenus() {
  document.querySelectorAll('[data-menu]').forEach((wrap) => {
    const button = wrap.querySelector('[aria-haspopup="menu"]');
    const menu = wrap.querySelector('[role="menu"]');
    if (!button || !menu) return;
    const items = () => [...menu.querySelectorAll('[role="menuitem"]')];

    const open = (focusIndex = 0) => {
      menu.hidden = false;
      button.setAttribute('aria-expanded', 'true');
      const list = items();
      list[(focusIndex + list.length) % list.length]?.focus();
    };
    const close = (returnFocus = true) => {
      if (menu.hidden) return;
      menu.hidden = true;
      button.setAttribute('aria-expanded', 'false');
      if (returnFocus) button.focus();
    };

    button.addEventListener('click', () => (menu.hidden ? open() : close()));
    button.addEventListener('keydown', (event) => {
      if (event.key === 'ArrowDown') { event.preventDefault(); open(0); }
      if (event.key === 'ArrowUp') { event.preventDefault(); open(-1); }
    });
    menu.addEventListener('keydown', (event) => {
      const list = items();
      const index = list.indexOf(document.activeElement);
      const move = {
        ArrowDown: index + 1, ArrowUp: index - 1, Home: 0, End: list.length - 1,
      }[event.key];
      if (move !== undefined) {
        event.preventDefault();
        list[(move + list.length) % list.length].focus();
      } else if (event.key === 'Escape') {
        event.preventDefault();
        close();
      } else if (event.key === 'Tab') {
        close(false);
      }
    });
    document.addEventListener('click', (event) => {
      if (!wrap.contains(event.target)) close(false);
    });
  });
}

// ---------- Copy to clipboard ----------
async function copy(text) {
  try {
    await navigator.clipboard.writeText(text);
    toast('Copied to clipboard');
  } catch {
    toast('Couldn’t copy — select the text and copy it manually', { type: 'error' });
  }
}

function initCopy() {
  document.addEventListener('click', (event) => {
    const value = event.target.closest('[data-copy]');
    if (value) { copy(value.dataset.copy); return; }
    const code = event.target.closest('[data-copy-code]');
    if (code) copy(code.closest('.mlt-code').querySelector('code').textContent);
  });
}

// ---------- Show / hide password ----------
function initPasswordToggles() {
  document.querySelectorAll('[data-password-toggle]').forEach((button) => {
    const input = document.getElementById(button.dataset.passwordToggle);
    if (!input) return;
    button.addEventListener('click', () => {
      const show = input.type === 'password';
      input.type = show ? 'text' : 'password';
      button.setAttribute('aria-pressed', String(show));
      button.setAttribute('aria-label', show ? 'Hide password' : 'Show password');
    });
  });
}

// ---------- Submit buttons in the Loading state ----------
export function setLoading(button, loading, text) {
  if (loading) {
    button.dataset.label = button.innerHTML;
    button.style.width = `${button.offsetWidth}px`;
    button.setAttribute('aria-busy', 'true');
    button.innerHTML = '<span class="mlt-btn__pixels" aria-hidden="true"><i></i><i></i><i></i></span>';
    button.append(document.createTextNode(text || button.dataset.loadingText || 'Saving…'));
  } else if (button.dataset.label !== undefined) {
    button.innerHTML = button.dataset.label;
    button.removeAttribute('aria-busy');
    button.style.width = '';
  }
}

function initLoadingForms() {
  document.querySelectorAll('form[data-loading-form]').forEach((form) => {
    form.addEventListener('submit', (event) => {
      if (event.defaultPrevented) return;
      const button = form.querySelector('[type="submit"]');
      if (button) setLoading(button, true);
      // readOnly instead of disabled: disabled fields are not submitted
      form.querySelectorAll('input, textarea').forEach((field) => { field.readOnly = true; });
    });
  });
}

// ---------- Flash toast after a redirect ----------
function initFlashToast() {
  const el = document.getElementById('toasts');
  if (el?.dataset.toast) toast(el.dataset.toast, { type: el.dataset.toastType || 'success' });
  // Toast carried over a client-side reload (see pages/run-*.js).
  const stored = sessionStorage.getItem('mlt.toast');
  if (stored) {
    sessionStorage.removeItem('mlt.toast');
    try { const { message, type } = JSON.parse(stored); toast(message, { type }); } catch { /* ignore */ }
  }
}

function initReload() {
  document.querySelectorAll('[data-reload]').forEach((el) => {
    el.addEventListener('click', (event) => { event.preventDefault(); window.location.reload(); });
  });
}

document.querySelectorAll('form[data-register-form]').forEach(initRegisterForm);
initSidebar();
initMenus();
initCopy();
initPasswordToggles();
initLoadingForms();
initFlashToast();
initReload();
formatTimes();
startLiveDurations();
