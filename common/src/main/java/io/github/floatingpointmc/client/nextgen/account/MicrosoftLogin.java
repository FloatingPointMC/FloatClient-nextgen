/*
 * FloatClient-nextgen - A free auxiliary mod for Minecraft Java Edition.
 * Copyright (C) 2026  FloatingPoint-MC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.github.floatingpointmc.client.nextgen.account;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class MicrosoftLogin implements AutoCloseable {
    private static final String CLIENT_ID = "a9c88196-1664-417d-aa4a-987d1a971cf2";
    private static final URI REDIRECT = URI.create("http://localhost:59125");
    private static final String ENDPOINT = "https://login.microsoftonline.com/consumers/oauth2/v2.0/";
    private static final String SCOPE = "XboxLive.signin offline_access";
    private final HttpClient client;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();
    private final String state = randomValue();
    private final String verifier = randomValue();
    private final HttpServer server;
    private final CompletableFuture<String> authorization = new CompletableFuture<>();
    private final CompletableFuture<Account> result = new CompletableFuture<>();

    private volatile String statusKey = "account.status";

    public String statusKey() {
        return statusKey;
    }

    public MicrosoftLogin() throws IOException {
        client = createClient();
        server = HttpServer.create(new InetSocketAddress(REDIRECT.getHost(), REDIRECT.getPort()), 0);
        server.createContext("/", this::callback);
        authorization.whenComplete((code, error) -> {
            if (error != null) result.completeExceptionally(error);
            else result.completeAsync(() -> authenticate(codeToToken(code), null));
        });
        result.orTimeout(5, TimeUnit.MINUTES);
        server.start();
    }

    private MicrosoftLogin(Account account) throws IOException {
        statusKey = "account.refreshing";
        client = createClient();
        server = null;
        result.completeAsync(() -> {
            String token = account.refreshToken();
            if (token == null || token.isBlank()) throw new IllegalStateException("Missing refresh token");
            Account refreshed = authenticate(exchangeToken("grant_type=refresh_token&refresh_token=" + encode(token)), token);
            if (!refreshed.uuid().equals(account.uuid())) throw new IllegalStateException("Profile mismatch");
            return refreshed;
        }).orTimeout(2, TimeUnit.MINUTES);
    }

    public static MicrosoftLogin refresh(Account account) throws IOException {
        return new MicrosoftLogin(account);
    }

    private static HttpClient createClient() throws IOException {
        try (var stream = MicrosoftLogin.class.getResourceAsStream("/ssl.jks")) {
            if (stream == null) throw new IOException("Missing /ssl.jks");
            char[] password = "floatILoveU".toCharArray();
            KeyStore store = KeyStore.getInstance("JKS");
            store.load(stream, password);
            KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keys.init(store, password);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(keys.getKeyManagers(), null, null);
            return HttpClient.newBuilder().sslContext(context).connectTimeout(Duration.ofSeconds(10)).build();
        } catch (GeneralSecurityException exception) {
            throw new IOException("TLS initialization failed", exception);
        }
    }

    public CompletableFuture<Account> result() {
        return result;
    }

    public URI link() {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return URI.create(ENDPOINT + "authorize?client_id=" + CLIENT_ID + "&redirect_uri=" + encode(REDIRECT.toString())
                    + "&response_type=code&response_mode=query&scope=" + encode(SCOPE) + "&prompt=select_account"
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

    private Account authenticate(JsonObject tokens, String previousRefreshToken) {
        String refreshToken = previousRefreshToken != null && !tokens.has("refresh_token")
                ? previousRefreshToken : required(tokens, "refresh_token");
        statusKey = "account.auth_xbl";
        String userToken = authXBL(required(tokens, "access_token"));
        statusKey = "account.auth_xsts";
        JsonObject xsts = authXSTS(userToken);
        statusKey = "account.auth_minecraft";
        long issuedAt = System.currentTimeMillis();
        JsonObject minecraft = authMinecraft(xsts);
        long lifetime = Long.parseLong(required(minecraft, "expires_in"));
        if (lifetime <= 0) throw new IllegalStateException("Invalid token lifetime");
        statusKey = "account.fetching_profile";
        return getProfile(required(minecraft, "access_token"), refreshToken, issuedAt + TimeUnit.SECONDS.toMillis(lifetime));
    }

    private JsonObject codeToToken(String code) {
        statusKey = "account.auth_microsoft";
        return exchangeToken("grant_type=authorization_code&code=" + encode(code)
                + "&redirect_uri=" + encode(REDIRECT.toString()) + "&code_verifier=" + verifier);
    }

    private JsonObject exchangeToken(String grant) {
        String form = "client_id=" + CLIENT_ID + "&scope=" + encode(SCOPE) + "&" + grant;
        return request(HttpRequest.newBuilder(URI.create(ENDPOINT + "token"))
                .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(form)));
    }

    private String authXBL(String accessToken) {
        JsonObject body = xboxRequest("http://auth.xboxlive.com");
        JsonObject properties = body.getAsJsonObject("Properties");
        properties.addProperty("AuthMethod", "RPS");
        properties.addProperty("SiteName", "user.auth.xboxlive.com");
        properties.addProperty("RpsTicket", "d=" + accessToken);
        return required(post("https://user.auth.xboxlive.com/user/authenticate", body), "Token");
    }

    private JsonObject authXSTS(String userToken) {
        JsonObject body = xboxRequest("rp://api.minecraftservices.com/");
        JsonObject properties = body.getAsJsonObject("Properties");
        properties.addProperty("SandboxId", "RETAIL");
        JsonArray tokens = new JsonArray();
        tokens.add(userToken);
        properties.add("UserTokens", tokens);
        return post("https://xsts.auth.xboxlive.com/xsts/authorize", body);
    }

    private static JsonObject xboxRequest(String relyingParty) {
        JsonObject body = new JsonObject();
        body.add("Properties", new JsonObject());
        body.addProperty("RelyingParty", relyingParty);
        body.addProperty("TokenType", "JWT");
        return body;
    }

    private JsonObject authMinecraft(JsonObject xsts) {
        JsonObject claims = xsts.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject();
        JsonObject body = new JsonObject();
        body.addProperty("identityToken", "XBL3.0 x=" + required(claims, "uhs") + ";" + required(xsts, "Token"));
        return post("https://api.minecraftservices.com/authentication/login_with_xbox", body);
    }

    private Account getProfile(String minecraftToken, String refreshToken, long expiresAt) {
        JsonObject profile = request(HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile"))
                .header("Authorization", "Bearer " + minecraftToken));
        String id = required(profile, "id").replaceFirst("^([\\da-fA-F]{8})([\\da-fA-F]{4})([\\da-fA-F]{4})([\\da-fA-F]{4})([\\da-fA-F]{12})$", "$1-$2-$3-$4-$5");
        return new Account(required(profile, "name"), minecraftToken, UUID.fromString(id), refreshToken, false, expiresAt);
    }

    private static String required(JsonObject json, String field) {
        if (!json.has(field) || json.get(field).isJsonNull() || json.get(field).getAsString().isBlank()) {
            throw new IllegalStateException("Missing " + field);
        }
        return json.get(field).getAsString();
    }

    private JsonObject post(String url, JsonObject body) {
        return request(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())));
    }

    private JsonObject request(HttpRequest.Builder builder) {
        if (result.isDone()) throw new IllegalStateException();
        try {
            var response = client.send(builder.header("Accept", "application/json").timeout(Duration.ofSeconds(20)).build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw new IllegalStateException(response.uri().getPath() + " HTTP " + response.statusCode());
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
        if (server != null) server.stop(0);
        client.shutdownNow();
    }
}
