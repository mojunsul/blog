package io.github.mojunsul.blog.global.common;

public final class ImageUrls {

	public static final String BUCKET = "blog-images";

	// 리전·네임스페이스 자리는 문자 종류만 본다. publicUrl이 만드는 주소와 같은 곳에서 관리해 어긋나지 않게 한다
	public static final String UPLOADED_IMAGE_URL_PATTERN = "^https://objectstorage\\.[a-z0-9-]+\\.oraclecloud\\.com/n/[a-z0-9]+/b/"
		+ BUCKET + "/o/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp|gif)$";

	private ImageUrls() {}

	public static String publicUrl(String region, String namespace, String name) {
		return "https://objectstorage." + region + ".oraclecloud.com/n/" + namespace + "/b/" + BUCKET + "/o/" + name;
	}
}
