package pe.ralvaro.hotelyaback.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(name = "rate")
public class Rate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_type_id", nullable = false)
    private RoomType roomType;
    @Enumerated(EnumType.STRING)
    @Column(name = "mode", length = 20, nullable = false)
    private RateMode mode;
    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;
    @Column(name = "currency", length = 3, nullable = false)
    private String currency;
    @Column(name = "package_hours")
    private Integer packageHours;
    @Column(name = "additional_hour_amount", precision = 12, scale = 2)
    private BigDecimal additionalHourAmount;
    @Column(name = "discount_percent")
    private Integer discountPercent;
    @Column(name = "simulated", nullable = false)
    private boolean simulated;

    protected Rate() {
    }

    public Rate(RoomType roomType, RateMode mode, BigDecimal amount, String currency, Integer packageHours, BigDecimal additionalHourAmount, boolean simulated) {
        this(roomType, mode, amount, currency, packageHours, additionalHourAmount, simulated, null);
    }

    public Rate(RoomType roomType, RateMode mode, BigDecimal amount, String currency, Integer packageHours,
                BigDecimal additionalHourAmount, boolean simulated, Integer discountPercent) {
        this.discountPercent = discountPercent;
        this.roomType = roomType;
        this.mode = mode;
        this.amount = amount;
        this.currency = currency;
        this.packageHours = packageHours;
        this.additionalHourAmount = additionalHourAmount;
        this.simulated = simulated;
    }

    public Long getId() {
        return id;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public RateMode getMode() {
        return mode;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Integer getDiscountPercent() {
        return discountPercent;
    }

    public BigDecimal getEffectiveAmount() {
        if (discountPercent == null) return amount;
        return amount.multiply(BigDecimal.valueOf(100 - discountPercent, 2))
                .setScale(2, RoundingMode.HALF_UP).max(new BigDecimal("0.01"));
    }

    public String getCurrency() {
        return currency;
    }

    public Integer getPackageHours() {
        return packageHours;
    }

    public BigDecimal getAdditionalHourAmount() {
        return additionalHourAmount;
    }

    public boolean getSimulated() {
        return simulated;
    }
}
