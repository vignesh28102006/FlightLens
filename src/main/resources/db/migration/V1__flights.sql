create table flights (
    flight_date date not null check(flight_date >= date '2024-01-01' and flight_date < date '2024-04-01'),
    airline text not null, origin text not null, destination text not null,
    departure real, arrival real,
    cancelled boolean not null, diverted boolean not null,
    weather real, carrier real, nas real, security real, late_aircraft real
);
create index origin_date on flights(origin,flight_date);
create index destination_date on flights(destination,flight_date);
create index airline_date on flights(airline,flight_date);
create table imports (source text primary key, rows_loaded bigint not null, loaded_at timestamptz default now());
