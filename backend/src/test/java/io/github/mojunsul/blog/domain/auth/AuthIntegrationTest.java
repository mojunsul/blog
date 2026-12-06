package io.github.mojunsul.blog.domain.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import io.github.mojunsul.blog.domain.auth.repository.AdminRepository;
import io.github.mojunsul.blog.fixture.AdminFixture;
import io.github.mojunsul.blog.support.IntegrationTestSupport;
import jakarta.servlet.http.Cookie;

@AutoConfigureMockMvc
class AuthIntegrationTest extends IntegrationTestSupport {

	private static final String CSRF = "csrf-token";
	private static final String BODY = "{\"username\":\"admin\",\"password\":\"password-1234\"}";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	AdminRepository adminRepository;

	@Autowired
	StringRedisTemplate redisTemplate;

	@Autowired
	PasswordEncoder passwordEncoder;

	@BeforeEach
	void setUp() {
		adminRepository.save(AdminFixture.admin("admin", passwordEncoder.encode("password-1234")));
	}

	@AfterEach
	void tearDown() {
		redisTemplate.delete(redisTemplate.keys("refresh_token:*"));
		adminRepository.deleteAll();
	}

	private MvcResult login() throws Exception {
		return mockMvc.perform(post("/api/v1/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.cookie(new Cookie("XSRF-TOKEN", CSRF))
			.header("X-XSRF-TOKEN", CSRF)
			.content(BODY)).andExpect(status().isOk()).andReturn();
	}

	@Test
	void CSRF_토큰_없는_로그인은_403이다() throws Exception {
		// when & then
		mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(BODY))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("INVALID_CSRF_TOKEN"));
	}

	@Test
	void 로그인_후_받은_access_token으로_me를_부르면_200이다() throws Exception {
		// given
		String accessToken = login().getResponse().getCookie("access_token").getValue();

		// when & then
		mockMvc.perform(get("/api/v1/auth/me").cookie(new Cookie("access_token", accessToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.username").value("admin"));
	}

	@Test
	void 쿠키가_없거나_비었거나_위조되면_me는_401이다() throws Exception {
		// when & then
		mockMvc.perform(get("/api/v1/auth/me"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		mockMvc.perform(get("/api/v1/auth/me").cookie(new Cookie("access_token", "")))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		mockMvc.perform(get("/api/v1/auth/me").cookie(new Cookie("access_token", "forged.token.value")))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	private Set<String> refreshKeys() {
		return redisTemplate.keys("refresh_token:*");
	}

	@Test
	void 로그인하면_Redis에는_Refresh_토큰의_해시_키와_관리자_키만_생기고_원문은_없다() throws Exception {
		// when
		String refreshToken = login().getResponse().getCookie("refresh_token").getValue();

		// then
		Long adminId = adminRepository.findByUsername("admin").orElseThrow().getId();
		assertThat(refreshKeys()).hasSize(2)
			.contains("refresh_token:admin:" + adminId)
			.anyMatch(key -> key.matches("refresh_token:[0-9a-f]{64}"))
			.noneMatch(key -> key.contains(refreshToken));
	}

	private ResultActions postWithCsrf(String path, Cookie... cookies) throws Exception {
		return mockMvc.perform(post(path)
			.cookie(Stream.concat(Stream.of(new Cookie("XSRF-TOKEN", CSRF)), Stream.of(cookies)).toArray(Cookie[]::new))
			.header("X-XSRF-TOKEN", CSRF));
	}

	@Test
	void 재발급하면_새_토큰을_받고_옛_토큰은_다시_쓸_수_없다() throws Exception {
		// given
		String oldToken = login().getResponse().getCookie("refresh_token").getValue();

		// when
		MvcResult result = postWithCsrf("/api/v1/auth/refresh", new Cookie("refresh_token", oldToken))
			.andExpect(status().isNoContent())
			.andReturn();

		// then
		String newToken = result.getResponse().getCookie("refresh_token").getValue();
		assertThat(newToken).isNotEqualTo(oldToken);
		assertThat(result.getResponse().getCookie("access_token").getValue()).isNotBlank();
		assertThat(refreshKeys()).hasSize(3);
		postWithCsrf("/api/v1/auth/refresh", new Cookie("refresh_token", newToken)).andExpect(status().isNoContent());
	}

	@Test
	void 옛_토큰을_다시_쓰면_401이고_쓸_수_있는_토큰_키와_Set이_지워져_사용_처리된_키만_남는다() throws Exception {
		// given
		String oldToken = login().getResponse().getCookie("refresh_token").getValue();
		String newToken = postWithCsrf("/api/v1/auth/refresh", new Cookie("refresh_token", oldToken))
			.andExpect(status().isNoContent())
			.andReturn()
			.getResponse()
			.getCookie("refresh_token")
			.getValue();

		// when & then
		postWithCsrf("/api/v1/auth/refresh", new Cookie("refresh_token", oldToken))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
		assertThat(refreshKeys()).hasSize(1).allMatch(key -> key.matches("refresh_token:[0-9a-f]{64}"));
		assertThat(redisTemplate.opsForHash().get(refreshKeys().iterator().next(), "used")).isEqualTo("1");
		postWithCsrf("/api/v1/auth/refresh", new Cookie("refresh_token", newToken))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
	}

	@Test
	void 재발급을_여러_번_해도_Set에는_마지막_토큰의_해시_하나만_남는다() throws Exception {
		// given
		String token = login().getResponse().getCookie("refresh_token").getValue();

		// when
		for (int i = 0; i < 3; i++) {
			token = postWithCsrf("/api/v1/auth/refresh", new Cookie("refresh_token", token))
				.andExpect(status().isNoContent())
				.andReturn()
				.getResponse()
				.getCookie("refresh_token")
				.getValue();
		}

		// then
		Long adminId = adminRepository.findByUsername("admin").orElseThrow().getId();
		assertThat(redisTemplate.opsForSet().members("refresh_token:admin:" + adminId))
			.containsExactly(sha256Hex(token));
	}

	private static String sha256Hex(String value) throws NoSuchAlgorithmException {
		return HexFormat.of()
			.formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void 로그아웃하면_그_토큰으로_재발급할_수_없다() throws Exception {
		// given
		String refreshToken = login().getResponse().getCookie("refresh_token").getValue();

		// when
		postWithCsrf("/api/v1/auth/logout", new Cookie("refresh_token", refreshToken))
			.andExpect(status().isNoContent());

		// then
		assertThat(refreshKeys()).noneMatch(key -> key.matches("refresh_token:[0-9a-f]{64}"));
		postWithCsrf("/api/v1/auth/refresh", new Cookie("refresh_token", refreshToken))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void 쿠키가_없어도_로그아웃은_204다() throws Exception {
		// when & then
		postWithCsrf("/api/v1/auth/logout").andExpect(status().isNoContent());
	}

	@Test
	void 쓸_수_없는_access_token이_남아_있어도_로그아웃하면_204이고_키를_지우고_쿠키를_만료시킨다() throws Exception {
		// given
		String refreshToken = login().getResponse().getCookie("refresh_token").getValue();

		// when
		MvcResult result = postWithCsrf("/api/v1/auth/logout", new Cookie("access_token", "forged.token.value"),
			new Cookie("refresh_token", refreshToken)).andExpect(status().isNoContent()).andReturn();

		// then
		assertThat(refreshKeys()).noneMatch(key -> key.matches("refresh_token:[0-9a-f]{64}"));
		assertThat(result.getResponse().getCookie("access_token").getMaxAge()).isZero();
		assertThat(result.getResponse().getCookie("refresh_token").getMaxAge()).isZero();
	}

	@Test
	void CSRF_토큰_없는_재발급과_로그아웃은_403이다() throws Exception {
		// when & then
		mockMvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie("refresh_token", "token")))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("INVALID_CSRF_TOKEN"));
		mockMvc.perform(post("/api/v1/auth/logout").cookie(new Cookie("refresh_token", "token")))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("INVALID_CSRF_TOKEN"));
	}

	@Test
	void 잘못된_access_token_쿠키가_있어도_공개_GET은_200이다() throws Exception {
		// when & then
		mockMvc.perform(get("/api/v1/posts").cookie(new Cookie("access_token", "forged.token.value")))
			.andExpect(status().isOk());
	}

	@Test
	void access_token_쿠키가_둘이면_첫_값만_쓴다() throws Exception {
		// given
		Cookie valid = new Cookie("access_token", login().getResponse().getCookie("access_token").getValue());
		Cookie invalid = new Cookie("access_token", "forged.token.value");

		// when & then
		mockMvc.perform(get("/api/v1/auth/me").cookie(valid, invalid)).andExpect(status().isOk());
		mockMvc.perform(get("/api/v1/auth/me").cookie(invalid, valid)).andExpect(status().isUnauthorized());
	}
}
