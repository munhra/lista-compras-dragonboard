package br.com.dragonboard.listacompras.server;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.Charset;
import java.security.SecureRandom;

final class DnsTxtResolver {
    private static final Charset ASCII = Charset.forName("US-ASCII");
    private static final String[] RESOLVERS = {"1.1.1.1", "8.8.8.8"};

    boolean contains(String hostname, String expected) {
        for (String resolver : RESOLVERS) {
            try {
                if (query(resolver, hostname, expected)) return true;
            } catch (IOException ignored) {
                // Tenta o próximo resolvedor público.
            }
        }
        return false;
    }

    private boolean query(String resolver, String hostname, String expected)
            throws IOException {
        int identifier = new SecureRandom().nextInt(0x10000);
        byte[] request = request(identifier, hostname);
        DatagramSocket socket = new DatagramSocket();
        try {
            socket.setSoTimeout(3500);
            DatagramPacket outgoing = new DatagramPacket(request, request.length,
                    InetAddress.getByName(resolver), 53);
            socket.send(outgoing);
            byte[] buffer = new byte[2048];
            DatagramPacket incoming = new DatagramPacket(buffer, buffer.length);
            socket.receive(incoming);
            return responseContains(buffer, incoming.getLength(), identifier, expected);
        } finally {
            socket.close();
        }
    }

    private byte[] request(int identifier, String hostname) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        writeShort(output, identifier);
        writeShort(output, 0x0100);
        writeShort(output, 1);
        writeShort(output, 0);
        writeShort(output, 0);
        writeShort(output, 0);
        for (String label : hostname.split("\\.")) {
            byte[] encoded = label.getBytes(ASCII);
            if (encoded.length == 0 || encoded.length > 63) {
                throw new IOException("Nome DNS inválido");
            }
            output.write(encoded.length);
            output.write(encoded);
        }
        output.write(0);
        writeShort(output, 16);
        writeShort(output, 1);
        return output.toByteArray();
    }

    boolean responseContains(byte[] data, int length, int identifier,
                             String expected) throws IOException {
        if (length < 12 || unsignedShort(data, 0) != identifier) return false;
        int questions = unsignedShort(data, 4);
        int answers = unsignedShort(data, 6);
        int offset = 12;
        for (int index = 0; index < questions; index++) {
            offset = skipName(data, length, offset) + 4;
            require(offset <= length);
        }
        for (int index = 0; index < answers; index++) {
            offset = skipName(data, length, offset);
            require(offset + 10 <= length);
            int type = unsignedShort(data, offset);
            int recordLength = unsignedShort(data, offset + 8);
            int content = offset + 10;
            require(content + recordLength <= length);
            if (type == 16 && txtValue(data, content, recordLength).equals(expected)) {
                return true;
            }
            offset = content + recordLength;
        }
        return false;
    }

    private String txtValue(byte[] data, int offset, int length) throws IOException {
        StringBuilder value = new StringBuilder();
        int end = offset + length;
        while (offset < end) {
            int partLength = data[offset++] & 0xff;
            require(offset + partLength <= end);
            value.append(new String(data, offset, partLength, ASCII));
            offset += partLength;
        }
        return value.toString();
    }

    private int skipName(byte[] data, int length, int offset) throws IOException {
        while (true) {
            require(offset < length);
            int labelLength = data[offset] & 0xff;
            if (labelLength == 0) return offset + 1;
            if ((labelLength & 0xc0) == 0xc0) {
                require(offset + 1 < length);
                return offset + 2;
            }
            require(labelLength <= 63 && offset + 1 + labelLength <= length);
            offset += 1 + labelLength;
        }
    }

    private int unsignedShort(byte[] data, int offset) {
        return ((data[offset] & 0xff) << 8) | (data[offset + 1] & 0xff);
    }

    private void writeShort(ByteArrayOutputStream output, int value) {
        output.write((value >>> 8) & 0xff);
        output.write(value & 0xff);
    }

    private void require(boolean condition) throws IOException {
        if (!condition) throw new IOException("Resposta DNS inválida");
    }
}
