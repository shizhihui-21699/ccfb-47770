package com.ccfb.press.web;

import com.ccfb.press.engine.LayoutInputException;
import com.ccfb.press.engine.LayoutService;
import com.ccfb.press.io.EditionCodec;
import com.ccfb.press.io.Json;
import com.ccfb.press.model.Edition;
import com.ccfb.press.model.LayoutPlan;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * 基于 JDK 内置 {@link HttpServer} 的极简 REST 服务(零依赖、可离线运行):
 * <ul>
 *   <li>{@code GET /health} → {@code {"status":"ok"}};</li>
 *   <li>{@code POST /v1/layout} → 请求体为版面需求 JSON(同 samples/sample-edition.json),
 *       返回方案 JSON;输入非法返回 400,求解失败返回 422。</li>
 * </ul>
 * 绑定 loopback,仅供夜班编辑部内网/本机集成;生产化时可把 {@link LayoutService}
 * 包进 Spring Boot/网关,领域逻辑无需改动。
 */
public final class LayoutHttpServer {

    private LayoutHttpServer() {
    }

    public static HttpServer start(int port, LayoutService service) throws IOException {
        HttpServer server = HttpServer.create(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        server.createContext("/health", new HealthHandler());
        server.createContext("/v1/layout", new LayoutHandler(service));
        server.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "press-http");
            t.setDaemon(true);
            return t;
        }));
        server.start();
        return server;
    }

    private static final class HealthHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "ok");
            body.put("service", "newspaper-layout");
            sendJson(exchange, 200, Json.pretty(body));
        }
    }

    private static final class LayoutHandler implements HttpHandler {
        private final LayoutService service;

        LayoutHandler(LayoutService service) {
            this.service = service;
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            try {
                if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                    sendJson(exchange, 405, errorBody("仅支持 POST"));
                    return;
                }
                String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                Edition edition;
                try {
                    edition = EditionCodec.fromJson(request);
                } catch (RuntimeException e) {
                    sendJson(exchange, 400, errorBody("JSON 解析失败: " + e.getMessage()));
                    return;
                }
                try {
                    LayoutPlan plan = service.plan(edition);
                    sendJson(exchange, 200, EditionCodec.writePlan(plan));
                } catch (LayoutInputException e) {
                    sendJson(exchange, 422, errorBody(e.getMessage()));
                } catch (RuntimeException e) {
                    sendJson(exchange, 500, errorBody("服务内部错误: " + e.getMessage()));
                }
            } finally {
                exchange.close();
            }
        }

        private static String errorBody(String message) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("error", message);
            return Json.pretty(m);
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
