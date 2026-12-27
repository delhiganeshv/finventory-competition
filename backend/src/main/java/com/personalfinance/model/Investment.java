package com.personalfinance.model;

import jakarta.persistence.*;

@Entity
@Table(name = "investments")
public class Investment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version
    private long version;
    private long userId;
    private String name;
    private String symbol;
    private String assetType;
    private String currency;

    protected Investment() {}

    public Investment(long userId, String name, String symbol, String assetType, String currency) {
        this.userId = userId;
        this.currency = currency;
        rename(name, symbol, assetType);
    }

    public void rename(String name, String symbol, String assetType) {
        this.name = name.strip();
        this.symbol = symbol == null ? null : symbol.strip();
        this.assetType = assetType;
    }

    public long getVersion() { return version; }
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getSymbol() { return symbol; }
    public String getAssetType() { return assetType; }
    public String getCurrency() { return currency; }
}
