package com.fuzis.railbooking.rating.service;

import com.fuzis.railbooking.rating.client.TicketServiceClient;
import com.fuzis.railbooking.rating.dto.TicketPriceBulkResponse;
import com.fuzis.railbooking.rating.dto.TicketData;
import com.fuzis.railbooking.rating.dto.TicketPriceRequest;
import com.fuzis.railbooking.rating.dto.TicketPriceResponse;
import com.fuzis.railbooking.rating.entity.CarriageRatePlan;
import com.fuzis.railbooking.rating.entity.Currency;
import com.fuzis.railbooking.rating.entity.RatePlan;
import com.fuzis.railbooking.rating.repository.CarriageRatePlanRepository;
import com.fuzis.railbooking.rating.repository.CurrencyRepository;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RatingService {
    private final TicketServiceClient tickets;
    private final CarriageRatePlanRepository carriagePlans;
    private final CurrencyRepository currencies;
    private final SerializableTransactionExecutor transactions;

    public RatingService(TicketServiceClient tickets, CarriageRatePlanRepository carriagePlans,
            CurrencyRepository currencies, SerializableTransactionExecutor transactions) {
        this.tickets = tickets;
        this.carriagePlans = carriagePlans;
        this.currencies = currencies;
        this.transactions = transactions;
    }

    public TicketPriceResponse calculate(TicketPriceRequest request) {
        TicketData ticket = findTickets(List.of(request.getTicketId())).getFirst();
        return transactions.execute(() -> calculateOne(ticket, request.getBenefitType(), defaultCurrency()));
    }

    public TicketPriceBulkResponse calculateBulk(List<TicketPriceRequest> requests) {
        List<UUID> ids = requests.stream().map(TicketPriceRequest::getTicketId).toList();
        List<TicketData> found = findTickets(ids);
        Map<UUID, TicketPriceRequest> requestById = new HashMap<>();
        requests.forEach(item -> requestById.put(item.getTicketId(), item));

        return transactions.execute(() -> {
            Currency currency = defaultCurrency();
            Map<Long, RatePlan> plansByCarriage = findPlans(found);
            List<TicketPriceResponse> results = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (TicketData ticket : found) {
                TicketPriceRequest request = requestById.get(ticket.getTicketId());
                TicketPriceResponse result = calculateOne(ticket, request.getBenefitType(),
                    currency, plansByCarriage);
                results.add(result);
                total = total.add(result.getFinalPrice());
            }
            return new TicketPriceBulkResponse(currency.getCode(), results,
                total.setScale(currency.getMinorUnits(), RoundingMode.HALF_UP));
        });
    }

    private List<TicketData> findTickets(List<UUID> ids) {
        if (ids.stream().distinct().count() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ticket identifiers must be unique");
        }
        List<TicketData> found = tickets.getTickets(ids);
        Map<UUID, TicketData> byId = new HashMap<>();
        found.forEach(ticket -> byId.put(ticket.getTicketId(), ticket));
        if (found.size() != ids.size() || !byId.keySet().equals(new HashSet<>(ids))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "One or more tickets were not found");
        }
        return ids.stream().map(byId::get).toList();
    }

    private Map<Long, RatePlan> findPlans(List<TicketData> tickets) {
        Set<Long> carriageIds = tickets.stream().map(TicketData::getCarriageId)
            .collect(java.util.stream.Collectors.toSet());
        Map<Long, RatePlan> result = new HashMap<>();
        for (CarriageRatePlan carriagePlan : carriagePlans.findAllByCarriageIdIn(carriageIds)) {
            result.put(carriagePlan.getCarriageId(), carriagePlan.getRatePlan());
        }
        for (Long carriageId : carriageIds) {
            if (!result.containsKey(carriageId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No rate plan assigned to carriage " + carriageId);
            }
        }
        return result;
    }

    private TicketPriceResponse calculateOne(TicketData ticket,
            String benefitType, Currency currency) {
        Map<Long, RatePlan> plans = findPlans(List.of(ticket));
        return calculateOne(ticket, benefitType, currency, plans);
    }

    private TicketPriceResponse calculateOne(TicketData ticket,
            String benefitType, Currency currency, Map<Long, RatePlan> plans) {
        RatePlan plan = plans.get(ticket.getCarriageId());
        if (plan == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "No rate plan assigned to carriage " + ticket.getCarriageId());
        }

        BigDecimal ticketCoefficient = plan.getTicketTypePricing()
            .getOrDefault(ticket.getTicketTypeCode(), BigDecimal.ONE);
        BigDecimal benefitCoefficient = benefitType == null || benefitType.isBlank()
            ? BigDecimal.ONE
            : plan.getBenefitTypePricing().getOrDefault(benefitType, BigDecimal.ONE);
        BigDecimal price = plan.getBasePrice().multiply(ticketCoefficient).multiply(benefitCoefficient)
            .setScale(currency.getMinorUnits(), RoundingMode.HALF_UP);

        return new TicketPriceResponse(ticket.getTicketId(), plan.getBasePrice(), ticketCoefficient,
            benefitCoefficient, price, currency.getCode(), plan.getRatePlanId(), plan.getVersionNumber());
    }

    private Currency defaultCurrency() {
        return currencies.findByIsDefaultTrue().orElseThrow(() ->
            new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Default currency is not configured"));
    }
}
