// GET filter forms: debounced search (300 ms) and selects that apply on change.
export function initFilterForms() {
  document.querySelectorAll('[data-filter-form]').forEach((form) => {
    let timer;
    form.querySelectorAll('[data-debounce-submit]').forEach((input) => {
      input.addEventListener('input', () => {
        clearTimeout(timer);
        timer = setTimeout(() => form.requestSubmit(), 300);
      });
    });
    form.querySelectorAll('[data-autosubmit]').forEach((select) => {
      select.addEventListener('change', () => form.requestSubmit());
    });
  });
  // Keep the caret in the search box after a debounced reload.
  const search = document.querySelector('[data-debounce-submit]');
  if (search && search.value && new URL(window.location.href).searchParams.has('q')) {
    search.focus();
    search.setSelectionRange(search.value.length, search.value.length);
  }
}
