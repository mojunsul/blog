package io.github.mojunsul.blog.domain.image.service;

import java.io.ByteArrayInputStream;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.oracle.bmc.auth.InstancePrincipalsAuthenticationDetailsProvider;
import com.oracle.bmc.objectstorage.ObjectStorageClient;
import com.oracle.bmc.objectstorage.requests.GetNamespaceRequest;
import com.oracle.bmc.objectstorage.requests.PutObjectRequest;

import io.github.mojunsul.blog.domain.image.entity.ImageType;
import io.github.mojunsul.blog.global.common.ImageUrls;

@Component
@Profile("prod")
public class OciImageStorage implements ImageStorage {

	private static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

	private ObjectStorageClient client;
	private String region;
	private String namespace;

	@Override
	public String upload(String name, ImageType type, byte[] bytes) {
		ObjectStorageClient storageClient = client();
		storageClient.putObject(PutObjectRequest.builder()
			.namespaceName(namespace)
			.bucketName(ImageUrls.BUCKET)
			.objectName(name)
			.contentType(type.contentType())
			.cacheControl(CACHE_CONTROL)
			.contentLength((long)bytes.length)
			.putObjectBody(new ByteArrayInputStream(bytes))
			.build());
		return ImageUrls.publicUrl(region, namespace, name);
	}

	// 기동 때 만들면 인스턴스 메타데이터가 없는 곳(로컬 운영 compose)에서 backend가 뜨지 않고, 메타데이터 응답이 늦으면 배포가 롤백된다
	private synchronized ObjectStorageClient client() {
		if (client == null) {
			InstancePrincipalsAuthenticationDetailsProvider provider = InstancePrincipalsAuthenticationDetailsProvider
				.builder()
				.build();
			ObjectStorageClient created = ObjectStorageClient.builder().build(provider);
			namespace = created.getNamespace(GetNamespaceRequest.builder().build()).getValue();
			region = provider.getRegion().getRegionId();
			client = created;
		}
		return client;
	}
}
