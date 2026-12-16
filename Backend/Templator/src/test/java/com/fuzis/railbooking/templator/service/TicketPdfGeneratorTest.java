package com.fuzis.railbooking.templator.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class TicketPdfGeneratorTest {
    private static final String FONT_PATH = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf";
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void generatesOneReadablePageForEachTicketFromOrderSnapshots() throws Exception {
        assertTrue(Files.isRegularFile(Path.of(FONT_PATH)), "DejaVu Sans font must be installed in the build image");
        TicketPdfGenerator generator = new TicketPdfGenerator(FONT_PATH);
        byte[] pdf = generator.generate(payload("""
            {
              "orderId": "7d9e84d2-9119-4c84-9cb2-5c9e1e46a101",
              "ticketSnapshots": [
                {
                  "passengerId": 41,
                  "ticket": {
                    "tripId": 501, "carriageId": 12, "carriageSeatId": 7, "ticketTypeName": "Эконом",
                    "schedule": {
                      "trip": {"departure": "2026-12-01T09:30:00+03:00", "arrival": "2026-12-01T15:45:00+03:00"},
                      "origin": {"city": "Москва", "name": "Москва-Пассажирская"},
                      "destination": {"city": "Казань", "name": "Казань-Пасс."},
                      "route": {"name": "Москва — Казань"}
                    }
                  },
                  "pricing": {"finalPrice": 4250.50, "currency": "RUB"}
                },
                {
                  "passengerId": 42,
                  "ticket": {
                    "tripId": 501, "carriageId": 12, "carriageSeatId": 8, "ticketTypeName": "Бизнес",
                    "schedule": {
                      "trip": {"departure": "2026-12-01T09:30:00+03:00", "arrival": "2026-12-01T15:45:00+03:00"},
                      "origin": {"city": "Москва", "name": "Москва-Пассажирская"},
                      "destination": {"city": "Казань", "name": "Казань-Пасс."},
                      "route": {"name": "Москва — Казань"}
                    }
                  },
                  "pricing": {"finalPrice": 9200.00, "currency": "RUB"}
                }
              ],
              "passengerSnapshots": [
                {"passengerId": 41, "passenger": {"firstName": "Иван", "lastName": "Иванов", "patronymic": "Иванович", "dateOfBirth": "1990-01-02"}, "document": {"documentTypeCode": "PASSPORT", "documentData": {"series": "1234", "number": "567890"}}},
                {"passengerId": 42, "passenger": {"firstName": "Мария", "lastName": "Петрова", "patronymic": "Сергеевна", "dateOfBirth": "1992-03-04"}, "document": {"documentTypeCode": "PASSPORT", "documentData": {"series": "4321", "number": "098765"}}}
              ]
            }
            """));

        try (PDDocument document = PDDocument.load(pdf)) {
            assertEquals(2, document.getNumberOfPages());
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Иванов Иван Иванович"));
            assertTrue(text.contains("Петрова Мария Сергеевна"));
            assertTrue(text.contains("Москва — Казань"));
            assertTrue(text.contains("1234 567890"));
            assertTrue(text.contains("4250.5 RUB"));
            assertTrue(text.contains("9200.0 RUB"));
            assertTrue(text.contains("Билет 1 из 2"));
            assertTrue(text.contains("Билет 2 из 2"));
        }
    }

    @Test
    void rejectsTicketWithoutPassengerSnapshot() throws Exception {
        TicketPdfGenerator generator = new TicketPdfGenerator(FONT_PATH);
        JsonNode payload = payload("""
            {"orderId": "7d9e84d2-9119-4c84-9cb2-5c9e1e46a101", "ticketSnapshots": [{"passengerId": 41, "ticket": {}, "pricing": {}}], "passengerSnapshots": []}
            """);
        assertThrows(IllegalArgumentException.class, () -> generator.generate(payload));
    }

    private JsonNode payload(String json) throws Exception {
        return mapper.readTree(json);
    }
}
