package io.github.mojunsul.blog.domain.auth.repository;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

@Repository
public class RefreshTokenRepository {

	private static final String TOKEN_KEY = "refresh_token:";
	private static final String ADMIN_KEY = "refresh_token:admin:";
	private static final Duration TTL = Duration.ofDays(14);

	// Set 키는 저장된 adminId를 읽어야 알 수 있어 KEYS 대신 스크립트 안에서 만든다 (단일 Redis라 Cluster 제약은 받아들인다)
	// 키 확인과 used 표시를 한 번에 해야 같은 토큰의 동시 요청 중 하나만 MARKED가 된다
	private static final DefaultRedisScript<List> MARK_USED = new DefaultRedisScript<>("""
		if redis.call('EXISTS', KEYS[1]) == 0 then return {'NOT_FOUND'} end
		local adminId = redis.call('HGET', KEYS[1], 'adminId')
		if redis.call('HEXISTS', KEYS[1], 'used') == 1 then return {'REUSED', adminId} end
		redis.call('HSET', KEYS[1], 'used', '1')
		redis.call('SREM', ARGV[1] .. adminId, ARGV[2])
		return {'MARKED', adminId}
		""", List.class);

	private final StringRedisTemplate redisTemplate;

	public RefreshTokenRepository(StringRedisTemplate redisTemplate) {
		this.redisTemplate = redisTemplate;
	}

	public void save(String tokenHash, Long adminId) {
		String tokenKey = TOKEN_KEY + tokenHash;
		String adminKey = ADMIN_KEY + adminId;
		// 중간에 끊겨 TTL 없는 키가 남지 않게 MULTI/EXEC로 묶는다
		redisTemplate.execute(new SessionCallback<>() {
			@Override
			@SuppressWarnings({"unchecked", "rawtypes"})
			public Object execute(RedisOperations operations) throws DataAccessException {
				operations.multi();
				operations.opsForHash().put(tokenKey, "adminId", String.valueOf(adminId));
				operations.expire(tokenKey, TTL);
				operations.opsForSet().add(adminKey, tokenHash);
				operations.expire(adminKey, TTL);
				return operations.exec();
			}
		});
	}

	public MarkUsedResult markUsed(String tokenHash) {
		List<?> result = redisTemplate.execute(MARK_USED, List.of(TOKEN_KEY + tokenHash), ADMIN_KEY, tokenHash);
		MarkUsedResult.Status status = MarkUsedResult.Status.valueOf((String)result.get(0));
		Long adminId = result.size() > 1 ? Long.valueOf((String)result.get(1)) : null;
		return new MarkUsedResult(status, adminId);
	}

	public void deleteByTokenHash(String tokenHash) {
		String tokenKey = TOKEN_KEY + tokenHash;
		Object adminId = redisTemplate.opsForHash().get(tokenKey, "adminId");
		if (adminId == null) {
			return;
		}
		redisTemplate.opsForSet().remove(ADMIN_KEY + adminId, tokenHash);
		redisTemplate.delete(tokenKey);
	}

	public void deleteAllByAdminId(Long adminId) {
		String adminKey = ADMIN_KEY + adminId;
		Set<String> tokenHashes = redisTemplate.opsForSet().members(adminKey);
		if (tokenHashes != null) {
			tokenHashes.forEach(hash -> redisTemplate.delete(TOKEN_KEY + hash));
		}
		redisTemplate.delete(adminKey);
	}
}
