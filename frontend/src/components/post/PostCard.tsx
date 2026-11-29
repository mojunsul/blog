import Image from "next/image";
import Link from "next/link";

import { PostMeta } from "@/components/post/PostMeta";
import { isUploadedImageUrl } from "@/lib/image";
import type { components } from "@/types/api";

type PostSummary = components["schemas"]["PostSummaryResponse"];

export function PostCard({ post }: { post: PostSummary }) {
  return (
    <article className="flex items-start gap-4 py-6">
      <div className="min-w-0 flex-1">
        <h2 className="text-xl font-semibold">
          <Link href={`/posts/${post.slug}`} className="hover:underline">
            {post.title}
          </Link>
        </h2>
        {post.summary && <p className="mt-2 text-zinc-600 dark:text-zinc-400">{post.summary}</p>}
        <PostMeta category={post.category} publishedAt={post.publishedAt} tags={post.tags} className="mt-3" />
      </div>
      {isUploadedImageUrl(post.thumbnailUrl) && (
        <Image src={post.thumbnailUrl} alt="" width={160} height={90} sizes="160px" className="h-[90px] w-40 shrink-0 object-cover" />
      )}
    </article>
  );
}
