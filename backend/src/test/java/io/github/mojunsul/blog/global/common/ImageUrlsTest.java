package io.github.mojunsul.blog.global.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class ImageUrlsTest {

	@Test
	void publicUrl_결과는_업로드_주소_패턴에_맞는다() {
		// given
		String name = UUID.randomUUID() + ".png";

		// when
		String url = ImageUrls.publicUrl("ap-chuncheon-1", "axabc123", name);

		// then
		assertThat(url).matches(ImageUrls.UPLOADED_IMAGE_URL_PATTERN);
	}
}
