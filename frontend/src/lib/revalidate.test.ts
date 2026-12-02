import { describe, expect, it } from "vitest";

import { isValidRevalidateSecret } from "@/lib/revalidate";

describe("isValidRevalidateSecret", () => {
  it("같은 값이면 true다", () => {
    expect(isValidRevalidateSecret("s3cret", "s3cret")).toBe(true);
  });

  it.each([
    ["다른 값", "other", "s3cret"],
    ["길이가 다른 값", "s3cret-longer", "s3cret"],
    ["받은 값이 null", null, "s3cret"],
    ["기대값이 없음", "s3cret", undefined],
    ["둘 다 빈 값", "", ""],
  ])("%s이면 false다", (_name, received, expected) => {
    expect(isValidRevalidateSecret(received, expected)).toBe(false);
  });
});
