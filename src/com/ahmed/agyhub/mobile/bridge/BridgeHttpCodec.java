package com.ahmed.agyhub.mobile.bridge;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;

public final class BridgeHttpCodec {

    private BridgeHttpCodec() {
    }

    public static String readAsciiLine(BufferedInputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(128);
        int prev = -1;
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (prev == '\r') bos.write(prev);
            if (b != '\r') bos.write(b);
            prev = b;
            if (bos.size() > 16384) break;
        }
        if (b == -1 && bos.size() == 0) return null;
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    public static byte[] readFixed(BufferedInputStream in, int length) throws IOException {
        byte[] out = new byte[length];
        int off = 0;
        while (off < length) {
            int n = in.read(out, off, length - off);
            if (n < 0) break;
            off += n;
        }
        if (off == length) return out;
        byte[] trimmed = new byte[off];
        System.arraycopy(out, 0, trimmed, 0, off);
        return trimmed;
    }

    public static void sendJson(OutputStream out, int code, String json) throws IOException {
        String status = code == 200 ? "OK" : (code == 401 ? "Unauthorized"
                : (code == 403 ? "Forbidden" : (code == 404 ? "Not Found"
                : (code == 405 ? "Method Not Allowed" : "Bad Request"))));
        sendRaw(out, code, status, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    public static void sendRaw(OutputStream out, int code, String status, String contentType, byte[] body)
            throws IOException {
        String header = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Connection: close\r\n\r\n";
        out.write(header.getBytes(StandardCharsets.US_ASCII));
        if (body.length > 0) out.write(body);
        out.flush();
    }

    public static String generateToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : bytes) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
        return sb.toString();
    }
}
