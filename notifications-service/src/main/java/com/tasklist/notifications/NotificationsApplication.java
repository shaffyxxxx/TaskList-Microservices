
package com.tasklist.notifications;

import com.sun.net.httpserver.HttpServer;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;

public class NotificationsApplication {

    private static final ObjectMapper mapper = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(
                System.getenv().getOrDefault("SERVER_PORT", "8083")
        );

        HttpServer server = HttpServer.create(
                new InetSocketAddress(port), 0
        );

        server.createContext("/notifications", exchange -> {
            try {
                String method = exchange.getRequestMethod();

                if (method.equals("GET")) {
                    send(exchange, 200, Map.of(
                            "service", "notifications-service",
                            "status", "running"
                    ));
                    return;
                }

                if (method.equals("POST")) {
                    Map<String, Object> body = mapper.readValue(
                            exchange.getRequestBody(),
                            Map.class
                    );

                    String message = String.valueOf(
                            body.getOrDefault("message", "New notification")
                    );

                    System.out.println(
                            "[" + LocalDateTime.now() + "] NOTIFICATION: " + message
                    );

                    send(exchange, 201, Map.of(
                            "message", "Notification received",
                            "notification", message
                    ));
                    return;
                }

                send(exchange, 405, Map.of("error", "Method not allowed"));

                       } catch (Exception e) {
                try {
                    send(exchange, 500, Map.of("error", String.valueOf(e.getMessage())));
                } catch (Exception responseError) {
                    System.err.println("Failed to send error response: " + responseError.getMessage());
                }
            }
        });

        server.start();

        System.out.println(
                "Notifications service started on port " + port
        );
    }

    private static void send(
            com.sun.net.httpserver.HttpExchange exchange,
            int status,
            Object data
    ) throws Exception {

        byte[] response = mapper.writeValueAsBytes(data);

        exchange.getResponseHeaders().set(
                "Content-Type", "application/json; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }
}
