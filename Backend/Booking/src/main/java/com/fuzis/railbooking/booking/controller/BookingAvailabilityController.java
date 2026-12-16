package com.fuzis.railbooking.booking.controller;

import com.fuzis.railbooking.booking.dto.AvailabilityItem;
import com.fuzis.railbooking.booking.dto.AvailabilityRequest;
import com.fuzis.railbooking.booking.dto.BatchAvailabilityRequest;
import com.fuzis.railbooking.booking.dto.BatchAvailabilityResponse;
import com.fuzis.railbooking.booking.dto.ReferenceResponse;
import com.fuzis.railbooking.booking.service.BookingAvailabilityService;
import com.fuzis.railbooking.booking.service.ReferenceService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Бронирование", description = "Проверка доступности билетов и справочники бронирования.")
@RestController
@RequestMapping("/api/v1/bookings")
public class BookingAvailabilityController {
    private final BookingAvailabilityService availability;
    private final ReferenceService references;

    public BookingAvailabilityController(BookingAvailabilityService availability, ReferenceService references) {
        this.availability = availability;
        this.references = references;
    }

    @GetMapping("/states")
    public List<ReferenceResponse> states() { return references.states(); }

    @GetMapping("/change-reasons")
    public List<ReferenceResponse> reasons() { return references.reasons(); }

    @PostMapping("/availability-checks")
    public AvailabilityItem check(@Valid @RequestBody AvailabilityRequest request) {
        return availability.check(List.of(request.getTicketId())).getFirst();
    }

    @PostMapping("/availability-checks/batch")
    public BatchAvailabilityResponse checkBatch(@Valid @RequestBody BatchAvailabilityRequest request) {
        return new BatchAvailabilityResponse(availability.check(request.getTicketIds()));
    }

    @GetMapping("/availability-checks")
    public BatchAvailabilityResponse checkCarriage(@RequestParam Long tripId, @RequestParam Long carriageId) {
        return new BatchAvailabilityResponse(availability.checkTripAndCarriage(tripId, carriageId));
    }
}
