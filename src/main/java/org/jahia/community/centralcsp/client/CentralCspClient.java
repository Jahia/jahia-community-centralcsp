package org.jahia.community.centralcsp.client;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.apache.commons.lang3.StringUtils;
import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.community.centralcsp.client.dto.Application;
import org.jahia.community.centralcsp.client.dto.CspViolationPage;
import org.jahia.community.centralcsp.client.dto.Workspace;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * OkHttp-based client for the CentralCSP API.
 *
 * <p>Auth header is the bare API key (no "Bearer " prefix). HTTPS is enforced unless the
 * developer mode system property {@code jahia.module.dev=true} is set AND the
 * {@code org.jahia.community.centralcsp.apiBaseUrl} property points to an http URL
 * (intended for hermetic integration tests against WireMock).</p>
 *
 * <p>Never logs the API key. {@link #toString()} returns a constant tag.</p>
 */
@Component(service = CentralCspClient.class, immediate = true)
public class CentralCspClient {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralCspClient.class);
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private volatile OkHttpClient httpClient;
    private volatile OkHttpClient probeClient;

    @Activate
    void activate() {
        this.httpClient = buildClient(CentralCspConstants.DEFAULT_HTTP_TIMEOUT_SECONDS,
                CentralCspConstants.DEFAULT_HTTP_TIMEOUT_SECONDS);
        this.probeClient = buildClient(CentralCspConstants.PROBE_TIMEOUT_SECONDS,
                CentralCspConstants.PROBE_TIMEOUT_SECONDS);
    }

    private OkHttpClient buildClient(int connectSec, int readSec) {
        return new OkHttpClient.Builder()
                .connectTimeout(connectSec, TimeUnit.SECONDS)
                .readTimeout(readSec, TimeUnit.SECONDS)
                .followSslRedirects(false)
                .followRedirects(false)
                .addInterceptor(new HttpsOnlyInterceptor())
                .build();
    }

    public String baseUrl() {
        final String override = System.getProperty(CentralCspConstants.API_BASE_URL_OVERRIDE_PROPERTY);
        if (StringUtils.isNotBlank(override) && Boolean.getBoolean(CentralCspConstants.DEV_MODE_PROPERTY)) {
            return override;
        }
        return CentralCspConstants.DEFAULT_API_BASE_URL;
    }

    public List<Workspace> listWorkspaces(String apiKey) throws CentralCspException {
        try (Response resp = call(httpClient, apiKey, baseUrl() + "/workspaces")) {
            ensureOk(resp);
            return Arrays.asList(MAPPER.readValue(safeBody(resp), Workspace[].class));
        } catch (IOException e) {
            throw network("listWorkspaces failed", e);
        }
    }

    public List<Application> listApplications(String apiKey, String workspaceId) throws CentralCspException {
        // SEC-009: validate workspaceId shape; use addPathSegment for proper encoding.
        requireValidId(workspaceId, "workspaceId");
        HttpUrl base = HttpUrl.parse(baseUrl());
        if (base == null) {
            throw new CentralCspException(CentralCspException.Kind.INVALID_URL, "Invalid base URL");
        }
        HttpUrl url = base.newBuilder()
                .addPathSegment("workspaces")
                .addPathSegment(workspaceId)
                .addPathSegment("applications")
                .build();
        try (Response resp = call(httpClient, apiKey, url.toString())) {
            ensureOk(resp);
            return Arrays.asList(MAPPER.readValue(safeBody(resp), Application[].class));
        } catch (IOException e) {
            throw network("listApplications failed", e);
        }
    }

    public CspViolationPage listViolations(String apiKey, String applicationId, Instant after, int limit)
            throws CentralCspException {
        // SEC-009: validate applicationId shape; use addPathSegment for proper encoding.
        requireValidId(applicationId, "applicationId");
        HttpUrl rootBase = HttpUrl.parse(baseUrl());
        if (rootBase == null) {
            throw new CentralCspException(CentralCspException.Kind.INVALID_URL, "Invalid base URL");
        }
        HttpUrl base = rootBase.newBuilder()
                .addPathSegment("applications")
                .addPathSegment(applicationId)
                .addPathSegment("violations")
                .build();
        HttpUrl.Builder b = base.newBuilder();
        if (after != null) {
            b.addQueryParameter("after", after.toString());
        }
        if (limit > 0) {
            b.addQueryParameter("limit", Integer.toString(Math.min(limit, CentralCspConstants.MAX_VIOLATIONS_PER_DIGEST)));
        }
        try (Response resp = call(httpClient, apiKey, b.build().toString())) {
            ensureOk(resp);
            return MAPPER.readValue(safeBody(resp), CspViolationPage.class);
        } catch (IOException e) {
            throw network("listViolations failed", e);
        }
    }

    public CspViolationPage listViolationsSince(String apiKey, String applicationId, Instant after)
            throws CentralCspException {
        return listViolations(apiKey, applicationId, after, CentralCspConstants.MAX_VIOLATIONS_PER_DIGEST);
    }

    /**
     * Lightweight reachability/auth probe used by the mutation save path.
     *
     * @return one of {@link CentralCspConstants#STATUS_OK}, {@code STATUS_UNAUTHORIZED}, {@code STATUS_UNREACHABLE}.
     * @throws InvalidApiKeyException if the server explicitly rejected the key (401/403).
     */
    public String probe(String apiKey) throws InvalidApiKeyException {
        try (Response resp = call(probeClient, apiKey, baseUrl() + "/workspaces")) {
            int code = resp.code();
            if (code == 401 || code == 403) {
                throw new InvalidApiKeyException(code);
            }
            if (code >= 200 && code < 300) {
                return CentralCspConstants.STATUS_OK;
            }
            return CentralCspConstants.STATUS_UNREACHABLE;
        } catch (IOException e) {
            LOGGER.debug("CentralCSP probe failed (treated as UNREACHABLE)", e);
            return CentralCspConstants.STATUS_UNREACHABLE;
        }
    }

    private Response call(OkHttpClient client, String apiKey, String url) throws IOException {
        Request req = new Request.Builder()
                .url(url)
                .header("Authorization", apiKey == null ? "" : apiKey)
                .header("Accept", "application/json")
                .header("User-Agent", "jahia-centralcsp/1.0")
                .get()
                .build();
        return client.newCall(req).execute();
    }

    private void ensureOk(Response resp) throws CentralCspException {
        int code = resp.code();
        if (code >= 200 && code < 300) {
            return;
        }
        if (code == 401 || code == 403) {
            throw new InvalidApiKeyException(code);
        }
        if (code == 404) {
            throw new CentralCspException(CentralCspException.Kind.NOT_FOUND, code, "Resource not found");
        }
        if (code == 429) {
            throw new CentralCspException(CentralCspException.Kind.RATE_LIMITED, code, "Rate limited");
        }
        if (code >= 500) {
            throw new CentralCspUnreachableException(CentralCspException.Kind.SERVER_ERROR, code,
                    "CentralCSP server error", null);
        }
        throw new CentralCspException(CentralCspException.Kind.MALFORMED_RESPONSE, code,
                "Unexpected HTTP status " + code);
    }

    private CentralCspException network(String msg, IOException e) {
        if (e instanceof SocketTimeoutException) {
            return new CentralCspUnreachableException(CentralCspException.Kind.NETWORK, 0, msg, e);
        }
        return new CentralCspUnreachableException(CentralCspException.Kind.NETWORK, 0, msg, e);
    }

    private String safeBody(Response resp) throws IOException {
        ResponseBody body = resp.body();
        return body == null ? "" : body.string();
    }

    // SEC-009: allowlist for CentralCSP ID path segments. Rejects empty, oversized,
    // and reserved-character payloads (e.g. "..", ";", "?param=", "/x/y").
    private static final Pattern VALID_ID = Pattern.compile("^[A-Za-z0-9_-]{1,128}$");

    private static void requireValidId(String s, String name) throws CentralCspException {
        if (s == null || !VALID_ID.matcher(s).matches()) {
            throw new CentralCspException(CentralCspException.Kind.INVALID_URL,
                    "Invalid " + name + " (must match [A-Za-z0-9_-]{1,128})");
        }
    }

    /** Exposed for the mutation layer to pre-validate IDs before persistence. */
    public static boolean isValidId(String s) {
        return s != null && VALID_ID.matcher(s).matches();
    }

    @Override
    public String toString() {
        return "CentralCspClient{baseUrl=" + CentralCspConstants.DEFAULT_API_BASE_URL + "}";
    }

    /**
     * SEC-003: Refuses non-HTTPS hops unless:
     *   (a) dev mode is on, AND
     *   (b) an http base URL override is configured, AND
     *   (c) the request's origin (scheme://host:port) matches the configured override origin.
     * This prevents an enabled dev-mode flag from globally relaxing HTTPS for arbitrary URLs
     * (e.g. URLs built from CentralCSP-returned data in future code paths).
     */
    private static final class HttpsOnlyInterceptor implements Interceptor {
        @Override
        public Response intercept(Chain chain) throws IOException {
            Request req = chain.request();
            HttpUrl url = req.url();
            if (!"https".equalsIgnoreCase(url.scheme())) {
                if (!Boolean.getBoolean(CentralCspConstants.DEV_MODE_PROPERTY)) {
                    throw new IOException("Non-HTTPS URL refused: scheme=" + url.scheme());
                }
                String override = System.getProperty(CentralCspConstants.API_BASE_URL_OVERRIDE_PROPERTY);
                if (StringUtils.isBlank(override)) {
                    throw new IOException("Non-HTTPS URL refused: no override configured");
                }
                HttpUrl overrideUrl = HttpUrl.parse(override);
                if (overrideUrl == null
                        || !overrideUrl.scheme().equalsIgnoreCase(url.scheme())
                        || !overrideUrl.host().equalsIgnoreCase(url.host())
                        || overrideUrl.port() != url.port()) {
                    throw new IOException("Non-HTTPS URL refused: origin does not match override");
                }
            }
            return chain.proceed(req);
        }
    }

    // Used by callers that may want to fine-tune timeouts.
    @SuppressWarnings("unused")
    public Duration defaultTimeout() {
        return Duration.ofSeconds(CentralCspConstants.DEFAULT_HTTP_TIMEOUT_SECONDS);
    }
}
