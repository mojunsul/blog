package io.github.mojunsul.blog.domain.image.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import io.github.mojunsul.blog.domain.image.entity.ImageType;
import io.github.mojunsul.blog.domain.image.storage.ImageStorage;
import io.github.mojunsul.blog.global.exception.BusinessException;
import io.github.mojunsul.blog.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ImageService {

	private static final Logger log = LoggerFactory.getLogger(ImageService.class);

	private final ImageStorage imageStorage;

	public String upload(MultipartFile file) {
		if (file.isEmpty()) {
			throw new BusinessException(ErrorCode.INVALID_IMAGE);
		}
		byte[] bytes;
		try {
			bytes = file.getBytes();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		ImageType type = ImageType.detect(bytes).orElseThrow(() -> new BusinessException(ErrorCode.INVALID_IMAGE));
		String name = UUID.randomUUID() + "." + type.extension();
		String url = imageStorage.upload(name, type, bytes);
		// 원래 파일 이름은 사용자 입력이라 줄바꿈으로 로그를 위조할 수 있어 남기지 않는다
		log.info("Image uploaded: name={}, bytes={}", name, bytes.length);
		return url;
	}
}
