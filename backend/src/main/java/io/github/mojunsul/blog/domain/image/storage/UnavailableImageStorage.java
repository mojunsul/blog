package io.github.mojunsul.blog.domain.image.storage;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import io.github.mojunsul.blog.domain.image.entity.ImageType;
import io.github.mojunsul.blog.global.exception.BusinessException;
import io.github.mojunsul.blog.global.exception.ErrorCode;

// 로컬·테스트에는 OCI 인증이 없고, 로컬 파일 저장을 따로 두면 제공 경로와 next/image 설정이 하나 더 생긴다
@Component
@Profile("!prod")
public class UnavailableImageStorage implements ImageStorage {

	@Override
	public String upload(String name, ImageType type, byte[] bytes) {
		throw new BusinessException(ErrorCode.IMAGE_STORAGE_UNAVAILABLE);
	}
}
