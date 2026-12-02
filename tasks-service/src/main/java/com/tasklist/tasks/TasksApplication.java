
package com.tasklist.tasks;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.*;
import java.util.*;

public class TasksApplication {

    private static final ObjectMapper mapper = new ObjectMapper();
    private static final HttpClient httpClient = HttpClient.newHttpClient();

    private static final String DB_URL =
            System.getenv().getOrDefault(
                    "DB_URL",
                    "jdbc:postgresql://localhost:5432/tasklist"
            );

    private static final String DB_USER =
            System.getenv().getOrDefault("DB_USER", "tasklist");

    private static final String DB_PASSWORD =
            System.getenv().getOrDefault("DB_PASSWORD", "tasklist123");

    private static final String USERS_URL =
            System.getenv().getOrDefault(
                    "USERS_SERVICE_URL",
                    "http://localhost:8081"
            );

    private static final String NOTIFICATIONS_URL =
            System.getenv().getOrDefault(
                    "NOTIFICATIONS_SERVICE_URL",
                    "http://localhost:8083"
            );

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(
                System.getenv().getOrDefault("SERVER_PORT", "8082")
        );

        HttpServer server = HttpServer.create(
                new InetSocketAddress(port), 0
        );

        server.createContext("/tasks", TasksApplication::handleTasks);

        server.start();

        System.out.println("Tasks service started on port " + port);
    }

    private static Connection connection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
    }

    private static void handleTasks(HttpExchange exchange) throws java.io.IOException {
        try {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();

            if (path.equals("/tasks") || path.equals("/tasks/")) {
                if (method.equals("GET")) {
                    getAllTasks(exchange);
                    return;
                }

                if (method.equals("POST")) {
                    createTask(exchange);
                    return;
                }

                send(exchange, 405, Map.of("error", "Method not allowed"));
                return;
            }

            String idText = path.substring("/tasks/".length());

            if (idText.isBlank() || idText.contains("/")) {
                send(exchange, 404, Map.of("error", "Task not found"));
                return;
            }

            long id;

            try {
                id = Long.parseLong(idText);
            } catch (NumberFormatException e) {
                send(exchange, 400, Map.of("error", "Invalid task ID"));
                return;
            }

            switch (method) {
                case "GET" -> getTask(exchange, id);
                case "PUT" -> updateTask(exchange, id);
                case "DELETE" -> deleteTask(exchange, id);
                default -> send(exchange, 405, Map.of("error", "Method not allowed"));
            }

        } catch (Exception e) {
            send(exchange, 500, Map.of("error", e.getMessage()));
        }
    }

    private static void getAllTasks(HttpExchange exchange) throws Exception {
        List<Map<String, Object>> tasks = new ArrayList<>();

        String sql = """
                SELECT id, user_id, title, description, completed, created_at
                FROM tasks
                ORDER BY id
                """;

        try (Connection connection = connection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            while (result.next()) {
                tasks.add(taskFromResult(result));
            }
        }

        send(exchange, 200, tasks);
    }

    private static void createTask(HttpExchange exchange) throws Exception {
        Map<String, Object> body = mapper.readValue(
                exchange.getRequestBody(), Map.class
        );

        String title = String.valueOf(
                body.getOrDefault("title", "")
        ).trim();

        String description = String.valueOf(
                body.getOrDefault("description", "")
        );

        Object userIdValue = body.get("userId");

        if (title.isBlank() || userIdValue == null) {
            send(exchange, 400, Map.of(
                    "error", "Fields 'title' and 'userId' are required"
            ));
            return;
        }

        long userId;

        try {
            userId = Long.parseLong(userIdValue.toString());
        } catch (NumberFormatException e) {
            send(exchange, 400, Map.of("error", "Invalid userId"));
            return;
        }

        if (!userExists(userId)) {
            send(exchange, 404, Map.of("error", "User does not exist"));
            return;
        }

        String sql = """
                INSERT INTO tasks (user_id, title, description)
                VALUES (?, ?, ?)
                RETURNING id, user_id, title, description, completed, created_at
                """;

        try (Connection connection = connection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, userId);
            statement.setString(2, title);
            statement.setString(3, description);

            Map<String, Object> createdTask;

            try (ResultSet result = statement.executeQuery()) {
                result.next();
                createdTask = taskFromResult(result);
            }

            sendNotification("Created task: " + title);
            send(exchange, 201, createdTask);
        }
    }

    private static void getTask(HttpExchange exchange, long id) throws Exception {
        String sql = """
                SELECT id, user_id, title, description, completed, created_at
                FROM tasks
                WHERE id = ?
                """;

        try (Connection connection = connection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, id);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    send(exchange, 404, Map.of("error", "Task not found"));
                    return;
                }

                send(exchange, 200, taskFromResult(result));
            }
        }
    }

    private static void updateTask(HttpExchange exchange, long id) throws Exception {
        Map<String, Object> body = mapper.readValue(
                exchange.getRequestBody(), Map.class
        );

        String title = String.valueOf(
                body.getOrDefault("title", "")
        ).trim();

        String description = String.valueOf(
                body.getOrDefault("description", "")
        );

        boolean completed = Boolean.parseBoolean(
                String.valueOf(body.getOrDefault("completed", "false"))
        );

        if (title.isBlank()) {
            send(exchange, 400, Map.of("error", "Field 'title' is required"));
            return;
        }

        String sql = """
                UPDATE tasks
                SET title = ?, description = ?, completed = ?
                WHERE id = ?
                RETURNING id, user_id, title, description, completed, created_at
                """;

        try (Connection connection = connection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, title);
            statement.setString(2, description);
            statement.setBoolean(3, completed);
            statement.setLong(4, id);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    send(exchange, 404, Map.of("error", "Task not found"));
                    return;
                }

                sendNotification("Updated task: " + title);
                send(exchange, 200, taskFromResult(result));
            }
        }
    }

    private static void deleteTask(HttpExchange exchange, long id) throws Exception {
        String sql = "DELETE FROM tasks WHERE id = ?";

        try (Connection connection = connection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, id);

            int deleted = statement.executeUpdate();

            if (deleted == 0) {
                send(exchange, 404, Map.of("error", "Task not found"));
            } else {
                sendNotification("Deleted task with ID: " + id);
                send(exchange, 200, Map.of("message", "Task deleted"));
            }
        }
    }

    private static boolean userExists(long userId) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(USERS_URL + "/users/" + userId))
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(
                request, HttpResponse.BodyHandlers.ofString()
        );

        return response.statusCode() == 200;
    }

    private static void sendNotification(String message) {
        try {
            String json = mapper.writeValueAsString(
                    Map.of("message", message)
            );

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(NOTIFICATIONS_URL + "/notifications"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString()
            );

        } catch (Exception e) {
            System.err.println("Could not send notification: " + e.getMessage());
        }
    }

    private static Map<String, Object> taskFromResult(ResultSet result)
            throws SQLException {

        Map<String, Object> task = new LinkedHashMap<>();
        task.put("id", result.getLong("id"));
        task.put("userId", result.getLong("user_id"));
        task.put("title", result.getString("title"));
        task.put("description", result.getString("description"));
        task.put("completed", result.getBoolean("completed"));
        task.put("createdAt", result.getTimestamp("created_at").toString());

        return task;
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
