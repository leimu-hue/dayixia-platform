package com.dayixia.ai.support.archive.service;

import com.dayixia.ai.support.archive.enums.Kind;
import com.dayixia.ai.support.archive.exception.ArchiveException;
import com.dayixia.ai.support.archive.model.ArchiveDownloadResult;
import com.dayixia.ai.support.archive.model.ArchiveLimits;
import com.dayixia.ai.support.archive.util.ArchiveStreams;
import org.kohsuke.github.GHRepository;
import org.kohsuke.github.GitHub;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.util.OptionalLong;

/**
 * 将 ZIP 来源写入调用方提供的输出流，不负责管理存储。
 */
@Component
public class ZipballDownloader {

    private static final int REDIRECT_MIN = 300;
    private static final int REDIRECT_MAX = 399;
    private static final int OK = 200;
    private final ArchiveUrlValidator urlValidator = new ArchiveUrlValidator();
    private final GitHub github;

    public ZipballDownloader(GitHub github) {
        this.github = github;
    }

    private static boolean containsTimeout(Throwable throwable) {
        for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketTimeoutException
                    || cause instanceof HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }

    public ArchiveDownloadResult download(URI uri, OutputStream target, ArchiveLimits limits) {
        URI current = uri;
        long deadline = System.nanoTime() + limits.totalTimeout().toNanos();
        HttpClient client = HttpClient.newBuilder().connectTimeout(limits.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        for (int hop = 0; hop <= limits.maxRedirects(); hop++) {
            urlValidator.validate(current, limits);
            HttpRequest request = HttpRequest.newBuilder(current)
                    .timeout(limits.readTimeout())
                    .header("User-Agent", limits.userAgent())
                    .GET().build();
            try {
                HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream body = response.body()) {
                    int status = response.statusCode();
                    if (status >= REDIRECT_MIN && status <= REDIRECT_MAX) {
                        if (hop == limits.maxRedirects()) {
                            throw new ArchiveException(Kind.FORBIDDEN, "redirect limit exceeded");
                        }
                        String location = response.headers().firstValue("location").orElse("");
                        if (location.isBlank()) {
                            throw new ArchiveException(Kind.FAILED, "redirect location is missing");
                        }
                        current = current.resolve(location);
                        continue;
                    }
                    if (status != OK) {
                        throw new ArchiveException(Kind.FAILED, "remote server returned an error");
                    }
                    OptionalLong contentLength = response.headers().firstValueAsLong("content-length");
                    if (contentLength.isPresent() && contentLength.getAsLong() > limits.maxZipBytes()) {
                        throw new ArchiveException(Kind.TOO_LARGE, "archive byte limit exceeded");
                    }
                    long bytes = ArchiveStreams.copyLimited(body, target, limits.maxZipBytes(), deadline);
                    if (bytes == 0) {
                        throw new ArchiveException(Kind.INVALID, "downloaded archive is empty");
                    }
                    return new ArchiveDownloadResult("", bytes);
                }
            } catch (HttpTimeoutException e) {
                throw new ArchiveException(Kind.TIMEOUT, "remote download timed out", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ArchiveException(Kind.TIMEOUT, "remote download interrupted", e);
            } catch (IOException e) {
                throw new ArchiveException(Kind.FAILED, "remote download failed", e);
            }
        }
        throw new ArchiveException(Kind.FORBIDDEN, "redirect limit exceeded");
    }

    public ArchiveDownloadResult downloadGitHub(String owner, String repository, String ref,
                                                OutputStream target, ArchiveLimits limits) {
        try {
            GHRepository repo = this.github.getRepository(owner + "/" + repository);
            String resolvedRef = ref == null || ref.isBlank() ? repo.getDefaultBranch() : ref;
            if (resolvedRef == null || resolvedRef.isBlank()) {
                throw new ArchiveException(Kind.FAILED, "repository default branch is missing");
            }
            long bytes = repo.readZip(input -> ArchiveStreams.copyLimited(input, target, limits.maxZipBytes(),
                    System.nanoTime() + limits.totalTimeout().toNanos()), resolvedRef);
            if (bytes == 0) {
                throw new ArchiveException(Kind.INVALID, "downloaded archive is empty");
            }
            return new ArchiveDownloadResult(resolvedRef, bytes);
        } catch (ArchiveException e) {
            throw e;
        } catch (IOException e) {
            if (containsTimeout(e)) {
                throw new ArchiveException(Kind.TIMEOUT, "GitHub download timed out", e);
            }
            throw new ArchiveException(Kind.FAILED, "GitHub download failed", e);
        }
    }
}
