package com.qc.likestorm.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Service
public class LoginLocationService {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ObjectMapper mapper;

    public LoginLocationService(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public String locate(String ip) {
        try {
            InetAddress address = InetAddress.getByName(ip);
            if (address.isLoopbackAddress()) return "本机";
            if (address.isSiteLocalAddress() || address.isLinkLocalAddress()) return "内网";
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://ipwho.is/" + ip))
                    .timeout(Duration.ofSeconds(3)).GET().build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode result = mapper.readTree(response.body());
            if (response.statusCode() != 200 || !result.path("success").asBoolean()) return "未知";
            String location = String.join(" ", result.path("country").asText(""), result.path("region").asText(""), result.path("city").asText("")).trim();
            return location.isBlank() ? "未知" : location.substring(0, Math.min(location.length(), 128));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "未知";
        } catch (Exception e) {
            return "未知";
        }
    }
}
