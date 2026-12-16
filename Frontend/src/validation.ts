import type { DocumentType } from "./api";
export type FieldErrors = Record<string, string>;
export type PassengerFields = {
  firstName: string;
  lastName: string;
  patronymic: string;
  hasNoPatronymic: boolean;
  dateOfBirth: string;
  documentTypeId: string;
  documentData: Record<string, string>;
};
const personName = /^[\p{L}\p{M}]+(?:[ '’.-][\p{L}\p{M}]+)*$/u;
export function validDate(value: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const d = new Date(`${value}T12:00:00Z`);
  return Number.isFinite(d.getTime()) && d.toISOString().slice(0, 10) === value;
}
export function phoneError(value: string): string {
  return !value ||
    (value.length <= 32 && /^\+?[0-9][0-9 ()-]{5,30}[0-9]$/.test(value))
    ? ""
    : "Введите телефон из 7–32 символов: цифры, пробелы, +, скобки или дефис.";
}
export function passengerErrors(
  draft: PassengerFields,
  documentType: DocumentType | undefined,
  today: string,
): FieldErrors {
  const errors: FieldErrors = {};
  for (const key of ["lastName", "firstName", "patronymic"] as const) {
    if (key === "patronymic" && draft.hasNoPatronymic) continue;
    const value = draft[key];
    if (!value.trim()) errors[key] = "Заполните поле.";
    else if (value.length > 100) errors[key] = "Не больше 100 символов.";
    else if (!personName.test(value))
      errors[key] =
        "Используйте буквы, одиночные пробелы, дефис, точку или апостроф.";
  }
  if (!validDate(draft.dateOfBirth))
    errors.dateOfBirth = "Введите существующую дату.";
  else if (draft.dateOfBirth > today)
    errors.dateOfBirth = "Дата рождения не может быть в будущем.";
  if (!documentType || !draft.documentTypeId)
    errors.documentTypeId = "Выберите тип документа.";
  if (documentType)
    for (const [key, rule] of Object.entries(
      documentType.schema.properties || {},
    )) {
      const value = draft.documentData[key] || "",
        field = `document.${key}`;
      if (!value.trim()) {
        if (documentType.schema.required?.includes(key))
          errors[field] = "Заполните поле.";
        continue;
      }
      if (value.length > (rule.maxLength ?? 1000))
        errors[field] = `Не больше ${rule.maxLength ?? 1000} символов.`;
      else if (rule.minLength && value.length < rule.minLength)
        errors[field] = `Не меньше ${rule.minLength} символов.`;
      else if (rule.format === "date" && !validDate(value))
        errors[field] = "Введите существующую дату.";
      else if (rule.format === "date" && value > today)
        errors[field] = "Дата выдачи не может быть в будущем.";
      else if (
        key === "issuedAt" &&
        validDate(draft.dateOfBirth) &&
        value < draft.dateOfBirth
      )
        errors[field] = "Дата выдачи не может быть раньше даты рождения.";
      else if (rule.pattern) {
        try {
          if (!new RegExp(rule.pattern, "u").test(value))
            errors[field] =
              (
                {
                  series: "Серия должна содержать 4 цифры.",
                  number: "Номер должен содержать 6 цифр.",
                  departmentCode: "Введите код в формате 123-456.",
                } as Record<string, string>
              )[key] || "Проверьте формат значения.";
        } catch {
          errors[field] = "Не удалось проверить поле. Попробуйте позже.";
        }
      }
    }
  return errors;
}
export function journeyError(
  origin: string,
  destination: string,
  date: string,
  today: string,
): string {
  if (!origin || !destination) return "Выберите обе станции.";
  if (origin === destination) return "Выберите разные станции.";
  if (!validDate(date)) return "Введите существующую дату отправления.";
  if (date < today) return "Дата отправления не может быть в прошлом.";
  return "";
}
