import { BadRequestError } from "../errors.js";

export function parsePositiveInt(raw: string, label: string): number {
  if (!/^\d+$/.test(raw)) {
    throw new BadRequestError(`${label} không hợp lệ: "${raw}"`, "INVALID_ID");
  }
  const value = Number.parseInt(raw, 10);
  if (!Number.isSafeInteger(value) || value <= 0) {
    throw new BadRequestError(`${label} không hợp lệ: "${raw}"`, "INVALID_ID");
  }
  return value;
}
