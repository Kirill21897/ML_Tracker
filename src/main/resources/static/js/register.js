// Registration: the same rules as the server (AuthPageController), shown after blur and on submit.

const bytes = (s) => new TextEncoder().encode(s).length;

export function initRegisterForm(form) {
  const min = Number(form.dataset.passwordMin || 12);
  const field = (name) => form.elements.namedItem(name);

  const rules = {
    displayName: (v) => {
      const s = v.trim();
      if (!s) return 'Enter your name';
      if (s.length > 80) return 'Keep it under 80 characters';
      return null;
    },
    username: (v) => (/^[a-z0-9_]{3,32}$/.test(v.trim().toLowerCase())
      ? null : 'Use 3–32 characters: letters, digits or _'),
    password: (v) => {
      if (!v.trim() || v.length < min) return `Use at least ${min} characters`;
      if (bytes(v) > 72) return 'Use a shorter password (up to 72 bytes)';
      return null;
    },
    confirmPassword: (v) => (v === field('password').value ? null : 'Passwords don’t match'),
  };

  const show = (name, message) => {
    const input = field(name);
    const error = form.querySelector(`[data-error-for="${name}"]`);
    const hint = document.getElementById(`${name}-hint`);
    if (!input || !error) return;
    error.querySelector('span').textContent = message || '';
    error.hidden = !message;
    if (hint) hint.hidden = Boolean(message);
    if (message) {
      input.setAttribute('aria-invalid', 'true');
      input.setAttribute('aria-describedby', error.id);
    } else {
      input.removeAttribute('aria-invalid');
      if (hint) input.setAttribute('aria-describedby', hint.id);
      else input.removeAttribute('aria-describedby');
    }
  };

  const check = (name) => {
    const message = rules[name](field(name).value);
    show(name, message);
    return message;
  };

  Object.keys(rules).forEach((name) => {
    const input = field(name);
    input?.addEventListener('blur', () => { if (input.value || input.hasAttribute('aria-invalid')) check(name); });
    input?.addEventListener('input', () => { if (input.hasAttribute('aria-invalid')) check(name); });
  });

  // Capture phase: runs before the generic loading-state handler in app.js.
  form.addEventListener('submit', (event) => {
    const failed = Object.keys(rules).filter((name) => check(name));
    if (failed.length) {
      event.preventDefault();
      field(failed[0]).focus();
    }
  }, true);
}
