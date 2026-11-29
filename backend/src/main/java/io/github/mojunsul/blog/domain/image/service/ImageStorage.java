package io.github.mojunsul.blog.domain.image.service;

import io.github.mojunsul.blog.domain.image.entity.ImageType;

public interface ImageStorage {

	String upload(String name, ImageType type, byte[] bytes);
}
