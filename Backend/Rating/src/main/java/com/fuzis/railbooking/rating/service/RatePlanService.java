package com.fuzis.railbooking.rating.service;

import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.rating.dto.CarriageRatePlanResponse;
import com.fuzis.railbooking.rating.dto.CurrencyResponse;
import com.fuzis.railbooking.rating.dto.RatePlanRequest;
import com.fuzis.railbooking.rating.dto.RatePlanResponse;
import com.fuzis.railbooking.rating.dto.RatePlanVersionResponse;
import com.fuzis.railbooking.rating.entity.CarriageRatePlan;
import com.fuzis.railbooking.rating.entity.Currency;
import com.fuzis.railbooking.rating.entity.RatePlan;
import com.fuzis.railbooking.rating.entity.RatePlanVersion;
import com.fuzis.railbooking.rating.repository.CarriageRatePlanRepository;
import com.fuzis.railbooking.rating.repository.CurrencyRepository;
import com.fuzis.railbooking.rating.repository.RatePlanRepository;
import com.fuzis.railbooking.rating.repository.RatePlanVersionRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RatePlanService {
    private static final BigDecimal MAX_BASE_PRICE = new BigDecimal("9999999999.99");
    private static final BigDecimal MAX_COEFFICIENT = new BigDecimal("1000000");
    private final RatePlanRepository plans;
    private final RatePlanVersionRepository versions;
    private final CarriageRatePlanRepository carriagePlans;
    private final CurrencyRepository currencies;
    private final SerializableTransactionExecutor transactions;

    public RatePlanService(RatePlanRepository plans, RatePlanVersionRepository versions,
            CarriageRatePlanRepository carriagePlans, CurrencyRepository currencies,
            SerializableTransactionExecutor transactions) {
        this.plans = plans;
        this.versions = versions;
        this.carriagePlans = carriagePlans;
        this.currencies = currencies;
        this.transactions = transactions;
    }

    public List<RatePlanResponse> getAll() {
        return transactions.execute(() -> plans.findAll().stream().map(this::response).toList());
    }

    public RatePlanResponse get(Integer id) {
        return transactions.execute(() -> response(findPlan(id)));
    }

    public RatePlanResponse create(RatePlanRequest request) {
        validate(request);
        return transactions.execute(() -> {
            RatePlan plan = new RatePlan();
            apply(plan, request);
            plan.setVersionNumber(1);
            return response(plans.saveAndFlush(plan));
        });
    }

    public RatePlanResponse update(Integer id, RatePlanRequest request, String changedBy) {
        validate(request);
        if (changedBy == null || changedBy.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User subject is missing");
        }
        return transactions.execute(() -> {
            RatePlan plan = findPlan(id);
            RatePlanVersion version = new RatePlanVersion();
            version.setRatePlanId(plan.getRatePlanId());
            version.setVersionNumber(plan.getVersionNumber());
            version.setName(plan.getName());
            version.setBasePrice(plan.getBasePrice());
            version.setTicketTypePricing(new HashMap<>(plan.getTicketTypePricing()));
            version.setBenefitTypePricing(new HashMap<>(plan.getBenefitTypePricing()));
            version.setCreatedAt(plan.getCreatedAt());
            version.setUpdatedAt(plan.getUpdatedAt());
            version.setChangedBy(changedBy);
            version.setChangedAt(OffsetDateTime.now(ZoneOffset.UTC));
            versions.save(version);

            apply(plan, request);
            plan.setVersionNumber(plan.getVersionNumber() + 1);
            return response(plans.saveAndFlush(plan));
        });
    }

    public void delete(Integer id) {
        transactions.execute(() -> {
            RatePlan plan = findPlan(id);
            if (carriagePlans.existsByRatePlan_RatePlanId(id) || versions.existsByRatePlanId(id)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Rate plan is assigned to a carriage or has archived versions");
            }
            plans.delete(plan);
            return null;
        });
    }

    public List<RatePlanVersionResponse> getVersions(Integer id) {
        return transactions.execute(() -> {
            findPlan(id);
            return versions.findAllByRatePlanIdOrderByVersionNumberDesc(id).stream()
                .map(this::versionResponse).toList();
        });
    }

    public List<CurrencyResponse> getCurrencies() {
        return transactions.execute(() -> currencies.findAll().stream().map(this::currencyResponse).toList());
    }

    public CarriageRatePlanResponse assign(Long carriageId, Integer ratePlanId) {
        if (carriageId == null || carriageId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid carriage identifier");
        }
        return transactions.execute(() -> {
            RatePlan plan = findPlan(ratePlanId);
            CarriageRatePlan mapping = carriagePlans.findById(carriageId).orElseGet(CarriageRatePlan::new);
            mapping.setCarriageId(carriageId);
            mapping.setRatePlan(plan);
            return carriageResponse(carriagePlans.saveAndFlush(mapping));
        });
    }

    public CarriageRatePlanResponse getCarriagePlan(Long carriageId) {
        if (carriageId == null || carriageId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid carriage identifier");
        }
        return transactions.execute(() -> carriagePlans.findByCarriageId(carriageId)
            .map(this::carriageResponse)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Rate plan is not assigned to this carriage")));
    }

    private RatePlan findPlan(Integer id) {
        return plans.findById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Rate plan not found"));
    }

    private void validate(RatePlanRequest request) {
        if (request.getBasePrice().signum() < 0 || request.getBasePrice().scale() > 2
                || request.getBasePrice().precision() > 12
                || request.getBasePrice().compareTo(MAX_BASE_PRICE) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Base price must fit NUMERIC(12,2)");
        }
        validateCoefficients(request.getTicketTypePricing());
        validateCoefficients(request.getBenefitTypePricing());
    }

    private void validateCoefficients(Map<String, BigDecimal> values) {
        if (values == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pricing coefficients are required");
        }
        for (Map.Entry<String, BigDecimal> entry : values.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank() || entry.getKey().length() > 50
                    || entry.getValue() == null || entry.getValue().signum() < 0
                    || entry.getValue().compareTo(MAX_COEFFICIENT) > 0
                    || entry.getValue().precision() > 12 || entry.getValue().scale() > 6) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pricing coefficient");
            }
        }
    }

    private void apply(RatePlan plan, RatePlanRequest request) {
        plan.setName(request.getName().trim());
        plan.setBasePrice(request.getBasePrice());
        plan.setTicketTypePricing(new HashMap<>(request.getTicketTypePricing()));
        plan.setBenefitTypePricing(new HashMap<>(request.getBenefitTypePricing()));
    }

    private RatePlanResponse response(RatePlan plan) {
        return new RatePlanResponse(plan.getRatePlanId(), plan.getName(), plan.getBasePrice(),
            plan.getTicketTypePricing(), plan.getBenefitTypePricing(), plan.getVersionNumber(),
            plan.getCreatedAt(), plan.getUpdatedAt());
    }

    private RatePlanVersionResponse versionResponse(RatePlanVersion version) {
        return new RatePlanVersionResponse(version.getVersionId(), version.getRatePlanId(),
            version.getVersionNumber(), version.getName(), version.getBasePrice(),
            version.getTicketTypePricing(), version.getBenefitTypePricing(),
            version.getCreatedAt(), version.getUpdatedAt(), version.getChangedBy(), version.getChangedAt());
    }

    private CurrencyResponse currencyResponse(Currency currency) {
        return new CurrencyResponse(currency.getCurrencyId(), currency.getCode(), currency.getName(),
            currency.getSymbol(), currency.getMinorUnits(), currency.isDefault());
    }

    private CarriageRatePlanResponse carriageResponse(CarriageRatePlan mapping) {
        RatePlan plan = mapping.getRatePlan();
        return new CarriageRatePlanResponse(mapping.getCarriageId(), plan.getRatePlanId(),
            plan.getName(), mapping.getCreatedAt(), mapping.getUpdatedAt());
    }
}
