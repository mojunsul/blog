package io.github.mojunsul.blog.global.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("blog.revalidate")
public record RevalidateProperties(String url, String secret) {

	// record가 만드는 toString은 secret 원문을 포함하므로, 객체를 로그나 예외 메시지에 넣어도 새지 않게 가린다
	@Override
	public String toString() {
		return "RevalidateProperties[url=" + url + ", secret=****]";
	}
}
