import { AdminCategoryManager } from "@/components/admin/AdminCategoryManager";

export default function AdminCategoriesPage() {
  return (
    <>
      <h1 className="mb-2 text-xl font-semibold">카테고리</h1>
      <p className="mb-6 text-sm text-zinc-500">
        변경한 내용은 공개 페이지에 바로 반영됩니다. 바로 보이지 않으면 1분 뒤 두 번 새로고침해 주세요.
      </p>
      <AdminCategoryManager />
    </>
  );
}
