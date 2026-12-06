package io.github.mojunsul.blog.domain.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import io.github.mojunsul.blog.domain.auth.repository.MarkUsedResult.Status;
import io.github.mojunsul.blog.support.RedisRepositoryTestSupport;

@Import(RefreshTokenRepository.class)
class RefreshTokenRepositoryTest extends RedisRepositoryTestSupport {

	@Autowired
	RefreshTokenRepository refreshTokenRepository;

	@Autowired
	StringRedisTemplate redisTemplate;

	@BeforeEach
	void setUp() {
		redisTemplate.getRequiredConnectionFactory().getConnection().serverCommands().flushDb();
	}

	@Test
	void save는_토큰_키와_관리자_Set_키를_14일_TTL로_만든다() {
		// when
		refreshTokenRepository.save("hash-1", 1L);

		// then
		assertThat(redisTemplate.opsForHash().get("refresh_token:hash-1", "adminId")).isEqualTo("1");
		assertThat(redisTemplate.opsForSet().members("refresh_token:admin:1")).containsExactly("hash-1");
		assertThat(redisTemplate.getExpire("refresh_token:hash-1", TimeUnit.SECONDS)).isBetween(1209001L, 1209600L);
		assertThat(redisTemplate.getExpire("refresh_token:admin:1", TimeUnit.SECONDS)).isBetween(1209001L, 1209600L);
	}

	@Test
	void markUsed는_없는_키면_NOT_FOUND다() {
		// when & then
		assertThat(refreshTokenRepository.markUsed("none")).isEqualTo(new MarkUsedResult(Status.NOT_FOUND, null));
	}

	@Test
	void markUsed를_두_번_부르면_MARKED_다음_REUSED다() {
		// given
		refreshTokenRepository.save("hash-1", 7L);

		// when & then
		assertThat(refreshTokenRepository.markUsed("hash-1")).isEqualTo(new MarkUsedResult(Status.MARKED, 7L));
		assertThat(refreshTokenRepository.markUsed("hash-1")).isEqualTo(new MarkUsedResult(Status.REUSED, 7L));
	}

	@Test
	void markUsed가_MARKED면_Set에서_그_해시가_빠지고_토큰_키는_남는다() {
		// given
		refreshTokenRepository.save("hash-1", 1L);
		refreshTokenRepository.save("hash-2", 1L);

		// when
		refreshTokenRepository.markUsed("hash-1");

		// then
		assertThat(redisTemplate.opsForSet().members("refresh_token:admin:1")).containsExactly("hash-2");
		assertThat(redisTemplate.hasKey("refresh_token:hash-1")).isTrue();
	}

	@Test
	void deleteByTokenHash는_토큰_키와_Set의_그_해시를_지우고_다른_해시는_남긴다() {
		// given
		refreshTokenRepository.save("hash-1", 1L);
		refreshTokenRepository.save("hash-2", 1L);

		// when
		refreshTokenRepository.deleteByTokenHash("hash-1");

		// then
		assertThat(redisTemplate.hasKey("refresh_token:hash-1")).isFalse();
		assertThat(redisTemplate.opsForSet().members("refresh_token:admin:1")).containsExactly("hash-2");
	}

	@Test
	void deleteByTokenHash에_없는_해시를_넘기면_다른_키를_건드리지_않는다() {
		// given
		refreshTokenRepository.save("hash-1", 1L);

		// when
		refreshTokenRepository.deleteByTokenHash("none");

		// then
		assertThat(redisTemplate.keys("refresh_token:*")).containsExactlyInAnyOrder("refresh_token:hash-1",
			"refresh_token:admin:1");
		assertThat(redisTemplate.opsForSet().members("refresh_token:admin:1")).containsExactly("hash-1");
	}

	@Test
	void deleteAllByAdminId는_그_관리자의_키만_지운다() {
		// given
		refreshTokenRepository.save("hash-1", 1L);
		refreshTokenRepository.save("hash-2", 1L);
		refreshTokenRepository.save("hash-3", 2L);

		// when
		refreshTokenRepository.deleteAllByAdminId(1L);

		// then
		assertThat(redisTemplate.keys("refresh_token:*")).containsExactlyInAnyOrder("refresh_token:hash-3",
			"refresh_token:admin:2");
	}
}
