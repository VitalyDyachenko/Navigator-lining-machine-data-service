const form = document.querySelector('#upload-form');
const status = document.querySelector('#upload-status');
const controls = [...form.elements];

form.addEventListener('submit', async (event) => {
  event.preventDefault(); //отмняем переход на новую страницу при отправке
  const body = new FormData(form);
  controls.forEach(control => control.disabled = true);
  status.textContent = 'Идёт загрузка…';

  try {
    const response = await fetch('/api/works', { method: 'POST', body });
    const result = await response.json();
    if (!response.ok) throw new Error(result.message || "Сервер отклонил загрузку.");
    form.reset();
    status.textContent = 'Комплект из трёх файлов сохранён.';
  } catch (error) {
    status.textContent = 'Ошибка загрузки: ' + error.message;
  } finally {
    controls.forEach(control => control.disabled = false);
  }
});

