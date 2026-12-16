const defaults: Record<number, string> = {
  400: "Проверьте введённые данные.",
  401: "Войдите в аккаунт, чтобы продолжить.",
  403: "У вас нет доступа к этому действию.",
  404: "Запись не найдена. Обновите страницу.",
  409: "Данные изменились или действие уже выполнено. Обновите список и попробуйте снова.",
  413: "Слишком много данных. Сократите введённый текст.",
  429: "Слишком много запросов. Подождите немного.",
  500: "Не удалось выполнить действие. Попробуйте позже.",
  502: "Сервис временно недоступен. Попробуйте позже.",
  503: "Сервис временно недоступен. Попробуйте позже.",
};
export function friendlyMessage(
  message: string | undefined,
  status: number,
): string {
  if (message && /[а-яё]/i.test(message)) return message;
  if (message && /already.*cart/i.test(message))
    return "Этот билет уже в корзине.";
  if (message && /not available|already booked|already locked/i.test(message))
    return "Это место уже занято. Выберите другое.";
  if (message && /session is not open/i.test(message))
    return "Время оплаты истекло или платёж уже выполнен. Обновите заказ.";
  return (
    defaults[status] || "Не удалось выполнить действие. Попробуйте ещё раз."
  );
}
export function fieldMessage(message: string | undefined): string {
  if (message && /[а-яё]/i.test(message)) return message;
  if (message && /must not be (blank|null|empty)/i.test(message))
    return "Заполните поле.";
  const size = message?.match(/size must be between (\d+) and (\d+)/);
  if (size) return `Допустимо от ${size[1]} до ${size[2]} символов.`;
  if (message && /past|present/i.test(message))
    return "Дата не может быть в будущем.";
  return "Проверьте значение поля.";
}
export function fieldLabel(field: string | undefined): string {
  if (field?.includes("documentData")) return "Документ";
  return (
    (
      {
        firstName: "Имя",
        lastName: "Фамилия",
        patronymic: "Отчество",
        dateOfBirth: "Дата рождения",
        phone: "Телефон",
        benefitId: "Льгота",
        documentTypeId: "Тип документа",
      } as Record<string, string>
    )[field || ""] || "Поле"
  );
}
