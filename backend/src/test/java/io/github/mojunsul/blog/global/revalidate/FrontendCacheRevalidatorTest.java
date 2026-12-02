package io.github.mojunsul.blog.global.revalidate;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import io.github.mojunsul.blog.global.config.RevalidateProperties;

class FrontendCacheRevalidatorTest {

	private static final String URL = "http://frontend:3000/internal/revalidate";

	private final RestClient.Builder builder = RestClient.builder();
	private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

	private FrontendCacheRevalidator revalidator(String url, String secret) {
		return new FrontendCacheRevalidator(new RevalidateProperties(url, secret), builder);
	}

	@Test
	void 갱신_요청은_POST로_시크릿_헤더와_함께_한_번_보낸다() {
		// given
		server.expect(requestTo(URL))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header("X-Revalidate-Secret", "s3cret"))
			.andRespond(withNoContent());

		// when
		revalidator(URL, "s3cret").revalidate(new PublicContentChangedEvent());

		// then
		server.verify();
	}

	@Test
	void url이나_secret이_비면_요청하지_않는다() {
		// when
		revalidator("", "s3cret").revalidate(new PublicContentChangedEvent());
		revalidator(URL, "").revalidate(new PublicContentChangedEvent());

		// then
		server.verify();
	}

	@Test
	void 서버_오류_응답에도_예외를_던지지_않는다() {
		// given
		server.expect(requestTo(URL)).andRespond(withServerError());

		// when & then
		assertThatCode(() -> revalidator(URL, "s3cret").revalidate(new PublicContentChangedEvent()))
			.doesNotThrowAnyException();
	}

	@Test
	void 연결_실패에도_예외를_던지지_않는다() {
		// given
		server.expect(requestTo(URL)).andRespond(withException(new IOException()));

		// when & then
		assertThatCode(() -> revalidator(URL, "s3cret").revalidate(new PublicContentChangedEvent()))
			.doesNotThrowAnyException();
	}
}
