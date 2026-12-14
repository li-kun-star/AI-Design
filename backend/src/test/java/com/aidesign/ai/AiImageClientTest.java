package com.aidesign.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class AiImageClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void openAiProtocolSendsImageAndDownloadsSignedUrlWithoutDoubleEncoding() throws Exception {
        byte[] samplePng = tinyPng(Color.BLUE);
        byte[] resultPng = tinyPng(Color.GREEN);
        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<JsonNode> capturedBody = new AtomicReference<>();
        AtomicReference<String> capturedQuery = new AtomicReference<>();

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        String expectedRawQuery = "Expires=1797059604&Signature=abc%2Fdef%3D";

        server.createContext("/compatible-mode/v1/images/generations", exchange -> {
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            capturedBody.set(objectMapper.readTree(exchange.getRequestBody().readAllBytes()));
            String respJson = objectMapper.writeValueAsString(java.util.Map.of(
                    "data", java.util.List.of(java.util.Map.of(
                            "url", "http://127.0.0.1:" + port + "/oss/out.png?" + expectedRawQuery
                    ))
            ));
            byte[] bytes = respJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });

        server.createContext("/oss/out.png", exchange -> {
            capturedQuery.set(exchange.getRequestURI().getRawQuery());
            exchange.getResponseHeaders().add("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, resultPng.length);
            exchange.getResponseBody().write(resultPng);
            exchange.close();
        });
        server.start();

        AiImageClient client = new AiImageClient(
                RestClient.builder(),
                objectMapper,
                "http://127.0.0.1:" + port + "/compatible-mode/v1",
                "sk-test-key",
                "qwen-image-3.0",
                "OPENAI",
                15000
        );

        byte[] output = client.applyStyleTransfer(samplePng, "png", "watercolor style");

        assertThat(capturedAuth.get()).isEqualTo("Bearer sk-test-key");
        assertThat(capturedBody.get().path("model").asText()).isEqualTo("qwen-image-3.0");
        assertThat(capturedBody.get().path("prompt").asText()).contains("watercolor style");
        assertThat(capturedBody.get().path("image").asText()).startsWith("data:image/png;base64,");
        assertThat(capturedQuery.get()).isEqualTo(expectedRawQuery);
        assertThat(output).isEqualTo(resultPng);
    }

    @Test
    void openAiProtocolSupportsBase64JsonResponse() throws Exception {
        byte[] samplePng = tinyPng(Color.RED);
        byte[] resultPng = tinyPng(Color.YELLOW);

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();

        server.createContext("/compatible-mode/v1/images/generations", exchange -> {
            String respJson = objectMapper.writeValueAsString(java.util.Map.of(
                    "data", java.util.List.of(java.util.Map.of(
                            "b64_json", Base64.getEncoder().encodeToString(resultPng)
                    ))
            ));
            byte[] bytes = respJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        AiImageClient client = new AiImageClient(
                RestClient.builder(),
                objectMapper,
                "http://127.0.0.1:" + port + "/compatible-mode/v1",
                "sk-test-key",
                "qwen-image-3.0",
                "OPENAI",
                15000
        );

        byte[] output = client.applyStyleTransfer(samplePng, "png", "cyberpunk");
        assertThat(output).isEqualTo(resultPng);
    }

    @Test
    void openAiProtocolSupportsTextToImageWithoutReferenceImage() throws Exception {
        byte[] resultPng = tinyPng(Color.MAGENTA);
        AtomicReference<JsonNode> capturedBody = new AtomicReference<>();

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();

        server.createContext("/compatible-mode/v1/images/generations", exchange -> {
            capturedBody.set(objectMapper.readTree(exchange.getRequestBody().readAllBytes()));
            String respJson = objectMapper.writeValueAsString(java.util.Map.of(
                    "data", java.util.List.of(java.util.Map.of(
                            "b64_json", Base64.getEncoder().encodeToString(resultPng)
                    ))
            ));
            byte[] bytes = respJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        AiImageClient client = new AiImageClient(
                RestClient.builder(),
                objectMapper,
                "http://127.0.0.1:" + port + "/compatible-mode/v1",
                "sk-test-key",
                "qwen-image-3.0",
                "OPENAI",
                15000
        );

        byte[] output = client.generateImage("neon night city poster", null, null, "9:16");
        assertThat(output).isEqualTo(resultPng);
        assertThat(capturedBody.get().has("image")).isFalse();
        assertThat(capturedBody.get().path("size").asText()).isEqualTo("768x1344");
        assertThat(capturedBody.get().path("prompt").asText()).isEqualTo("neon night city poster");
    }

    private byte[] tinyPng(Color color) throws IOException {
        BufferedImage img = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                img.setRGB(x, y, color.getRGB());
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
