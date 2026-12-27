package de.dadecker.inubit.mcp.adapter.rest;

import de.dadecker.inubit.mcp.adapter.CredentialGuard;
import de.dadecker.inubit.mcp.adapter.rest.RestEndpoint.Method;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.config.NodeCredentials;
import de.dadecker.inubit.mcp.config.SourcedValue;
import de.dadecker.inubit.mcp.domain.model.Durations;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.NotConnectedException;
import de.dadecker.inubit.mcp.domain.model.SecretTextMasker;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.domain.port.WriteLock;
import de.dadecker.inubit.mcp.infra.Secret;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateException;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The REST client of one INUBIT server (research R-5): its own {@link HttpClient} with the
 * server's {@code SSLContext} ({@link SslContexts}), HTTP/1.1, no redirects.
 *
 * <ul>
 *   <li>Every request carries the {@code Accept} header of its {@link MediaRange} (feature 017,
 *       research D-11; the overloads without a range send the 0.8.0 {@link #ACCEPT}) and, if
 *       credentials are configured, an {@code Authorization: Basic} header that is built from the
 *       {@link Secret} for each request.
 *   <li>The request timeout is the server's {@code timeout}.
 *   <li>Failures become {@link ToolErrorException}s with the server id: 401 → {@code AUTH_FAILED}
 *       (the body is not read), 403 → {@code FORBIDDEN}, 404 → {@code NOT_FOUND} (on an
 *       {@link ResourceKind#ENDPOINT} request {@code UNEXPECTED_RESPONSE}), 503 →
 *       {@code MAINTENANCE_MODE} if the {@link MaintenanceProbe} reports maintenance, otherwise
 *       {@code UNREACHABLE} (the server answered but is not serving), a body above
 *       {@link #MAX_BODY_BYTES} (after decoding a {@code gzip} content encoding, which INUBIT
 *       9.0 uses for the model export) → {@code UNEXPECTED_RESPONSE}, any other
 *       non-2xx status → {@code UNEXPECTED_RESPONSE} with a scrubbed excerpt (the string
 *       {@code message} of a JSON body, INUBIT 9.0, research D-12; otherwise the body);
 *       timeouts → {@code TIMEOUT}, refused connections and unknown hosts →
 *       {@code UNREACHABLE}, TLS failures → {@code TLS_ERROR}. Statuses passed as
 *       {@code acceptedStatuses} are returned instead (e.g. 503 of {@code /ready}).
 *   <li>No message or excerpt contains a credential: the text is scrubbed, an excerpt is also
 *       masked by {@link SecretTextMasker}, and exception messages are never forwarded (only
 *       their class names).
 * </ul>
 */
public final class InubitHttpClient implements AutoCloseable {

    /**
     * The {@code Accept} header of a request without a {@link MediaRange} (0.8.0, research R-5).
     * The adapters pass the range of their parser instead (feature 017, research D-11).
     */
    public static final String ACCEPT = "application/json, application/xml;q=0.9, */*;q=0.8";

    /** Upper bound of a response body; larger responses are {@code UNEXPECTED_RESPONSE}. */
    public static final long MAX_BODY_BYTES = 64L << 20;
    /** Raw prefix of an error body that is turned into an excerpt. */
    static final int EXCERPT_WINDOW = 4096;
    /** Scrubbed beyond the window, so that no secret crossing the cut survives in part. */
    private static final int EXCERPT_OVERLAP = 512;
    static final String UNAVAILABLE_CAUSE =
        "INUBIT answered 503: starting up, overloaded, or behind a proxy that is not serving";
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** A larger error body is not parsed as JSON; its raw prefix becomes the excerpt. */
    private static final int MAX_JSON_ERROR_CHARS = 64 * 1024;

    /**
     * The format a request asks for (feature 017, research D-11): INUBIT 9.0 requires
     * {@code Accept} and chooses JSON or XML from it; the {@code *}{@code /*;q=0.1} fallback keeps
     * an endpoint that offers only the other format from answering 406.
     */
    public enum MediaRange {
        /** XML parsers ({@code /system/info}, {@code /model/models}, {@code modelByName}). */
        XML("application/xml, */*;q=0.1"),
        /** JSON parsers ({@code /healthcheck}, {@code /ready}, {@code /metrics}, {@code /log}). */
        JSON("application/json, */*;q=0.1"),
        /** Archives ({@code /model/export}). */
        ANY("*/*");

        private final String header;

        MediaRange(String header) {
            this.header = header;
        }

        /** The value of the {@code Accept} header. */
        public String header() {
            return header;
        }
    }

    /** What an HTTP 404 of a request means (feature 009 research D-10). */
    public enum ResourceKind {
        /** A requested name or id (a process, a diagram): 404 → {@code NOT_FOUND}. */
        RESOURCE,
        /**
         * A fixed endpoint that exists on every working server of the adapter's version: 404 →
         * {@code UNEXPECTED_RESPONSE}, the node may run another INUBIT version.
         */
        ENDPOINT
    }

    /**
     * The {@code UNEXPECTED_RESPONSE} of an HTTP 404 on a {@link ResourceKind#ENDPOINT} request.
     * On the version detection's {@code /system/info} it gives the INUBIT 6.1 hint (feature 012
     * FR-003, research D-11).
     */
    public static final class EndpointMissing extends ToolErrorException {

        private static final long serialVersionUID = 1L;

        EndpointMissing(ToolError error) {
            super(error);
        }
    }

    /** The body of a write. */
    public sealed interface Body permits JsonBody, Multipart {
        /** The value of the {@code Content-Type} header. */
        String contentType();

        HttpRequest.BodyPublisher publisher();
    }

    /** A JSON body, which may hold a secret: {@link #toString()} does not show it. */
    public record JsonBody(String json) implements Body {
        @Override
        public String contentType() {
            return "application/json";
        }

        @Override
        public HttpRequest.BodyPublisher publisher() {
            return HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8);
        }

        @Override
        public String toString() {
            return "JsonBody[***]";
        }
    }

    /** Username (not secret, FR-025) and password of the INUBIT account. */
    public record Credentials(String username, Secret password) {
        public Credentials {
            Objects.requireNonNull(username, "username");
            Objects.requireNonNull(password, "password");
        }
    }

    private final NodeId server;
    private final URI baseUrl;
    private final Duration timeout;
    private final Optional<Credentials> credentials;
    private final SecretScrubber scrubber;
    private final MaintenanceProbe maintenanceProbe;
    private final long maxBodyBytes;
    private final CredentialGuard guard;
    private final HttpClient client;
    /** One log query at a time ({@link #oneLogQueryAtATime}); fair, so no call starves. */
    private final ReentrantLock logQueries = new ReentrantLock(true);

    /**
     * @param trustStorePassword the resolved trust-store password, if the trust store needs one
     * @param maintenanceProbe asked once per HTTP 503 whether the server is in maintenance mode
     * @throws ToolErrorException {@code TLS_ERROR} (with the server id) if the trust store or the
     *     pin cannot be used
     */
    public InubitHttpClient(EffectiveNodeConfig server, Optional<Credentials> credentials,
        Optional<Secret> trustStorePassword, MaintenanceProbe maintenanceProbe,
        SecretScrubber scrubber) {
        this(server, credentials, trustStorePassword, maintenanceProbe, scrubber,
            new CredentialGuard(server.secretLabels(), Clock.systemUTC()));
    }

    /** As above, with the server's shared {@link CredentialGuard} (Phase 3 review M2). */
    public InubitHttpClient(EffectiveNodeConfig server, Optional<Credentials> credentials,
        Optional<Secret> trustStorePassword, MaintenanceProbe maintenanceProbe,
        SecretScrubber scrubber, CredentialGuard guard) {
        this(server, credentials, trustStorePassword, maintenanceProbe, scrubber, guard,
            MAX_BODY_BYTES);
    }

    InubitHttpClient(EffectiveNodeConfig server, Optional<Credentials> credentials,
        Optional<Secret> trustStorePassword, MaintenanceProbe maintenanceProbe,
        SecretScrubber scrubber, long maxBodyBytes) {
        this(server, credentials, trustStorePassword, maintenanceProbe, scrubber,
            new CredentialGuard(server.secretLabels(), Clock.systemUTC()), maxBodyBytes);
    }

    private InubitHttpClient(EffectiveNodeConfig server, Optional<Credentials> credentials,
        Optional<Secret> trustStorePassword, MaintenanceProbe maintenanceProbe,
        SecretScrubber scrubber, CredentialGuard guard, long maxBodyBytes) {
        this.guard = Objects.requireNonNull(guard, "guard");
        this.server = server.id();
        this.baseUrl = server.baseUrl();
        this.timeout = server.timeout();
        this.credentials = Objects.requireNonNull(credentials, "credentials");
        this.scrubber = Objects.requireNonNull(scrubber, "scrubber");
        this.maintenanceProbe = Objects.requireNonNull(maintenanceProbe, "maintenanceProbe");
        this.maxBodyBytes = maxBodyBytes;
        credentials.ifPresent(c -> {
            scrubber.register(c.password());
            scrubber.registerBasicAuth(c.username(), c.password());
        });
        this.client = HttpClient.newBuilder()
            .sslContext(sslContext(server, trustStorePassword))
            .connectTimeout(server.timeout())
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    }

    /** A client with the resolved credentials of {@code server}, scrubbing globally. */
    public static InubitHttpClient create(EffectiveNodeConfig server,
        NodeCredentials credentials, MaintenanceProbe maintenanceProbe) {
        return create(server, credentials, maintenanceProbe, SecretScrubber.global());
    }

    /** A client with the resolved credentials of {@code server}. */
    public static InubitHttpClient create(EffectiveNodeConfig server,
        NodeCredentials credentials, MaintenanceProbe maintenanceProbe,
        SecretScrubber scrubber) {
        return create(server, credentials, maintenanceProbe, scrubber,
            new CredentialGuard(server.secretLabels(), Clock.systemUTC()));
    }

    /** A client with the resolved credentials and the shared credential guard of a server. */
    public static InubitHttpClient create(EffectiveNodeConfig server,
        NodeCredentials credentials, MaintenanceProbe maintenanceProbe,
        SecretScrubber scrubber, CredentialGuard guard) {
        Optional<Credentials> account = credentials.username().isPresent()
            && credentials.password().isPresent()
            ? Optional.of(new Credentials(credentials.username().get().value(),
                credentials.password().get().value()))
            : Optional.empty();
        return new InubitHttpClient(server, account,
            credentials.trustStorePassword().map(SourcedValue::value), maintenanceProbe,
            scrubber, guard);
    }

    /** The server's context; {@code TLS_ERROR} with the server id if the settings are unusable. */
    static SSLContext sslContext(EffectiveNodeConfig server,
        Optional<Secret> trustStorePassword) {
        try {
            return SslContexts.forServer(server.secretLabels(), server.tls(),
                trustStorePassword);
        } catch (ToolErrorException e) {
            throw new ToolErrorException(e.error().withNode(server.id()));
        } catch (IllegalArgumentException e) {
            // malformed pin or a pin-less disableHostnameVerification; the message has no value
            throw new ToolErrorException(ToolError.of(ErrorCode.TLS_ERROR,
                "The TLS settings of " + server.id() + " are invalid: " + e.getMessage(),
                "tls.pinnedCertificateSha256 is malformed or missing",
                "Fix the tls block of " + server.id() + " (run --check-config)")
                .withNode(server.id()));
        }
    }

    /** Percent-encodes one path segment (spaces as {@code %20}, {@code /} as {@code %2F}). */
    public static String encodePathSegment(String segment) {
        return encode(segment);
    }

    /**
     * {@code GET <baseUrl><path>?<query>}.
     *
     * @param endpoint the endpoint whose path is requested
     * @param params the path parameters of {@code endpoint} (see {@link RestEndpoint#path})
     * @param query parameters in iteration order; keys and values are encoded here
     * @param acceptedStatuses non-2xx statuses that are returned instead of mapped to an error
     */
    public RestResponse get(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, int... acceptedStatuses) {
        return get(endpoint, params, query, ResourceKind.RESOURCE, acceptedStatuses);
    }

    /** As {@link #get(RestEndpoint, List, Map, int...)}, with the meaning of a 404. */
    public RestResponse get(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, ResourceKind kind, int... acceptedStatuses) {
        String path = path(endpoint, Method.GET, params);
        return send("GET", path, HttpRequest.newBuilder(uri(path, query)).GET(), true, kind,
            ACCEPT, acceptedStatuses);
    }

    /**
     * As {@link #get(RestEndpoint, List, Map, int...)}, asking for {@code range} (research
     * D-11).
     */
    public RestResponse get(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, MediaRange range, int... acceptedStatuses) {
        return get(endpoint, params, query, range, ResourceKind.RESOURCE, acceptedStatuses);
    }

    /** As {@link #get(RestEndpoint, List, Map, ResourceKind, int...)}, asking for {@code range}. */
    public RestResponse get(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, MediaRange range, ResourceKind kind, int... acceptedStatuses) {
        String path = path(endpoint, Method.GET, params);
        return send("GET", path, HttpRequest.newBuilder(uri(path, query)).GET(), true, kind,
            range.header(), acceptedStatuses);
    }

    /** As {@link #get}, but never with the {@code Authorization} header (public endpoints). */
    public RestResponse getWithoutCredentials(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, int... acceptedStatuses) {
        String path = path(endpoint, Method.GET, params);
        return send("GET", path, HttpRequest.newBuilder(uri(path, query)).GET(), false,
            ResourceKind.RESOURCE, ACCEPT, acceptedStatuses);
    }

    /**
     * As {@link #getWithoutCredentials(RestEndpoint, List, Map, int...)}, asking for
     * {@code range}.
     */
    public RestResponse getWithoutCredentials(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, MediaRange range, int... acceptedStatuses) {
        String path = path(endpoint, Method.GET, params);
        return send("GET", path, HttpRequest.newBuilder(uri(path, query)).GET(), false,
            ResourceKind.RESOURCE, range.header(), acceptedStatuses);
    }

    /** {@code POST} with a text body of the given content type; see {@link #get}. */
    public RestResponse post(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, String body, String contentType, int... acceptedStatuses) {
        return post(endpoint, params, query, body, contentType, ResourceKind.RESOURCE,
            acceptedStatuses);
    }

    /** As {@link #post(RestEndpoint, List, Map, String, String, int...)}, with a 404 meaning. */
    public RestResponse post(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, String body, String contentType, ResourceKind kind,
        int... acceptedStatuses) {
        return post(path(endpoint, Method.POST, params), query, body, contentType, kind, ACCEPT,
            acceptedStatuses);
    }

    /** As {@link #post(RestEndpoint, List, Map, String, String, int...)}, asking for a range. */
    public RestResponse post(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, String body, String contentType, MediaRange range,
        int... acceptedStatuses) {
        return post(endpoint, params, query, body, contentType, range, ResourceKind.RESOURCE,
            acceptedStatuses);
    }

    /**
     * As {@link #post(RestEndpoint, List, Map, String, String, ResourceKind, int...)}, asking for
     * {@code range}.
     */
    public RestResponse post(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, String body, String contentType, MediaRange range,
        ResourceKind kind, int... acceptedStatuses) {
        return post(path(endpoint, Method.POST, params), query, body, contentType, kind,
            range.header(), acceptedStatuses);
    }

    /**
     * {@code POST} without a body as a write (feature 022, US4); a 404 means a missing endpoint
     * ({@link ResourceKind#ENDPOINT}).
     *
     * @param acceptedStatuses non-2xx statuses that are returned instead of mapped to an error
     *     (e.g. 503 of {@code POST /ready/off}, research D-22)
     * @see #write
     */
    public RestResponse post(RestEndpoint endpoint, List<String> params, WritePermit permit,
        WriteLock lock, int... acceptedStatuses) {
        return writeTo(Method.POST, endpoint, params, Map.of(), Optional.empty(),
            ResourceKind.ENDPOINT, permit, lock, acceptedStatuses);
    }

    /** {@code POST} with a JSON or multipart body as a write; see {@link #write}. */
    public RestResponse post(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, Body body, ResourceKind kind, WritePermit permit,
        WriteLock lock, int... acceptedStatuses) {
        return writeTo(Method.POST, endpoint, params, query, Optional.of(body), kind, permit,
            lock, acceptedStatuses);
    }

    /** {@code PUT} as a write (feature 022, research D-8); see {@link #write}. */
    public RestResponse put(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, Body body, ResourceKind kind, WritePermit permit,
        WriteLock lock, int... acceptedStatuses) {
        return writeTo(Method.PUT, endpoint, params, query, Optional.of(body), kind, permit,
            lock, acceptedStatuses);
    }

    /** {@code DELETE} as a write (feature 022, research D-8); see {@link #write}. */
    public RestResponse delete(RestEndpoint endpoint, List<String> params,
        Map<String, String> query, ResourceKind kind, WritePermit permit, WriteLock lock,
        int... acceptedStatuses) {
        return writeTo(Method.DELETE, endpoint, params, query, Optional.empty(), kind, permit,
            lock, acceptedStatuses);
    }

    private RestResponse writeTo(Method method, RestEndpoint endpoint, List<String> params,
        Map<String, String> query, Optional<Body> body, ResourceKind kind, WritePermit permit,
        WriteLock lock, int... acceptedStatuses) {
        return write(method, path(endpoint, method, params), query, body, kind, permit, lock,
            acceptedStatuses);
    }

    /**
     * A write (feature 017, research D-24): the request is built outside the node's write lock,
     * handed to the HTTP client inside {@link WriteLock#handOff} with {@code permit} and its
     * answer awaited outside the lock; a refused hand-off ({@code UNSUPPORTED_VERSION}) sends
     * nothing. Otherwise as {@link #get}. Callers use the method of the verb, which checks the
     * endpoint.
     *
     * @throws IllegalArgumentException for a permit of another node; nothing is sent
     */
    RestResponse write(Method method, String path, Map<String, String> query,
        Optional<Body> body, ResourceKind kind, WritePermit permit, WriteLock lock,
        int... acceptedStatuses) {
        permit.requireFor(server);
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path, query)).method(
            method.name(),
            body.map(Body::publisher).orElseGet(HttpRequest.BodyPublishers::noBody));
        body.ifPresent(content -> builder.header("Content-Type", content.contentType()));
        return send(method.name(), path, builder, true, kind, ACCEPT, acceptedStatuses,
            request -> awaited(lock.handOff(permit,
                version -> client.sendAsync(request, info -> new LimitedBody(maxBodyBytes)))));
    }

    private static String path(RestEndpoint endpoint, Method method, List<String> params) {
        if (endpoint.method() != method) {
            throw new IllegalArgumentException(
                endpoint.name() + " is a " + endpoint.method() + " endpoint, not " + method);
        }
        return endpoint.path(params.toArray(String[]::new));
    }

    private RestResponse post(String path, Map<String, String> query, String body,
        String contentType, ResourceKind kind, String accept, int[] acceptedStatuses) {
        return send("POST", path, HttpRequest.newBuilder(uri(path, query))
            .header("Content-Type", contentType)
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)), true,
            kind, accept, acceptedStatuses);
    }

    @Override
    public void close() {
        client.close();
    }

    @Override
    public String toString() {
        return "InubitHttpClient[" + server + "]";
    }

    /** How a built request reaches the HTTP client: sent at once, or handed off as a write. */
    @FunctionalInterface
    private interface Transfer {
        HttpResponse<byte[]> send(HttpRequest request) throws IOException, InterruptedException;
    }

    private RestResponse send(String method, String path, HttpRequest.Builder builder,
        boolean authenticate, ResourceKind kind, String accept, int[] acceptedStatuses) {
        return send(method, path, builder, authenticate, kind, accept, acceptedStatuses,
            request -> client.send(request, info -> new LimitedBody(maxBodyBytes)));
    }

    private RestResponse send(String method, String path, HttpRequest.Builder builder,
        boolean authenticate, ResourceKind kind, String accept, int[] acceptedStatuses,
        Transfer transfer) {
        Objects.requireNonNull(kind, "kind");
        builder.timeout(timeout).header("Accept", accept);
        if (!authenticate || credentials.isEmpty()) {
            return evaluate(method, path, exchange(method, path, builder, transfer), kind,
                acceptedStatuses);
        }
        // at most one failed login per server and pause (Phase 3 review M2)
        try (CredentialGuard.Permit permit = guard.acquire()) {
            builder.header("Authorization", basicAuth(credentials.get()));
            HttpResponse<byte[]> response = exchange(method, path, builder, transfer);
            int status = response.statusCode();
            if (status == 401) {
                permit.rejected();
            } else if ((status >= 200 && status < 300) || status == 403) {
                permit.accepted();
            }
            return evaluate(method, path, response, kind, acceptedStatuses);
        }
    }

    /**
     * Runs {@code query}, a log query ({@code POST /log/<log>}), once the log queries of other
     * calls on this client are done. INUBIT (8.1 and 9.0) runs one log query of a user at a time
     * and refuses an overlapping one with HTTP 500 {@code MonitoringLockedByOtherClient}
     * (feature 017 live check, F-4); a client sends one user's credentials to one server, so
     * this is that user's queue on that server. Queries of other servers do not wait.
     *
     * @throws ToolErrorException {@code TIMEOUT} if interrupted (the call's deadline) while
     *     waiting; then nothing is sent
     */
    public <T> T oneLogQueryAtATime(Supplier<T> query) {
        try {
            logQueries.lockInterruptibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ToolErrorException(error(ErrorCode.TIMEOUT,
                "A log query was cancelled while it waited for another log query of the server",
                "The overall deadline of the request expired; INUBIT runs one log query of a user"
                    + " at a time, and other calls on the server queried the logs",
                "Retry, query fewer logs at once, or raise the timeout in the configuration"));
        }
        try {
            return query.get();
        } finally {
            logQueries.unlock();
        }
    }

    /** The guard of this server's authenticated calls (shared with its CLI calls). */
    public CredentialGuard credentialGuard() {
        return guard;
    }

    private HttpResponse<byte[]> exchange(String method, String path,
        HttpRequest.Builder builder, Transfer transfer) {
        try {
            return transfer.send(builder.build());
        } catch (IOException e) {
            if (hasCause(e, ResponseTooLargeException.class)) {
                throw tooLarge(method, path);
            }
            Optional<Multipart.UploadFileException> localFile =
                causeOf(e, Multipart.UploadFileException.class);
            if (localFile.isPresent()) {
                throw uploadFileError(localFile.get());
            }
            ToolError error = transportError(method, path, e);
            throw neverOpened(e) ? new NotConnectedException(error)
                : new ToolErrorException(error);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ToolErrorException(error(ErrorCode.TIMEOUT,
                method + " " + path + " was cancelled before INUBIT answered",
                "The overall deadline of the request expired",
                "Retry, or raise the timeout in the configuration"));
        }
    }

    /**
     * The response of a request handed off with {@code sendAsync}; its failure is thrown as the
     * {@link IOException} (or unchecked exception) {@code HttpClient.send} would throw.
     */
    private static HttpResponse<byte[]> awaited(CompletableFuture<HttpResponse<byte[]>> pending)
        throws IOException, InterruptedException {
        try {
            return pending.get();
        } catch (InterruptedException e) {
            pending.cancel(true);
            throw e;
        } catch (CancellationException e) {
            throw new InterruptedException("cancelled");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            while (cause instanceof CompletionException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            if (cause instanceof IOException io) {
                throw io;
            }
            // a body that cannot be read while it is sent
            if (cause instanceof UncheckedIOException unchecked) {
                throw unchecked.getCause();
            }
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IOException(cause);
        }
    }

    private RestResponse evaluate(String method, String path, HttpResponse<byte[]> response,
        ResourceKind kind, int[] acceptedStatuses) {
        int status = response.statusCode();
        boolean success = (status >= 200 && status < 300)
            || Arrays.stream(acceptedStatuses).anyMatch(accepted -> accepted == status);
        RestResponse result = new RestResponse(status,
            response.headers().firstValue("Content-Type"),
            decoded(method, path, response, success));
        if (success) {
            return result;
        }
        ToolError error = statusError(method, path, kind, result);
        throw status == 404 && kind == ResourceKind.ENDPOINT ? new EndpointMissing(error)
            : new ToolErrorException(error);
    }

    private ToolErrorException uploadFileError(Multipart.UploadFileException e) {
        return new ToolErrorException(error(ErrorCode.INVALID_INPUT, e.getMessage(),
            e.likelyCause() + "; INUBIT did not get the whole request", e.nextStep()));
    }

    private ToolErrorException tooLarge(String method, String path) {
        return new ToolErrorException(error(ErrorCode.UNEXPECTED_RESPONSE,
            "The INUBIT response to " + method + " " + path + " is too large (more than "
                + (maxBodyBytes >> 20) + " MB)",
            "The request selects far more data than expected",
            "Narrow the request (filters, paging)"));
    }

    /**
     * The body with a {@code gzip} content encoding removed (INUBIT 9.0 sends the model export
     * so although no {@code Accept-Encoding} is requested, feature 017 live check F-3), bounded
     * by {@link #maxBodyBytes} after decoding; any other encoding is left as received. A body
     * that cannot be decoded is {@code UNEXPECTED_RESPONSE} if {@code strict}; otherwise (an
     * error status, whose own error wins) it is cut at the bound or empty.
     */
    private byte[] decoded(String method, String path, HttpResponse<byte[]> response,
        boolean strict) {
        String encoding = response.headers().firstValue("Content-Encoding").orElse("").strip()
            .toLowerCase(Locale.ROOT);
        if (!encoding.equals("gzip") && !encoding.equals("x-gzip")) {
            return response.body();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(response.body()))) {
            byte[] buffer = new byte[8192];
            long total = 0;
            for (int read = in.read(buffer); read != -1; read = in.read(buffer)) {
                total += read;
                if (total > maxBodyBytes) {
                    if (strict) {
                        throw tooLarge(method, path);
                    }
                    return out.toByteArray();
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } catch (IOException e) {
            if (!strict) {
                return new byte[0];
            }
            throw new ToolErrorException(error(ErrorCode.UNEXPECTED_RESPONSE,
                "The gzip-encoded INUBIT response to " + method + " " + path
                    + " cannot be decoded (" + e.getClass().getSimpleName() + ")",
                "INUBIT sent a damaged or truncated response",
                "Retry; if it persists, check the INUBIT system log"));
        }
    }

    private static String basicAuth(Credentials credentials) {
        String pair = credentials.username() + ":" + credentials.password().reveal();
        return "Basic " + Base64.getEncoder()
            .encodeToString(pair.getBytes(StandardCharsets.UTF_8));
    }

    private URI uri(String path, Map<String, String> query) {
        if (path == null || !path.startsWith("/")) {
            throw new IllegalArgumentException("path must start with '/'");
        }
        StringBuilder text = new StringBuilder(baseUrl.toString()).append(path);
        if (!query.isEmpty()) {
            StringJoiner parameters = new StringJoiner("&", "?", "");
            query.forEach((key, value) -> parameters.add(encode(key) + "=" + encode(value)));
            text.append(parameters);
        }
        return URI.create(text.toString());
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private ToolError statusError(String method, String path, ResourceKind kind,
        RestResponse response) {
        String request = method + " " + path;
        int status = response.status();
        return switch (status) {
            case 401 -> error(ErrorCode.AUTH_FAILED,
                "INUBIT rejected the credentials (HTTP 401) for " + request,
                "Wrong username or password, or the account is locked",
                guard.fixCredentials());
            case 403 -> error(ErrorCode.FORBIDDEN,
                "The INUBIT account is not allowed to call " + request + " (HTTP 403)",
                "The account lacks the INUBIT permission (or license) for this function",
                "Ask the INUBIT administrators for the permission, or use another account");
            case 404 -> kind == ResourceKind.ENDPOINT
                ? error(ErrorCode.UNEXPECTED_RESPONSE,
                    "INUBIT endpoint not found for " + request + " (HTTP 404); the node may run"
                        + " another INUBIT version",
                    "The endpoint is missing in the INUBIT version of this node",
                    "Run get_health to read the INUBIT version of the node")
                : error(ErrorCode.NOT_FOUND,
                    "INUBIT has no resource for " + request + " (HTTP 404)",
                    "The name or id does not exist on this INUBIT server, or the endpoint is"
                        + " missing in this INUBIT version",
                    "Check the name or id, e.g. with the list tools");
            case 503 -> inMaintenance()
                ? error(ErrorCode.MAINTENANCE_MODE,
                    "INUBIT is in maintenance mode (HTTP 503 for " + request + ")",
                    "An administrator switched the INUBIT server to maintenance mode",
                    "Retry after the maintenance window")
                : error(ErrorCode.UNREACHABLE,
                    "INUBIT is not serving (HTTP 503 for " + request + ")",
                    UNAVAILABLE_CAUSE, "run get_health")
                    .withExcerpt(excerpt(response));
            default -> error(ErrorCode.UNEXPECTED_RESPONSE,
                "Unexpected HTTP " + status + " from INUBIT for " + request,
                "The request was not accepted, or the INUBIT server failed internally",
                "See the excerpt; check the INUBIT system log for the time of the call")
                .withExcerpt(excerpt(response));
        };
    }

    private boolean inMaintenance() {
        try {
            return maintenanceProbe.maintenance().orElse(false);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private ToolError transportError(String method, String path, IOException e) {
        String request = method + " " + path;
        if (hasCause(e, SSLException.class) || hasCause(e, CertificateException.class)) {
            return error(ErrorCode.TLS_ERROR,
                "The TLS connection to " + server + " failed for " + request + " ("
                    + TransportErrorTexts.causeName(e) + ")",
                TransportErrorTexts.TLS_ERROR_LIKELY_CAUSE,
                TransportErrorTexts.tlsErrorNextStep(server));
        }
        if (hasCause(e, HttpTimeoutException.class)) {
            return error(ErrorCode.TIMEOUT,
                "INUBIT did not answer " + request + " within " + Durations.human(timeout),
                TransportErrorTexts.TIMEOUT_LIKELY_CAUSE, TransportErrorTexts.TIMEOUT_NEXT_STEP);
        }
        return error(ErrorCode.UNREACHABLE,
            "Cannot connect to " + server + " for " + request + " ("
                + TransportErrorTexts.causeName(e) + ")",
            isUnreachable(e)
                ? TransportErrorTexts.UNREACHABLE_LIKELY_CAUSE
                : TransportErrorTexts.INTERRUPTED_LIKELY_CAUSE,
            "Check baseUrl, DNS and the VPN, then retry");
    }

    /** Whether the request cannot have reached INUBIT: no connection, or no TLS session. */
    private static boolean neverOpened(IOException e) {
        return isUnreachable(e) || hasCause(e, HttpConnectTimeoutException.class)
            || hasCause(e, SSLHandshakeException.class);
    }

    /**
     * Whether no connection could be opened at all (down, unknown host, no route); shared with
     * {@link TlsHandshakeCheck}.
     */
    static boolean isUnreachable(IOException e) {
        return hasCause(e, ConnectException.class)
            || hasCause(e, UnresolvedAddressException.class)
            || hasCause(e, UnknownHostException.class)
            || hasCause(e, NoRouteToHostException.class);
    }

    private ToolError error(ErrorCode code, String message, String likelyCause, String nextStep) {
        return ToolError.of(code, scrubber.scrub(message), scrubber.scrub(likelyCause),
            scrubber.scrub(nextStep)).withNode(server);
    }

    /**
     * The first {@value #EXCERPT_WINDOW} chars of the body, HTML tags removed and whitespace
     * collapsed, scrubbed of registered secrets and with free-text secrets masked
     * ({@link SecretTextMasker}): on the raw text, where secret-named XML elements are still
     * seen, and again on the stripped text, where markup no longer splits a credential. The
     * window is scrubbed and masked together with an overlap before it is cut, so a secret
     * crossing the cut is masked as a whole. Masking may shorten the window, so when the body was
     * cut at the window's end, the last {@value #EXCERPT_OVERLAP} chars are always dropped: a
     * secret cut there, too short to be recognized, never remains. ToolError cuts the result to
     * 500 chars.
     */
    private String excerpt(RestResponse response) {
        String raw = jsonMessage(response.bodyText()).orElse(response.bodyText());
        int rawEnd = Math.min(raw.length(), EXCERPT_WINDOW + EXCERPT_OVERLAP);
        String window = SecretTextMasker.mask(scrubber.scrub(raw.substring(0, rawEnd)));
        int end = rawEnd < raw.length() ? window.length() - EXCERPT_OVERLAP : window.length();
        String text = window.substring(0, Math.max(0, Math.min(end, EXCERPT_WINDOW)));
        boolean html = response.contentType()
            .map(type -> type.toLowerCase(Locale.ROOT).contains("html"))
            .orElse(text.stripLeading().startsWith("<html"));
        if (html) {
            text = HTML_TAG.matcher(text).replaceAll(" ");
        }
        text = WHITESPACE.matcher(text).replaceAll(" ").strip();
        return SecretTextMasker.mask(scrubber.scrub(text));
    }

    /**
     * The string {@code message} of a JSON object body (INUBIT 9.0 error body
     * {@code {statusCode, message, path, timestamp}}, research D-12), if it is not blank.
     */
    private static Optional<String> jsonMessage(String body) {
        if (body.length() > MAX_JSON_ERROR_CHARS || !body.stripLeading().startsWith("{")) {
            return Optional.empty();
        }
        try {
            JsonNode message = JSON.readTree(body).get("message");
            return message != null && message.isString() && !message.asString().isBlank()
                ? Optional.of(message.asString()) : Optional.empty();
        } catch (JacksonException e) {
            return Optional.empty();
        }
    }

    static boolean hasCause(Throwable error, Class<? extends Throwable> type) {
        return causeOf(error, type).isPresent();
    }

    private static <T extends Throwable> Optional<T> causeOf(Throwable error, Class<T> type) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return Optional.of(type.cast(t));
            }
        }
        return Optional.empty();
    }

    /** Signals that a response body exceeded the limit. */
    private static final class ResponseTooLargeException extends IOException {
        private static final long serialVersionUID = 1L;

        ResponseTooLargeException() {
            super("response body too large");
        }
    }

    /** Collects the body up to {@code max} bytes and fails (cancelling the stream) beyond. */
    private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {

        private final long max;
        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private Flow.Subscription subscription;

        LimitedBody(long max) {
            this.max = max;
        }

        @Override
        public CompletionStage<byte[]> getBody() {
            return result;
        }

        @Override
        public void onSubscribe(Flow.Subscription newSubscription) {
            this.subscription = newSubscription;
            newSubscription.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(List<ByteBuffer> items) {
            if (result.isDone()) {
                return;
            }
            for (ByteBuffer item : items) {
                if (bytes.size() + (long) item.remaining() > max) {
                    subscription.cancel();
                    result.completeExceptionally(new ResponseTooLargeException());
                    return;
                }
                byte[] chunk = new byte[item.remaining()];
                item.get(chunk);
                bytes.write(chunk, 0, chunk.length);
            }
        }

        @Override
        public void onError(Throwable throwable) {
            result.completeExceptionally(throwable);
        }

        @Override
        public void onComplete() {
            result.complete(bytes.toByteArray());
        }
    }
}
