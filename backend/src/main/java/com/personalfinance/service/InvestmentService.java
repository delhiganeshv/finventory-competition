package com.personalfinance.service;

import com.personalfinance.enums.AccountType;
import com.personalfinance.enums.TransactionKind;
import com.personalfinance.enums.TransactionStatus;
import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.model.*;
import com.personalfinance.pojo.request.MarketRequest.*;
import com.personalfinance.pojo.response.Portfolio;
import com.personalfinance.pojo.response.Portfolio.*;
import com.personalfinance.repository.*;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

import static com.personalfinance.pojo.response.AccountResponse.decimal;
import static com.personalfinance.service.CurrencyService.*;
import static java.math.BigDecimal.ZERO;

@Service
public class InvestmentService {
    private final AuthenticatedUser owner;
    private final InvestmentRepository assets;
    private final AccountWriteGuard accounts;
    private final TransactionEventRepository events;
    private final AccountEffectRepository effects;
    private final UserPreferencesRepository preferences;
    private final CurrencyService fx;

    public InvestmentService(AuthenticatedUser owner, InvestmentRepository assets, AccountWriteGuard accounts,
                             TransactionEventRepository events, AccountEffectRepository effects,
                             UserPreferencesRepository preferences, CurrencyService fx) {
        this.owner = owner;
        this.assets = assets;
        this.accounts = accounts;
        this.events = events;
        this.effects = effects;
        this.preferences = preferences;
        this.fx = fx;
    }

    @Transactional
    public long create(Asset request) {
        if (request.version() != null) throw new InvalidFieldException("version");
        digits(request.currency());
        try {
            var asset = new Investment(owner.id(), request.name(), request.symbol(), request.type(), request.currency());
            return assets.save(asset).getId();
        } catch (DataIntegrityViolationException duplicate) {
            throw new BusinessConflictException();
        }
    }

    @Transactional
    public void rename(long id, Asset request) {
        var asset = lock(id);
        if (request.version() == null) throw new InvalidFieldException("version");
        if (asset.getVersion() != request.version() || !asset.getCurrency().equals(request.currency())) {
            throw new BusinessConflictException();
        }
        asset.rename(request.name(), request.symbol(), request.type());
        try {
            assets.flush();
        } catch (DataIntegrityViolationException duplicate) {
            throw new BusinessConflictException();
        }
    }

    private Investment lock(long id) {
        return assets.findByUserIdAndId(owner.id(), id).orElseThrow(ResourceNotFoundException::new);
    }

    private void validateDate(LocalDate date) {
        if (date.getYear() < 1 || date.isAfter(fx.today())) throw new InvalidFieldException("date");
    }

    @Transactional
    public Price price(long id, Price request) {
        lock(id);
        validateDate(request.date());
        assets.price(owner.id(), id, request.date(), positive(request.price(), "price"));
        return request;
    }

    private record Disposal(TransactionEvent sale, BigDecimal gain) {}
    private record PositionHistory(Holding holding, List<Disposal> disposals) {}

    private static PositionHistory replay(List<TransactionEvent> history) {
        var holding = new Holding();
        var disposals = new ArrayList<Disposal>();
        for (var event : history) {
            if (event.getStatus() != TransactionStatus.POSTED) continue;
            if (event.getKind() == TransactionKind.BUY) {
                holding.buy(event.getQuantity(), event.getTradeAmount());
            } else {
                var previous = holding.realized();
                holding.sell(event.getQuantity(), event.getTradeAmount());
                disposals.add(new Disposal(event, holding.realized().subtract(previous)));
            }
        }
        return new PositionHistory(holding, disposals);
    }

    // All trades use the same owner-scoped asset lock. Replay detects a negative
    // position at any point, even if a subsequent purchase would cover the gap.
    void checkVoid(TransactionEvent event) {
        lock(event.getInvestmentId());
        var retained = assets.trades(owner.id(), event.getInvestmentId()).stream()
                .filter(item -> !item.getId().equals(event.getId())).toList();
        replay(retained);
    }

    public record Execution(long id, boolean created) {}

