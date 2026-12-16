package com.fuzis.railbooking.templator.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TicketPdfGenerator {
    private final String fontPath;

    public TicketPdfGenerator(@Value("${templator.pdf.font-path:/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf}") String fontPath) {
        this.fontPath = fontPath;
    }

    public byte[] generate(JsonNode payload) {
        JsonNode tickets = payload.path("ticketSnapshots");
        JsonNode passengerSnapshots = payload.path("passengerSnapshots");
        if (!tickets.isArray() || tickets.isEmpty() || tickets.size() > 100 || !passengerSnapshots.isArray()) {
            throw new IllegalArgumentException("Ticket and passenger snapshots are required");
        }
        Map<Long, JsonNode> passengers = new HashMap<>();
        for (JsonNode row : passengerSnapshots) {
            long passengerId = row.path("passengerId").asLong(-1);
            if (passengerId > 0 && row.path("passenger").isObject()) passengers.put(passengerId, row);
        }
        for (JsonNode ticket : tickets) {
            long passengerId = ticket.path("passengerId").asLong(-1);
            if (!passengers.containsKey(passengerId)) throw new IllegalArgumentException("Ticket passenger snapshot is missing");
        }

        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDFont regular = PDType0Font.load(document, Path.of(fontPath).toFile());
            PDFont bold = PDType0Font.load(document, Path.of(fontPath).toFile());
            for (int index = 0; index < tickets.size(); index++) {
                JsonNode row = tickets.get(index);
                JsonNode ticket = row.path("ticket");
                JsonNode passengerRow = passengers.get(row.path("passengerId").asLong());
                JsonNode passenger = passengerRow.path("passenger");
                JsonNode documentData = passengerRow.path("document").path("documentData");
                JsonNode schedule = ticket.path("schedule");
                JsonNode trip = schedule.path("trip");
                JsonNode origin = schedule.path("origin");
                JsonNode destination = schedule.path("destination");
                JsonNode pricing = row.path("pricing");

                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    float y = 785;
                    y = write(content, bold, 19, 48, y, "ЖЕЛЕЗНОДОРОЖНЫЙ БИЛЕТ");
                    y -= 10;
                    y = write(content, regular, 10, 48, y, "Заказ: " + payload.path("orderId").asText());
                    y = write(content, regular, 10, 48, y, "Билет " + (index + 1) + " из " + tickets.size());
                    y -= 18;
                    y = write(content, bold, 13, 48, y, "Пассажир");
                    y = write(content, regular, 11, 48, y, fullName(passenger));
                    y = write(content, regular, 10, 48, y, "Дата рождения: " + text(passenger, "dateOfBirth", "—"));
                    String documentLabel = text(passengerRow.path("document"), "documentTypeCode", "Документ") + ": "
                        + text(documentData, "series", "") + " " + text(documentData, "number", "");
                    y = write(content, regular, 10, 48, y, documentLabel.trim());
                    y -= 18;
                    y = write(content, bold, 13, 48, y, "Маршрут и поездка");
                    y = write(content, regular, 11, 48, y, text(origin, "city", "") + " — " + text(destination, "city", ""));
                    y = write(content, regular, 10, 48, y, "Станции: " + text(origin, "name", "—") + " — " + text(destination, "name", "—"));
                    y = write(content, regular, 10, 48, y, "Отправление: " + text(trip, "departure", "—"));
                    y = write(content, regular, 10, 48, y, "Прибытие: " + text(trip, "arrival", "—"));
                    y = write(content, regular, 10, 48, y, "Рейс: " + text(ticket, "tripId", "—") + "   Маршрут: " + text(schedule.path("route"), "name", "—"));
                    y -= 18;
                    y = write(content, bold, 13, 48, y, "Место и стоимость");
                    y = write(content, regular, 11, 48, y, "Вагон: " + text(ticket, "carriageId", "—") + "   Место: " + text(ticket, "carriageSeatId", "—"));
                    y = write(content, regular, 11, 48, y, "Тип билета: " + text(ticket, "ticketTypeName", "—"));
                    y = write(content, bold, 13, 48, y, "Стоимость: " + text(pricing, "finalPrice", "—") + " " + text(pricing, "currency", ""));
                    y -= 30;
                    write(content, regular, 8, 48, y, "Сохраните билет и предъявите его вместе с документом пассажира при посадке.");
                }
            }
            document.save(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not generate ticket PDF", exception);
        }
    }

    private float write(PDPageContentStream content, PDFont font, int size, float x, float y, String value) throws IOException {
        List<String> lines = wrap(value == null ? "" : value, font, size, 500);
        content.beginText();
        content.setFont(font, size);
        content.newLineAtOffset(x, y);
        for (String line : lines) {
            content.showText(line);
            content.newLineAtOffset(0, -size - 5);
        }
        content.endText();
        return y - lines.size() * (size + 5);
    }

    private List<String> wrap(String text, PDFont font, int size, float maxWidth) throws IOException {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && font.getStringWidth(candidate) / 1000 * size > maxWidth) {
                lines.add(line.toString());
                line.setLength(0);
                line.append(word);
            } else {
                if (!line.isEmpty()) line.append(' ');
                line.append(word);
            }
        }
        if (!line.isEmpty()) lines.add(line.toString());
        if (lines.isEmpty()) lines.add("");
        return lines;
    }

    private String fullName(JsonNode passenger) {
        return String.join(" ", List.of(text(passenger, "lastName", ""), text(passenger, "firstName", ""),
            text(passenger, "patronymic", "")).stream().filter(value -> !value.isBlank()).toList());
    }

    private String text(JsonNode node, String field, String fallback) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() || value.asText().isBlank() ? fallback : value.asText();
    }
}
