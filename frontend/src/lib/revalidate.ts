import { createHash, timingSafeEqual } from "node:crypto";

export const PUBLIC_DATA_TAG = "public-data";

// digest로 길이를 맞춰 비교해 시간 차로 값을 추측하지 못하게 한다.
export function isValidRevalidateSecret(received: string | null, expected: string | undefined): boolean {
  if (!expected || received === null) return false;
  const digest = (value: string) => createHash("sha256").update(value).digest();
  return timingSafeEqual(digest(received), digest(expected));
}
