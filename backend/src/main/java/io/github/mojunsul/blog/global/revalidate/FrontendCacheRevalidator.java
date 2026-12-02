package io.github.mojunsul.blog.global.revalidate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import io.github.mojunsul.blog.global.config.RevalidateProperties;

@Component
public class FrontendCacheRevalidator {

	private static final Logger log = LoggerFactory.getLogger(FrontendCacheRevalidator.class);

	private final RevalidateProperties properties;
	private final RestClient restClient;

	@Autowired
	public FrontendCacheRevalidator(RevalidateProperties properties) {
		this(properties, RestClient.builder().requestFactory(timeoutRequestFactory()));
	}

	FrontendCacheRevalidator(RevalidateProperties properties, RestClient.Builder builder) {
		this.properties = properties;
		this.restClient = builder.build();
	}

	private static SimpleClientHttpRequestFactory timeoutRequestFactory() {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(1000);
		factory.setReadTimeout(2000);
		return factory;
	}

	// 커밋 뒤 리스너의 예외는 요청으로 전파되어 이미 저장된 변경이 500으로 보이므로 던지지 않는다. 재시도 대신 프론트의 60초 갱신에 맡긴다.
	@TransactionalEventListener
	public void revalidate(PublicContentChangedEvent event) {
		if (isBlank(properties.url()) || isBlank(properties.secret())) {
			return;
		}
		try {
			restClient.post()
				.uri(properties.url())
				.header("X-Revalidate-Secret", properties.secret())
				.retrieve()
				.toBodilessEntity();
		} catch (RestClientException e) {
			log.warn("Frontend cache revalidation failed: {}", e.getMessage());
		}
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}
}
