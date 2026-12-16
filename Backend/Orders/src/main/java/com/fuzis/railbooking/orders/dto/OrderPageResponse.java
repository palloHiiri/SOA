package com.fuzis.railbooking.orders.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(description = "Страница заказов текущего клиента")
public class OrderPageResponse {
    @Schema(description = "Заказы текущего клиента") private List<OrderResponse> orders;
    @Schema(description = "Номер страницы, начиная с нуля") private int page;
    @Schema(description = "Размер страницы") private int size;
    @Schema(description = "Общее количество заказов текущего клиента") private long totalElements;
    @Schema(description = "Общее количество страниц") private int totalPages;
}
