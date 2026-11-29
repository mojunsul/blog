import { describe, expect, it } from "vitest";

import { insertImageMarkdown, isUploadedImageUrl, validateImageFile } from "@/lib/image";

const UUID = "3f2b8c1e-4d5a-4b6c-8e7f-0a1b2c3d4e5f";
const URL_PNG = `https://objectstorage.ap-chuncheon-1.oraclecloud.com/n/axabc123/b/blog-images/o/${UUID}.png`;

describe("isUploadedImageUrl", () => {
  it("올린 이미지 주소는 통과한다", () => {
    expect(isUploadedImageUrl(URL_PNG)).toBe(true);
    expect(isUploadedImageUrl(URL_PNG.replace(".png", ".webp"))).toBe(true);
  });

  it.each([
    null,
    undefined,
    "",
    URL_PNG.replace("https", "http"),
    URL_PNG.replace("blog-images", "other"),
    URL_PNG.replace("objectstorage.ap-chuncheon-1.oraclecloud.com", "example.com"),
    URL_PNG.replace(UUID, "photo"),
    URL_PNG.replace(".png", ".PNG"),
    URL_PNG.replace(".png", ".svg"),
    `${URL_PNG}?a=1`,
  ])("그 밖의 값은 거절한다: %s", (value) => {
    expect(isUploadedImageUrl(value)).toBe(false);
  });
});

describe("validateImageFile", () => {
  it.each(["image/jpeg", "image/png", "image/webp", "image/gif"])("%s는 통과한다", (type) => {
    expect(validateImageFile({ type, size: 1 })).toBeNull();
  });

  it("지원하지 않는 형식은 형식 문구다", () => {
    expect(validateImageFile({ type: "image/svg+xml", size: 1 })).toBe("JPEG, PNG, WebP, GIF 이미지만 올릴 수 있습니다.");
    expect(validateImageFile({ type: "", size: 1 })).toBe("JPEG, PNG, WebP, GIF 이미지만 올릴 수 있습니다.");
  });

  it("5MB 정확히는 통과하고 1바이트 넘으면 크기 문구다", () => {
    expect(validateImageFile({ type: "image/png", size: 5_242_880 })).toBeNull();
    expect(validateImageFile({ type: "image/png", size: 5_242_881 })).toBe("이미지는 5MB 이하여야 합니다.");
  });

  it("형식과 크기를 함께 어기면 형식 문구다", () => {
    expect(validateImageFile({ type: "image/svg+xml", size: 5_242_881 })).toBe(
      "JPEG, PNG, WebP, GIF 이미지만 올릴 수 있습니다.",
    );
  });
});

describe("insertImageMarkdown", () => {
  const alt = "이미지 설명";

  it("빈 본문에 넣는다", () => {
    expect(insertImageMarkdown("", 0, 0, "u").value).toBe(`![${alt}](u)`);
  });

  it("커서가 가운데면 그 자리에 넣는다", () => {
    expect(insertImageMarkdown("abcd", 2, 2, "u").value).toBe(`ab![${alt}](u)cd`);
  });

  it("선택 범위를 바꾼다", () => {
    expect(insertImageMarkdown("abcd", 1, 3, "u").value).toBe(`a![${alt}](u)d`);
  });

  it("끝에 넣는다", () => {
    expect(insertImageMarkdown("ab", 2, 2, "u").value).toBe(`ab![${alt}](u)`);
  });

  it("돌려받은 선택 범위가 이미지 설명을 가리킨다", () => {
    const result = insertImageMarkdown("abcd", 1, 3, "u");
    expect(result.value.slice(result.selectionStart, result.selectionEnd)).toBe(alt);
  });
});
