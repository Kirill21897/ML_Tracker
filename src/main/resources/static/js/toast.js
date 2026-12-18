// Toasts: bottom-right, role="status", disappear after 5 s, paused while hovered.

// Icons come from the asset kit, rendered by the layout into <template id="icon-...">.
function kitIcon(name) {
  const tpl = document.getElementById(`icon-${name}`);
  return tpl ? tpl.content.cloneNode(true) : document.createTextNode('');
}

function container() {
  let el = document.getElementById('toasts');
  if (!el) {
    el = document.createElement('div');
    el.id = 'toasts';
    el.className = 'mlt-toasts';
    document.body.append(el);
  }
  return el;
}

export function toast(message, { type = 'success', timeout = 5000 } = {}) {
  const el = document.createElement('div');
  el.className = `mlt-toast${type === 'error' ? ' mlt-toast--error' : ''}`;
  el.setAttribute('role', type === 'error' ? 'alert' : 'status');
  el.setAttribute('aria-live', type === 'error' ? 'assertive' : 'polite');

  const iconEl = document.createElement('span');
  iconEl.className = 'mlt-toast__icon';
  iconEl.append(kitIcon(type === 'error' ? 'warning' : 'check'));

  const text = document.createElement('span');
  text.className = 'mlt-toast__text';
  text.textContent = message;

  const close = document.createElement('button');
  close.type = 'button';
  close.className = 'mlt-btn mlt-btn--ghost mlt-btn--icon mlt-btn--sm';
  close.setAttribute('aria-label', 'Dismiss notification');
  close.append(kitIcon('close'));

  el.append(iconEl, text, close);
  container().append(el);

  let remaining = timeout;
  let started = Date.now();
  let timer = setTimeout(remove, remaining);

  function remove() { clearTimeout(timer); el.remove(); }

  el.addEventListener('mouseenter', () => { clearTimeout(timer); remaining -= Date.now() - started; });
  el.addEventListener('mouseleave', () => { started = Date.now(); timer = setTimeout(remove, Math.max(remaining, 1000)); });
  close.addEventListener('click', remove);
  return el;
}
