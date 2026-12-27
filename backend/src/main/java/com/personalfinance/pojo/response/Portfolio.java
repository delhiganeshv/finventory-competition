package com.personalfinance.pojo.response;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record Portfolio(String currency, String value, String cost, String realized, String unrealized,
                        Map<String, String> allocation, List<Position> holdings) {
    public record Position(long id, long version, String name, String symbol, String type, String currency,
                           String quantity, String cost, String average, String realized, String price,
                           LocalDate priceDate, String value, String unrealized, String rate, String converted,
                           List<TradeEntry> history) {}

    public record TradeEntry(long id, long version, String status, LocalDate date, String side,
                             String quantity, String unitPrice, String fees, String settlement,
                             long accountId, String account, String amount, String currency, String rate) {}
}
