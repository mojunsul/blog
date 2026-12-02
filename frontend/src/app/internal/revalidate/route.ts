import { revalidateTag } from "next/cache";

import { isValidRevalidateSecret, PUBLIC_DATA_TAG } from "@/lib/revalidate";

export async function POST(request: Request): Promise<Response> {
  if (!isValidRevalidateSecret(request.headers.get("X-Revalidate-Secret"), process.env.REVALIDATE_SECRET)) {
    return new Response(null, { status: 401 });
  }
  // expire: 0이라 다음 요청이 새 데이터를 기다려 받는다. updateTag는 Server Action에서만 쓸 수 있다.
  revalidateTag(PUBLIC_DATA_TAG, { expire: 0 });
  return new Response(null, { status: 204 });
}
