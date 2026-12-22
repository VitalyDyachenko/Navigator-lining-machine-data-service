// Оформление выбора периода; значение и событие change остаются у исходного select.
export function connectPeriodSelect(select) {
  const root = select.closest('.period-select');
  const trigger = root.querySelector('.period-select-trigger');
  const label = root.querySelector('.period-select-label');
  const list = root.querySelector('[role="listbox"]');
  const options = Array.from(select.options, (option, index) => {
    const item = document.createElement('div');
    item.id = `${list.id}-${index}`;
    item.role = 'option';
    item.textContent = option.textContent;
    item.addEventListener('pointermove', () => highlight(index));
    item.addEventListener('click', () => choose(index));
    list.append(item);
    return item;
  });
  let active = select.selectedIndex;

  function highlight(index) {
    active = index;
    options.forEach((item, i) => item.classList.toggle('is-active', i === active));
    trigger.setAttribute('aria-activedescendant', options[active].id);
  }
  function sync() {
    label.textContent = select.selectedOptions[0].textContent;
    options.forEach((item, i) => item.setAttribute('aria-selected', String(i === select.selectedIndex)));
    if (!list.hidden) highlight(select.selectedIndex);
  }
  function close() {
    list.hidden = true;
    trigger.setAttribute('aria-expanded', 'false');
    trigger.removeAttribute('aria-activedescendant');
  }
  function open() {
    list.hidden = false;
    trigger.setAttribute('aria-expanded', 'true');
    highlight(select.selectedIndex);
  }
  function choose(index) {
    const changed = select.selectedIndex !== index;
    select.selectedIndex = index;
    sync();
    close();
    trigger.focus();
    if (changed) select.dispatchEvent(new Event('change', { bubbles: true }));
  }

  trigger.addEventListener('click', () => list.hidden ? open() : close());
  // Сохраняем фокус на combobox до click: иначе blur скроет пункт до выбора.
  list.addEventListener('pointerdown', event => event.preventDefault());
  trigger.addEventListener('keydown', event => {
    const { key } = event;
    if (key === 'Escape') {
      if (!list.hidden) { event.preventDefault(); event.stopPropagation(); close(); }
      return;
    }
    if (key === 'Tab') { close(); return; }
    if (!['ArrowDown', 'ArrowUp', 'Home', 'End', 'Enter', ' '].includes(key)) return;
    event.preventDefault();
    if (key === 'Enter' || key === ' ') {
      if (list.hidden) open(); else choose(active);
      return;
    }
    const wasClosed = list.hidden;
    if (wasClosed) open();
    if (key === 'Home') highlight(0);
    else if (key === 'End') highlight(options.length - 1);
    else if (!wasClosed) highlight(Math.max(0, Math.min(options.length - 1, active + (key === 'ArrowDown' ? 1 : -1))));
  });
  document.addEventListener('pointerdown', event => { if (!root.contains(event.target)) close(); });
  root.addEventListener('focusout', event => { if (!root.contains(event.relatedTarget)) close(); });
  window.addEventListener('hashchange', close);
  select.addEventListener('change', sync);
  sync();
  select.hidden = true;
  trigger.hidden = false;
}
