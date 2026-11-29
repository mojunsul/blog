package io.github.mojunsul.blog.domain.image.controller;

import java.net.URI;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.github.mojunsul.blog.domain.image.dto.ImageUploadResponse;
import io.github.mojunsul.blog.domain.image.service.ImageService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/images")
@RequiredArgsConstructor
public class AdminImageController {

	private final ImageService imageService;

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<ImageUploadResponse> upload(
		@RequestPart("file")
		MultipartFile file) {
		String url = imageService.upload(file);
		return ResponseEntity.created(URI.create(url)).body(new ImageUploadResponse(url));
	}
}
