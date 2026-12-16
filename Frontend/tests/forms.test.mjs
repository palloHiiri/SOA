import { test } from "node:test";
import assert from "node:assert/strict";
import {
  passengerErrors,
  phoneError,
  journeyError,
  validDate,
} from "../src/validation.ts";
import { friendlyMessage, fieldMessage } from "../src/errors.ts";
const document = {
  id: 1,
  code: "RU_PASSPORT",
  name: "Паспорт",
  schema: {
    required: ["series", "number", "issuedAt"],
    properties: {
      series: { type: "string", pattern: "^[0-9]{4}$" },
      number: { type: "string", pattern: "^[0-9]{6}$" },
      issuedAt: { type: "string", format: "date" },
      issuedBy: { type: "string", minLength: 1, maxLength: 500 },
      departmentCode: { type: "string", pattern: "^[0-9]{3}-[0-9]{3}$" },
    },
  },
};
const draft = {
  lastName: "Иванов",
  firstName: "Иван",
  hasNoPatronymic: true,
  patronymic: "",
  dateOfBirth: "2000-01-01",
  documentTypeId: "1",
  documentData: { series: "1234", number: "123456", issuedAt: "2020-01-01" },
};
const check = (changes = {}) =>
  passengerErrors({ ...draft, ...changes }, document, "2026-11-16");
test("valid names include Cyrillic, accents and compound names", () => {
  for (const name of [
    "Анна-Мария",
    "O’Connor",
    "Ёлкин",
    "De la Cruz",
    "А".repeat(100),
  ])
    assert.equal(check({ lastName: name }).lastName, undefined, name);
});
test("blank, numeric, markup, repeated spaces and oversized names fail", () => {
  for (const name of [
    "",
    " ",
    "123",
    "<script>alert(1)</script>",
    "Иван  Иванов",
    "Иван ",
    "А".repeat(101),
    "Я".repeat(10000),
  ])
    assert.ok(check({ lastName: name }).lastName, name);
});
test("patronymic required only when selected", () => {
  assert.equal(check().patronymic, undefined);
  assert.ok(check({ hasNoPatronymic: false }).patronymic);
});
test("dates reject future and nonexistent dates", () => {
  for (const value of [
    "2026-11-17",
    "2025-02-29",
    "2026-02-30",
    "2026-13-01",
    "not a date",
    "",
  ])
    assert.ok(check({ dateOfBirth: value }).dateOfBirth, value);
  assert.equal(validDate("2024-02-29"), true);
});
test("document checks required fields, digits, date order and length boundaries", () => {
  assert.deepEqual(check(), {});
  for (const [key, value] of [
    ["series", "12ab"],
    ["number", "1234567"],
    ["number", "x".repeat(10000)],
    ["issuedAt", "1999-01-01"],
    ["issuedAt", "2026-11-17"],
    ["issuedAt", "2025-02-29"],
    ["issuedBy", "А".repeat(501)],
    ["departmentCode", "123456"],
  ])
    assert.ok(
      check({ documentData: { ...draft.documentData, [key]: value } })[
        `document.${key}`
      ],
      key,
    );
  assert.equal(
    check({
      documentData: { ...draft.documentData, issuedBy: "А".repeat(500) },
    })["document.issuedBy"],
    undefined,
  );
  assert.ok(passengerErrors(draft, undefined, "2026-11-16").documentTypeId);
});
test("phone rejects invalid and oversized values, permits clearing", () => {
  for (const value of ["", "+7 (900) 123-45-67", "1234567", "1".repeat(32)])
    assert.equal(phoneError(value), "");
  for (const value of [
    "abc",
    "123",
    "+" + "1".repeat(32),
    "1".repeat(10000),
    "<img src=x>",
  ])
    assert.ok(phoneError(value));
});
test("journey requires different stations and valid current or future date", () => {
  assert.equal(journeyError("1", "2", "2026-11-16", "2026-11-16"), "");
  for (const args of [
    ["", "2", "2026-11-16"],
    ["1", "1", "2026-11-16"],
    ["1", "2", "2026-11-15"],
    ["1", "2", "2026-02-30"],
    ["1", "2", ""],
  ])
    assert.ok(journeyError(...args, "2026-11-16"));
});
test("server errors remain understandable and do not expose implementation details", () => {
  for (const code of [400, 401, 403, 404, 409, 413, 429, 500, 502, 503])
    assert.match(friendlyMessage("Request validation failed", code), /[а-я]/i);
  assert.equal(fieldMessage("must not be blank"), "Заполните поле.");
  assert.match(fieldMessage("size must be between 1 and 100"), /100/);
  assert.equal(
    friendlyMessage("Выберите другое место", 409),
    "Выберите другое место",
  );
});
