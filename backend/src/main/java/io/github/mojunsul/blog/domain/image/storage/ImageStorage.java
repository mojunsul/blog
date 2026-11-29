package io.github.mojunsul.blog.domain.image.storage;

import io.github.mojunsul.blog.domain.image.entity.ImageType;

public interface ImageStorage {

	/** 저장한 이미지의 공개 주소를 돌려준다. */
	String upload(String name, ImageType type, byte[] bytes);
}
