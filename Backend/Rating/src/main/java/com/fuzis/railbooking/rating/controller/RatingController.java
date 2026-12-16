package com.fuzis.railbooking.rating.controller;

import com.fuzis.railbooking.rating.dto.TicketPriceBulkRequest;
import com.fuzis.railbooking.rating.dto.TicketPriceBulkResponse;
import com.fuzis.railbooking.rating.dto.TicketPriceRequest;
import com.fuzis.railbooking.rating.dto.TicketPriceResponse;
import com.fuzis.railbooking.rating.service.RatingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Расчёт стоимости", description = "Синхронный расчёт стоимости одного или нескольких билетов.")
@RestController
@RequestMapping("/api/v1/rating")
public class RatingController {
    private final RatingService service;

    public RatingController(RatingService service) {
        this.service = service;
    }

    @PostMapping("/calculate")
    public TicketPriceResponse calculate(@Valid @RequestBody TicketPriceRequest request) {
        return service.calculate(request);
    }

    @PostMapping("/calculate/bulk")
    public TicketPriceBulkResponse calculateBulk(@Valid @RequestBody TicketPriceBulkRequest request) {
        return service.calculateBulk(request.getItems());
    }
}
