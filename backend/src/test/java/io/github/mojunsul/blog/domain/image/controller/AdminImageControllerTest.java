package io.github.mojunsul.blog.domain.image.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MultipartFile;

import io.github.mojunsul.blog.domain.image.service.ImageService;
import io.github.mojunsul.blog.global.exception.BusinessException;
import io.github.mojunsul.blog.global.exception.ErrorCode;
import io.github.mojunsul.blog.global.exception.GlobalExceptionHandler;
import io.github.mojunsul.blog.support.ControllerTestSupport;

@WebMvcTest(AdminImageController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class AdminImageControllerTest extends ControllerTestSupport {

	private static final String URL = "/api/v1/admin/images";
	private static final String IMAGE_URL = "https://objectstorage.r-1.oraclecloud.com/n/ns/b/blog-images/o/a.png";

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	ImageService imageService;

	private static MockMultipartFile file(String name, String content) {
		return new MockMultipartFile(name, "a.png", "image/png", content.getBytes());
	}

	@Test
	void 업로드하면_201과_Location_url을_돌려준다() throws Exception {
		// given
		given(imageService.upload(any())).willReturn(IMAGE_URL);

		// when & then
		mockMvc.perform(multipart(URL).file(file("file", "x"))).andExpect(status().isCreated())
			.andExpect(header().string("Location", IMAGE_URL)).andExpect(jsonPath("$.url").value(IMAGE_URL));
	}

	@Test
	void 같은_이름_파트가_둘이면_첫_파트를_쓴다() throws Exception {
		// given
		given(imageService.upload(any())).willReturn(IMAGE_URL);

		// when
		mockMvc.perform(multipart(URL).file(file("file", "first")).file(file("file", "second")))
			.andExpect(status().isCreated());

		// then
		ArgumentCaptor<MultipartFile> captor = ArgumentCaptor.forClass(MultipartFile.class);
		then(imageService).should().upload(captor.capture());
		org.assertj.core.api.Assertions.assertThat(captor.getValue().getBytes()).isEqualTo("first".getBytes());
	}

	@Test
	void file_파트가_없으면_400_INVALID_INPUT이다() throws Exception {
		// when & then
		mockMvc.perform(multipart(URL).file(file("other", "x"))).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT")).andExpect(jsonPath("$.errors").isEmpty());
	}

	@Test
	void JSON이면_415다() throws Exception {
		// when & then
		mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnsupportedMediaType());
	}

	@Test
	void 크기_초과는_413_IMAGE_TOO_LARGE다() throws Exception {
		// given
		given(imageService.upload(any())).willThrow(new MaxUploadSizeExceededException(5L));

		// when & then
		mockMvc.perform(multipart(URL).file(file("file", "x"))).andExpect(status().isContentTooLarge())
			.andExpect(jsonPath("$.code").value("IMAGE_TOO_LARGE")).andExpect(jsonPath("$.errors").isEmpty());
	}

	@Test
	void multipart를_읽지_못하면_400_INVALID_INPUT이다() throws Exception {
		// given
		given(imageService.upload(any())).willThrow(new MultipartException("broken"));

		// when & then
		mockMvc.perform(multipart(URL).file(file("file", "x"))).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT")).andExpect(jsonPath("$.errors").isEmpty());
	}

	@Test
	void INVALID_IMAGE는_400이다() throws Exception {
		// given
		given(imageService.upload(any())).willThrow(new BusinessException(ErrorCode.INVALID_IMAGE));

		// when & then
		mockMvc.perform(multipart(URL).file(file("file", "x"))).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_IMAGE"));
	}

	@Test
	void IMAGE_STORAGE_UNAVAILABLE은_503이다() throws Exception {
		// given
		given(imageService.upload(any())).willThrow(new BusinessException(ErrorCode.IMAGE_STORAGE_UNAVAILABLE));

		// when & then
		mockMvc.perform(multipart(URL).file(file("file", "x"))).andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.code").value("IMAGE_STORAGE_UNAVAILABLE"));
	}
}
