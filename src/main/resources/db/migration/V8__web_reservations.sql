ALTER TABLE hotel
    ADD COLUMN night_check_in time,
    ADD COLUMN night_check_out time,
    ADD CONSTRAINT hotel_night_hours_check CHECK (
        (night_check_in IS NULL AND night_check_out IS NULL)
        OR (night_check_in IS NOT NULL AND night_check_out IS NOT NULL
            AND night_check_in < time '24:00' AND night_check_out < time '24:00'
            AND extract(minute FROM night_check_in) = 0 AND extract(second FROM night_check_in) = 0
            AND extract(minute FROM night_check_out) = 0 AND extract(second FROM night_check_out) = 0)
    );

CREATE TABLE reservation (
    code uuid PRIMARY KEY,
    request_id uuid NOT NULL,
    account_id bigint NOT NULL REFERENCES owner_account(id),
    hotel_id bigint NOT NULL REFERENCES hotel(id),
    room_type_id bigint NOT NULL,
    hotel_name varchar(200) NOT NULL,
    room_name varchar(200) NOT NULL,
    guest_email varchar(254) NOT NULL,
    mode varchar(20) NOT NULL CHECK (mode IN ('HOUR', 'PACKAGE', 'NIGHT')),
    quantity integer NOT NULL CHECK (quantity > 0),
    starts_at timestamptz NOT NULL,
    ends_at timestamptz NOT NULL CHECK (ends_at > starts_at),
    currency varchar(3) NOT NULL,
    total numeric(22,2) NOT NULL CHECK (total > 0),
    created_at timestamptz NOT NULL,
    UNIQUE (account_id, hotel_id, request_id)
);
CREATE INDEX reservation_occupancy_idx ON reservation(room_type_id, ends_at);
CREATE INDEX reservation_account_list_idx ON reservation(account_id, created_at DESC, code DESC);
CREATE INDEX reservation_hotel_list_idx ON reservation(hotel_id, starts_at DESC, code DESC);
REVOKE ALL ON TABLE reservation FROM anon, authenticated, service_role;
