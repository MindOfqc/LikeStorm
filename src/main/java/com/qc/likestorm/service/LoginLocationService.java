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
import java.util.Locale;

@Service
public class LoginLocationService {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ObjectMapper mapper;

    public LoginLocationService(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public String locate(String ip) {
        try {
            String normalizedIp = normalizeIp(ip);
            if (normalizedIp == null || !normalizedIp.matches("[0-9a-fA-F:.]+")) return "未知";
            InetAddress address = InetAddress.getByName(normalizedIp);
            if (address.isLoopbackAddress()) return "本机";
            if (address.isAnyLocalAddress()) return "未知";
            if (address.isSiteLocalAddress() || address.isLinkLocalAddress()) return "内网";
            if (address.isMulticastAddress()) return "内网";
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://ipwho.is/" + normalizedIp))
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

    private String normalizeIp(String ip) {
        if (ip == null || ip.isBlank()) return null;
        String normalized = ip.trim();
        if (normalized.startsWith("[") && normalized.endsWith("]")) {
            normalized = normalized.substring(1, normalized.length() - 1);
        }
        int scope = normalized.indexOf('%');
        if (scope >= 0) normalized = normalized.substring(0, scope);
        if (normalized.toLowerCase(Locale.ROOT).startsWith("::ffff:")) normalized = normalized.substring(7);
        return normalized;
    }
}
