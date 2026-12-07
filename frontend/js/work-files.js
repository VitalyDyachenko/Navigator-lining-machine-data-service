const fileSpecs = [
  { extension: '.srv', field: 'surveyFile', label: 'Съёмка' },
  { extension: '.prm', field: 'calculationFile', label: 'Проект' },
  { extension: '.crm', field: 'correctionFile', label: 'Выправка' },
];
const maxFileSize = 10 * 1024 * 1024;
const maxTotalSize = 30 * 1024 * 1024;

export function getWorkFiles(files) {
  const entries = fileSpecs.map(spec => {
    const matches = files.filter(file => file.name.toLowerCase().endsWith(spec.extension));
    if (matches.length === 0) throw new Error(`В папке отсутствует файл ${spec.extension}.`);
    if (matches.length > 1) throw new Error(`Найдено несколько файлов ${spec.extension}. Выберите папку с одним комплектом.`);
    const file = matches[0];
    if (file.size === 0) throw new Error(`Файл ${file.name} пуст.`);
    if (file.size > maxFileSize) throw new Error(`Файл ${file.name} превышает 10 МиБ.`);
    return { ...spec, file };
  });
  const names = entries.map(({ file, extension }) => file.name.slice(0, -extension.length));
  if (!names[0] || !names.every(name => name === names[0])) {
    throw new Error('Имена файлов до расширения должны совпадать с учётом регистра.');
  }
  const directories = entries.map(({ file }) => {
    const path = file.webkitRelativePath || file.name;
    return path.slice(0, path.lastIndexOf('/') + 1);
  });
  if (!directories.every(directory => directory === directories[0])) {
    throw new Error('Все три файла должны находиться в одной папке.');
  }
  if (entries.reduce((total, { file }) => total + file.size, 0) > maxTotalSize) {
    throw new Error('Размер комплекта превышает 30 МиБ.');
  }
  return entries;
}

