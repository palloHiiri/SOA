package com.fuzis.railbooking.tickets.soap;

import com.fuzis.railbooking.tickets.dto.TicketPricingDataResponse;
import com.fuzis.railbooking.tickets.dto.TicketResponse;
import com.fuzis.railbooking.tickets.dto.TicketTypeResponse;
import com.fuzis.railbooking.tickets.service.TicketService;
import com.fuzis.railbooking.tickets.service.TicketTypeService;
import com.fuzis.railbooking.tickets.service.TripInventoryService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.Source;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMResult;
import javax.xml.transform.dom.DOMSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;
import org.springframework.web.server.ResponseStatusException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

@Endpoint
@Component
public class TicketsSoapEndpoint {
    private static final String NAMESPACE = "urn:railbooking:tickets:v1";
    private final TicketService tickets;
    private final TicketTypeService ticketTypes;
    private final TripInventoryService inventory;

    public TicketsSoapEndpoint(TicketService tickets, TicketTypeService ticketTypes, TripInventoryService inventory) {
        this.tickets = tickets;
        this.ticketTypes = ticketTypes;
        this.inventory = inventory;
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "getTicketTypesRequest")
    @ResponsePayload
    public Source getTicketTypes(@RequestPayload Source request) throws Exception {
        Document response = response("getTicketTypesResponse");
        Element list = add(response.getDocumentElement(), "ticketTypes");
        for (TicketTypeResponse type : ticketTypes.getAll()) {
            Element item = add(list, "ticketType");
            value(item, "ticketTypeId", type.getTicketTypeId());
            value(item, "code", type.getCode());
            value(item, "name", type.getName());
        }
        return new DOMSource(response);
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "getTicketByIdRequest")
    @ResponsePayload
    @PreAuthorize("hasAuthority('ROLE_rb:ticketsSrv:baseUse')")
    public Source getTicketById(@RequestPayload Source request) throws Exception {
        Element root = parse(request).getDocumentElement();
        TicketResponse ticket = tickets.getById(uuid(text(root, "ticketId")));
        Document response = response("getTicketByIdResponse");
        writeTicket(add(response.getDocumentElement(), "ticket"), ticket);
        return new DOMSource(response);
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "getTicketsByTripAndCarriageRequest")
    @ResponsePayload
    @PreAuthorize("hasAuthority('ROLE_rb:ticketsSrv:baseUse')")
    public Source getTicketsByTripAndCarriage(@RequestPayload Source request) throws Exception {
        Element root = parse(request).getDocumentElement();
        long tripId = positiveLong(root, "tripId");
        long carriageId = positiveLong(root, "carriageId");
        String seat = optionalText(root, "carriageSeatId");
        List<TicketResponse> result = seat == null
            ? tickets.getByTripAndCarriage(tripId, carriageId)
            : List.of(tickets.getByTripCarriageAndSeat(tripId, carriageId, positiveInt(seat)));
        Document response = response("getTicketsByTripAndCarriageResponse");
        Element list = add(response.getDocumentElement(), "tickets");
        result.forEach(ticket -> writeTicket(add(list, "ticket"), ticket));
        return new DOMSource(response);
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "getTicketsBulkRequest")
    @ResponsePayload
    @PreAuthorize("hasAuthority('ROLE_rb:ticketsSrv:baseUse')")
    public Source getTicketsBulk(@RequestPayload Source request) throws Exception {
        List<UUID> ids = uuidList(parse(request).getDocumentElement(), 100);
        if (ids.isEmpty() || ids.size() > 100 || ids.stream().distinct().count() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ticketIds must contain 1..100 unique values");
        }
        Document response = response("getTicketsBulkResponse");
        Element list = add(response.getDocumentElement(), "tickets");
        for (TicketPricingDataResponse ticket : tickets.getPricingData(ids)) {
            Element item = add(list, "ticket");
            value(item, "ticketId", ticket.getTicketId());
            value(item, "carriageId", ticket.getCarriageId());
            value(item, "ticketTypeCode", ticket.getTicketTypeCode());
            value(item, "tripId", ticket.getTripId());
            value(item, "carriageSeatId", ticket.getCarriageSeatId());
            value(item, "ticketTypeName", ticket.getTicketTypeName());
        }
        return new DOMSource(response);
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "batchCheckTicketsRequest")
    @ResponsePayload
    @PreAuthorize("hasAuthority('ROLE_rb:ticketsSrv:baseUse')")
    public Source batchCheckTickets(@RequestPayload Source request) throws Exception {
        List<UUID> ids = uuidList(parse(request).getDocumentElement(), 200);
        if (ids.isEmpty() || ids.size() > 200 || ids.stream().distinct().count() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ticketIds must contain 1..200 unique values");
        }
        Document response = response("batchCheckTicketsResponse");
        Element list = add(response.getDocumentElement(), "existingTicketIds");
        tickets.findExistingIds(ids).forEach(id -> value(list, "ticketId", id));
        return new DOMSource(response);
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "searchTripsRequest")
    @ResponsePayload
    @PreAuthorize("hasAuthority('ROLE_rb:ticketsSrv:baseUse')")
    public Source searchTrips(@RequestPayload Source request) throws Exception {
        Element root = parse(request).getDocumentElement();
        var result = inventory.search(positiveLong(root, "originId"), positiveLong(root, "destinationId"),
            date(text(root, "date")), token());
        Document response = response("searchTripsResponse");
        Element list = add(response.getDocumentElement(), "trips");
        for (var item : result) {
            Element trip = add(list, "tripResult");
            var data = item.getTrip();
            Element schedule = add(trip, "trip");
            value(schedule, "status", data.getStatus());
            value(schedule, "id", data.getId());
            value(schedule, "routeId", data.getRouteId());
            value(schedule, "trainId", data.getTrainId());
            value(schedule, "departure", data.getDeparture());
            value(schedule, "arrival", data.getArrival());
            Element ticketList = add(trip, "tickets");
            item.getTickets().forEach(ticket -> writeTicket(add(ticketList, "ticket"), ticket));
        }
        return new DOMSource(response);
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "publishTripTicketsRequest")
    @ResponsePayload
    @PreAuthorize("hasAuthority('ROLE_rb:ticketsSrv:admin')")
    public Source publishTripTickets(@RequestPayload Source request) throws Exception {
        long tripId = positiveLong(parse(request).getDocumentElement(), "tripId");
        List<TicketResponse> result = inventory.publish(tripId, token());
        Document response = response("publishTripTicketsResponse");
        Element list = add(response.getDocumentElement(), "tickets");
        result.forEach(ticket -> writeTicket(add(list, "ticket"), ticket));
        return new DOMSource(response);
    }

