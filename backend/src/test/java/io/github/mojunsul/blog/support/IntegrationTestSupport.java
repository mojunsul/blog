package io.github.mojunsul.blog.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles("test")
public abstract class IntegrationTestSupport {

	@DynamicPropertySource
	static void datasource(DynamicPropertyRegistry registry) {
		TestContainers.registerDatasource(registry);
		TestContainers.registerRedis(registry);
	}
}
