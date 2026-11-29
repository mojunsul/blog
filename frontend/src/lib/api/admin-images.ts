import type { components } from "@/types/api";

import { apiFetch } from "@/lib/api/client";

type ImageUploadResponse = components["schemas"]["ImageUploadResponse"];

export function uploadImage(file: File): Promise<ImageUploadResponse> {
  const body = new FormData();
  body.append("file", file);
  return apiFetch("/admin/images", { method: "POST", body });
}
