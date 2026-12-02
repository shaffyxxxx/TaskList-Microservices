
package com.tasklist.gateway;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

public class GatewayApplication {

    private static final HttpClient client = HttpClient.newHttpClient();

    private static final Map<String, String> ROUTES = Map.of(
            "/users", System.getenv().getOrDefault(
                    "USERS_SERVICE_URL", "http://localhost:8081"
            ),
            "/tasks", System.getenv().getOrDefault(
                    "TASKS_SERVICE_URL", "http://localhost:8082"
            ),
            "/notifications", System.getenv().getOrDefault(
                    "NOTIFICATIONS_SERVICE_URL", "http://localhost:8083"
            )
    );

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(
                System.getenv().getOrDefault("SERVER_PORT", "8080")
        );

        HttpServer server = HttpServer.create(
                new InetSocketAddress(port), 0
        );

        server.createContext("/", GatewayApplication::handleRequest);

        server.start();

        System.out.println("API Gateway started on port " + port);
    }

    private static void handleRequest(HttpExchange exchange)
            throws IOException {

        try {
            String path = exchange.getRequestURI().getRawPath();
            String query = exchange.getRequestURI().getRawQuery();

            String targetService = null;

            for (Map.Entry<String, String> route : ROUTES.entrySet()) {
                if (path.equals(route.getKey())
                        || path.startsWith(route.getKey() + "/")) {
                    targetService = route.getValue();
                    break;
                }
            }

            if (targetService == null) {
                send(exchange, 404, "{\"error\":\"Route not found\"}");
                return;
            }

            String targetUrl = targetService + path;

            if (query != null && !query.isBlank()) {
                targetUrl += "?" + query;
            }

            String method = exchange.getRequestMethod();
            byte[] requestBody = exchange.getRequestBody().readAllBytes();

            HttpRequest.BodyPublisher publisher;

            if (method.equalsIgnoreCase("GET")
                    || method.equalsIgnoreCase("HEAD")) {
                publisher = HttpRequest.BodyPublishers.noBody();
            } else {
                publisher = HttpRequest.BodyPublishers.ofByteArray(requestBody);
            }

            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(targetUrl))
                    .method(method, publisher);

            String contentType = exchange.getRequestHeaders()
                    .getFirst("Content-Type");

            if (contentType != null) {
                requestBuilder.header("Content-Type", contentType);
            }

            HttpResponse<byte[]> response = client.send(
                    requestBuilder.build(),
                    HttpResponse.BodyHandlers.ofByteArray()
            );

            String responseType = response.headers()
                    .firstValue("Content-Type")
                    .orElse("application/json; charset=UTF-8");

            exchange.getResponseHeaders().set("Content-Type", responseType);

            byte[] responseBody = response.body();

            exchange.sendResponseHeaders(
                    response.statusCode(),
                    responseBody.length
            );

            exchange.getResponseBody().write(responseBody);
            exchange.close();

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            send(exchange, 500, "{\"error\":\"Request interrupted\"}");

        } catch (Exception e) {
            send(exchange, 502,
                    "{\"error\":\"Gateway error: " + escapeJson(e.getMessage()) + "\"}");
        }
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "Unknown error";
        }

        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"");
    }

    private static void send(
            HttpExchange exchange,
            int status,
            String message
    ) throws IOException {

        byte[] response = message.getBytes(java.nio.charset.StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type", "application/json; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }
}
