
package com.tasklist.users;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

public class UsersApplication {

    private static final ObjectMapper mapper = new ObjectMapper();

    private static final String DB_URL =
            System.getenv().getOrDefault(
                    "DB_URL",
                    "jdbc:postgresql://localhost:5432/tasklist"
            );

    private static final String DB_USER =
            System.getenv().getOrDefault("DB_USER", "tasklist");

    private static final String DB_PASSWORD =
            System.getenv().getOrDefault("DB_PASSWORD", "tasklist123");

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(
                System.getenv().getOrDefault("SERVER_PORT", "8081")
        );

        HttpServer server = HttpServer.create(
                new InetSocketAddress(port), 0
        );

        server.createContext("/users", UsersApplication::handleUsers);

        server.start();

        System.out.println("Users service started on port " + port);
    }

    private static void handleUsers(HttpExchange exchange) throws java.io.IOException {
        try {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();

            if (path.equals("/users") || path.equals("/users/")) {
                if (method.equals("GET")) {
                    getAllUsers(exchange);
                    return;
                }

                if (method.equals("POST")) {
                    createUser(exchange);
                    return;
                }

                send(exchange, 405, Map.of("error", "Method not allowed"));
                return;
            }

            String idText = path.substring("/users/".length());

            if (idText.isBlank() || idText.contains("/")) {
                send(exchange, 404, Map.of("error", "User not found"));
                return;
            }

            long id;

            try {
                id = Long.parseLong(idText);
            } catch (NumberFormatException e) {
                send(exchange, 400, Map.of("error", "Invalid user ID"));
                return;
            }

            if (method.equals("GET")) {
                getUser(exchange, id);
            } else if (method.equals("DELETE")) {
                deleteUser(exchange, id);
            } else {
                send(exchange, 405, Map.of("error", "Method not allowed"));
            }

        } catch (Exception e) {
            send(exchange, 500, Map.of("error", e.getMessage()));
        }
    }

    private static Connection connection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
    }

    private static void getAllUsers(HttpExchange exchange) throws Exception {
        List<Map<String, Object>> users = new ArrayList<>();

        String sql = "SELECT id, name, email, created_at FROM users ORDER BY id";

        try (Connection connection = connection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            while (result.next()) {
                users.add(userFromResult(result));
            }
        }

        send(exchange, 200, users);
    }

    private static void createUser(HttpExchange exchange) throws Exception {
        Map<String, Object> body = mapper.readValue(
                exchange.getRequestBody(), Map.class
        );

        String name = String.valueOf(body.getOrDefault("name", "")).trim();
        String email = String.valueOf(body.getOrDefault("email", "")).trim();

        if (name.isBlank() || email.isBlank()) {
            send(exchange, 400, Map.of(
                    "error", "Fields 'name' and 'email' are required"
            ));
            return;
        }

        String sql = """
                INSERT INTO users (name, email)
                VALUES (?, ?)
                RETURNING id, name, email, created_at
                """;

        try (Connection connection = connection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, name);
            statement.setString(2, email);

            try (ResultSet result = statement.executeQuery()) {
                result.next();
                send(exchange, 201, userFromResult(result));
            }

        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) {
                send(exchange, 409, Map.of("error", "Email already exists"));
            } else {
                throw e;
            }
        }
    }

    private static void getUser(HttpExchange exchange, long id) throws Exception {
        String sql = """
                SELECT id, name, email, created_at
                FROM users
                WHERE id = ?
                """;

        try (Connection connection = connection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, id);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    send(exchange, 404, Map.of("error", "User not found"));
                    return;
                }

                send(exchange, 200, userFromResult(result));
            }
        }
    }

    private static void deleteUser(HttpExchange exchange, long id) throws Exception {
        String sql = "DELETE FROM users WHERE id = ?";

        try (Connection connection = connection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, id);

            int deleted = statement.executeUpdate();

            if (deleted == 0) {
                send(exchange, 404, Map.of("error", "User not found"));
            } else {
                send(exchange, 200, Map.of("message", "User deleted"));
            }
        }
    }

    private static Map<String, Object> userFromResult(ResultSet result)
            throws SQLException {

        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", result.getLong("id"));
        user.put("name", result.getString("name"));
        user.put("email", result.getString("email"));
        user.put("createdAt", result.getTimestamp("created_at").toString());

        return user;
    }

    private static void send(
            HttpExchange exchange,
            int status,
            Object data
    ) throws java.io.IOException {

        byte[] response = mapper.writeValueAsBytes(data);

        exchange.getResponseHeaders().set(
                "Content-Type", "application/json; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }
}
