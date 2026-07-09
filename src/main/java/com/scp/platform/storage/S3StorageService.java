package com.scp.platform.storage;

import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/**
 * The DB only ever stores the S3 object key (see Contract.pdfUrl), never a public URL.
 * Downloadable links are generated on demand as short-lived presigned URLs so a leaked
 * key alone can't be used to fetch a contract PDF indefinitely.
 */
@Service
public class S3StorageService {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final String bucket;
    private final long presignedUrlTtlMinutes;

    public S3StorageService(
            S3Client s3Client,
            S3Presigner s3Presigner,
            @Value("${scp.aws.s3.bucket}") String bucket,
            @Value("${scp.aws.s3.presigned-url-ttl-minutes}") long presignedUrlTtlMinutes) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.bucket = bucket;
        this.presignedUrlTtlMinutes = presignedUrlTtlMinutes;
    }

    public String uploadPdf(byte[] pdfBytes, Long contractId) {
        String key = "contracts/%d/%s.pdf".formatted(contractId, UUID.randomUUID());
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType("application/pdf")
                .build();
        s3Client.putObject(request, RequestBody.fromBytes(pdfBytes));
        return key;
    }

    public String generatePresignedDownloadUrl(String key) {
        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(presignedUrlTtlMinutes))
                .getObjectRequest(builder -> builder.bucket(bucket).key(key))
                .build();
        return s3Presigner.presignGetObject(presignRequest).url().toString();
    }
}
