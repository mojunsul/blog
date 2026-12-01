package io.github.mojunsul.blog.support;

import org.springframework.boot.data.redis.test.autoconfigure.DataRedisTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@DataRedisTest
@ActiveProfiles("test")
public abstract class RedisRepositoryTestSupport {

	@DynamicPropertySource
	static void redis(DynamicPropertyRegistry registry) {
		TestContainers.registerRedis(registry);
	}
}
