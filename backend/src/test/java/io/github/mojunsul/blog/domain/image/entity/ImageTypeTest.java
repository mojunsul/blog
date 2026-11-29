package io.github.mojunsul.blog.domain.image.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class ImageTypeTest {

	@Test
	void 네_형식의_시그니처를_판정한다() {
		// when & then
		assertThat(ImageType.detect(bytes(0xFF, 0xD8, 0xFF, 0xE0))).contains(ImageType.JPEG);
		assertThat(ImageType.detect(bytes(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0))).contains(ImageType.PNG);
		assertThat(ImageType.detect("GIF87a".getBytes(StandardCharsets.US_ASCII))).contains(ImageType.GIF);
		assertThat(ImageType.detect("GIF89a".getBytes(StandardCharsets.US_ASCII))).contains(ImageType.GIF);
		assertThat(ImageType.detect(bytes('R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E', 'B', 'P')))
			.contains(ImageType.WEBP);
	}

	@Test
	void 빈_입력과_시그니처보다_짧은_입력은_거절한다() {
		// when & then
		assertThat(ImageType.detect(new byte[0])).isEmpty();
		assertThat(ImageType.detect(bytes(0xFF, 0xD8))).isEmpty();
		assertThat(ImageType.detect(bytes(0x89, 'P', 'N', 'G'))).isEmpty();
		assertThat(ImageType.detect("GIF89".getBytes(StandardCharsets.US_ASCII))).isEmpty();
		assertThat(ImageType.detect(bytes('R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E'))).isEmpty();
	}

	@Test
	void SVG_HTML_글자는_거절한다() {
		// when & then
		assertThat(ImageType.detect("<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(StandardCharsets.UTF_8)))
			.isEmpty();
		assertThat(ImageType.detect("<html></html>".getBytes(StandardCharsets.UTF_8))).isEmpty();
	}

	@Test
	void RIFF만_맞고_WEBP가_아니면_거절한다() {
		// when & then
		assertThat(ImageType.detect(bytes('R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'A', 'V', 'E'))).isEmpty();
	}

	private static byte[] bytes(int... values) {
		byte[] result = new byte[values.length];
		for (int i = 0; i < values.length; i++) {
			result[i] = (byte)values[i];
		}
		return result;
	}
}
