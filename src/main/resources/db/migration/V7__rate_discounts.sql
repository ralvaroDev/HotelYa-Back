ALTER TABLE rate ADD COLUMN discount_percent integer;
ALTER TABLE rate ADD CONSTRAINT rate_discount_percent_check
    CHECK (discount_percent BETWEEN 5 AND 95);
