package io.github.floatingpointmc.client.nextgen.account;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class MicrosoftLogin implements AutoCloseable {
    private static final String CLIENT_ID = "a9c88196-1664-417d-aa4a-987d1a971cf2";
    private static final URI REDIRECT = URI.create("http://localhost:59125");
    private static final String ENDPOINT = "https://login.microsoftonline.com/consumers/oauth2/v2.0/";
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();
    private final String state = randomValue();
    private final String verifier = randomValue();
    private final HttpServer server;
    private final CompletableFuture<String> authorization = new CompletableFuture<>();
    private final CompletableFuture<Profile> result;

    public record Profile(String name, String subject) { }

    public MicrosoftLogin() throws IOException {
        server = HttpServer.create(new InetSocketAddress(REDIRECT.getHost(), REDIRECT.getPort()), 0);
        server.createContext("/", this::callback);
        result = authorization.thenApplyAsync(this::fetchProfile).orTimeout(5, TimeUnit.MINUTES);
        server.start();
    }

    public CompletableFuture<Profile> result() {
        return result;
    }

    public URI link() {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return URI.create(ENDPOINT + "authorize?client_id=" + CLIENT_ID + "&redirect_uri=" + encode(REDIRECT.toString())
                    + "&response_type=code&response_mode=query&scope=openid%20profile&prompt=select_account"
                    + "&state=" + state + "&code_challenge_method=S256&code_challenge=" + BASE64.encodeToString(digest));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void callback(HttpExchange exchange) throws IOException {
        try (exchange) {
            URI uri = exchange.getRequestURI();
            Map<String, String> params = new HashMap<>();
            if ("GET".equals(exchange.getRequestMethod()) && "/".equals(uri.getPath()) && uri.getRawQuery() != null) {
                for (String pair : uri.getRawQuery().split("&")) {
                    String[] parts = pair.split("=", 2);
                    if (parts.length == 2) params.put(parts[0], URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
                }
            }
            boolean valid = state.equals(params.get("state")) && !authorization.isDone()
                    && (params.containsKey("error") || !params.getOrDefault("code", "").isBlank());
            byte[] body = LanguageManager.get(valid ? "account.return" : "account.rejected").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(valid ? 200 : 400, body.length);
            exchange.getResponseBody().write(body);
            if (valid) {
                if (params.containsKey("error")) authorization.completeExceptionally(new IOException());
                else authorization.complete(params.get("code"));
            }
        }
    }

    private Profile fetchProfile(String code) {
        String form = "client_id=" + CLIENT_ID + "&grant_type=authorization_code&code=" + encode(code)
                + "&redirect_uri=" + encode(REDIRECT.toString()) + "&code_verifier=" + verifier;
        JsonObject token = request(HttpRequest.newBuilder(URI.create(ENDPOINT + "token"))
                .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(form)));
        JsonObject profile = request(HttpRequest.newBuilder(URI.create("https://graph.microsoft.com/oidc/userinfo"))
                .header("Authorization", "Bearer " + token.get("access_token").getAsString()));
        String name = profile.get("name").getAsString().strip();
        String subject = profile.get("sub").getAsString();
        if (name.isBlank() || subject.isBlank()) throw new IllegalStateException();
        return new Profile(name, subject);
    }

    private JsonObject request(HttpRequest.Builder builder) {
        if (result.isDone()) throw new IllegalStateException();
        try {
            var response = CLIENT.send(builder.timeout(Duration.ofSeconds(20)).build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw new IllegalStateException();
            return JsonParser.parseString(response.body()).getAsJsonObject();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String randomValue() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return BASE64.encodeToString(bytes);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        result.cancel(false);
        authorization.cancel(false);
        server.stop(0);
    }
}
