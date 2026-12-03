import { cacheLife, cacheTag } from "next/cache";

import { ApiError } from "@/lib/api/errors";
import { apiGet } from "@/lib/api/server";
import { PUBLIC_DATA_TAG } from "@/lib/revalidate";
import type { components } from "@/types/api";

type PostSummaryPage = components["schemas"]["PageResponsePostSummaryResponse"];
type PostSummary = components["schemas"]["PostSummaryResponse"];
type PostDetail = components["schemas"]["PostDetailResponse"];

// 호출자는 요청 시점 API(searchParams) 뒤에서 호출해야 한다. 아니면 빌드 중에 실행되어 백엔드를 호출한다.
// filter 값은 목록 API로 존재를 확인한 카테고리 slug·태그 이름만 넘긴다. 캐시 키가 실제 분류 수로 묶인다.
export async function getPosts(
  zeroBasedPage: number,
  filter: { category?: string; tag?: string } = {},
): Promise<PostSummaryPage> {
  "use cache";
  cacheLife({ revalidate: 60 });
  cacheTag(PUBLIC_DATA_TAG);
  const params = new URLSearchParams({ page: String(zeroBasedPage) });
  if (filter.category) params.set("category", filter.category);
  if (filter.tag) params.set("tag", filter.tag);
  return apiGet<PostSummaryPage>(`/api/v1/posts?${params}`);
}

// 호출자는 slug가 isValidSlug를 통과한 뒤에 호출해야 한다. 규칙 밖 값은 API 경로를 바꾸거나 400을 일으킬 수 있다.
// 'use cache' 경계를 넘으면 ApiError가 일반 Error로 바뀌어 status를 잃으므로, 404는 여기서 null로 바꿔 돌려준다.
export async function getPost(slug: string): Promise<PostDetail | null> {
  "use cache";
  cacheLife({ revalidate: 60 });
  cacheTag(PUBLIC_DATA_TAG);
  try {
    return await apiGet<PostDetail>(`/api/v1/posts/${slug}`);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return null;
    throw error;
  }
}

// 검색어는 캐시 키가 끝없이 늘어 캐시하지 않는다.
export async function searchPosts(q: string, zeroBasedPage: number): Promise<PostSummaryPage> {
  const params = new URLSearchParams({ q, page: String(zeroBasedPage) });
  return apiGet<PostSummaryPage>(`/api/v1/posts?${params}`);
}

// 요청 시점 API(connection) 뒤에서 호출해야 한다. 아니면 빌드 중에 실행되어 백엔드를 호출한다. 50은 공개 목록 API의 size 최대값이다.
export async function getAllPublishedPosts(): Promise<PostSummary[]> {
  "use cache";
  cacheLife({ revalidate: 60 });
  cacheTag(PUBLIC_DATA_TAG);
  const posts: PostSummary[] = [];
  for (let page = 0, hasNext = true; hasNext; page++) {
    const result = await apiGet<PostSummaryPage>(`/api/v1/posts?page=${page}&size=50`);
    posts.push(...result.content);
    hasNext = result.hasNext;
  }
  return posts;
}