    @Transactional
    public Execution trade(long id, UUID key, Trade request) {
        var user = owner.id();
        var asset = lock(id);
        var fingerprint = RequestFingerprint.digest(String.join("|", Long.toString(id),
                request.accountId().toString(), request.side(), request.date().toString(), request.quantity(),
                request.unitPrice(), request.fees(), String.valueOf(request.rate())));
        var previous = events.findByUserIdAndOperationId(user, key);
        if (previous.isPresent()) {
            if (!previous.get().getRequestFingerprint().equals(fingerprint)) throw new BusinessConflictException();
            return new Execution(previous.get().getId(), false);
        }
        var account = accounts.lockActive(request.accountId());
        validateDate(request.date());
        var opening = effects.opening(user, account.getId()).orElseThrow(BusinessConflictException::new);
        if (request.date().isBefore(opening.getTransaction().getTransactionDate())) throw new InvalidFieldException("date");
        if (account.getType() == AccountType.CREDIT_CARD) throw new BusinessConflictException();
        var units = positive(request.quantity(), "quantity");
        var price = positive(request.unitPrice(), "unitPrice");
        var fees = new BigDecimal(request.fees());
        if (fees.signum() != 0) {
            try {
                MonetaryAmount.validate(fees, asset.getCurrency());
            } catch (IllegalArgumentException invalid) {
                throw new InvalidFieldException("fees");
            }
        }
        var side = TransactionKind.valueOf(request.side());
        boolean buy = side == TransactionKind.BUY;
        var gross = units.multiply(price);
        var settlement = settle(buy ? gross.add(fees) : gross.subtract(fees), asset.getCurrency());
        var rate = fx.execution(asset.getCurrency(), account.getCurrency(), request.date(), request.rate());
        var cash = settle(settlement.multiply(rate), account.getCurrency());
        if (buy && effects.balance(user, account.getId()).compareTo(cash) < 0) throw new BusinessConflictException();

        var event = new TransactionEvent(user, side, TransactionStatus.POSTED, cash, account.getCurrency(),
                request.date(), null, key, fingerprint, asset.getName(), null);
        event.trade(id, asset.getCurrency(), units, price, fees, settlement, rate);
        var reporting = preferences.findById(user).orElseThrow(ResourceNotFoundException::new).getReportingCurrency();
        event.reportIn(reporting, reporting.equals(account.getCurrency()) ? rate
                : fx.lookup(asset.getCurrency(), reporting, request.date()));
        try {
            events.save(event);
            if (!buy) replay(assets.trades(user, id));
            effects.save(new AccountEffect(event, account, buy ? cash.negate() : cash));
        } catch (DataIntegrityViolationException duplicate) {
            throw new BusinessConflictException();
        }
        return new Execution(event.getId(), true);
    }

    private TradeEntry entry(AccountEffect posting) {
        var trade = posting.getTransaction();
        var account = posting.getAccount();
        return new TradeEntry(trade.getId(), trade.getVersion(), trade.getStatus().name(), trade.getTransactionDate(),
                trade.getKind().name(), decimal(trade.getQuantity()), decimal(trade.getUnitPrice()), decimal(trade.getFees()),
                decimal(trade.getTradeAmount()), account.getId(), account.getName(), decimal(posting.getSignedAmount()),
                trade.getCurrency(), decimal(trade.getAppliedRate()));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Portfolio portfolio() {
        return valuation(true);
    }

    // Dashboard and reports need the same replay and valuation, without serializing trade history.
    Portfolio valuation(boolean historyRequested) {
        var user = owner.id();
        var target = preferences.findById(user).orElseThrow(ResourceNotFoundException::new).getReportingCurrency();
        var today = fx.today();
        var history = assets.history(user).stream()
                .collect(Collectors.groupingBy(effect -> effect.getTransaction().getInvestmentId()));
        var prices = assets.latest(user, today).stream()
                .collect(Collectors.toMap(InvestmentRepository.Price::getAsset, price -> price));
        var rates = fx.observations(target);
        var holdings = new ArrayList<Position>();
        var allocation = new TreeMap<String, BigDecimal>();
        var total = ZERO;
        var invested = ZERO;
        var realized = ZERO;
        boolean priced = true;
        boolean converted = true;
        boolean returns = true;
        for (var asset : assets.findByUserIdOrderByNameAscIdAsc(user)) {
            var code = asset.getCurrency();
            var trades = history.getOrDefault(asset.getId(), List.of());
            var position = replay(trades.stream().map(AccountEffect::getTransaction).toList());
            var holding = position.holding();
            var price = prices.get(asset.getId());
            var rate = rates.at(code, today);
            var cost = round(holding.cost(), code);
            var gain = round(holding.realized(), code);
            BigDecimal value = ZERO;
            BigDecimal base = ZERO;
            if (holding.quantity().signum() != 0) {
                value = price == null ? null : round(holding.quantity().multiply(price.getPrice()), code);
                base = value == null || rate == null ? null : round(value.multiply(rate), target);
                if (rate == null) converted = false;
                else invested = invested.add(round(cost.multiply(rate), target));
                if (base == null) priced = false;
                else {
                    total = total.add(base);
                    allocation.merge(asset.getAssetType(), base, BigDecimal::add);
                }
            }
            for (var disposal : position.disposals()) {
                var sale = disposal.sale();
                var historical = target.equals(sale.getReportingCurrency()) ? sale.getReportingRate() : null;
                if (historical == null) historical = rates.at(code, sale.getTransactionDate());
                if (historical == null && disposal.gain().signum() != 0) returns = false;
                else if (historical != null) realized = realized.add(round(disposal.gain().multiply(historical), target));
            }
            holdings.add(new Position(asset.getId(), asset.getVersion(), asset.getName(), asset.getSymbol(), asset.getAssetType(), code,
                    decimal(holding.quantity()), decimal(cost), decimal(holding.average()), decimal(gain),
                    price == null ? null : decimal(price.getPrice()), price == null ? null : price.getDate(),
                    decimal(value), value == null ? null : decimal(value.subtract(cost)), decimal(rate), decimal(base),
                    historyRequested ? trades.reversed().stream().map(this::entry).toList() : List.of()));
        }
        var shares = new TreeMap<String, String>();
        if (priced && total.signum() > 0) {
            for (var part : allocation.entrySet()) {
                shares.put(part.getKey(), decimal(part.getValue().movePointRight(2).divide(total, 2, RoundingMode.HALF_UP)));
            }
        }
        return new Portfolio(target, priced ? decimal(total) : null, converted ? decimal(invested) : null,
                returns ? decimal(realized) : null, priced ? decimal(total.subtract(invested)) : null, shares, holdings);
    }
}
