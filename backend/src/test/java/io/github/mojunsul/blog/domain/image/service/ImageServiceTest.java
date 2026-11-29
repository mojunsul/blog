package io.github.mojunsul.blog.domain.image.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import io.github.mojunsul.blog.domain.image.entity.ImageType;
import io.github.mojunsul.blog.domain.image.storage.ImageStorage;
import io.github.mojunsul.blog.global.exception.BusinessException;
import io.github.mojunsul.blog.global.exception.ErrorCode;

@ExtendWith(MockitoExtension.class)
class ImageServiceTest {

	@Mock
	ImageStorage imageStorage;

	@InjectMocks
	ImageService imageService;

	@Test
	void 빈_파일은_INVALID_IMAGE이고_저장소를_부르지_않는다() {
		// given
		MockMultipartFile file = new MockMultipartFile("file", new byte[0]);

		// when & then
		assertThatThrownBy(() -> imageService.upload(file)).isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).errorCode()).isEqualTo(ErrorCode.INVALID_IMAGE);
		then(imageStorage).shouldHaveNoInteractions();
	}

	@Test
	void 형식_판정에_실패하면_INVALID_IMAGE이고_저장소를_부르지_않는다() {
		// given
		MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", "<svg/>".getBytes());

		// when & then
		assertThatThrownBy(() -> imageService.upload(file)).isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).errorCode()).isEqualTo(ErrorCode.INVALID_IMAGE);
		then(imageStorage).shouldHaveNoInteractions();
	}

	@Test
	void 성공하면_UUID_확장자_이름과_판정한_형식으로_저장하고_주소를_돌려준다() {
		// given
		byte[] bytes = {(byte)0xFF, (byte)0xD8, (byte)0xFF, 0x00};
		MockMultipartFile file = new MockMultipartFile("file", "x.png", "image/png", bytes);
		given(imageStorage.upload(any(), eq(ImageType.JPEG), eq(bytes))).willReturn("https://stored");

		// when
		String url = imageService.upload(file);

		// then
		ArgumentCaptor<String> name = ArgumentCaptor.forClass(String.class);
		then(imageStorage).should().upload(name.capture(), eq(ImageType.JPEG), eq(bytes));
		assertThat(name.getValue()).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg");
		assertThat(url).isEqualTo("https://stored");
	}
}