    private static String token() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bearer token is required");
        }
        return jwt.getToken().getTokenValue();
    }

    private static List<UUID> uuidList(Element root, int maxSize) {
        Element ids = first(root, "ticketIds");
        if (ids == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ticketIds is required");
        var nodes = ids.getElementsByTagNameNS(NAMESPACE, "ticketId");
        if (nodes.getLength() == 0 || nodes.getLength() > maxSize) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ticketIds must contain between 1 and " + maxSize + " items");
        }
        java.util.ArrayList<UUID> result = new java.util.ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) result.add(uuid(nodes.item(i).getTextContent().trim()));
        return result;
    }

    private static void writeTicket(Element element, TicketResponse ticket) {
        value(element, "ticketId", ticket.getTicketId());
        value(element, "tripId", ticket.getTripId());
        value(element, "carriageId", ticket.getCarriageId());
        value(element, "carriageSeatId", ticket.getCarriageSeatId());
        Element type = add(element, "ticketType");
        value(type, "ticketTypeId", ticket.getTicketType().getTicketTypeId());
        value(type, "code", ticket.getTicketType().getCode());
        value(type, "name", ticket.getTicketType().getName());
        value(element, "createdAt", ticket.getCreatedAt());
    }

    private static Document response(String name) throws Exception {
        Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
        Element root = document.createElementNS(NAMESPACE, "tns:" + name);
        root.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:tns", NAMESPACE);
        document.appendChild(root);
        return document;
    }

    private static Document parse(Source source) throws Exception {
        DOMResult result = new DOMResult();
        TransformerFactory.newInstance().newTransformer().transform(source, result);
        if (result.getNode() instanceof Document document) return document;
        Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
        document.appendChild(document.importNode(result.getNode(), true));
        return document;
    }

    private static Element add(Element parent, String name) {
        Document document = parent.getOwnerDocument();
        Element child = document.createElementNS(NAMESPACE, "tns:" + name);
        parent.appendChild(child);
        return child;
    }

    private static void value(Element parent, String name, Object value) {
        if (value != null) add(parent, name).setTextContent(value.toString());
    }

    private static Element first(Element parent, String name) {
        var nodes = parent.getElementsByTagNameNS(NAMESPACE, name);
        return nodes.getLength() == 0 ? null : (Element) nodes.item(0);
    }

    private static String text(Element parent, String name) {
        Element element = first(parent, name);
        if (element == null || element.getTextContent().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing " + name);
        }
        return element.getTextContent().trim();
    }

    private static String optionalText(Element parent, String name) {
        Element element = first(parent, name);
        return element == null || element.getTextContent().isBlank() ? null : element.getTextContent().trim();
    }

    private static long positiveLong(Element parent, String name) {
        try {
            long value = Long.parseLong(text(parent, name));
            if (value <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, name + " must be positive");
            return value;
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, name + " must be a number");
        }
    }

    private static int positiveInt(String value) {
        try {
            int result = Integer.parseInt(value);
            if (result <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "carriageSeatId must be positive");
            return result;
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "carriageSeatId must be a number");
        }
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ticketId must be a UUID");
        }
    }

    private static LocalDate date(String value) {
        try {
            return LocalDate.parse(value);
        } catch (java.time.format.DateTimeParseException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "date must use yyyy-MM-dd format");
        }
    }
}
