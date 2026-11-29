// 서버 ImageUrls.UPLOADED_IMAGE_URL_PATTERN과 같은 식이다. 둘이 어긋나면 서버가 받은 주소를 화면이 거절한다.
export const UPLOADED_IMAGE_URL_PATTERN =
  /^https:\/\/objectstorage\.[a-z0-9-]+\.oraclecloud\.com\/n\/[a-z0-9]+\/b\/blog-images\/o\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.(jpg|png|webp|gif)$/;

export const MAX_IMAGE_BYTES = 5 * 1024 * 1024;

const IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp", "image/gif"];
export const INVALID_IMAGE_TYPE_MESSAGE = "JPEG, PNG, WebP, GIF 이미지만 올릴 수 있습니다.";
export const IMAGE_TOO_LARGE_MESSAGE = "이미지는 5MB 이하여야 합니다.";
const ALT_PLACEHOLDER = "이미지 설명";

export function isUploadedImageUrl(url: string | null | undefined): url is string {
  return !!url && UPLOADED_IMAGE_URL_PATTERN.test(url);
}

// type은 확장자로 정해진 값이라 내용 판정은 서버가 한다
export function validateImageFile({ type, size }: { type: string; size: number }): string | null {
  if (!IMAGE_TYPES.includes(type)) return INVALID_IMAGE_TYPE_MESSAGE;
  if (size > MAX_IMAGE_BYTES) return IMAGE_TOO_LARGE_MESSAGE;
  return null;
}

export function insertImageMarkdown(
  value: string,
  start: number,
  end: number,
  url: string,
): { value: string; selectionStart: number; selectionEnd: number } {
  const prefix = "![";
  const selectionStart = start + prefix.length;
  return {
    value: `${value.slice(0, start)}${prefix}${ALT_PLACEHOLDER}](${url})${value.slice(end)}`,
    selectionStart,
    selectionEnd: selectionStart + ALT_PLACEHOLDER.length,
  };
}
