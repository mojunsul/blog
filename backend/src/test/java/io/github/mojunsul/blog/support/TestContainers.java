package io.github.mojunsul.blog.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

// 모든 테스트 클래스가 PostgreSQL·Redis 컨테이너 하나씩을 공유한다 (JVM 종료 시 Ryuk가 정리).
final class TestContainers {

	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");
	static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8").withExposedPorts(6379);

	static {
		POSTGRES.start();
		REDIS.start();
	}

	private TestContainers() {}

	static void registerDatasource(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
		registry.add("spring.datasource.username", POSTGRES::getUsername);
		registry.add("spring.datasource.password", POSTGRES::getPassword);
	}

	static void registerRedis(DynamicPropertyRegistry registry) {
		registry.add("spring.data.redis.host", REDIS::getHost);
		registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
	}
}
