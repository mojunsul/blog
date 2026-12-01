package io.github.mojunsul.blog.domain.auth.repository;

public record MarkUsedResult(Status status, Long adminId) {

	public enum Status {
		NOT_FOUND, MARKED, REUSED
	}
}
